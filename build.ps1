# Builds Life Track and copies the app file to dist\.
# Add -Install to also put it on a phone connected by USB.
param([switch]$Install)

$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

# Java: use JAVA_HOME if it is set, otherwise a JDK 21 in your user folder.
if (-not $env:JAVA_HOME) {
    $jdk = Get-ChildItem "$env:USERPROFILE\.jdks" -Directory -Filter "jdk-21*" -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $jdk) { throw "Java 21 was not found. Set JAVA_HOME or put a JDK 21 in $env:USERPROFILE\.jdks" }
    $env:JAVA_HOME = $jdk.FullName
}

& .\gradlew.bat assembleDebug
if ($LASTEXITCODE -ne 0) { throw "Build failed" }

# Name the file after the version in app\build.gradle.kts, for example LifeTrack-0.1.apk
$version = (Select-String -Path "app\build.gradle.kts" -Pattern 'versionName\s*=\s*"([^"]+)"').Matches[0].Groups[1].Value
New-Item -ItemType Directory -Force "dist" | Out-Null
$apk = Join-Path $PSScriptRoot "dist\LifeTrack-$version.apk"
Copy-Item "app\build\outputs\apk\debug\app-debug.apk" $apk -Force
Write-Host "Built: $apk"

if ($Install) {
    $adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
    & $adb install -r $apk
    if ($LASTEXITCODE -ne 0) { throw "Install failed" }
}
