param([ValidateSet('up','stop','status','verify','backup','restore-check')][string]$Action = 'up')
$ErrorActionPreference = 'Stop'
Push-Location (Split-Path $PSScriptRoot -Parent)
function New-PlaceFlowKey {
    $bytes = [byte[]]::new(36)
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    [Convert]::ToBase64String($bytes)
}
function Invoke-PlaceFlowCompose {
    docker compose --project-name placeflow-local --env-file .env.placeflow/settings -f docker-compose.prod.yml @args
    if ($LASTEXITCODE) { throw 'PlaceFlow Compose command failed.' }
}
try {
    if ($IsLinux) {
        # The mounted OpenSSL key is owner-readable on Linux.
        $env:PLACEFLOW_WEB_UID = (id -u)
        if ($env:PLACEFLOW_WEB_UID -eq '0') { throw 'Run as an unprivileged Docker user.' }
    }
    $dir = Join-Path (Get-Location) '.env.placeflow'
    $config = Join-Path $dir 'settings'
    $tls = Join-Path $dir 'tls'
    if ($Action -eq 'up') {
        New-Item -ItemType Directory -Force -Path $tls | Out-Null
        if ($IsLinux) {
            chmod 700 $dir
            if ($LASTEXITCODE) { throw 'Could not protect the settings directory.' }
        }
        if (!(Test-Path $config)) {
            if (docker volume ls --format '{{.Name}}' | Where-Object { $_ -eq 'placeflow-local_records' }) {
                throw 'Restore the original settings for the existing records volume.'
            }
            [IO.File]::WriteAllLines($config, @(
                "PLACEFLOW_ROOT_PASSWORD=$(New-PlaceFlowKey)",
                "PLACEFLOW_DB_PASSWORD=$(New-PlaceFlowKey)",
                "PLACEFLOW_JWT=$(New-PlaceFlowKey)",
                "DEMO_PASSWORD=$(New-PlaceFlowKey)"
            ))
        }
        $ssl = (Get-Command openssl -ErrorAction SilentlyContinue).Source
        if (!$ssl) { $ssl = 'C:\Program Files\Git\usr\bin\openssl.exe' }
        $cert = Join-Path $tls 'localhost.crt'
        $key = Join-Path $tls 'localhost.key'
        if (!(Test-Path $cert) -or !(Test-Path $key)) {
            & $ssl req -x509 -newkey rsa:2048 -nodes -days 90 -subj '/CN=localhost' -addext 'subjectAltName=DNS:localhost' -keyout $key -out $cert
            if ($LASTEXITCODE) { throw 'Could not generate localhost certificate.' }
        }
        Invoke-PlaceFlowCompose up -d --build --wait --wait-timeout 240
        $previous = $env:DEMO_PASSWORD
        try {
            $env:DEMO_PASSWORD = (Get-Content -Raw $config | ConvertFrom-StringData).DEMO_PASSWORD
            Get-Content -Raw scripts/demo.sql | docker compose -p placeflow-local --env-file $config -f docker-compose.prod.yml exec -T -e DEMO_PASSWORD db psql -X -v ON_ERROR_STOP=1 -U pdms_demo -d pdms_demo
            if ($LASTEXITCODE) { throw 'Demo provisioning failed.' }
        } finally { $env:DEMO_PASSWORD = $previous }
        Write-Output 'Open https://localhost:8443 and use the generated DEMO_PASSWORD in .env.placeflow/settings.'
    }
    if ($Action -eq 'stop') { Invoke-PlaceFlowCompose stop }
    if ($Action -eq 'status') { Invoke-PlaceFlowCompose ps }
    if ($Action -eq 'verify') { node scripts/verify-local.mjs; if ($LASTEXITCODE) { throw 'Smoke tests failed.' } }
    if ($Action -eq 'backup') {
        $name = 'backup-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '.dump'
        Invoke-PlaceFlowCompose exec -T db pg_dump -Fc -U pdms_demo -d pdms_demo -f "/tmp/$name"
        try { Invoke-PlaceFlowCompose cp "db:/tmp/$name" ".env.placeflow/$name" }
        finally { Invoke-PlaceFlowCompose exec -T db unlink "/tmp/$name" }
    }
    if ($Action -eq 'restore-check') {
        $file = Get-ChildItem -LiteralPath $dir -Filter 'backup-*.dump' | Sort-Object Name -Descending | Select-Object -First 1
        if (!$file) { throw 'Run backup first.' }
        $scratch = 'restore_' + [guid]::NewGuid().ToString('N')
        Invoke-PlaceFlowCompose cp $file.FullName "db:/tmp/$scratch.dump"
        Invoke-PlaceFlowCompose exec -T db createdb -U postgres -O pdms_demo $scratch
        try {
            Invoke-PlaceFlowCompose exec -T db pg_restore -U pdms_demo -d $scratch --exit-on-error "/tmp/$scratch.dump"
            Invoke-PlaceFlowCompose exec -T db psql -X -U pdms_demo -d $scratch -c 'SELECT count(*) AS restored_accounts FROM users'
        } finally {
            Invoke-PlaceFlowCompose exec -T db dropdb -U postgres $scratch
            Invoke-PlaceFlowCompose exec -T db unlink "/tmp/$scratch.dump"
        }
    }
} finally { Pop-Location }
