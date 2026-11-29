$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$work = Join-Path $root 'work\maps-2647-capsule-20261119'
$dist = Join-Path $root 'dist\0.12.2-prototype'
$staging = Join-Path $work 'source-staging'
$apk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
$report = Join-Path $root 'docs\verification\prototype-0.12.2.md'
$expectedHash = '1F33D45B26ABB7F9845EF5B88401DAB9B404CB9D8D34F3EA2106B232E195A7D9'

if (Test-Path -LiteralPath $dist) { throw 'Delivery already exists; preserve it.' }
if (Test-Path -LiteralPath $staging) { throw 'Source staging already exists.' }
if ((Get-FileHash -Algorithm SHA256 -LiteralPath $apk).Hash -ne $expectedHash) { throw 'Built APK differs from Pixel-tested APK.' }
if ((Get-FileHash -Algorithm SHA256 -LiteralPath (Join-Path $work 'pixel-installed-0.12.2.apk')).Hash -ne $expectedHash) { throw 'Pixel installation differs.' }

$counts = @{tests=0; failures=0; errors=0; skipped=0}
Get-ChildItem -LiteralPath (Join-Path $root 'app\build\test-results\testDebugUnitTest') -Filter 'TEST-*.xml' | ForEach-Object {
    [xml]$suite = Get-Content -LiteralPath $_.FullName
    foreach ($key in @($counts.Keys)) { $counts[$key] += [int]$suite.testsuite.$key }
}
if ($counts.tests -ne 447 -or $counts.failures -ne 0 -or $counts.errors -ne 0 -or $counts.skipped -ne 0) { throw 'JVM test results differ.' }
[xml]$lint = Get-Content -LiteralPath (Join-Path $root 'app\build\reports\lint-results-debug.xml')
$issues = @($lint.issues.issue)
if ($issues.Count -ne 1 -or $issues[0].id -ne 'OldTargetApi' -or $issues[0].severity -ne 'Warning') { throw 'Lint results differ.' }
foreach ($version in @('26.44','26.45','26.46','2647')) {
    $lines = Get-Content -LiteralPath (Join-Path $work "verify-$version-after.txt")
    if (-not ($lines | Where-Object { $_ -match '^PASS .*assertions' })) { throw "Cross-version verification failed: $version" }
}

New-Item -ItemType Directory -Path $staging | Out-Null
New-Item -ItemType Directory -Path (Join-Path $staging 'app') | Out-Null
Copy-Item -LiteralPath (Join-Path $root 'app\src') -Destination (Join-Path $staging 'app\src') -Recurse
Copy-Item -LiteralPath (Join-Path $root 'app\build.gradle') -Destination (Join-Path $staging 'app\build.gradle')
Copy-Item -LiteralPath (Join-Path $root 'gradle') -Destination (Join-Path $staging 'gradle') -Recurse
foreach ($name in @('build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','README.md')) {
    Copy-Item -LiteralPath (Join-Path $root $name) -Destination (Join-Path $staging $name)
}
New-Item -ItemType Directory -Path (Join-Path $staging 'tools') | Out-Null
Get-ChildItem -LiteralPath (Join-Path $root 'tools') -Filter '*.java' -File | Copy-Item -Destination (Join-Path $staging 'tools')
Copy-Item -LiteralPath $PSCommandPath -Destination (Join-Path $staging 'tools\package_v0122.ps1')
New-Item -ItemType Directory -Path (Join-Path $staging 'docs\verification') -Force | Out-Null
Copy-Item -LiteralPath $report -Destination (Join-Path $staging 'docs\verification\prototype-0.12.2.md')
Copy-Item -LiteralPath (Join-Path $root 'docs\verification\capsule-maps-2647-20261119.md') -Destination (Join-Path $staging 'docs\verification\capsule-maps-2647-20261119.md')

New-Item -ItemType Directory -Path $dist | Out-Null
$deliveredApk = Join-Path $dist 'CleverMap-0.12.2-prototype-debug.apk'
$sourceZip = Join-Path $dist 'CleverMap-0.12.2-prototype-source.zip'
Copy-Item -LiteralPath $apk -Destination $deliveredApk
Copy-Item -LiteralPath $report -Destination (Join-Path $dist 'verification-report.md')
Compress-Archive -Path (Join-Path $staging '*') -DestinationPath $sourceZip -CompressionLevel Optimal
if ((Get-FileHash -Algorithm SHA256 -LiteralPath $deliveredApk).Hash -ne $expectedHash) { throw 'Packaged APK differs.' }
$hashes = [ordered]@{
    version = '0.12.2-prototype'
    versionCode = 87
    apkSha256 = $expectedHash.ToLowerInvariant()
    sourceZipSha256 = (Get-FileHash -Algorithm SHA256 -LiteralPath $sourceZip).Hash.ToLowerInvariant()
    jvmTests = $counts.tests
    mapsVersionsChecked = @('26.44','26.45','26.46','26.47')
    pixelMaps2647NavigationCapsuleVisible = $true
}
$hashes | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $dist 'verification-report.json') -Encoding utf8
Write-Output ($hashes | ConvertTo-Json -Compress)
