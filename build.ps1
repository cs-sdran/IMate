param([string[]]$Tasks = @(':app:assembleDebug', ':app:testDebugUnitTest'))
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $localSdk = Join-Path $PSScriptRoot '.tooling\sdk'
    $localGradle = Join-Path $PSScriptRoot '.tooling\gradle-8.10.2\bin\gradle.bat'
    if (Test-Path (Join-Path $localSdk 'platforms\android-35')) { $env:ANDROID_HOME = $localSdk }
    if (Test-Path $localGradle) {
        $env:GRADLE_USER_HOME = Join-Path $PSScriptRoot '.tooling\gradle-home'
        & $localGradle @Tasks --console=plain
    } else {
        & (Join-Path $PSScriptRoot 'gradlew.bat') @Tasks --console=plain
    }
    exit $LASTEXITCODE
} finally { Pop-Location }
