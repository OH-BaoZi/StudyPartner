param([switch]$NoBuild)

$ErrorActionPreference = 'Stop'
$savedEnvironment = @{}
Push-Location $PSScriptRoot
try {
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        throw 'Docker is not installed. Install Docker Desktop with Linux containers first.'
    }
    $dockerOs = docker info --format '{{.OSType}}' 2>$null
    if ($LASTEXITCODE -ne 0) {
        throw 'Docker Engine is not running. Start Docker Desktop with Linux containers, then retry.'
    }
    if ($dockerOs -ne 'linux') { throw 'Switch Docker Desktop to Linux containers, then retry.' }
    docker compose version | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Docker Compose v2 or later is required.' }

    if (-not (Test-Path -LiteralPath '.env')) {
        $template = [System.IO.File]::ReadAllText((Join-Path $PSScriptRoot '.env.example'))
        $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try {
            foreach ($name in @('DB_ROOT_PASSWORD', 'DB_PASSWORD', 'REDIS_PASSWORD', 'JWT_SECRET')) {
                $bytes = New-Object byte[] 32
                $random.GetBytes($bytes)
                $secret = [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
                $template = $template.Replace("__GENERATE_${name}__", $secret)
            }
        } finally { $random.Dispose() }
        $path = Join-Path $PSScriptRoot '.env'
        $stream = [System.IO.File]::Open($path, [System.IO.FileMode]::CreateNew)
        try {
            $content = (New-Object System.Text.UTF8Encoding($false)).GetBytes($template)
            $stream.Write($content, 0, $content.Length)
        } finally { $stream.Dispose() }
        Write-Host 'Created .env with random database, Redis and JWT secrets. Add your model keys there for AI features.'
    }

    if (Select-String -LiteralPath '.env' -Pattern '__GENERATE_' -Quiet) {
        throw 'Unreplaced secret placeholders in .env. Set independent random passwords and a JWT_SECRET of at least 32 bytes.'
    }
    # Prefer the repository .env over inherited native-development settings.
    # Restore the caller's process environment even when startup fails.
    foreach ($line in [System.IO.File]::ReadAllLines((Join-Path $PSScriptRoot '.env'))) {
        if ($line -match '^\s*(?:export\s+)?((?:APP_|DB_|REDIS_|JWT_|CORS_|DEEPSEEK_|VISION_|EMBEDDING_|VECTOR_|MILVUS_)[A-Z0-9_]+)\s*=') {
            $name = $Matches[1]
            if (-not $savedEnvironment.ContainsKey($name)) {
                $savedEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
                Remove-Item -LiteralPath "Env:$name" -ErrorAction SilentlyContinue
            }
        }
    }
    docker compose config --quiet
    if ($LASTEXITCODE -ne 0) { throw 'Invalid Docker Compose configuration.' }
    $composeArgs = @('compose', 'up', '-d', '--wait', '--wait-timeout', '240')
    if ($NoBuild) { $composeArgs += '--no-build' } else { $composeArgs += '--build' }
    & docker @composeArgs
    if ($LASTEXITCODE -ne 0) { throw 'Startup failed. Inspect: docker compose logs --tail=100' }
    docker compose ps
    Write-Host 'StudyAgent is ready. Use the published port above (default: http://localhost:8088).'
} finally {
    foreach ($name in $savedEnvironment.Keys) {
        if ($null -eq $savedEnvironment[$name]) {
            Remove-Item -LiteralPath "Env:$name" -ErrorAction SilentlyContinue
        } else {
            [Environment]::SetEnvironmentVariable($name, $savedEnvironment[$name], 'Process')
        }
    }
    Pop-Location
}
