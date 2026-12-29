<#
.SYNOPSIS
  Build, install and launch MultiLingo on the emulator. Starts the emulator first if no device is connected.

.EXAMPLE
  .\scripts\dev.ps1            # build + install + launch
  .\scripts\dev.ps1 -Fresh     # also clear app data (shows onboarding again)
  .\scripts\dev.ps1 -Logcat    # stream the app's log after launch (Ctrl+C to stop)
#>
param(
    [string]$Avd = "MultiLingo_API_34",
    [switch]$Fresh,
    [switch]$Logcat
)
$ErrorActionPreference = "Stop"
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA "Android\Sdk" }
$adb = Join-Path $sdk "platform-tools\adb.exe"
$emulator = Join-Path $sdk "emulator\emulator.exe"
$pkg = "com.dgs.learn.languages"
Set-Location (Split-Path $PSScriptRoot -Parent)

$devices = & $adb devices | Select-String "`tdevice$"
if (-not $devices) {
    Write-Host "Starting emulator $Avd..."
    Start-Process -FilePath $emulator -ArgumentList "-avd", $Avd, "-no-boot-anim" -WindowStyle Normal
    & $adb wait-for-device
    do { Start-Sleep -Seconds 2; $boot = (& $adb shell getprop sys.boot_completed).Trim() } until ($boot -eq "1")
    Write-Host "Emulator ready."
}

.\gradlew.bat installDebug
if ($LASTEXITCODE -ne 0) { throw "Build or install failed." }

if ($Fresh) { & $adb shell pm clear $pkg | Out-Null }
& $adb shell am start -n "$pkg/com.multilingo.app.MainActivity" | Out-Null
Write-Host "Launched $pkg."

if ($Logcat) {
    $appPid = (& $adb shell pidof $pkg).Trim()
    & $adb logcat --pid=$appPid
}
