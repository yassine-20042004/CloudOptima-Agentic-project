# Lance la partie ingestion : Docker + backend (8081) + Angular (4200) [+ simulation optionnelle]
# A placer dans services\ingestion-service
# Utilisation : .\start-ingestion.ps1              (demarrer)
#               .\start-ingestion.ps1 -Simulation  (demarrer avec simulation.ps1)
#               .\start-ingestion.ps1 -Stop        (tout arreter : backend, Angular, simulation)
param(
    [switch]$Stop,
    [switch]$Simulation
)

$ErrorActionPreference = "Stop"
$service = $PSScriptRoot
$root = (Resolve-Path (Join-Path $service "..\..")).Path
$ui = Join-Path $root "frontend"
$proxyIngestionOnly = Join-Path $service "proxy-ingestion-only.json"
$simScript = Join-Path $service "simulation.ps1"
$simPidFile = Join-Path $service ".simulation.pid"

function Test-Port($port) {
    [bool](Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue)
}

function Wait-Port($port, $nom, $secondes = 120) {
    for ($i = 0; $i -lt $secondes; $i += 2) {
        if (Test-Port $port) { Write-Host "OK : $nom (port $port)" -ForegroundColor Green; return }
        Start-Sleep -Seconds 2
    }
    throw "$nom ne repond pas sur le port $port. Regarde sa fenetre."
}

function Stop-Simulation {
    if (Test-Path $simPidFile) {
        $simPid = Get-Content $simPidFile -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($simPid -and ($simPid -match '^\d+$')) {
            Stop-Process -Id ([int]$simPid) -Force -ErrorAction SilentlyContinue
        }
        Remove-Item -Path $simPidFile -Force -ErrorAction SilentlyContinue
    }
    $parentPid = (Get-CimInstance Win32_Process -Filter "ProcessId = $PID" -ErrorAction SilentlyContinue).ParentProcessId
    Get-CimInstance Win32_Process -Filter "Name = 'powershell.exe' OR Name = 'pwsh.exe'" -ErrorAction SilentlyContinue |
        Where-Object {
            $_.ProcessId -ne $PID -and
            $_.ProcessId -ne $parentPid -and
            $_.CommandLine -match '-File\s+["'']?[^"'']*simulation\.ps1["'']?(\s|$)'
        } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
}

if ($Stop) {
    Stop-Simulation
    foreach ($port in 8081, 4200) {
        Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
            Select-Object -ExpandProperty OwningProcess -Unique |
            ForEach-Object { Stop-Process -Id $_ -Force -ErrorAction SilentlyContinue }
    }
    Write-Host "Backend, Angular et simulation arretes. Docker reste allume."
    exit
}

# 1. Docker (sans Kafka UI, a cause du port 8090)
docker info *> $null
if ($LASTEXITCODE -ne 0) { throw "Ouvre Docker Desktop puis relance le script." }
Set-Location $root
$outils = docker compose config --services | Where-Object { $_ -ne "kafka-ui" }
docker compose up -d $outils
if ($LASTEXITCODE -ne 0) { throw "Docker Compose a echoue." }
Wait-Port 5432 "PostgreSQL"
Wait-Port 5672 "RabbitMQ"
Wait-Port 9092 "Kafka"
Start-Sleep -Seconds 15

# 2. Backend
if (Test-Port 8081) {
    Write-Host "Backend deja lance sur 8081 (pas de recompilation)."
} else {
    mvn -f services\ingestion-service\pom.xml package
    if ($LASTEXITCODE -ne 0) { throw "La compilation ou les tests ont echoue." }
    Start-Process powershell -WorkingDirectory $service -ArgumentList "-NoExit", "-Command",
        "java -jar target\ingestion-service-1.0.0-SNAPSHOT.jar --spring.profiles.active=postgres"
    Wait-Port 8081 "Backend"
}

# 3. Angular
if (Test-Port 4200) {
    Write-Host "Angular deja lance sur 4200."
} else {
    if (-not (Test-Path (Join-Path $ui "node_modules"))) {
        Set-Location $ui
        npm install
        if ($LASTEXITCODE -ne 0) { throw "npm install a echoue." }
    }
    if (Test-Port 8090) {
        Start-Process powershell -WorkingDirectory $ui -ArgumentList "-NoExit", "-Command", "npm start"
    } else {
        Start-Process powershell -WorkingDirectory $ui -ArgumentList "-NoExit", "-Command", "npx ng serve --host 0.0.0.0 --proxy-config `"$proxyIngestionOnly`""
    }
    Wait-Port 4200 "Angular" 180
}

# 4. Simulation optionnelle
if ($Simulation) {
    if (-not (Test-Path $simScript)) {
        throw "Script de simulation introuvable : $simScript"
    }
    Stop-Simulation
    Start-Process powershell -WorkingDirectory $service -ArgumentList "-NoExit", "-ExecutionPolicy", "Bypass", "-File", $simScript
    Write-Host "OK : Simulation demarree (AWS aws-prod-101 & Azure az-sub-202 toutes les 10s)." -ForegroundColor Green
}

Set-Location $service
Start-Process "http://localhost:4200/#ingestion"
Write-Host "Pret : http://localhost:4200/#ingestion (frontend global, donnees simulees)" -ForegroundColor Green
