#requires -Version 7.0
# Dot-source: . .\scripts\manual-api.ps1
# Session cookies and CSRF tokens stay in this PowerShell process; no provider key is needed.

$script:CrawlexaBase = 'http://127.0.0.1:8099'
$script:CrawlexaSession = $null
$script:CrawlexaHeaders = @{}

function Connect-Crawlexa {
    [CmdletBinding()]
    param([switch]$UseLocalReviewAccount, [string]$Email,
          [ValidateSet('http://127.0.0.1:8095','http://127.0.0.1:8099')][string]$BaseUrl='http://127.0.0.1:8099')
    $ErrorActionPreference = 'Stop'
    $script:CrawlexaBase=$BaseUrl
    $health=Invoke-RestMethod -NoProxy -Uri "$script:CrawlexaBase/actuator/health/readiness" -TimeoutSec 45
    if($health.status-ne'UP'){throw 'Crawlexa is not ready. Start the services and inspect startup logs before signing in.'}
    if ($UseLocalReviewAccount) {
        $access = Get-Content -LiteralPath 'D:\Codex-temp\signal-java\local-access.json' -Raw | ConvertFrom-Json
        $Email = $access.email
        $secret = ConvertTo-SecureString $access.protectedPassword
    } else {
        if (-not $Email) { $Email = Read-Host 'Account email' }
        $secret = Read-Host 'Account password' -AsSecureString
    }
    try {
        $login = Invoke-WebRequest -NoProxy -Uri "$script:CrawlexaBase/login" -SessionVariable session -TimeoutSec 60
        $token = [regex]::Match($login.Content, 'name="_csrf"[^>]*value="([^"]+)"').Groups[1].Value
        if (-not $token) { throw 'The login page did not provide a CSRF token.' }
        $plain = [Net.NetworkCredential]::new('', $secret).Password
        $null = Invoke-WebRequest -NoProxy -Uri "$script:CrawlexaBase/login" -Method Post -WebSession $session -TimeoutSec 60 -Body @{username=$Email; password=$plain; _csrf=$token}
        $signalHomeResponse = Invoke-WebRequest -NoProxy -Uri "$script:CrawlexaBase/" -WebSession $session -TimeoutSec 60
        if ($signalHomeResponse.Content -notmatch 'id="audit-form"') { throw 'Sign-in failed or login is temporarily limited. Check the account/password.' }
        $csrf = [regex]::Match($signalHomeResponse.Content, 'name="csrf-token"[^>]*content="([^"]+)"').Groups[1].Value
        $header = [regex]::Match($signalHomeResponse.Content, 'name="csrf-header"[^>]*content="([^"]+)"').Groups[1].Value
        if (-not $csrf -or -not $header) { throw 'The signed-in page did not provide CSRF metadata.' }
        $script:CrawlexaSession = $session
        $script:CrawlexaHeaders = @{$header=$csrf}
        Write-Host "Signed in as $Email. Session and CSRF values are kept private."
    } finally {
        $plain = $null
        $secret.Dispose()
    }
}

function Invoke-CrawlexaApi {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory)][ValidatePattern('^/(audits(?:/[^\s?#]*)?(?:\?[^\s]*)?|openapi\.yaml)$')][string]$Path,
        [ValidateSet('GET','POST','DELETE')][string]$Method='GET',
        [object]$Body,
        [string]$IdempotencyKey,
        [switch]$WithoutCsrf
    )
    if (-not $script:CrawlexaSession) { throw 'Run Connect-Crawlexa first.' }
    # Invoke-WebRequest can retain supplied headers on WebRequestSession. Clear them so
    # missing-header/CSRF probes really omit those headers; the cookie container is unchanged.
    $script:CrawlexaSession.Headers.Clear()
    $headers = @{}
    if (-not $WithoutCsrf) { foreach ($entry in $script:CrawlexaHeaders.GetEnumerator()) { $headers[$entry.Key]=$entry.Value } }
    if ($IdempotencyKey) { $headers['Idempotency-Key']=$IdempotencyKey }
    $arguments = @{Uri="$script:CrawlexaBase/api/v1$Path"; Method=$Method; WebSession=$script:CrawlexaSession; Headers=$headers; TimeoutSec=60; SkipHttpErrorCheck=$true; ErrorAction='Stop'}
    if ($null -ne $Body) {
        $arguments.ContentType='application/json'
        $arguments.Body=ConvertTo-Json -InputObject $Body -Depth 25 -Compress
    }
    try { $response = Invoke-WebRequest -NoProxy @arguments }
    catch { throw 'No HTTP response was obtained. Check readiness and container logs. An audit submission may have been accepted: inspect history or retry with the SAME Idempotency-Key before creating another job.' }
    $data = $null
    if ($response.Content) {
        try { $data = ConvertFrom-Json -InputObject $response.Content -Depth 100 }
        catch { $data = $response.Content }
    }
    [pscustomobject]@{Status=[int]$response.StatusCode; Data=$data; CorrelationId=($response.Headers['X-Correlation-ID'] -join ','); RetryAfter=($response.Headers['Retry-After'] -join ',')}
}

function New-CrawlexaAudit {
    [CmdletBinding()]
    param([Parameter(Mandatory)][string]$Url, [string[]]$Exclusions=@(), [string]$Key=([guid]::NewGuid().ToString()))
    Invoke-CrawlexaApi -Path '/audits' -Method POST -IdempotencyKey $Key -Body @{url=$Url; exclusions=@($Exclusions)}
}

function Get-CrawlexaAudit {
    [CmdletBinding()]
    param([Parameter(Mandatory)][guid]$Id, [switch]$Wait, [ValidateRange(1,600)][int]$TimeoutSeconds=360)
    $deadline=[DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
    do {
        $response=Invoke-CrawlexaApi -Path "/audits/$Id"
        if ($response.Status -ne 200) { return $response }
        if (-not $Wait -or $response.Data.status -notin @('QUEUED','RUNNING')) { return $response.Data }
        Write-Host ($response.Data.status + ' | ' + $response.Data.stage)
        if ([DateTime]::UtcNow -ge $deadline) { throw "Polling timed out. The durable audit still exists: $Id" }
        Start-Sleep -Seconds 3
    } while ($true)
}

function Export-CrawlexaAudit {
    [CmdletBinding()]
    param([Parameter(Mandatory)][guid]$Id, [ValidateSet('json','csv')][string]$Format='json', [string]$Directory='D:\ChatGPT\AI-Marketing\reports\manual-tests')
    if (-not $script:CrawlexaSession) { throw 'Run Connect-Crawlexa first.' }
    New-Item -ItemType Directory -Path $Directory -Force | Out-Null
    $path=Join-Path $Directory "crawlexa-$Id.$Format"
    $null=Invoke-WebRequest -NoProxy -Uri "$script:CrawlexaBase/api/v1/audits/$Id/export?format=$Format" -WebSession $script:CrawlexaSession -OutFile $path -TimeoutSec 60 -ErrorAction Stop
    Write-Output $path
}

function Show-CrawlexaMetrics {
    [CmdletBinding()]
    param([Parameter(Mandatory,ValueFromPipeline)][object]$Audit)
    process {
        $Audit | Select-Object id,url,status,aiStatus
        if ($Audit.report) {
            $Audit.report.metrics | Format-Table group,name,score,pass,fail,unknown,advisory,na -AutoSize
            Write-Host ('Core: ' + $Audit.report.core.value + '; extended: ' + $Audit.report.extended.value + '; provisional: ' + $Audit.report.extended.provisional)
        }
    }
}

# Keep commands from earlier manual guides working in the same shell.
Set-Alias -Name Connect-Signal -Value Connect-Crawlexa
Set-Alias -Name Invoke-SignalApi -Value Invoke-CrawlexaApi
Set-Alias -Name New-SignalAudit -Value New-CrawlexaAudit
Set-Alias -Name Get-SignalAudit -Value Get-CrawlexaAudit
Set-Alias -Name Export-SignalAudit -Value Export-CrawlexaAudit
Set-Alias -Name Show-SignalMetrics -Value Show-CrawlexaMetrics
