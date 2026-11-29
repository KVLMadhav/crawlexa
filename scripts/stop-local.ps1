#requires -Version 7.0
# Stop only the task-owned native Java process. Run after important audits finish.
$ErrorActionPreference='Stop'
$taskPidFile='D:\Codex-temp\signal-java\application.pid'
if(-not(Test-Path -LiteralPath $taskPidFile)){Write-Host 'No native Crawlexa PID file exists.';return}
$taskProcessId=[int](Get-Content -LiteralPath $taskPidFile -Raw)
$taskProcess=Get-CimInstance Win32_Process -Filter "ProcessId=$taskProcessId"
if(-not $taskProcess){Write-Host 'The recorded native Crawlexa process is already stopped.';return}
if($taskProcess.Name -ne 'java.exe' -or $taskProcess.CommandLine -notmatch '(?i)-jar\s+"?D:\\Codex-temp\\signal-java\\runtime-[0-9a-f-]+\.jar'){
  throw 'The recorded PID does not identify a task-owned Crawlexa runtime JAR. Nothing was stopped.'
}
Stop-Process -Id $taskProcessId
Write-Host 'Native Crawlexa stopped. The database and saved reports remain. In-flight work relies on lease recovery, so finish/cancel important audits before using this helper.'
