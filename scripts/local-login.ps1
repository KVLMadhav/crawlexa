param([ValidateRange(1,65535)][int]$Port=8095)
$ErrorActionPreference='Stop'
$taskAccess=Get-Content -LiteralPath 'D:\Codex-temp\signal-java\local-access.json' -Raw|ConvertFrom-Json
$taskSecret=ConvertTo-SecureString $taskAccess.protectedPassword
try {Set-Clipboard -Value ([System.Net.NetworkCredential]::new('', $taskSecret).Password)} finally {$taskSecret.Dispose()}
Write-Host ('Account: '+$taskAccess.email)
Write-Host "The local review password is on your clipboard. Paste it into http://127.0.0.1:$Port/login, then clear your clipboard."
