#requires -Version 7.0
param(
    [string[]]$Urls=@('https://books.toscrape.com/','https://the-internet.herokuapp.com/status_codes'),
    [guid[]]$ResumeAuditIds=@(),
    [ValidateSet('http://127.0.0.1:8095','http://127.0.0.1:8099')][string]$BaseUrl='http://127.0.0.1:8099',
    [switch]$UseLocalReviewAccount,
    [string]$Email
)
$ErrorActionPreference='Stop'
. 'D:\ChatGPT\AI-Marketing\scripts\manual-api.ps1'
Connect-Crawlexa -UseLocalReviewAccount:$UseLocalReviewAccount -Email $Email -BaseUrl $BaseUrl
$directory=Join-Path 'D:\ChatGPT\AI-Marketing\reports\manual-tests' ([DateTime]::UtcNow.ToString('yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $directory -Force | Out-Null
$summaries=[Collections.Generic.List[object]]::new()
function Save-CrawlexaBaseline([object]$audit) {
    $null=Export-CrawlexaAudit -Id $audit.id -Directory $directory
    Show-CrawlexaMetrics -Audit $audit
    $pageCount=if($null-ne$audit.report){@($audit.report.pages).Count}else{0}
    $destinationCount=if($null-ne$audit.report){@($audit.report.links).Count}else{0}
    $summaries.Add([pscustomobject]@{id=$audit.id;url=$audit.url;status=$audit.status;aiStatus=$audit.aiStatus;createdAt=$audit.createdAt;configuration=$audit.report.configuration;pages=$pageCount;destinations=$destinationCount;requests=$audit.report.requests;core=$audit.report.core;extended=$audit.report.extended;metrics=$audit.report.metrics;performance=$audit.report.performance;confirmedHttpErrors=@($audit.report.links|Where-Object{$null-ne$_.httpStatus-and$_.httpStatus-ge400-and$_.httpStatus-le599}|Select-Object original,destination,httpStatus,referringPages)})
}
foreach($resumeId in $ResumeAuditIds) {
    Write-Host "Resuming saved audit $resumeId; no new audit or Gemini request."
    $audit=Get-CrawlexaAudit -Id $resumeId -Wait -TimeoutSeconds 600
    Save-CrawlexaBaseline $audit
}
foreach($url in $Urls) {
    Write-Host "Starting measured baseline: $url (no Gemini request)"
    $requestKey=[guid]::NewGuid().ToString()
    $requestFile=Join-Path $directory ('request-'+$requestKey+'.json')
    @{url=$url;idempotencyKey=$requestKey}|ConvertTo-Json|Set-Content -LiteralPath $requestFile
    $created=New-CrawlexaAudit -Url $url -Key $requestKey
    if($created.Status -ne 202) { throw ('Audit creation returned ' + $created.Status + ': ' + $created.Data.message) }
    Write-Host ('Saved audit ID: '+$created.Data.id)
    @{url=$url;idempotencyKey=$requestKey;id=$created.Data.id}|ConvertTo-Json|Set-Content -LiteralPath $requestFile
    $audit=Get-CrawlexaAudit -Id $created.Data.id -Wait -TimeoutSeconds 600
    Save-CrawlexaBaseline $audit
}
ConvertTo-Json -InputObject $summaries.ToArray() -Depth 40 | Set-Content -LiteralPath (Join-Path $directory 'summary.json')
Write-Host "Baseline exports saved in $directory. These are dated observations, not guaranteed future values."
