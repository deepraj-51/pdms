$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot)
$previous = $env:DEMO_PASSWORD
try {
    $env:DEMO_PASSWORD = (Get-Content .env.demo -Raw | ConvertFrom-StringData).DEMO_PASSWORD
    if ($env:DEMO_PASSWORD.Length -ne 48) { throw 'Expected generated demo credentials.' }
    Get-Content scripts/demo.sql -Raw | docker exec -i --env DEMO_PASSWORD pdms-demo-postgres psql -X -v ON_ERROR_STOP=1 -U pdms_demo -d pdms_demo
    if ($LASTEXITCODE -ne 0) { throw 'Seed failed. Check the demo server completed Flyway startup.' }
} finally {
    $env:DEMO_PASSWORD = $previous
}
