# 启动本轮隔离验收环境；不覆盖本机 .env，不输出密钥。
$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path $PSScriptRoot -Parent
Set-Location -LiteralPath $taskRoot
$taskConfig = Get-Content target/p0-database.json | ConvertFrom-Json
if ($taskConfig.database -notmatch '^studyhelper_p0_[a-z0-9_]+$') { throw '需要隔离验收库' }
if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) { $env:DB_PASSWORD = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User') }
if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) { throw '用户环境变量 DB_PASSWORD 未配置' }
$env:SPRING_DATASOURCE_URL = $taskConfig.url
$env:JWT_SECRET = [Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
$env:EMBEDDING_API_URL = 'http://127.0.0.1:11434'
$env:EMBEDDING_API_KEY = 'ollama'
$env:EMBEDDING_MODEL = 'qllama/bge-small-zh-v1.5'
$env:EMBEDDING_PATH = '/api/embed'
$env:EMBEDDING_DIMENSION = '512'
$env:AI_DEEPSEEK_THINKING_ENABLED = 'false'
$env:MYBATIS_CONFIGURATION_LOG_IMPL = 'org.apache.ibatis.logging.nologging.NoLoggingImpl'
$env:LOGGING_LEVEL_DEMO16_BACKEND = 'INFO'
$taskProcesses = if (Test-Path target/p0-processes.json) { Get-Content target/p0-processes.json | ConvertFrom-Json } else { [pscustomobject]@{ backend = 0; frontend = 0 } }
$taskPrevious = if ($taskProcesses.backend -gt 0) { Get-CimInstance Win32_Process -Filter ("ProcessId=" + $taskProcesses.backend) } else { $null }
if ($taskPrevious) {
  if ($taskPrevious.Name -ne 'java.exe' -or $taskPrevious.CommandLine -notlike '*backend-0.0.1-SNAPSHOT.jar*') {
    throw '已有 PID 与本轮后端不符，未停止任何进程'
  }
  Stop-Process -Id $taskProcesses.backend
  Wait-Process -Id $taskProcesses.backend -Timeout 15 -ErrorAction SilentlyContinue
}
$taskServer = Start-Process -FilePath 'C:/Program Files/Java/jdk-17.0.19/bin/java.exe' -ArgumentList @('-jar','target/backend-0.0.1-SNAPSHOT.jar') -WorkingDirectory $taskRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput target/p0-server.log -RedirectStandardError target/p0-server-error.log
$taskProcesses.backend = $taskServer.Id
$taskProcesses | ConvertTo-Json | Set-Content target/p0-processes.json
Write-Output ('Started isolated P0 backend PID ' + $taskServer.Id + '; login tokens need refresh.')
