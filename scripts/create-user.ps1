param([Parameter(Mandatory=$true)][string]$Email,[switch]$Member,[string]$JavaHome=$env:JAVA_HOME)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath 'D:\ChatGPT\AI-Marketing'
if (-not $JavaHome) { throw 'Install JDK 21 and set JAVA_HOME.' }
$taskSecret=Read-Host 'New password (12–72 characters)' -AsSecureString
$taskPlain=[System.Net.NetworkCredential]::new('', $taskSecret).Password
try {
  $taskInfo=[System.Diagnostics.ProcessStartInfo]::new()
  $taskInfo.FileName=Join-Path $JavaHome 'bin\java.exe'
  $taskInfo.WorkingDirectory='D:\ChatGPT\AI-Marketing'
  $taskInfo.UseShellExecute=$false
  $taskInfo.RedirectStandardInput=$true
  foreach($taskArg in @('-jar','target\signal-marketing-1.0.0.jar',"--signal.create-user=$Email",'--signal.worker=false','--server.port=0')){$taskInfo.ArgumentList.Add($taskArg)}
  if($Member){$taskInfo.ArgumentList.Add('--signal.member')}
  $taskProcess=[System.Diagnostics.Process]::Start($taskInfo)
  $taskProcess.StandardInput.WriteLine($taskPlain)
  $taskProcess.StandardInput.Close()
  $taskProcess.WaitForExit()
  if($taskProcess.ExitCode -ne 0){throw 'User creation failed; check the database and email.'}
} finally {$taskPlain=$null;$taskSecret.Dispose()}
