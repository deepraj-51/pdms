# Run once from the project root after starting the existing local Docker Compose service.
$ErrorActionPreference = 'Stop'
$target = Join-Path (Split-Path $PSScriptRoot -Parent) '.env.test'
if (Test-Path -LiteralPath $target) { throw '.env.test already exists. Refusing to overwrite it.' }
function New-PdmsSecret {
    $bytes = [byte[]]::new(36)
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [Convert]::ToBase64String($bytes)
}
$password = New-PdmsSecret
$jwt = New-PdmsSecret
# Base64 contains no SQL quotes. Pass SQL through stdin, never on the command line.
@"
CREATE ROLE pdms_test_user LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD '$password';
CREATE DATABASE pdms_test OWNER pdms_test_user;
REVOKE CONNECT ON DATABASE pdms_test FROM PUBLIC;
GRANT CONNECT ON DATABASE pdms_test TO pdms_test_user;
"@ | docker exec -i pdms-postgres sh -c 'psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d postgres'
if ($LASTEXITCODE -ne 0) { throw 'Test provisioning failed. No existing databases or credentials were replaced.' }
[IO.File]::WriteAllLines($target, @("TEST_DB_PASSWORD=$password","TEST_JWT_SECRET=$jwt"))
Write-Output 'Created pdms_test and the ignored .env.test configuration.'
