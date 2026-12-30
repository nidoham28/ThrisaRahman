# Installs the debug APK that matches the connected device's ABI (adb install -r).
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'android-tools.ps1')
. (Join-Path $PSScriptRoot 'device-tools.ps1')

try {
    Install-DebugApk
} catch {
    Write-Host "ERROR: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
