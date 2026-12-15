param(
    [string]$AndroidSdk
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

if (-not $AndroidSdk) {
    $AndroidSdk = $env:ANDROID_HOME
}
if (-not $AndroidSdk) {
    $candidate = Join-Path $projectRoot '..\tools\android-sdk'
    if (Test-Path $candidate) {
        $AndroidSdk = (Resolve-Path $candidate).Path
    }
}
if (-not $AndroidSdk -or -not (Test-Path $AndroidSdk)) {
    throw 'Android SDK was not found. Set ANDROID_HOME or pass -AndroidSdk.'
}

$ndkRoot = $env:ANDROID_NDK_HOME
if (-not $ndkRoot) {
    $ndkRoot = Join-Path $AndroidSdk 'ndk'
}
$ndk = $null
if (Test-Path $ndkRoot) {
    $ndk = Get-ChildItem $ndkRoot -Directory -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending |
        Select-Object -First 1
}
if (-not $ndk) {
    throw 'Android NDK was not found. Install one, for example: sdkmanager "ndk;26.3.11579264".'
}

$bin = Join-Path $ndk.FullName 'toolchains\llvm\prebuilt\windows-x86_64\bin'
$source = Join-Path $projectRoot 'app\src\main\cpp\gift_native.c'
$targets = @(
    @{ Abi = 'armeabi-v7a'; Compiler = 'armv7a-linux-androideabi23-clang.cmd' },
    @{ Abi = 'arm64-v8a'; Compiler = 'aarch64-linux-android23-clang.cmd' }
)

foreach ($target in $targets) {
    $outDir = Join-Path $projectRoot ("app\src\main\jniLibs\" + $target.Abi)
    New-Item -ItemType Directory -Force -Path $outDir | Out-Null
    $outFile = Join-Path $outDir 'libgiftstation.so'
    & (Join-Path $bin $target.Compiler) -shared -fPIC -O2 '-Wl,-soname,libgiftstation.so' -o $outFile $source
    if ($LASTEXITCODE -ne 0) {
        throw ("Native build failed for " + $target.Abi)
    }
    Write-Host ("Generated " + $outFile)
}

Write-Host ("Using NDK: " + $ndk.FullName)
