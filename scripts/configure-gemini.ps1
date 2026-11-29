# Run with dot-sourcing so the environment remains in your current PowerShell session.
# . .\scripts\configure-gemini.ps1
$taskSecret=Read-Host 'Gemini API key (private input)' -AsSecureString
try {$env:GEMINI_API_KEY=[System.Net.NetworkCredential]::new('', $taskSecret).Password} finally {$taskSecret.Dispose()}
$env:GEMINI_MODEL='gemini-3.1-flash-lite'
$env:LLM_ENABLED='true'
# Set this after reviewing the quotas for your project in AI Studio.
$env:LLM_PROVIDER_LIMITS_VERIFIED='false'
Write-Host 'Key loaded for this shell only. Review free-tier project quotas, then set LLM_PROVIDER_LIMITS_VERIFIED=true before starting the worker.'
