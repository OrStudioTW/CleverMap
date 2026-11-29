$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$prior = Join-Path $root 'dist/0.12.5-prototype/CleverMap-0.12.5-prototype-source.zip'
$destination = Join-Path $root 'dist/0.12.6-prototype'
if (Test-Path -LiteralPath $destination) { throw '0.12.6 delivery already exists' }
New-Item -ItemType Directory -Path $destination | Out-Null

$apk = Join-Path $destination 'CleverMap-0.12.6-prototype-debug.apk'
$source = Join-Path $destination 'CleverMap-0.12.6-prototype-source.zip'
$reportName = 'docs/verification/maps-26.48-interval-path-0.12.6.md'
Copy-Item -LiteralPath (Join-Path $root 'app/build/outputs/apk/debug/app-debug.apk') -Destination $apk
Copy-Item -LiteralPath (Join-Path $root ($reportName.Replace('/', '\'))) -Destination (Join-Path $destination 'verification-report.md')

$old = [System.IO.Compression.ZipFile]::OpenRead($prior)
try { $names = @($old.Entries | Where-Object { $_.Name } | ForEach-Object { $_.FullName }) }
finally { $old.Dispose() }
$names += $reportName
$names += 'tools/package_v0126.ps1'
$names = @($names | Sort-Object -Unique)
$archive = [System.IO.Compression.ZipFile]::Open($source, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($name in $names) {
        $path = Join-Path $root ($name.Replace('/', '\'))
        if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "Missing source: $name" }
        [void][System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $path, $name, [System.IO.Compression.CompressionLevel]::Optimal)
    }
} finally { $archive.Dispose() }

$archive = [System.IO.Compression.ZipFile]::OpenRead($source)
try {
    if ($archive.Entries.Count -ne $names.Count) { throw 'Source entry count mismatch' }
    foreach ($entry in $archive.Entries) {
        $path = Join-Path $root ($entry.FullName.Replace('/', '\'))
        $stream = $entry.Open()
        try { $actual = (Get-FileHash -InputStream $stream -Algorithm SHA256).Hash }
        finally { $stream.Dispose() }
        $expected = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash
        if ($actual -ne $expected) { throw "Source byte mismatch: $($entry.FullName)" }
    }
} finally { $archive.Dispose() }

$result = [ordered]@{
    version = '0.12.6-prototype'
    versionCode = 92
    mapsVersion = '26.48.00.1027729593'
    apkSha256 = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
    sourceZipSha256 = (Get-FileHash -LiteralPath $source -Algorithm SHA256).Hash.ToLowerInvariant()
    sourceZipFiles = $names.Count
    sourceZipByteVerified = $true
    jvmTests = 452
    lintErrors = 0
    lintWarnings = @('OldTargetApi')
    crossVersionContractChecksPerVersion = 1118
    crossVersionMaps = @('26.44', '26.45', '26.46', '26.47', '26.48')
    apkSignatureV2 = $true
    installedOnMaps2648 = $false
    intervalPathRuntimeVerified = $false
    intervalSpeechAccepted = $false
    roadAccepted = $false
    carAccepted = $false
}
$result | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $destination 'verification-report.json') -Encoding utf8
$result | ConvertTo-Json -Depth 4
