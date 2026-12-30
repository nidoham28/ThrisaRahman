# Builds the debug APK, installs it on the connected device and opens the app.
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'android-tools.ps1')
. (Join-Path $PSScriptRoot 'device-tools.ps1')

try {
    Invoke-GradleBuild -Tasks @(':app:assembleDebug')
    Install-DebugApk
    Open-NairaApp
} catch {
    Write-Host "ERROR: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
