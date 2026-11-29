param(
    [Parameter(Mandatory = $true)][string]$JadxJar,
    [string]$ResearchJavaHome = 'C:/Program Files/Android/Android Studio/jbr'
)
$ErrorActionPreference = 'Stop'
$researchRoot = Split-Path -Parent $PSScriptRoot
$researchOutput = Join-Path $researchRoot 'work/route-enhancements/feasibility-v1'
$researchClasses = Join-Path $researchOutput 'classes'
$java = Join-Path $ResearchJavaHome 'bin/java.exe'
$javac = Join-Path $ResearchJavaHome 'bin/javac.exe'
$jar = (Resolve-Path -LiteralPath $JadxJar).Path
New-Item -ItemType Directory -Path $researchClasses -Force | Out-Null
$sources = @('CodeDigest', 'DexGraph', 'DexReader', 'ProtoRegisters', 'ProtoSchema', 'SymbolResolver',
    'RouteMatcher', 'CameraData', 'EnforcementData') | ForEach-Object {
    Join-Path $researchRoot "app/src/main/java/tw/orstudio/clevermap/$_.java"
}
$sources += @('ResourceNames', 'ProbeRouteFeasibility', 'AuditEnforcementFeasibility') | ForEach-Object {
    Join-Path $PSScriptRoot "$_.java"
}
& $javac --release 17 -encoding UTF-8 -cp $jar -d $researchClasses @sources
if ($LASTEXITCODE -ne 0) { throw 'Research probe compilation failed.' }
$baseline = Join-Path $researchRoot 'work/samples/maps-26.44.06/base.apk'
$targets = @{
    '26.44' = $baseline
    '26.45' = Join-Path $researchRoot 'work/samples/maps-pixel/base.apk'
}
foreach ($version in @('26.44', '26.45')) {
    & $java '-Dfile.encoding=UTF-8' -Xmx4g -cp "$researchClasses;$jar" tw.orstudio.clevermap.ProbeRouteFeasibility $baseline $targets[$version] > (Join-Path $researchOutput "final-$version.txt")
    if ($LASTEXITCODE -ne 0) { throw "Research probe failed for sample $version." }
    Get-Content -LiteralPath (Join-Path $researchOutput "final-$version.txt") -Tail 1
}
& $java '-Dfile.encoding=UTF-8' -cp $researchClasses AuditEnforcementFeasibility (Join-Path $researchRoot 'app/src/main/assets') > (Join-Path $researchOutput 'public-data-audit.txt')
if ($LASTEXITCODE -ne 0) { throw 'Public dataset audit failed.' }
Get-Content -LiteralPath (Join-Path $researchOutput 'public-data-audit.txt') -Tail 3
