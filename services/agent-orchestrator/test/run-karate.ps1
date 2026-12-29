param(
    [string]$BaseUrl = "",
    [string]$Feature = ""
)

$ErrorActionPreference = "Stop"

if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
    $jdk21 = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
    if (Test-Path "$jdk21\bin\java.exe") {
        $env:JAVA_HOME = $jdk21
    }
}

$mvnCmd = "mvn"
$localMvn = "C:\Users\LENOVO\tools\maven\apache-maven-3.9.16\bin\mvn.cmd"
if (Test-Path $localMvn) {
    $mvnCmd = $localMvn
}

$servicePom = Join-Path (Split-Path -Parent $PSScriptRoot) "pom.xml"
$mavenArgs = @("-f", $servicePom, "test", "-Dtest=CommitteeKarateTest")

if ($BaseUrl) {
    $mavenArgs += "-Dkarate.baseUrl=$BaseUrl"
}
if ($Feature) {
    $mavenArgs += "-Dkarate.options=classpath:features/$Feature"
}

Write-Host "[Karate] Running: $mvnCmd $($mavenArgs -join ' ')"
& $mvnCmd @mavenArgs
exit $LASTEXITCODE
