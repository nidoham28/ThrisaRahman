# Builds the debug APK (ABI splits) the same way CI does: :app:assembleDebug.
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'android-tools.ps1')

try {
    Invoke-GradleBuild -Tasks @(':app:assembleDebug')
} catch {
    Write-Host "ERROR: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
