# Simulation continue de collectes AWS (aws-prod-101) et Azure (az-sub-202)
# Toutes les 10 secondes jusqu'a Ctrl+C.
# Les ressources inactives restent inactives (profils stables cote backend).
# Utilisation : .\simulation.ps1
param(
    [string]$BaseUrl = "http://localhost:8081",
    [int]$IntervalSeconds = 10,
    [string]$AwsAccountId = "aws-prod-101",
    [string]$AzureAccountId = "az-sub-202"
)

$ErrorActionPreference = "Continue"
$PidFile = Join-Path $PSScriptRoot ".simulation.pid"
$PID | Set-Content -Path $PidFile

function Invoke-Collect([string]$Provider, [string]$AccountId) {
    $body = @{
        provider = $Provider
        accountId = $AccountId
        asyncViaRabbitMq = $false
    } | ConvertTo-Json -Compress

    try {
        $res = Invoke-RestMethod -Uri "$BaseUrl/api/ingestion/collect" -Method Post -ContentType "application/json" -Body $body -TimeoutSec 15
        $ts = Get-Date -Format "HH:mm:ss"
        Write-Host "[$ts] OK $Provider ($AccountId) -> $($res.count) ressources traitees" -ForegroundColor Green
    } catch {
        $ts = Get-Date -Format "HH:mm:ss"
        Write-Host "[$ts] ERREUR $Provider ($AccountId) : $($_.Exception.Message)" -ForegroundColor Red
    }
}

Write-Host "Simulation CloudOptima demarree (AWS: $AwsAccountId, Azure: $AzureAccountId, intervalle: ${IntervalSeconds}s). Ctrl+C pour arreter." -ForegroundColor Cyan

try {
    while ($true) {
        Invoke-Collect -Provider "AWS" -AccountId $AwsAccountId
        Invoke-Collect -Provider "AZURE" -AccountId $AzureAccountId
        Start-Sleep -Seconds $IntervalSeconds
    }
} finally {
    if (Test-Path $PidFile) {
        Remove-Item -Path $PidFile -Force -ErrorAction SilentlyContinue
    }
    Write-Host "Simulation arretee." -ForegroundColor Yellow
}
