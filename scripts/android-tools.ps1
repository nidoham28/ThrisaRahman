# Shared helpers for the VS Code Android tasks (build).
# Every machine path is resolved at run time, so nothing here is tied to one computer.

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$script:RepoRoot = Split-Path -Parent $PSScriptRoot

function Get-SdkDirFromLocalProperties {
    $properties = Join-Path $script:RepoRoot 'local.properties'
    if (-not (Test-Path -LiteralPath $properties)) { return $null }

    $line = Get-Content -LiteralPath $properties |
        Where-Object { $_ -match '^\s*sdk\.dir\s*=' } |
        Select-Object -First 1
    if (-not $line) { return $null }

    # local.properties escapes ':' and '\' the way java.util.Properties does.
    $value = ($line -replace '^\s*sdk\.dir\s*=', '').Trim()
    $value = $value.Replace('\\', '\').Replace('\:', ':')
    return $value
}

function Resolve-JavaHome {
    $candidates = New-Object System.Collections.Generic.List[string]

    if ($env:JAVA_HOME) { $candidates.Add($env:JAVA_HOME) }

    $studioRoots = @((Join-Path $env:ProgramFiles 'Android\Android Studio'))
    if (${env:ProgramFiles(x86)}) {
        $studioRoots += (Join-Path ${env:ProgramFiles(x86)} 'Android\Android Studio')
    }
    if ($env:LOCALAPPDATA) {
        $studioRoots += (Join-Path $env:LOCALAPPDATA 'Programs\Android Studio')
    }
    foreach ($studio in $studioRoots) { $candidates.Add((Join-Path $studio 'jbr')) }

    foreach ($root in @(
        (Join-Path $env:USERPROFILE '.gradle\jdks'),
        'C:\Program Files\Java',
        'C:\Program Files\Eclipse Adoptium',
        'C:\Program Files\Microsoft'
    )) {
        if (Test-Path -LiteralPath $root) {
            Get-ChildItem -LiteralPath $root -Directory |
                Sort-Object Name -Descending |
                ForEach-Object { $candidates.Add($_.FullName) }
        }
    }

    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path -LiteralPath (Join-Path $candidate 'bin\java.exe'))) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }

    $java = Get-Command java.exe -ErrorAction SilentlyContinue
    if ($java) { return (Split-Path (Split-Path $java.Source -Parent) -Parent) }

    throw 'No Java runtime found. Set JAVA_HOME to a JDK 17+ installation or install Android Studio.'
}

function Invoke-GradleBuild {
    param([string[]]$Tasks = @(':app:assembleDebug'))

    $javaHome = Resolve-JavaHome
    $gradlew = Join-Path $script:RepoRoot 'gradlew.bat'
    if (-not (Test-Path -LiteralPath $gradlew)) { throw "gradlew.bat not found at $gradlew" }

    $previousJavaHome = $env:JAVA_HOME
    $previousPath = $env:Path
    $env:JAVA_HOME = $javaHome
    $env:Path = (Join-Path $javaHome 'bin') + [System.IO.Path]::PathSeparator + $env:Path

    Write-Host "JAVA_HOME=$javaHome"
    Write-Host "gradlew $($Tasks -join ' ')"

    Push-Location -LiteralPath $script:RepoRoot
    try {
        & $gradlew @Tasks
        $exitCode = $LASTEXITCODE
    } finally {
        Pop-Location
        $env:JAVA_HOME = $previousJavaHome
        $env:Path = $previousPath
    }

    if ($exitCode -ne 0) { throw "Gradle build failed (exit code $exitCode)." }

    $debugDir = Join-Path $script:RepoRoot 'app\build\outputs\apk\debug'
    if (Test-Path -LiteralPath $debugDir) {
        Get-ChildItem -LiteralPath $debugDir -Filter *.apk -File | Sort-Object Name | ForEach-Object {
            Write-Host ('APK: {0} ({1:N1} MB)' -f $_.FullName, ($_.Length / 1MB))
        }
    }
}
