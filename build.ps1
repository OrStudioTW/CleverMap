param(
    [string[]]$Tasks = @(':app:assembleDebug', ':app:testDebugUnitTest', ':app:lintDebug'),
    [switch]$Offline,
    [string]$JavaHome = 'C:/Program Files/Android/Android Studio/jbr'
)
$ErrorActionPreference = 'Stop'
$previousJava = $env:JAVA_HOME
$previousGradle = $env:GRADLE_USER_HOME
$previousAndroid = $env:ANDROID_USER_HOME
try {
    if (-not (Test-Path -LiteralPath (Join-Path $PSScriptRoot 'local.properties'))) {
        $sdkDirectory = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else {
            Join-Path $env:LOCALAPPDATA 'Android/Sdk'
        }
        if (-not (Test-Path -LiteralPath (Join-Path $sdkDirectory 'platforms/android-36/android.jar'))) {
            throw 'Install Android SDK platform 36 and set ANDROID_HOME first.'
        }
        $sdkProperty = $sdkDirectory.Replace('\', '/').Replace(':', '\:')
        Set-Content -LiteralPath (Join-Path $PSScriptRoot 'local.properties') -Value "sdk.dir=$sdkProperty" -Encoding utf8
    }
    $env:JAVA_HOME = (Resolve-Path -LiteralPath $JavaHome).Path
    $env:GRADLE_USER_HOME = Join-Path $PSScriptRoot 'work/gradle-home'
    $env:ANDROID_USER_HOME = Join-Path $PSScriptRoot 'work/android-home'
    $arguments = @('-p', $PSScriptRoot, '--no-daemon')
    if ($Offline) { $arguments += '--offline' }
    & (Join-Path $PSScriptRoot 'gradlew.bat') @arguments @Tasks
    if ($LASTEXITCODE -ne 0) { throw "Build failed: $LASTEXITCODE" }
} finally {
    $env:JAVA_HOME = $previousJava
    $env:GRADLE_USER_HOME = $previousGradle
    $env:ANDROID_USER_HOME = $previousAndroid
}
