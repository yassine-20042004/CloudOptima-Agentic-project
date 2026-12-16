<#
.SYNOPSIS
    Starts the entire CloudOptima Agentic microservices platform.

.DESCRIPTION
    1. Auto-detects Java 17+ JDK and Maven (PATH or IntelliJ bundled Maven).
    2. Optionally starts Kafka, Kafka UI, RabbitMQ, and PostgreSQL via Docker Compose (-WithDocker).
    3. Builds all Maven modules (unless -SkipBuild is provided).
    4. Starts Eureka Server (:8761), waits for readiness, launches the 4 core microservices
       (:8081, :8082, :8083, :8084), and starts API Gateway (:8080).
    5. Tracks PIDs in .cloudoptima.pids so stop-all.ps1 can cleanly stop everything.

.EXAMPLE
    .\run-all.ps1
    .\run-all.ps1 -WithDocker
    .\run-all.ps1 -SkipBuild -SeparateWindows
#>
param(
    [switch]$WithDocker,
    [switch]$SkipBuild,
    [switch]$SeparateWindows,
    [string]$Profile = ""
)

$ErrorActionPreference = "Stop"
$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $RootDir

$LogsDir = Join-Path $RootDir "logs"
$PidFile = Join-Path $RootDir ".cloudoptima.pids"

function Write-Info([string]$msg) {
    Write-Host "[CloudOptima] $msg" -ForegroundColor Cyan
}

function Write-Ok([string]$msg) {
    Write-Host "[OK] $msg" -ForegroundColor Green
}

function Write-Warn([string]$msg) {
    Write-Host "[WARN] $msg" -ForegroundColor Yellow
}

function Test-PortOpen([string]$HostName, [int]$Port, [int]$TimeoutMs = 1000) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $iar = $client.BeginConnect($HostName, $Port, $null, $null)
        $wait = $iar.AsyncWaitHandle.WaitOne($TimeoutMs, $false)
        if (-not $wait) { return $false }
        $client.EndConnect($iar) | Out-Null
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Wait-ForPort([string]$Name, [string]$HostName, [int]$Port, [int]$TimeoutSeconds = 90) {
    Write-Info "Waiting for $Name on ${HostName}:${Port}..."
    $elapsed = 0
    while ($elapsed -lt $TimeoutSeconds) {
        if (Test-PortOpen -HostName $HostName -Port $Port) {
            Write-Ok "$Name is listening on port $Port."
            return $true
        }
        Start-Sleep -Seconds 2
        $elapsed += 2
    }
    Write-Warn "$Name did not respond on port $Port within ${TimeoutSeconds}s (check logs/)."
    return $false
}

function Find-Java17PlusHome {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
        return $env:JAVA_HOME
    }
    $searchRoots = @(
        (Join-Path $env:USERPROFILE ".jdks"),
        "C:\Program Files\Java",
        "C:\Program Files\Eclipse Adoptium",
        "C:\Program Files\Microsoft"
    )
    $candidates = @()
    foreach ($root in $searchRoots) {
        if (Test-Path $root) {
            $dirs = Get-ChildItem -Path $root -Directory -ErrorAction SilentlyContinue
            foreach ($d in $dirs) {
                if (Test-Path (Join-Path $d.FullName "bin\java.exe")) {
                    $candidates += $d.FullName
                }
            }
        }
    }
    # Prefer JDK 17 or 21 first if present, otherwise first modern JDK found
    foreach ($pref in @("17", "21", "22", "23", "24", "25", "27")) {
        $match = $candidates | Where-Object { $_ -match $pref } | Select-Object -First 1
        if ($match) { return $match }
    }
    if ($candidates.Count -gt 0) { return $candidates[0] }
    return $null
}

function Find-MavenCmd {
    $cmd = Get-Command mvn -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $jetbrainsDir = "C:\Program Files\JetBrains"
    if (Test-Path $jetbrainsDir) {
        $found = Get-ChildItem -Path $jetbrainsDir -Recurse -Filter "mvn.cmd" -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($found) { return $found.FullName }
    }
    return $null
}

# 1. Resolve Java & Maven
$JavaHome = Find-Java17PlusHome
if (-not $JavaHome) {
    throw "No Java 17+ JDK found. Please install JDK 17+ or set JAVA_HOME."
}
$env:JAVA_HOME = $JavaHome
$JavaExe = Join-Path $JavaHome "bin\java.exe"
Write-Ok "Using JAVA_HOME: $JavaHome"

$MvnCmd = Find-MavenCmd
if (-not $SkipBuild -and -not $MvnCmd) {
    throw "Maven (mvn) was not found in PATH or IntelliJ IDEA plugins. Install Maven or pass -SkipBuild if JARs are already built."
}
if ($MvnCmd) {
    Write-Ok "Using Maven: $MvnCmd"
}

# 2. Determine Spring Profile
if (-not $Profile) {
    if ($WithDocker) {
        $Profile = "postgres"
    } else {
        $Profile = "default"
    }
}
Write-Info "Active Spring profile: $Profile"

# 3. Optional Docker Compose Infrastructure
if ($WithDocker) {
    $dockerCmd = Get-Command docker -ErrorAction SilentlyContinue
    if (-not $dockerCmd) {
        throw "Docker CLI not found in PATH."
    }
    Write-Info "Starting Docker infrastructure (Kafka, Kafka UI, RabbitMQ, PostgreSQL)..."
    & docker compose up -d
    if ($LASTEXITCODE -ne 0) {
        throw "docker compose up -d failed. Ensure Docker Desktop is running."
    }
    Wait-ForPort -Name "PostgreSQL" -HostName "localhost" -Port 5432 -TimeoutSeconds 60 | Out-Null
    Wait-ForPort -Name "RabbitMQ" -HostName "localhost" -Port 5672 -TimeoutSeconds 60 | Out-Null
    Wait-ForPort -Name "Apache Kafka" -HostName "localhost" -Port 9092 -TimeoutSeconds 90 | Out-Null
}

# 4. Build All Modules
if (-not $SkipBuild) {
    Write-Info "Building all Maven modules (mvn package -DskipTests)..."
    & $MvnCmd package -DskipTests
    if ($LASTEXITCODE -ne 0) {
        throw "Maven build failed with exit code $LASTEXITCODE."
    }
    Write-Ok "Maven build succeeded."
}

# 5. Stop previously tracked instances if any
if (Test-Path $PidFile) {
    Write-Warn "Existing .cloudoptima.pids found. Stopping previous processes first..."
    & (Join-Path $RootDir "stop-all.ps1")
}

if (-not (Test-Path $LogsDir)) {
    New-Item -ItemType Directory -Path $LogsDir | Out-Null
}

function Start-Microservice([string]$Name, [string]$ModuleRelPath, [int]$Port, [string]$ActiveProfile) {
    $targetDir = Join-Path $RootDir (Join-Path $ModuleRelPath "target")
    $jar = Get-ChildItem -Path $targetDir -Filter "*.jar" -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notlike "*.original" } |
        Select-Object -First 1

    if (-not $jar) {
        throw "Executable JAR not found in $targetDir. Run without -SkipBuild first."
    }

    $argsList = @()
    if ($ActiveProfile -and $ActiveProfile -ne "default" -and $Name -notin @("eureka-server", "api-gateway")) {
        $argsList += "-Dspring.profiles.active=$ActiveProfile"
    }
    $argsList += "-jar"
    $argsList += "`"$($jar.FullName)`""

    Write-Info "Starting $Name (port $Port)..."
    if ($SeparateWindows) {
        $proc = Start-Process -FilePath $JavaExe -ArgumentList $argsList -WorkingDirectory $RootDir -PassThru
    } else {
        $outLog = Join-Path $LogsDir "$Name.out.log"
        $errLog = Join-Path $LogsDir "$Name.err.log"
        $proc = Start-Process -FilePath $JavaExe -ArgumentList $argsList -WorkingDirectory $RootDir -NoNewWindow -RedirectStandardOutput $outLog -RedirectStandardError $errLog -PassThru
    }

    Add-Content -Path $PidFile -Value "$($proc.Id)|$Name|$Port"
    return $proc
}

# 6. Launch in dependency order
"" | Set-Content -Path $PidFile

Start-Microservice -Name "eureka-server" -ModuleRelPath "infrastructure\eureka-server" -Port 8761 -ActiveProfile $Profile | Out-Null
Wait-ForPort -Name "Eureka Server" -HostName "localhost" -Port 8761 -TimeoutSeconds 90 | Out-Null

Start-Microservice -Name "ingestion-service" -ModuleRelPath "services\ingestion-service" -Port 8081 -ActiveProfile $Profile | Out-Null
Start-Microservice -Name "cost-allocation-service" -ModuleRelPath "services\cost-allocation-service" -Port 8082 -ActiveProfile $Profile | Out-Null
Start-Microservice -Name "analytics-service" -ModuleRelPath "services\analytics-service" -Port 8083 -ActiveProfile $Profile | Out-Null
Start-Microservice -Name "agent-orchestrator" -ModuleRelPath "services\agent-orchestrator" -Port 8084 -ActiveProfile $Profile | Out-Null
Start-Microservice -Name "api-gateway" -ModuleRelPath "infrastructure\api-gateway" -Port 8080 -ActiveProfile $Profile | Out-Null

Wait-ForPort -Name "ingestion-service" -HostName "localhost" -Port 8081 -TimeoutSeconds 90 | Out-Null
Wait-ForPort -Name "cost-allocation-service" -HostName "localhost" -Port 8082 -TimeoutSeconds 90 | Out-Null
Wait-ForPort -Name "analytics-service" -HostName "localhost" -Port 8083 -TimeoutSeconds 90 | Out-Null
Wait-ForPort -Name "agent-orchestrator" -HostName "localhost" -Port 8084 -TimeoutSeconds 90 | Out-Null
Wait-ForPort -Name "API Gateway" -HostName "localhost" -Port 8080 -TimeoutSeconds 90 | Out-Null

Write-Host ""
Write-Host "=================================================================" -ForegroundColor Green
Write-Host " CloudOptima Agentic Platform is UP!" -ForegroundColor Green
Write-Host "=================================================================" -ForegroundColor Green
Write-Host " Web Console (API Gateway) : http://localhost:8080/"
Write-Host " Eureka Service Registry   : http://localhost:8761/"
Write-Host " Ingestion Swagger UI      : http://localhost:8081/api/ingestion/swagger-ui.html"
Write-Host " Cost Allocation Swagger   : http://localhost:8082/api/cost/swagger-ui.html"
Write-Host " Analytics Swagger UI      : http://localhost:8083/api/analytics/swagger-ui.html"
Write-Host " Agent Orchestrator Swagger: http://localhost:8084/api/agent/swagger-ui.html"
if ($WithDocker) {
    Write-Host " Kafka UI                  : http://localhost:8090/"
    Write-Host " RabbitMQ Management       : http://localhost:15672/ (guest / guest)"
}
Write-Host " Logs directory            : $LogsDir"
Write-Host " To stop all services      : .\stop-all.ps1"
Write-Host "=================================================================" -ForegroundColor Green
