<#
.SYNOPSIS
    Simulates real-time AWS & Azure cloud servers, cost spikes, idle GPUs, orphan resources,
    and 24h GBM-LSTM forecasts so you can watch the CloudOptima Analytics dashboard update LIVE.

.EXAMPLE
    .\scripts\simulate-cloud-traffic.ps1                  # Sends 15 events (1 every 3s) + 1 forecast
    .\scripts\simulate-cloud-traffic.ps1 -Continuous      # Runs continuously until Ctrl+C
    .\scripts\simulate-cloud-traffic.ps1 -Count 30 -IntervalSeconds 2
#>
param(
    [string]$GatewayUrl = "http://localhost:8090",
    [int]$Count = 15,
    [int]$IntervalSeconds = 3,
    [switch]$Continuous
)

$ErrorActionPreference = "Continue"
$rng = New-Object System.Random

$teams = @("ai-labs", "platform-ops", "finops-core", "data-engineering")
$providers = @("AWS", "AZURE")
$regions = @{
    "AWS"   = @("eu-west-3", "eu-west-1", "us-east-1")
    "AZURE" = @("westeurope", "northeurope", "eastus")
}

function New-SimulatedEvent([int]$seq) {
    $team = $teams[$rng.Next($teams.Count)]
    $provider = $providers[$rng.Next($providers.Count)]
    $region = $regions[$provider][$rng.Next($regions[$provider].Count)]
    $roll = $rng.Next(100)

    if ($roll -lt 22) {
        # Idle expensive GPU (triggers VAE IDLE_GPU CRITICAL)
        return @{
            externalResourceId = "sim-gpu-$seq-$($team.Substring(0,3))"
            provider           = $provider
            resourceType       = "GPU_INSTANCE"
            region             = $region
            owner              = $team
            teamTag            = "ai-labs"
            productTag         = "llm-training"
            environmentTag     = if ($rng.Next(2) -eq 0) { "prod" } else { "staging" }
            billingAmount      = [math]::Round(2400 + $rng.NextDouble() * 1900, 2)
            currency           = "USD"
            cpuUtilization     = [math]::Round(1.0 + $rng.NextDouble() * 7.5, 1)
            memoryUtilization  = [math]::Round(4.0 + $rng.NextDouble() * 10.0, 1)
            attached           = $true
            resourceState      = "running"
        }
    } elseif ($roll -lt 38) {
        # Cost spike (triggers Isolation Forest COST_SPIKE)
        return @{
            externalResourceId = "sim-spike-db-$seq"
            provider           = $provider
            resourceType       = "DATABASE"
            region             = $region
            owner              = $team
            teamTag            = $team
            productTag         = "core-api"
            environmentTag     = "prod"
            billingAmount      = [math]::Round(850 + $rng.NextDouble() * 650, 2)
            currency           = "USD"
            cpuUtilization     = [math]::Round(50 + $rng.NextDouble() * 30, 1)
            memoryUtilization  = [math]::Round(55 + $rng.NextDouble() * 25, 1)
            attached           = $true
            resourceState      = "running"
        }
    } elseif ($roll -lt 58) {
        # One of the 4 orphan categories (EF-ANA-03)
        $orphanPick = $rng.Next(4)
        switch ($orphanPick) {
            0 { return @{ externalResourceId = "sim-vol-orp-$seq"; provider = $provider; resourceType = "STORAGE_DISK"; region = $region; teamTag = $team; environmentTag = "dev"; billingAmount = [math]::Round(90 + $rng.NextDouble() * 260, 2); currency = "USD"; cpuUtilization = 0.0; memoryUtilization = 0.0; attached = $false; resourceState = "unattached" } }
            1 { return @{ externalResourceId = "sim-snap-old-$seq"; provider = $provider; resourceType = "SNAPSHOT"; region = $region; teamTag = $team; environmentTag = "dev"; billingAmount = [math]::Round(45 + $rng.NextDouble() * 140, 2); currency = "USD"; cpuUtilization = 0.0; memoryUtilization = 0.0; attached = $false; resourceState = "obsolete" } }
            2 { return @{ externalResourceId = "sim-vm-stop-$seq"; provider = $provider; resourceType = "COMPUTE_VM"; region = $region; teamTag = $team; environmentTag = "staging"; billingAmount = [math]::Round(120 + $rng.NextDouble() * 200, 2); currency = "USD"; cpuUtilization = 0.0; memoryUtilization = 0.0; attached = $true; resourceState = "deallocated" } }
            default { return @{ externalResourceId = "sim-eip-orp-$seq"; provider = $provider; resourceType = "ELASTIC_IP"; region = $region; teamTag = $team; environmentTag = "dev"; billingAmount = [math]::Round(12 + $rng.NextDouble() * 45, 2); currency = "USD"; cpuUtilization = 0.0; memoryUtilization = 0.0; attached = $false; resourceState = "unassociated" } }
        }
    } elseif ($roll -lt 74) {
        # Gradual drift / underutilized VM (triggers VAE GRADUAL_DRIFT)
        return @{
            externalResourceId = "sim-drift-vm-$seq"
            provider           = $provider
            resourceType       = "COMPUTE_VM"
            region             = $region
            teamTag            = $team
            environmentTag     = "staging"
            billingAmount      = [math]::Round(240 + $rng.NextDouble() * 180, 2)
            currency           = "USD"
            cpuUtilization     = [math]::Round(3.0 + $rng.NextDouble() * 7.5, 1)
            memoryUtilization  = [math]::Round(8.0 + $rng.NextDouble() * 10.0, 1)
            attached           = $true
            resourceState      = "running"
        }
    } else {
        # Healthy workload (should NOT trigger anomaly!)
        return @{
            externalResourceId = "sim-ok-vm-$seq"
            provider           = $provider
            resourceType       = "COMPUTE_VM"
            region             = $region
            teamTag            = $team
            environmentTag     = "prod"
            billingAmount      = [math]::Round(145 + $rng.NextDouble() * 55, 2)
            currency           = "USD"
            cpuUtilization     = [math]::Round(48 + $rng.NextDouble() * 28, 1)
            memoryUtilization  = [math]::Round(50 + $rng.NextDouble() * 25, 1)
            attached           = $true
            resourceState      = "running"
        }
    }
}

Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host " CloudOptima Live Workload Simulator -> $GatewayUrl" -ForegroundColor Cyan
Write-Host " Open Dashboard: http://localhost:4200/#analytics" -ForegroundColor Green
Write-Host "=================================================================" -ForegroundColor Cyan

$i = 1
while ($Continuous -or $i -le $Count) {
    $ev = New-SimulatedEvent -seq $i
    $json = $ev | ConvertTo-Json -Compress
    try {
        # Feed BOTH Analytics & ML (:8083) and Cost Allocation (:8082) so BOTH dashboard tabs update live
        $res = Invoke-RestMethod -Method Post -Uri "$GatewayUrl/api/analytics/analyze" -ContentType "application/json" -Body $json -TimeoutSec 10
        $now = (Get-Date).ToUniversalTime()
        $ccMap = @{ "ai-labs" = "CC-AI_LABS"; "data-engineering" = "CC-DATA_ENG"; "platform-ops" = "CC-PLATFORM_OPS"; "finops-core" = "CC-FINOPS_CORE" }
        $costRecord = @{
            idempotencyKey     = "sim-$seq-$($now.Ticks)"
            externalResourceId = $ev.externalResourceId
            provider           = $ev.provider
            resourceType       = $ev.resourceType
            region             = $ev.region
            owner              = $ev.teamTag
            periodStart        = $now.AddHours(-1).ToString("o")
            periodEnd          = $now.ToString("o")
            amount             = $ev.billingAmount
            currency           = "USD"
            billingCategory    = if ($ev.resourceType -in @("STORAGE_DISK", "SNAPSHOT")) { "STORAGE" } elseif ($ev.resourceType -eq "DATABASE") { "DATABASE" } else { "COMPUTE" }
            usageUnit          = if ($ev.resourceType -in @("STORAGE_DISK", "SNAPSHOT")) { "GB-month" } else { "hours" }
            usageQuantity      = 100
            tags               = if ($ev.attached) { @{ team = $ev.teamTag; product = "simulated"; environment = $ev.environmentTag; cost_center = $ccMap[$ev.teamTag] } } else { @{} }
        } | ConvertTo-Json -Depth 4 -Compress
        try { Invoke-RestMethod -Method Post -Uri "$GatewayUrl/api/cost/records" -ContentType "application/json" -Body $costRecord -TimeoutSec 5 | Out-Null } catch {}
        if ($res.anomalyDetected) {
            Write-Host ("[{0:D2}] ANOMALY  {1,-18} {2,-5} {3,-15} {4,-16} score={5} waste={6}" -f `
                $i, $ev.externalResourceId, $ev.provider, $res.anomaly.anomalyType, $res.anomaly.severity, $res.anomaly.anomalyScore, $res.wasteScore.overallWasteScore) -ForegroundColor Yellow
        } else {
            Write-Host ("[{0:D2}] HEALTHY  {1,-18} {2,-5} {3,-15} cost=`${4} waste={5}" -f `
                $i, $ev.externalResourceId, $ev.provider, $ev.resourceType, $ev.billingAmount, $res.wasteScore.overallWasteScore) -ForegroundColor Green
        }
    } catch {
        Write-Host ("[{0:D2}] ERROR sending {1}: {2}" -f $i, $ev.externalResourceId, $_.Exception.Message) -ForegroundColor Red
    }

    # Every 5th event, trigger a fresh 24h GBM-LSTM forecast with jittered history
    if ($i % 5 -eq 0) {
        $team = $teams[$rng.Next($teams.Count)]
        $base = switch ($team) { "ai-labs" { 3400 } "data-engineering" { 1300 } "platform-ops" { 860 } default { 450 } }
        $history = 1..10 | ForEach-Object { [math]::Round($base * (0.94 + ($_ * 0.012) + ($rng.NextDouble() * 0.04 - 0.02)), 2) }
        $fcBody = @{ historicalDailyCosts = $history } | ConvertTo-Json -Compress
        try {
            $fc = Invoke-RestMethod -Method Post -Uri "$GatewayUrl/api/analytics/forecast/$team" -ContentType "application/json" -Body $fcBody -TimeoutSec 15
            Write-Host ("     FORECAST {0,-18} predicted=`${1} MAPE={2}% ({3})" -f $team, $fc.predictedCost, $fc.mapePercent, $fc.evaluationMethod) -ForegroundColor Cyan
        } catch {
            Write-Host ("     FORECAST ERROR: {0}" -f $_.Exception.Message) -ForegroundColor Red
        }
    }

    $i++
    if ($Continuous -or $i -le $Count) {
        Start-Sleep -Seconds $IntervalSeconds
    }
}

Write-Host "Simulation finished!" -ForegroundColor Green
