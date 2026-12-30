# Shared helpers for the VS Code Android tasks (install, open).
# Every machine path is resolved at run time, so nothing here is tied to one computer.

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$script:RepoRoot = Split-Path -Parent $PSScriptRoot

function Resolve-Adb {
    $candidates = New-Object System.Collections.Generic.List[string]

    foreach ($root in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)) {
        if ($root) { $candidates.Add((Join-Path $root 'platform-tools\adb.exe')) }
    }

    $properties = Join-Path $script:RepoRoot 'local.properties'
    if (Test-Path -LiteralPath $properties) {
        $line = Get-Content -LiteralPath $properties |
            Where-Object { $_ -match '^\s*sdk\.dir\s*=' } |
            Select-Object -First 1
        if ($line) {
            $sdkDir = ($line -replace '^\s*sdk\.dir\s*=', '').Trim()
            $sdkDir = $sdkDir.Replace('\\', '\').Replace('\:', ':')
            $candidates.Add((Join-Path $sdkDir 'platform-tools\adb.exe'))
        }
    }

    if ($env:LOCALAPPDATA) {
        $candidates.Add((Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'))
    }

    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path -LiteralPath $candidate)) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }

    $adb = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($adb) { return $adb.Source }

    throw 'adb was not found. Set ANDROID_HOME, or add the Android SDK platform-tools folder to PATH.'
}

function Get-AdbDevice {
    param([Parameter(Mandatory = $true)][string]$Adb)

    $connected = New-Object System.Collections.Generic.List[string]
    $blocked = New-Object System.Collections.Generic.List[string]

    foreach ($item in @(& $Adb devices 2>&1)) {
        $line = ([string]$item).Trim()
        if ($line -eq '' -or $line.StartsWith('*')) { continue }
        if ($line -notmatch '^(\S+)\s+(\S+)') { continue }

        $serial = $Matches[1]
        $state = $Matches[2]
        if ($serial -eq 'List') { continue } # "List of devices attached" header

        if ($state -eq 'device') { $connected.Add($serial) }
        else { $blocked.Add("$serial ($state)") }
    }

    if ($env:ANDROID_SERIAL) {
        if ($connected -contains $env:ANDROID_SERIAL) { return $env:ANDROID_SERIAL }
        throw "ANDROID_SERIAL=$($env:ANDROID_SERIAL) is not a connected adb device."
    }

    if ($connected.Count -eq 0) {
        if ($blocked.Count -gt 0) {
            throw "adb found no usable device: $($blocked -join ', '). Unlock the phone and accept the USB debugging prompt, then retry."
        }
        throw 'No Android device is connected over adb. Connect the phone with USB debugging enabled and retry.'
    }

    if ($connected.Count -gt 1) {
        throw "More than one Android device is connected ($($connected -join ', ')). Set ANDROID_SERIAL to pick one."
    }

    return $connected[0]
}

function Get-DeviceAbi {
    param(
        [Parameter(Mandatory = $true)][string]$Adb,
        [Parameter(Mandatory = $true)][string]$Serial
    )

    $value = @(& $Adb -s $Serial shell getprop ro.product.cpu.abi 2>$null) | Select-Object -First 1
    if (-not $value) { return $null }
    return ([string]$value).Trim()
}

function Resolve-DebugApk {
    param([string]$DeviceAbi)

    $debugDir = Join-Path $script:RepoRoot 'app\build\outputs\apk\debug'
    if (-not (Test-Path -LiteralPath $debugDir)) {
        throw 'No debug APK found. Run "Naira: Build APK" first.'
    }

    $apks = @(Get-ChildItem -LiteralPath $debugDir -Filter *.apk -File | Sort-Object LastWriteTime -Descending)
    if ($apks.Count -eq 0) {
        throw 'No debug APK found in app\build\outputs\apk\debug. Run "Naira: Build APK" first.'
    }

    if ($DeviceAbi) {
        $forAbi = $apks | Where-Object { $_.Name -eq "app-$DeviceAbi-debug.apk" } | Select-Object -First 1
        if ($forAbi) { return $forAbi.FullName }
    }

    $universal = $apks | Where-Object { $_.Name -eq 'app-debug.apk' } | Select-Object -First 1
    if ($universal) { return $universal.FullName }

    if ($apks.Count -eq 1) { return $apks[0].FullName }

    $built = ($apks | ForEach-Object { $_.Name }) -join ', '
    throw "No debug APK matches the device ABI ($DeviceAbi). Built APKs: $built"
}

function Install-DebugApk {
    $adb = Resolve-Adb
    $serial = Get-AdbDevice -Adb $adb
    $abi = Get-DeviceAbi -Adb $adb -Serial $serial
    $apk = Resolve-DebugApk -DeviceAbi $abi

    Write-Host "Device: $serial ($abi)"
    Write-Host "Installing: $apk"

    $output = & $adb -s $serial install -r $apk 2>&1
    $joined = ($output | ForEach-Object { [string]$_ }) -join [Environment]::NewLine
    Write-Host $joined

    if ($LASTEXITCODE -ne 0 -or $joined -notmatch 'Success') {
        throw "adb install failed. $($joined.Trim())"
    }
    Write-Host 'Installed.'
}

function Open-NairaApp {
    $adb = Resolve-Adb
    $serial = Get-AdbDevice -Adb $adb
    $component = 'com.naira.assistant/com.naira.assistant.App'

    Write-Host "Launching $component on $serial"
    $output = & $adb -s $serial shell am start -W -n $component 2>&1
    $joined = ($output | ForEach-Object { [string]$_ }) -join [Environment]::NewLine
    Write-Host $joined

    if ($LASTEXITCODE -ne 0 -or $joined -match '(?m)^\s*Error') {
        throw "Could not launch $component. Is the app installed? Run ""Naira: Install APK"" first."
    }
}

