$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
$settings = Join-Path (Get-Location) '.env.demo'
if (Test-Path -LiteralPath $settings) { throw 'Demo already configured. Start pdms-demo-postgres instead.' }

function New-DemoSecret {
    $bytes = New-Object byte[] 36
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes); return [Convert]::ToBase64String($bytes) }
    finally { $rng.Dispose() }
}

$previous = $env:POSTGRES_PASSWORD
try {
    $env:POSTGRES_PASSWORD = New-DemoSecret
    docker run --detach --name pdms-demo-postgres --publish 127.0.0.1:5434:5432 --env POSTGRES_DB=pdms_demo --env POSTGRES_USER=pdms_demo --env POSTGRES_PASSWORD postgres:17
    if ($LASTEXITCODE -ne 0) { throw 'Could not create demo container.' }
    @(
        "DEMO_DB_PASSWORD=$env:POSTGRES_PASSWORD"
        "DEMO_JWT_SECRET=$(New-DemoSecret)"
        "DEMO_PASSWORD=$(New-DemoSecret)"
    ) | Set-Content -LiteralPath $settings -Encoding ascii
} finally {
    $env:POSTGRES_PASSWORD = $previous
}
Write-Host 'Demo credentials saved in ignored .env.demo. Start the demo profile, then run seed-demo.ps1.'
