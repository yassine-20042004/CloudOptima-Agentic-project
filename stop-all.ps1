<#
.SYNOPSIS
    Stops all running CloudOptima Agentic Spring Boot services (and optionally Docker containers).
#>
param(
    [switch]$WithDocker
)

$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $RootDir
$PidFile = Join-Path $RootDir ".cloudoptima.pids"

if (Test-Path $PidFile) {
    $lines = Get-Content $PidFile | Where-Object { $_ -match "\S" }
    foreach ($line in $lines) {
        $parts = $line -split "\|"
        if ($parts.Length -ge 2) {
            $procId = [int]$parts[0]
            $name = $parts[1]
            $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
            if ($proc) {
                Write-Host "[CloudOptima] Stopping $name (PID $procId)..." -ForegroundColor Yellow
                Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
            }
        }
    }
    Remove-Item $PidFile -Force -ErrorAction SilentlyContinue
    Write-Host "[OK] All tracked CloudOptima Java services stopped." -ForegroundColor Green
} else {
    Write-Host "[INFO] No .cloudoptima.pids file found. Checking standard ports (8080-8084, 8761)..." -ForegroundColor Cyan
    foreach ($port in @(8080, 8081, 8082, 8083, 8084, 8761)) {
        $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
        foreach ($c in $conns) {
            $proc = Get-Process -Id $c.OwningProcess -ErrorAction SilentlyContinue
            if ($proc -and $proc.ProcessName -like "java*") {
                Write-Host "[CloudOptima] Stopping Java process on port $port (PID $($proc.Id))..." -ForegroundColor Yellow
                Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
            }
        }
    }
}

if ($WithDocker) {
    Write-Host "[CloudOptima] Stopping Docker Compose infrastructure..." -ForegroundColor Yellow
    & docker compose down
}
