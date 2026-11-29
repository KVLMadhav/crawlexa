#requires -Version 7.0
# Prepared local installation: Java on Windows; existing PostgreSQL/browser containers.
param(
    [ValidateRange(1,65535)][int]$Port=8099,
    [ValidateRange(1,100)][int]$MaxPages=8,
    [ValidateRange(1,300)][int]$MaxDestinations=40,
    [ValidateRange(10,600)][int]$MaxRequests=80,
    [switch]$WithoutPerformance,
    [switch]$EnableAI
)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath 'D:\ChatGPT\AI-Marketing'
$env:JAVA_HOME='D:\Codex-temp\signal-java\jdk\jdk-21.0.9+10'
$env:PATH=$env:JAVA_HOME+'\bin;'+$env:PATH
docker compose --profile performance start db proxy browser lab-gateway
if($LASTEXITCODE-ne0){throw 'Start Docker Desktop and prepare the existing services using the manual guide.'}
$taskRunning=$false
try{$taskRunning=(Invoke-RestMethod -NoProxy "http://127.0.0.1:$Port/actuator/health/readiness" -TimeoutSec 3).status-eq'UP'}catch{}
if($taskRunning){
    if($EnableAI-or$WithoutPerformance-or$PSBoundParameters.ContainsKey('MaxPages')-or$PSBoundParameters.ContainsKey('MaxDestinations')-or$PSBoundParameters.ContainsKey('MaxRequests')){throw 'The app is already running. Finish/cancel important audits, run scripts/stop-local.ps1, then relaunch to change its configuration.'}
    Write-Host "Crawlexa is already ready at http://127.0.0.1:$Port/ . No duplicate process launched."
    return
}
if($EnableAI){
    if(-not$env:GEMINI_API_KEY-or$env:GEMINI_MODEL-ne'gemini-3.1-flash-lite'-or$env:LLM_PROVIDER_LIMITS_VERIFIED-ne'true'){throw 'Dot-source scripts/configure-gemini.ps1 privately and verify the provider limits first. No key is printed or saved by this helper.'}
    $env:LLM_ENABLED='true'
    if(-not$env:LLM_REQUESTS_PER_DAY){$env:LLM_REQUESTS_PER_DAY='1'}
}else{$env:LLM_ENABLED='false'}
$env:WORKER_ENABLED='true'
$env:MAX_PAGES=[string]$MaxPages
$env:MAX_DESTINATIONS=[string]$MaxDestinations
$env:MAX_REQUESTS=[string]$MaxRequests
$env:PERFORMANCE_ENABLED=if($WithoutPerformance){'false'}else{'true'}
$env:PERFORMANCE_URL='http://127.0.0.1:8096'
# Existing local proxy/sandbox setup was checked; recheck if you alter that infrastructure.
$env:EGRESS_VERIFIED='true'
& 'D:\ChatGPT\AI-Marketing\scripts\start-local.ps1' -JavaHome $env:JAVA_HOME -Port $Port
$taskDeadline=[DateTime]::UtcNow.AddSeconds(90)
do {
    try {
        if((Invoke-RestMethod -NoProxy "http://127.0.0.1:$Port/actuator/health/readiness" -TimeoutSec 3).status-eq'UP'){
            Write-Host "Crawlexa is ready at http://127.0.0.1:$Port/ ."
            return
        }
    } catch {}
    Start-Sleep -Seconds 2
} while([DateTime]::UtcNow-lt$taskDeadline)
throw 'Startup did not become ready within 90 seconds. Inspect D:\Codex-temp\signal-java\application.log and application-error.log; do not launch another copy.'
