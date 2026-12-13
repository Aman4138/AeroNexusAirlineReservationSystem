$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$env:MAVEN_USER_HOME = Join-Path $root '.cache\maven'
$env:npm_config_cache = Join-Path $root '.cache\npm'
$repo = Join-Path $root '.cache\repository'
Push-Location (Join-Path $root 'frontend')
try {
    npm.cmd ci --no-audit --no-fund
    if ($LASTEXITCODE -ne 0) { throw 'npm ci failed' }
    npm.cmd run build
    if ($LASTEXITCODE -ne 0) { throw 'Frontend failed' }
    Set-Location (Join-Path $root 'backend')
    .\mvnw.cmd "-Dmaven.repo.local=$repo" clean verify
    if ($LASTEXITCODE -ne 0) { throw 'Backend failed' }
    Copy-Item -LiteralPath 'target\aeronexus-backend-1.0.0.jar' -Destination (Join-Path $root 'AeroNexus.jar')
} finally { Pop-Location }
