$ErrorActionPreference = 'Stop'
Push-Location (Split-Path $PSScriptRoot -Parent)
try {
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Docker Compose is required. Start Docker Desktop first.' }
    docker compose version
    if ($LASTEXITCODE) { throw 'Docker Compose v2 not available' }
    $settings = Join-Path $PSScriptRoot '.env'
    if (-not (Test-Path -LiteralPath $settings)) {
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        try {
            $lines = foreach ($name in 'DB_PASSWORD','MYSQL_ROOT_PASSWORD','JWT_SECRET') {
                $buf = New-Object byte[] 32
                $rng.GetBytes($buf)
                $name + '=' + [BitConverter]::ToString($buf).Replace('-', '')
            }
            [IO.File]::WriteAllLines($settings,[string[]]$lines,[Text.Encoding]::ASCII)
        } finally { $rng.Dispose() }
    }
    docker compose --env-file $settings config --quiet
    if ($LASTEXITCODE) { throw 'Invalid Compose configuration' }
    docker compose --env-file $settings up --build --detach --wait
    if ($LASTEXITCODE) { throw 'Startup failed, see docker compose logs' }
    $port = if ($env:DEMO_PORT) { $env:DEMO_PORT } else { '8180' }
    $endpoint = "http://127.0.0.1:$port"
    $report = Invoke-RestMethod -Uri "$endpoint/api/reports/demo" -TimeoutSec 10
    if (-not $report.sessionId) { throw 'Report smoke check failed' }
    Write-Host "Ready at $endpoint"
} finally { Pop-Location }
