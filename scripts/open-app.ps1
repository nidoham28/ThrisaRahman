# Starts Naira Assistant on the connected device (adb shell am start).
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'device-tools.ps1')

try {
    Open-NairaApp
} catch {
    Write-Host "ERROR: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
