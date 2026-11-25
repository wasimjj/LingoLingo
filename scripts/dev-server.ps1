<#
.SYNOPSIS
  Starts the MultiLingo backend for local development:
  Postgres + Redis (Docker) -> migrations -> content packs -> API on http://127.0.0.1:8000

.EXAMPLE
  .\scripts\dev-server.ps1            # start everything, API in this window (Ctrl+C to stop)
  .\scripts\dev-server.ps1 -Test      # run server + content tests instead of serving
  .\scripts\dev-server.ps1 -Setup     # first time: create server venv and install dependencies
#>
param([switch]$Setup, [switch]$Test)
# Native tools (docker, alembic) log to stderr; check exit codes instead of treating stderr as failure.
$ErrorActionPreference = "Continue"
function Assert-Ok($what) { if ($LASTEXITCODE -ne 0) { Write-Error "$what failed (exit $LASTEXITCODE)"; exit 1 } }
$root = Split-Path $PSScriptRoot -Parent
Set-Location $root
$py = Join-Path $root "server\.venv\Scripts\python.exe"

if (-not (Test-Path "$root\.env")) {
    Write-Error ".env is missing. Copy .env.example to .env and set JWT_SECRET and POSTGRES_PASSWORD (see docs/SETUP.md)."; exit 1
}
if ($Setup -or -not (Test-Path $py)) {
    Write-Host "Creating server virtual environment..."
    python -m venv server\.venv
    & $py -m pip install --upgrade pip
    & $py -m pip install -e "server[dev]"; Assert-Ok "Dependency install"
}

cmd /c "docker info >nul 2>&1"
if ($LASTEXITCODE -ne 0) { Write-Error "Docker is not running. Start Docker Desktop and try again."; exit 1 }
cmd /c "docker compose up -d db redis 2>&1"; Assert-Ok "docker compose up"
Write-Host "Waiting for Postgres..."
for ($i = 0; $i -lt 60; $i++) {
    $state = docker inspect -f "{{.State.Health.Status}}" multilingo-db-1 2>$null
    if ($state -eq "healthy") { break }
    Start-Sleep -Seconds 1
}
if ($state -ne "healthy") { Write-Error "Postgres did not become healthy."; exit 1 }

Push-Location server
cmd /c "`"$py`" -m alembic upgrade head 2>&1"; Assert-Ok "Database migration"
Pop-Location
& $py tools\content\compile.py | Select-Object -Last 1; Assert-Ok "Content compile"

if ($Test) {
    & $py -m pytest server\tests tools\content\tests -q -p no:cacheprovider
    exit $LASTEXITCODE
}

Write-Host "API: http://127.0.0.1:8000  (docs: http://127.0.0.1:8000/docs, emulator: http://10.0.2.2:8000)"
Push-Location server
& $py -m uvicorn multilingo_server.main:app_factory --factory --host 127.0.0.1 --port 8000 --reload
Pop-Location
