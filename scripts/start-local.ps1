#requires -Version 7.0
param([string]$JavaHome=$env:JAVA_HOME,[ValidateRange(1,65535)][int]$Port=8095)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath 'D:\ChatGPT\AI-Marketing'
try {
  $taskHealth=Invoke-RestMethod -NoProxy -Uri "http://127.0.0.1:$Port/actuator/health/readiness" -TimeoutSec 3
  if($taskHealth.status -eq 'UP') { Write-Host "Crawlexa is already ready at http://127.0.0.1:$Port/ . Reusing the running process; no duplicate launched."; return }
} catch { }
$taskListener=Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
if($taskListener) { throw "Port $Port is already in use but readiness is not UP. Inspect its existing process/logs before starting another copy." }
if (-not $JavaHome) {
  $taskBundled='D:\Codex-temp\signal-java\jdk\jdk-21.0.9+10'
  if(Test-Path -LiteralPath $taskBundled){$JavaHome=$taskBundled}else{throw 'Set JAVA_HOME to JDK 21.'}
}
if(-not(Test-Path -LiteralPath 'target\signal-marketing-1.0.0.jar')){throw 'Build first: .\mvnw.cmd verify'}
docker compose up -d db
if($LASTEXITCODE-ne 0){throw 'Start Docker Desktop, then retry.'}
$env:DATABASE_URL='jdbc:postgresql://127.0.0.1:55436/signal_java'
$env:PORT=[string]$Port
$taskLogs='D:\Codex-temp\signal-java'
New-Item -ItemType Directory -Path $taskLogs -Force|Out-Null
$taskRuntimeJar=Join-Path $taskLogs ('runtime-'+[guid]::NewGuid().ToString()+'.jar')
Copy-Item -LiteralPath 'D:\ChatGPT\AI-Marketing\target\signal-marketing-1.0.0.jar' -Destination $taskRuntimeJar
$taskProcess=Start-Process -FilePath (Join-Path $JavaHome 'bin\java.exe') -ArgumentList @('-jar',$taskRuntimeJar) -WorkingDirectory 'D:\ChatGPT\AI-Marketing' -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $taskLogs 'application.log') -RedirectStandardError (Join-Path $taskLogs 'application-error.log')
$taskProcess.Id | Set-Content -LiteralPath (Join-Path $taskLogs 'application.pid')
Write-Host "Crawlexa is starting at http://127.0.0.1:$Port/ . Logs: $taskLogs"
