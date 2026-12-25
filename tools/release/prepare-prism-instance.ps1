<#
  Prepares the Prism Launcher instance for the single production-client check (A7.3, D-A60).

  Creates a fresh instance with Minecraft 1.20.1 and Forge 47.3.0 and puts only release jars into its mods folder:
  the Athenaeum release candidate (build\release), Pyrotech built against it (..\Pyrotech\build\libs) and JEI
  15.20.0.130 (the published jar from the Gradle cache). Run the verify step `clean-server` first: it builds both jars.
  It also writes a small check datapack (rc-check-datapack: fern -> 4 straw in 40 ticks on the crude drying rack).
  The checklist is docs/release/PRODUCTION_CLIENT_CHECK.md.

  Usage (from the Athenaeum folder; close Prism Launcher first, or use its "Folders > Instances" refresh):
    powershell -ExecutionPolicy Bypass -File tools\release\prepare-prism-instance.ps1 [-PrismDir <Prism data folder>] [-Force]
      [-JeiJarPath <path to jei-1.20.1-forge-15.20.0.130.jar>]
  JEI comes from -JeiJarPath, else the Gradle cache (GRADLE_USER_HOME or ~\.gradle), else the mods folder of the instance
  being recreated (a previous check put the same jar there).
#>
param(
  [string] $PrismDir = (Join-Path $env:APPDATA 'PrismLauncher'),
  [string] $InstanceName = 'Athenaeum RC check',
  [string] $PyrotechDir = (Join-Path $PSScriptRoot '..\..\..\Pyrotech'),
  [string] $JavaHome = $env:JAVA_HOME,
  [string] $JeiJarPath,
  [switch] $Force
)
$ErrorActionPreference = 'Stop'
$Ath = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$ver = (Get-Content (Join-Path $Ath 'gradle.properties') | Select-String '^mod_version=(.+)$').Matches[0].Groups[1].Value.Trim()

$athJar = Join-Path $Ath "build\release\athenaeum-$ver.jar"
if (-not (Test-Path $athJar)) { throw "missing ${athJar}: run the verify step clean-server (or gradlew releaseArtifacts) first" }
$pyroJar = Get-ChildItem (Join-Path $PyrotechDir 'build\libs') -Filter 'pyrotech-*.jar' -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -notmatch '-(sources|javadoc)\.jar$' } | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $pyroJar) { throw "no Pyrotech jar in $PyrotechDir\build\libs: run the verify step clean-server first" }
if (-not (Test-Path (Join-Path $PrismDir 'instances'))) { throw "no Prism Launcher data folder at $PrismDir (pass -PrismDir)" }
$inst = Join-Path $PrismDir "instances\$InstanceName"
$jeiName = 'jei-1.20.1-forge-15.20.0.130.jar'
$jeiFile = $null
if ($JeiJarPath) {
  if (-not (Test-Path $JeiJarPath)) { throw "-JeiJarPath $JeiJarPath not found" }
  $jeiFile = Get-Item $JeiJarPath
} else {
  $gradleHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $env:USERPROFILE '.gradle' }
  $jeiRoot = Join-Path $gradleHome 'caches\modules-2\files-2.1\mezz.jei\jei-1.20.1-forge\15.20.0.130'
  $jeiFile = Get-ChildItem $jeiRoot -Recurse -Filter $jeiName -ErrorAction SilentlyContinue | Select-Object -First 1
  $previous = Join-Path $inst "minecraft\mods\$jeiName"
  if (-not $jeiFile -and (Test-Path $previous)) {
    # keep the previous check's copy before the instance is recreated
    $keepDir = Join-Path $env:TEMP 'athenaeum-rc-check'
    New-Item -ItemType Directory -Force -Path $keepDir | Out-Null
    $keep = Join-Path $keepDir $jeiName
    Copy-Item $previous $keep -Force
    $jeiFile = Get-Item $keep
    Write-Host "JEI taken from the previous '$InstanceName' instance" -ForegroundColor Yellow
  }
}
if (-not $jeiFile) { throw "JEI 15.20.0.130 not found (Gradle cache $jeiRoot, previous instance): pass -JeiJarPath <path to $jeiName>" }

if (Test-Path $inst) {
  if (-not $Force) { throw "instance '$InstanceName' exists; pass -Force to recreate it" }
  Remove-Item -Recurse -Force $inst
}
$mods = Join-Path $inst 'minecraft\mods'
New-Item -ItemType Directory -Force -Path $mods | Out-Null
foreach ($j in @((Get-Item $athJar), $pyroJar, $jeiFile)) { Copy-Item $j.FullName $mods }

$cfg = @('[General]', 'ConfigVersion=1.2', 'InstanceType=OneSix', "name=$InstanceName", 'iconKey=default',
  'notes=Athenaeum release-candidate production client check (docs/release/PRODUCTION_CLIENT_CHECK.md)')
if ($JavaHome -and (Test-Path (Join-Path $JavaHome 'bin\javaw.exe'))) {
  $cfg += @('OverrideJavaLocation=true', "JavaPath=$((Join-Path $JavaHome 'bin\javaw.exe') -replace '\\', '/')")
}
Set-Content -Path (Join-Path $inst 'instance.cfg') -Value $cfg -Encoding ASCII
Set-Content -Path (Join-Path $inst 'mmc-pack.json') -Encoding ASCII -Value @'
{
    "components": [
        { "important": true, "uid": "net.minecraft", "version": "1.20.1" },
        { "uid": "net.minecraftforge", "version": "47.3.0" }
    ],
    "formatVersion": 1
}
'@

# Check datapack: one quick crude-drying recipe with a 4-item result, so the quantity number (shown only for stacks
# above one; the racks' inputs hold one item) can be checked in the production client. Text files only.
$pack = Join-Path $inst 'minecraft\rc-check-datapack'
New-Item -ItemType Directory -Force -Path (Join-Path $pack 'data\athenaeum_rc_check\recipes') | Out-Null
Set-Content -Path (Join-Path $pack 'pack.mcmeta') -Encoding ASCII -Value '{ "pack": { "pack_format": 15, "description": "Athenaeum RC check: quick 4-straw recipe" } }'
Set-Content -Path (Join-Path $pack 'data\athenaeum_rc_check\recipes\fern_to_straw.json') -Encoding ASCII -Value `
  '{ "type": "pyrotech:crude_drying", "ingredient": { "item": "minecraft:fern" }, "result": { "item": "pyrotech:straw", "count": 4 }, "time": 40 }'

Write-Host "Instance '$InstanceName' ready in $inst" -ForegroundColor Green
Get-ChildItem $mods | ForEach-Object { Write-Host ("  {0}  {1}" -f (Get-FileHash $_.FullName -Algorithm SHA256).Hash.Substring(0, 16), $_.Name) }
Write-Host 'Start Prism Launcher (or refresh it), launch the instance and follow docs/release/PRODUCTION_CLIENT_CHECK.md.'
