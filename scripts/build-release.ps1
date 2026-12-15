param(
    [switch]$Clean,
    [string]$JavaHome,
    [string]$AndroidSdk
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

if (-not $JavaHome) {
    $JavaHome = $env:JAVA_HOME
}
if (-not $JavaHome) {
    $jdkRoot = Join-Path $projectRoot '..\tools\jdk17'
    $candidate = Get-ChildItem $jdkRoot -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path (Join-Path $_.FullName 'bin\java.exe') } |
        Select-Object -First 1
    if ($candidate) {
        $JavaHome = $candidate.FullName
    }
}
if (-not $JavaHome -or -not (Test-Path (Join-Path $JavaHome 'bin\java.exe'))) {
    throw 'JDK 17 was not found. Set JAVA_HOME or pass -JavaHome.'
}

if (-not $AndroidSdk) {
    $AndroidSdk = $env:ANDROID_HOME
}
if (-not $AndroidSdk) {
    $sdkCandidate = Join-Path $projectRoot '..\tools\android-sdk'
    if (Test-Path $sdkCandidate) {
        $AndroidSdk = (Resolve-Path $sdkCandidate).Path
    }
}
if (-not $AndroidSdk -or -not (Test-Path $AndroidSdk)) {
    throw 'Android SDK was not found. Set ANDROID_HOME or pass -AndroidSdk.'
}

$env:JAVA_HOME = $JavaHome
$env:Path = (Join-Path $JavaHome 'bin') + ';' + $env:Path
$env:ANDROID_HOME = $AndroidSdk
$env:ANDROID_SDK_ROOT = $AndroidSdk

# local.properties is machine specific; rewrite it for the current SDK path.
$sdkForProperties = $AndroidSdk -replace '\\', '/'
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText(
    (Join-Path $projectRoot 'local.properties'),
    "sdk.dir=$sdkForProperties`n",
    $utf8NoBom
)

Push-Location $projectRoot
try {
    $gradleArgs = @()
    if ($Clean) {
        $gradleArgs += 'clean'
    }
    $gradleArgs += 'assembleRelease'
    $gradleArgs += '--console=plain'

    & .\gradlew.bat @gradleArgs
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle build failed with exit code $LASTEXITCODE"
    }

    Write-Host ''
    Write-Host 'Build finished. APKs:'
    Get-ChildItem (Join-Path $projectRoot 'dist') -Filter 'GiftStation-release-*.apk' |
        Sort-Object Name |
        ForEach-Object {
            Write-Host ("  {0}  ({1} KB)" -f $_.FullName, [math]::Round($_.Length / 1KB))
        }
} finally {
    Pop-Location
}
