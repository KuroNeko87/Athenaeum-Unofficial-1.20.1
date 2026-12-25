<#
.SYNOPSIS
  Athenaeum A1 verification (with the Pyrotech side of the Gradle spike) and the D-A14 recipe-lifecycle suite.

.DESCRIPTION
  Runs every A1 check that needs ForgeGradle or the game, keeps each step's console output and game logs, and
  writes summary.md into Athenaeum\verification\<timestamp>\ (outside build\, which `gradlew clean` deletes).
  Nothing is marked passed unless its
  evidence (exit code + log marker) was seen.

  Usage, from the Athenaeum folder (for example C:\Dev\Modding\Minecraft\Athenaeum):
    powershell -ExecutionPolicy Bypass -File tools\verify\verify-a1.ps1                # everything (~45-90 min)
    powershell -ExecutionPolicy Bypass -File tools\verify\verify-a1.ps1 -Steps build,gametest
    powershell -ExecutionPolicy Bypass -File tools\verify\verify-a1.ps1 -Steps lifecycle -Scenarios kubejs

  Steps: build, gametest, server, client, scripted, stages, pyrotech, maven, lifecycle, pyrotech-lifecycle, pyrotech-modules, pyrotech-worldgen, pyrotech-jei, pyrotech-scripted, perf, claims, rc, clean-server (default: all of these); final (A7.6, explicit only: -Steps build,final,clean-server -CandidateDir <validated build\release copy>)
  pyrotech-lifecycle (A5.4): Pyrotech's CraftTweaker / KubeJS scripting checks, one run per -Scenarios entry.
  pyrotech-modules (Pyrotech M2.2 closing, D-54): Pyrotech's tool module on, off, on again across three server runs on
  one world (run\modules-tool, recreated): recipes, creative tab, registry, stored stacks, missing-mapping and registry
  errors; about 4-6 minutes.
  pyrotech-worldgen (Pyrotech M2.5c, D-67): two dedicated servers on fresh worlds with a fixed seed, Pyrotech's world_gen
  module on and off (run\worldgen-on, run\worldgen-off, recreated): a bounded chunk sample in the overworld, Nether and
  End, generated and scanned (kinds, heights, abundance, biomes, dimension restrictions, unsupported rocks, nothing
  generated with the module off); reports pyrotech-worldgen-<phase>.txt; about 4-8 minutes.
  pyrotech-jei (A5.5): Pyrotech's automatic JEI client check (a game window opens and closes by itself), one run per
  -Scenarios entry; restores the upstream JEI texture first (KI-16) and collects the screenshots.
  stages: the scripted pair again with GameStages installed (A5.2 adapter check); about 4-6 minutes.
  scripted: dedicated test server + the acting scripted client (interactions, A3.4) + an observer client that joins
  late (A6.3, D-A54); about 5-8 minutes, three game processes at once.
  server: also one dedicated server per project with every optional mod at once (V3A, V7A; A6.3).
  pyrotech-scripted (A6.3): Pyrotech's scripted ladder climb, a scripted client against a dedicated server.
  claims (A6.5, D-A52): scroll protection with each claim mod in -Claims (ftbchunks, openpac): the scripted pair
  with that mod installed; about 5-8 minutes each.
  perf (A6.4, D-A51): performance measurement, about 6-8 minutes; the first complete run becomes the baseline in
  verification\perf-baseline.txt, later runs raise an ALARM for a metric above +50 % of it.
  Dedicated-server steps need eula=true in each run\eula.txt. Accept the Minecraft EULA
  (https://aka.ms/MinecraftEULA) yourself, or pass -AcceptEula to have this script write eula=true for you.

.NOTES
  Athenaeum Unofficial - KuroNeko87.
#>
param(
  [string[]] $Steps = @('build', 'release', 'gametest', 'server', 'client', 'scripted', 'stages', 'pyrotech', 'maven', 'lifecycle', 'pyrotech-lifecycle', 'pyrotech-modules', 'pyrotech-worldgen', 'pyrotech-jei', 'pyrotech-scripted', 'perf', 'claims', 'rc', 'clean-server'),
  [string[]] $Scenarios = @('none', 'crafttweaker', 'kubejs', 'both'),
  [string[]] $Claims = @('ftbchunks', 'openpac'),
  [string] $PyrotechDir = (Join-Path $PSScriptRoot '..\..\..\Pyrotech'),
  [switch] $AcceptEula,
  # A7.6 step `final`: the build\release folder of the validated release candidate (e.g. <run>\release-2)
  [string] $CandidateDir = '',
  # JDK 17 used for every Gradle call (A7.2): the machine-specific org.gradle.java.home left the committed gradle.properties.
  # Default (D-A63): the maintained development JDK jdk-17-dev next to the repositories; falls back to the release JDK of
  # 1.0.0 (jdk next to the repositories, 17.0.5) with a warning. Reproducing 1.0.0: -JavaHome <workspace>\jdk.
  [string] $JavaHome = '',
  [int] $StartupTimeoutSec = 600
)

$ErrorActionPreference = 'Stop'
# `powershell -File script.ps1 -Steps build,gametest` passes ONE string "build,gametest" (comma lists are only
# parsed as arrays inside PowerShell), which matched no step and ran nothing (run 20261204-233117). Split them.
$Known = @('build', 'release', 'gametest', 'server', 'client', 'scripted', 'stages', 'pyrotech', 'maven', 'lifecycle', 'pyrotech-lifecycle', 'pyrotech-modules', 'pyrotech-worldgen', 'pyrotech-jei', 'pyrotech-scripted', 'perf', 'claims', 'rc', 'clean-server', 'final')
$Steps = @($Steps | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim().ToLowerInvariant() } | Where-Object { $_ })
$Scenarios = @($Scenarios | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim().ToLowerInvariant() } | Where-Object { $_ })
$unknown = @($Steps | Where-Object { $Known -notcontains $_ })
if ($unknown.Count -gt 0) { Write-Host "Unknown step(s): $($unknown -join ', '). Known: $($Known -join ', ')" -ForegroundColor Red; exit 2 }
$Ath = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
if (-not $JavaHome) {
  # The JDKs sit next to the repositories (<workspace>\jdk-17-dev, <workspace>\jdk), wherever the workspace lives
  $workspace = Split-Path $Ath -Parent
  $JavaHome = Join-Path $workspace 'jdk-17-dev'
  if (-not (Test-Path (Join-Path $JavaHome 'bin\java.exe'))) {
    $releaseJdk = Join-Path $workspace 'jdk'
    Write-Host "Development JDK $JavaHome not found: using the 1.0.0 release JDK $releaseJdk (D-A63)" -ForegroundColor Yellow
    $JavaHome = $releaseJdk
  }
}
if ($JavaHome -and (Test-Path (Join-Path $JavaHome 'bin\java.exe'))) {
  $env:JAVA_HOME = (Resolve-Path $JavaHome).Path
  $env:Path = (Join-Path $env:JAVA_HOME 'bin') + ';' + $env:Path
} elseif (-not $env:JAVA_HOME) {
  Write-Host "No JDK: $JavaHome has no bin\java.exe and JAVA_HOME is not set. Pass -JavaHome <JDK 17>." -ForegroundColor Red; exit 2
}
$JdkVersion = ((& cmd.exe /c "`"$env:JAVA_HOME\bin\java.exe`" -version 2>&1") | Select-Object -First 2) -join ' / '
Write-Host "JDK:       $env:JAVA_HOME ($JdkVersion)"
$Pyro = if (Test-Path $PyrotechDir) { (Resolve-Path $PyrotechDir).Path } else { $null }
$Stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
# Never under build\: `gradlew clean` deletes build\ and fails on the open log file (run 20261204-093012).
$Out = Join-Path $Ath "verification\$Stamp"
New-Item -ItemType Directory -Force -Path $Out | Out-Null
$Results = New-Object System.Collections.Generic.List[object]
# Extra Gradle arguments for every Pyrotech call; the 'rc' step sets the release-candidate jar mode (A7.3).
$PyroArgs = @()

function Add-Result([string]$Id, [string]$Check, [string]$Status, [string]$Evidence) {
  $Results.Add([pscustomobject]@{ Id = $Id; Check = $Check; Status = $Status; Evidence = $Evidence })
  $color = switch ($Status) { 'PASS' { 'Green' } 'FAIL' { 'Red' } default { 'Yellow' } }
  Write-Host ("[{0}] {1} - {2}: {3}" -f $Status, $Id, $Check, $Evidence) -ForegroundColor $color
}

# Copies the game logs of the run that just ended. A log older than the start of the last Gradle invocation belongs
# to an earlier run (the game never started, e.g. after a build failure) and is NOT copied, so it can never be read as
# evidence of this run (KuroNeko87 review 2026-12-07).
$script:LastGradleStart = Get-Date
function Save-GameLogs([string]$ProjectDir, [string]$RunDir, [string]$Prefix) {
  $logs = Join-Path $ProjectDir "$RunDir\logs"
  foreach ($name in 'latest.log', 'debug.log') {
    $src = Join-Path $logs $name
    if (-not (Test-Path $src)) { continue }
    if ((Get-Item $src).LastWriteTime -lt $script:LastGradleStart) {
      Write-Host "  [stale] $src was written before this step started; not used as evidence" -ForegroundColor Yellow
      continue
    }
    Copy-Item $src (Join-Path $Out "$Prefix-$name") -Force
  }
}

# All lines a game wrote to its logs since $Since: latest.log plus the archives Minecraft rolls at midnight
# (run 20261205-235618: the server log rolled over during the scripted run, and half its CHECK lines were archived).
function Get-RunLogLines([string]$ProjectDir, [string]$RunDir, [datetime]$Since) {
  $logs = Join-Path $ProjectDir "$RunDir\logs"
  $lines = @()
  # only the dated archives of latest.log: debug-N.log.gz is the previous run's debug log, compressed at startup
  # (run 20261206-002027 counted its CHECK lines)
  foreach ($gz in @(Get-ChildItem $logs -Filter '*.log.gz' -ErrorAction SilentlyContinue |
      Where-Object { $_.Name -match '^\d{4}-\d{2}-\d{2}-\d+\.log\.gz$' -and $_.LastWriteTime -ge $Since } | Sort-Object LastWriteTime)) {
    $stream = [System.IO.File]::OpenRead($gz.FullName)
    try {
      $reader = New-Object System.IO.StreamReader (New-Object System.IO.Compression.GZipStream($stream, [System.IO.Compression.CompressionMode]::Decompress))
      $lines += $reader.ReadToEnd() -split "`r?`n"
      $reader.Close()
    } finally { $stream.Close() }
  }
  $latest = Join-Path $logs 'latest.log'
  if (Test-Path $latest) { $lines += Get-Content $latest }
  return ,$lines
}

# Runs gradlew to completion; returns the exit code. Console output goes to <Out>\<Log>.
function Invoke-Gradle([string]$ProjectDir, [string]$Log, [string[]]$GradleArgs) {
  $logPath = Join-Path $Out $Log
  Write-Host "> $ProjectDir> gradlew $($GradleArgs -join ' ')" -ForegroundColor Cyan
  $script:LastGradleStart = Get-Date
  Push-Location $ProjectDir
  try {
    & cmd.exe /c "gradlew.bat --no-daemon --console=plain $($GradleArgs -join ' ') > `"$logPath`" 2>&1"
    return $LASTEXITCODE
  } finally { Pop-Location }
}

# Starts a long-running gradlew run task, waits until $ReadyPattern appears in the game log (or the process
# ends / times out), then stops the whole process tree. Returns the matched line or $null.
function Invoke-GradleUntil([string]$ProjectDir, [string]$RunDir, [string]$Log, [string[]]$GradleArgs, [string]$ReadyPattern) {
  $logPath = Join-Path $Out $Log
  $gameLog = Join-Path $ProjectDir "$RunDir\logs\latest.log"
  if (Test-Path $gameLog) { Remove-Item $gameLog -Force -ErrorAction SilentlyContinue }
  Write-Host "> $ProjectDir> gradlew $($GradleArgs -join ' ')  (until /$ReadyPattern/)" -ForegroundColor Cyan
  $script:LastGradleStart = Get-Date
  $p = Start-Process -FilePath cmd.exe -WorkingDirectory $ProjectDir -PassThru -WindowStyle Minimized `
      -ArgumentList "/c gradlew.bat --no-daemon --console=plain $($GradleArgs -join ' ') > `"$logPath`" 2>&1"
  $deadline = (Get-Date).AddSeconds($StartupTimeoutSec)
  $hit = $null
  while ((Get-Date) -lt $deadline -and -not $p.HasExited) {
    Start-Sleep -Seconds 3
    if (Test-Path $gameLog) {
      $hit = Select-String -Path $gameLog -Pattern $ReadyPattern -SimpleMatch:$false -ErrorAction SilentlyContinue | Select-Object -First 1
      if ($hit) { break }
    }
  }
  if (-not $p.HasExited) { & taskkill.exe /PID $p.Id /T /F | Out-Null; Start-Sleep -Seconds 3 }
  # a run that stops itself right after its last line (e.g. the world-generation smoke check) ends the loop first
  if (-not $hit -and (Test-Path $gameLog)) {
    $hit = Select-String -Path $gameLog -Pattern $ReadyPattern -ErrorAction SilentlyContinue | Select-Object -First 1
  }
  if ($hit) { return $hit.Line } else { return $null }
}

# A6.3 (A6_PLAN 2.3): a dedicated server with every optional mod at once (CraftTweaker, KubeJS with its scripts, GameStages,
# and JEI, which the scripting runs add): it must reach "Done" without a wrong-side class load or a class-loading error
# from Athenaeum or Pyrotech.
function Invoke-AllOptionalServer([string]$Id, [string]$ProjectDir, [string]$Prefix, [string[]]$GradleArgs, [string]$What) {
  $runRel = 'run\lifecycle-both-gamestages'
  $dir = Join-Path $ProjectDir $runRel
  New-Item -ItemType Directory -Force -Path $dir | Out-Null
  Set-Content -Path (Join-Path $dir 'eula.txt') -Value 'eula=true' -Encoding ASCII
  if (-not (Test-Path (Join-Path $dir 'server.properties'))) {
    Set-Content -Path (Join-Path $dir 'server.properties') -Encoding ASCII -Value @('online-mode=false', 'server-port=25597', 'level-type=minecraft\:flat')
  }
  $line = Invoke-GradleUntil $ProjectDir $runRel "$Prefix.log" ($GradleArgs + @('runServer')) 'Done \(\d'
  Save-GameLogs $ProjectDir $runRel $Prefix
  $latest = Join-Path $Out "$Prefix-latest.log"
  $debug = Join-Path $Out "$Prefix-debug.log"
  $mods = @(foreach ($m in 'crafttweaker', 'kubejs', 'gamestages', 'jei') {
      if (Select-String -Path $debug -Pattern "with \{$m\}|modid $m|Found mod .*\b$m\b|\b$m\b.*version" -Quiet -ErrorAction SilentlyContinue) { $m } })
  # "Attempted to load class ... for invalid dist" from any mod, or a class-loading error naming our code. Case-sensitive:
  # Forge's list of launch plugins names "runtimedistcleaner" (run 20261205-235618 counted it).
  $bad = @(Select-String -Path $latest, $debug -CaseSensitive -Pattern 'for invalid dist|NoClassDefFoundError|ClassNotFoundException|LinkageError' -ErrorAction SilentlyContinue |
      Where-Object { $_.Line -match 'for invalid dist' -or $_.Line -match 'kuroneko87' })
  $ok = $line -and $bad.Count -eq 0
  Add-Result $Id $What ($(if ($ok) { 'PASS' } else { 'FAIL' })) ("$(if ($line) { $line.Trim() } else { 'no Done line before timeout/exit' }); optional mods seen in the log: $($mods -join ', '); wrong-side or class-loading error lines: $($bad.Count)" +
      $(if ($bad.Count) { ' (first: ' + $bad[0].Line.Trim() + ')' } else { '' }))
}

function Test-Eula([string]$ProjectDir) {
  $eula = Join-Path $ProjectDir 'run\eula.txt'
  if ($AcceptEula) {
    New-Item -ItemType Directory -Force -Path (Split-Path $eula) | Out-Null
    Set-Content -Path $eula -Value 'eula=true' -Encoding ASCII
    return $true
  }
  return (Test-Path $eula) -and ((Get-Content $eula -Raw) -match 'eula\s*=\s*true')
}

# Forge "Object did not get ID it asked for": expected once when a world saved before a new block/item existed is
# loaded (numeric ID remap); it must not repeat in the next run on the same world (A2.2 classification, AKI-15).
function Add-RegistryWarnings([string]$Id, [string[]]$Logs) {
  $counts = @()
  foreach ($l in $Logs) {
    $path = Join-Path $Out $l
    $n = if (Test-Path $path) { @(Select-String -Path $path -Pattern 'did not get ID it asked for').Count } else { 'n/a' }
    $counts += "$l=$n"
  }
  Add-Result $Id 'Forge registry ID warnings per run (first run on an older world may warn; the repeat run on the same world should show 0)' 'INFO' ($counts -join '; ')
}

# Wraps the cmdlet for the whole script: a -Path that does not exist (a JVM that crashed before writing its log) reads as
# "no match" instead of aborting the run under ErrorActionPreference=Stop (run 20261213-011920, V6 after an AKI-25 crash).
function Select-String {
  [CmdletBinding()]
  param([Parameter(ValueFromPipeline = $true)] $InputObject,
        [Parameter(Position = 0)] [string[]] $Pattern,
        [string[]] $Path, [switch] $Quiet, [switch] $SimpleMatch, [switch] $CaseSensitive)
  begin { $items = New-Object System.Collections.Generic.List[object] }
  process { if ($PSBoundParameters.ContainsKey('InputObject')) { $items.Add($InputObject) } }
  end {
    $opts = @{ Pattern = $Pattern; Quiet = $Quiet; SimpleMatch = $SimpleMatch; CaseSensitive = $CaseSensitive }
    if ($Path) {
      $existing = @($Path | Where-Object { $_ -and (Test-Path $_) })
      if ($existing.Count -eq 0) { if ($Quiet) { return $false } else { return } }
      return (Microsoft.PowerShell.Utility\Select-String @opts -Path $existing)
    }
    if ($items.Count -eq 0) { return }
    return ($items | Microsoft.PowerShell.Utility\Select-String @opts)
  }
}

function Get-GameTestResult([string]$GameLog) {
  if (-not (Test-Path $GameLog)) { return $null }
  $pass = Select-String -Path $GameLog -Pattern 'All (\d+) required tests passed' | Select-Object -Last 1
  if ($pass) { return @{ Ok = $true; Line = $pass.Line.Trim() } }
  $fail = Select-String -Path $GameLog -Pattern '(\d+) required tests failed' | Select-Object -Last 1
  if ($fail) { return @{ Ok = $false; Line = $fail.Line.Trim() } }
  return $null
}

Write-Host "Athenaeum: $Ath"; Write-Host "Pyrotech:  $Pyro"; Write-Host "Output:    $Out"

# --------------------------------------------------------------------------- Athenaeum standalone
if ($Steps -contains 'build') {
  $rc = Invoke-Gradle $Ath 'athenaeum-build.log' @('clean', 'build')
  $buildLog = Join-Path $Out 'athenaeum-build.log'
  # A7.4/A7.6: the example mod compiles and the guide's snippets equal their source regions
  $gates = @('verifyReleaseJar: OK', 'verifyReleaseArtifacts: OK', 'apiDocCheck: OK', 'licenseHeaderCheck: OK', '[apicompat] OK',
    '> Task :compileExamplesJava', 'exampleSnippetCheck: DEVELOPER_GUIDE.md: 17 snippets')
  $missingGates = @($gates | Where-Object { -not (Select-String -Path $buildLog -SimpleMatch -Pattern $_ -Quiet) })
  $ok = ($rc -eq 0) -and $missingGates.Count -eq 0
  $compatLine = Select-String -Path $buildLog -SimpleMatch -Pattern '[apicompat] ' | Select-Object -Last 1
  $compatReport = Join-Path $Ath 'build\reports\apiCompatCheck.txt'
  if (Test-Path $compatReport) { Copy-Item $compatReport (Join-Path $Out 'apiCompatCheck.txt') }
  $docLine = Select-String -Path $buildLog -Pattern 'apiDocCheck: ' | Select-Object -Last 1
  $apiDocReport = Join-Path $Ath 'build\reports\apiDocCheck.txt'
  if (Test-Path $apiDocReport) { Copy-Item $apiDocReport (Join-Path $Out 'apiDocCheck.txt') }
  Add-Result 'V1' 'Athenaeum standalone: ForgeGradle compile (main + testmod), reobfJar, jar, verifyReleaseJar, apiDocCheck (A6.2), sources and javadoc jars + POM (verifyReleaseArtifacts), licenseHeaderCheck, apiCompatCheck (A7)' `
    ($(if ($ok) { 'PASS' } else { 'FAIL' })) "exit $rc; $(if ($docLine) { $docLine.Line.Trim() } else { 'no apiDocCheck line' }); $(if ($compatLine) { $compatLine.Line.Trim() } else { 'no apicompat line' })$(if ($missingGates.Count) { '; missing: ' + ($missingGates -join ', ') }); see athenaeum-build.log"
  $script:AthBuildFailed = -not $ok
  if (Test-Path (Join-Path $Ath 'build\libs')) {
    Get-ChildItem (Join-Path $Ath 'build\libs') | Select-Object Name, Length | Out-File (Join-Path $Out 'athenaeum-libs.txt')
    # A7.6: independent of the Gradle checks, no distributable jar may contain the example mod (or the test mod)
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $leaks = @(); $jars = @(Get-ChildItem (Join-Path $Ath 'build\libs') -Filter 'athenaeum-*.jar')
    foreach ($j in $jars) {
      $zip = [System.IO.Compression.ZipFile]::OpenRead($j.FullName)
      try { $leaks += @($zip.Entries | Where-Object { $_.FullName -match '^com/example/|testmod' } | ForEach-Object { "$($j.Name)!$($_.FullName)" }) } finally { $zip.Dispose() }
    }
    Add-Result 'V1X' 'Distributable jars (main, sources, javadoc) contain no example-mod or test-mod entries (A7.4, D-A58)' `
      ($(if ($jars.Count -ge 3 -and $leaks.Count -eq 0) { 'PASS' } else { 'FAIL' })) "jars checked: $(($jars | ForEach-Object Name) -join ', '); leaked entries: $($leaks.Count)$(if ($leaks.Count) { ' (first: ' + $leaks[0] + ')' })"
  }
}

# Release bundle and reproducibility (A7.2, D-A57, D-A59): two clean builds of the release bundle, compared byte for
# byte; artifacts that differ are compared entry by entry (normalized: names and contents, ignoring zip metadata).
if ($Steps -contains 'release') {
  Add-Type -AssemblyName System.IO.Compression.FileSystem
  $builds = @()
  foreach ($i in 1, 2) {
    $rc = Invoke-Gradle $Ath "athenaeum-release-$i.log" @('clean', 'releaseArtifacts')
    $src = Join-Path $Ath 'build\release'
    $dest = Join-Path $Out "release-$i"
    if ($rc -eq 0 -and (Test-Path $src)) { Copy-Item $src $dest -Recurse; $builds += $dest } else { $builds += $null }
    if ($i -eq 2 -and $rc -eq 0 -and (Test-Path (Join-Path $Ath 'build\repo'))) { Copy-Item (Join-Path $Ath 'build\repo') (Join-Path $Out 'release-repo') -Recurse }
  }
  $javaVersion = (& cmd.exe /c "`"$env:JAVA_HOME\bin\java.exe`" -version 2>&1" | Select-Object -First 1)
  $wrapper = (Get-Content (Join-Path $Ath 'gradle\wrapper\gradle-wrapper.properties') | Select-String 'distributionUrl').Line -replace '^.*/', ''
  if ($builds -contains $null) {
    Add-Result 'R-release' 'Release bundle built twice from clean (A7.2, D-A57, D-A59)' 'FAIL' 'a releaseArtifacts build failed; see athenaeum-release-*.log'
  } else {
    $identical = @(); $normalized = @(); $different = @()
    foreach ($f in Get-ChildItem $builds[0] -File | Where-Object { $_.Name -notlike 'SHA*SUMS' }) {
      $other = Join-Path $builds[1] $f.Name
      if (-not (Test-Path $other)) { $different += "$($f.Name) (missing in build 2)"; continue }
      $h1 = (Get-FileHash $f.FullName -Algorithm SHA256).Hash; $h2 = (Get-FileHash $other -Algorithm SHA256).Hash
      if ($h1 -eq $h2) { $identical += $f.Name; continue }
      if ($f.Extension -ne '.jar') { $different += "$($f.Name) (bytes differ)"; continue }
      $entries = @{}
      foreach ($k in 0, 1) {
        $zip = [System.IO.Compression.ZipFile]::OpenRead($(if ($k -eq 0) { $f.FullName } else { $other }))
        try {
          foreach ($e in $zip.Entries) {
            $stream = $e.Open(); $ms = New-Object System.IO.MemoryStream; $stream.CopyTo($ms); $stream.Close()
            $sha = [System.Security.Cryptography.SHA256]::Create()
            $hash = [BitConverter]::ToString($sha.ComputeHash($ms.ToArray()))
            if (-not $entries.ContainsKey($e.FullName)) { $entries[$e.FullName] = @($null, $null) }
            $entries[$e.FullName][$k] = $hash
          }
        } finally { $zip.Dispose() }
      }
      $diffEntries = @($entries.Keys | Where-Object { $entries[$_][0] -ne $entries[$_][1] } | Sort-Object)
      if ($diffEntries.Count -eq 0) { $normalized += $f.Name } else { $different += "$($f.Name): $($diffEntries.Count) entries differ ($(($diffEntries | Select-Object -First 5) -join ', '))" }
    }
    $sums = Get-Content (Join-Path $builds[1] 'SHA256SUMS')
    $ok = $different.Count -eq 0
    $kind = if ($normalized.Count -eq 0) { 'byte-identical: every artifact' } else { "byte-identical: $($identical -join ', '); NOT byte-identical but normalized-equivalent (same entries and contents, zip metadata differs): $($normalized -join ', ')" }
    Add-Result 'R-release' 'Release bundle built twice from clean: jar, sources, javadoc, POM, checksums, Maven repository; byte-identical or normalized-equivalent, reported separately (A7.2, D-A57, D-A59)' `
      ($(if ($ok) { 'PASS' } else { 'FAIL' })) ("$kind$(if ($different.Count) { '; DIFFERENT: ' + ($different -join '; ') }); toolchain: $javaVersion, $wrapper; SHA-256 (build 2): $($sums -join ' ; ')")
  }
}

if ($Steps -contains 'gametest' -and $script:AthBuildFailed) {
  Add-Result 'V2' 'Athenaeum GameTests' 'SKIPPED' 'prerequisite V1 (Athenaeum build) failed in this run'
} elseif ($Steps -contains 'gametest') {
  $rc = Invoke-Gradle $Ath 'athenaeum-gametest.log' @('runGameTestServer')
  Save-GameLogs $Ath 'run' 'athenaeum-gametest'
  $r = Get-GameTestResult (Join-Path $Out 'athenaeum-gametest-latest.log')
  Add-Result 'V2' 'Athenaeum GameTests (A1 + lifecycle + A2.1 sync + A2.2 capabilities/inventories incl. real chunk unload, scenario none)' `
    ($(if ($r -and $r.Ok -and $rc -eq 0) { 'PASS' } else { 'FAIL' })) "exit $rc; $(if ($r) { $r.Line } else { 'no GameTest summary found' })"

  # Server restart: the second run must find the state the first run saved (InventoryGameTests#invServerRestartPersistence).
  $rc = Invoke-Gradle $Ath 'athenaeum-gametest-restart.log' @('runGameTestServer')
  Save-GameLogs $Ath 'run' 'athenaeum-gametest-restart'
  $latest = Join-Path $Out 'athenaeum-gametest-restart-latest.log'
  $r = Get-GameTestResult $latest
  $verified = Select-String -Path $latest -Pattern '\[restart\] VERIFIED' -ErrorAction SilentlyContinue | Select-Object -First 1
  Add-Result 'V2R' 'Athenaeum restart persistence: second GameTest server run finds the inventory state saved by the first' `
    ($(if ($r -and $r.Ok -and $rc -eq 0 -and $verified) { 'PASS' } else { 'FAIL' })) "exit $rc; $(if ($verified) { $verified.Line.Trim() } else { 'no [restart] VERIFIED line' })"
  Add-RegistryWarnings 'R-ath' @('athenaeum-gametest-latest.log', 'athenaeum-gametest-restart-latest.log')
}

if ($Steps -contains 'server') {
  if (Test-Eula $Ath) {
    $line = Invoke-GradleUntil $Ath 'run' 'athenaeum-server.log' @('runServer') 'Done \(\d'
    Save-GameLogs $Ath 'run' 'athenaeum-server'
    Add-Result 'V3' 'Athenaeum standalone dedicated server reaches "Done"' ($(if ($line) { 'PASS' } else { 'FAIL' })) "$(if ($line) { $line.Trim() } else { 'no Done line before timeout/exit' })"
    Invoke-AllOptionalServer 'V3A' $Ath 'athenaeum-server-all-optional' @('-Pathenaeum.lifecycle=both', '-Pathenaeum.gamestages=true') `
      'Athenaeum dedicated server with every optional mod at once (CraftTweaker, KubeJS, GameStages, JEI) reaches "Done", no wrong-side or class-loading errors (A6.3)'
  } else { Add-Result 'V3' 'Athenaeum standalone dedicated server' 'SKIPPED' 'run\eula.txt is not eula=true (accept the EULA or pass -AcceptEula)' }
}

if ($Steps -contains 'client') {
  $line = Invoke-GradleUntil $Ath 'run' 'athenaeum-client.log' @('runClient') 'Sound engine started'
  Save-GameLogs $Ath 'run' 'athenaeum-client'
  $mods = Select-String -Path (Join-Path $Out 'athenaeum-client-debug.log') -Pattern 'Found valid mod file .* with \{athenaeum\}|with \{athenaeum_testmod\}' -ErrorAction SilentlyContinue
  Add-Result 'V4' 'Athenaeum standalone client starts to the title screen with athenaeum + testmod' `
    ($(if ($line -and $mods) { 'PASS' } else { 'FAIL' })) "$(if ($line) { 'Sound engine started' } else { 'client did not finish loading' }); mod lines: $(@($mods).Count)"
}

# Scripted client against a dedicated server (A3.4, D-A30): real right clicks and sneak + scroll on a real
# client, judged by the server. One window; nothing to do by hand.
# Runs the dedicated test server in the background and the scripted client until its RESULT line.
# $Suffix '' = the A3/A4 pair (run\scripted-*); '-gamestages' = the same pair with GameStages + Bookshelf at runtime (A5.2).
function Invoke-ScriptedPair([string]$Suffix, [string[]]$ExtraArgs) {
  $srvRel = "run\scripted-server$Suffix"
  $cliRel = "run\scripted-client$Suffix"
  $srv = Join-Path $Ath $srvRel
  New-Item -ItemType Directory -Force -Path $srv | Out-Null
  $world = Join-Path $srv 'scripted-world'
  if (Test-Path $world) { Remove-Item -Recurse -Force $world }
  Set-Content -Path (Join-Path $srv 'eula.txt') -Value 'eula=true' -Encoding ASCII
  Set-Content -Path (Join-Path $srv 'server.properties') -Encoding ASCII -Value @(
    'online-mode=false', 'enforce-secure-profile=false', 'server-port=25599', 'level-name=scripted-world',
    'level-type=minecraft\:flat', 'spawn-protection=0', 'gamemode=survival', 'difficulty=peaceful',
    'spawn-monsters=false', 'max-tick-time=-1', 'view-distance=4', 'simulation-distance=4')
  if ($Suffix -eq '-gamestages') {
    # GameStages validates stage names against its known-stages list; declare the test stages up front
    $gsConfig = Join-Path $srv 'config\gamestages'
    New-Item -ItemType Directory -Force -Path $gsConfig | Out-Null
    Set-Content -Path (Join-Path $gsConfig 'known_stages.json') -Encoding ASCII -Value '["athenaeum_test", "athenaeum_other", "athenaeum_extra", "athenaeum_banned"]'
  }
  $srvLog = Join-Path $srv 'logs\latest.log'
  if (Test-Path $srvLog) { Remove-Item $srvLog -Force -ErrorAction SilentlyContinue }
  $pairStart = Get-Date
  # A6.3: each client build uses its own project cache, so it would recompile (no task history for the current
  # outputs) while another game already runs from the same class folders. Bring both caches up to date first, while no
  # game runs; the client launches below then find compileJava and compileTestmodJava up to date and write no classes.
  foreach ($prime in @(@('.gradle-scripted', 'client'), @('.gradle-observer', 'observer'))) {
    $pArgs = @('--project-cache-dir', $prime[0]) + $ExtraArgs + @("-Pathenaeum.scripted=$($prime[1])", 'testmodClasses', 'prepareRunClient')
    $prc = Invoke-Gradle $Ath "athenaeum-scripted-prime-$($prime[1])$Suffix.log" $pArgs
    if ($prc -ne 0) { Write-Host "  priming the $($prime[1]) build cache failed (exit $prc); the launch will compile itself" -ForegroundColor Yellow }
  }
  $gArgs = ($ExtraArgs + @('-Pathenaeum.scripted=server', 'runServer')) -join ' '
  Write-Host "> $Ath> gradlew $gArgs  (background)" -ForegroundColor Cyan
  $sp = Start-Process -FilePath cmd.exe -WorkingDirectory $Ath -PassThru -WindowStyle Minimized `
      -ArgumentList "/c gradlew.bat --no-daemon --console=plain $gArgs > `"$(Join-Path $Out "athenaeum-scripted-server$Suffix.log")`" 2>&1"
  $deadline = (Get-Date).AddSeconds($StartupTimeoutSec)
  $ready = $null
  while ((Get-Date) -lt $deadline -and -not $sp.HasExited -and -not $ready) {
    Start-Sleep -Seconds 3
    if (Test-Path $srvLog) { $ready = Select-String -Path $srvLog -Pattern 'Done \(\d' -ErrorAction SilentlyContinue | Select-Object -First 1 }
  }
  $clientLine = $null
  $observerLine = $null
  $observerStarted = $false
  $obsRel = "run\scripted-observer$Suffix"
  $shotDir = Join-Path $Ath "$cliRel\screenshots"
  if (Test-Path $shotDir) { Get-ChildItem $shotDir -Filter 'a4_*.png' | Remove-Item -Force -ErrorAction SilentlyContinue }
  if ($ready) {
    # A6.3 (D-A54): the acting client runs in the background; when the server asks for the observer
    # ("OBSERVER WANTED"), a second client with its own folder, username and project cache joins.
    $cliLog = Join-Path $Ath "$cliRel\logs\latest.log"
    $obsLog = Join-Path $Ath "$obsRel\logs\latest.log"
    foreach ($l in $cliLog, $obsLog) { if (Test-Path $l) { Remove-Item $l -Force -ErrorAction SilentlyContinue } }
    $cArgs = (@('--project-cache-dir', '.gradle-scripted') + $ExtraArgs + @('-Pathenaeum.scripted=client', 'runClient')) -join ' '
    Write-Host "> $Ath> gradlew $cArgs  (background)" -ForegroundColor Cyan
    $cp = Start-Process -FilePath cmd.exe -WorkingDirectory $Ath -PassThru -WindowStyle Minimized `
        -ArgumentList "/c gradlew.bat --no-daemon --console=plain $cArgs > `"$(Join-Path $Out "athenaeum-scripted-client$Suffix.log")`" 2>&1"
    $op = $null
    $deadline = (Get-Date).AddSeconds(2 * $StartupTimeoutSec)
    while ((Get-Date) -lt $deadline -and -not $cp.HasExited) {
      Start-Sleep -Seconds 3
      if (-not $observerStarted -and (Select-String -Path $srvLog -Pattern '\[scripted/server\] OBSERVER WANTED' -Quiet -ErrorAction SilentlyContinue)) {
        $observerStarted = $true
        $oArgs = (@('--project-cache-dir', '.gradle-observer') + $ExtraArgs + @('-Pathenaeum.scripted=observer', 'runClient')) -join ' '
        Write-Host "> $Ath> gradlew $oArgs  (background, observer)" -ForegroundColor Cyan
        $op = Start-Process -FilePath cmd.exe -WorkingDirectory $Ath -PassThru -WindowStyle Minimized `
            -ArgumentList "/c gradlew.bat --no-daemon --console=plain $oArgs > `"$(Join-Path $Out "athenaeum-scripted-observer$Suffix.log")`" 2>&1"
      }
      if (-not $observerLine -and (Test-Path $obsLog)) {
        $hit = Select-String -Path $obsLog -Pattern '\[scripted/observer\] RESULT' -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($hit) { $observerLine = $hit.Line }
      }
      if (Test-Path $cliLog) {
        $hit = Select-String -Path $cliLog -Pattern '\[scripted/client\] RESULT' -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($hit) { $clientLine = $hit.Line; break }
      }
    }
    # the observer finishes before the actor's last barrier; give a late RESULT line a moment
    for ($i = 0; $i -lt 10 -and $observerStarted -and -not $observerLine; $i++) {
      Start-Sleep -Seconds 3
      if (Test-Path $obsLog) {
        $hit = Select-String -Path $obsLog -Pattern '\[scripted/observer\] RESULT' -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($hit) { $observerLine = $hit.Line }
      }
    }
    foreach ($proc in $cp, $op) { if ($proc -and -not $proc.HasExited) { & taskkill.exe /PID $proc.Id /T /F | Out-Null } }
    Start-Sleep -Seconds 3
  }
  if (-not $sp.HasExited) { & taskkill.exe /PID $sp.Id /T /F | Out-Null; Start-Sleep -Seconds 3 }
  $null = Save-GameLogs $Ath $srvRel "athenaeum-scripted-server$Suffix"
  $null = Save-GameLogs $Ath $cliRel "athenaeum-scripted-client$Suffix"
  $null = Save-GameLogs $Ath $obsRel "athenaeum-scripted-observer$Suffix"
  $serverLatest = Join-Path $Out "athenaeum-scripted-server$Suffix-latest.log"
  # no latest.log means the server never started (e.g. a dependency did not resolve): see athenaeum-scripted-server$Suffix.log
  $serverChecks = @((Get-RunLogLines $Ath $srvRel $pairStart) | Select-String -Pattern '\[scripted/server\] CHECK (\S+) (PASS|FAIL)')
  return [pscustomobject]@{
    Ready = $ready; ClientLine = $clientLine; ShotDir = $shotDir; ServerLog = "athenaeum-scripted-server$Suffix.log"
    ObserverStarted = $observerStarted; ObserverLine = $observerLine
    Passed = @($serverChecks | Where-Object { $_.Matches[0].Groups[2].Value -eq 'PASS' }).Count
    Failed = @($serverChecks | Where-Object { $_.Matches[0].Groups[2].Value -eq 'FAIL' } | ForEach-Object { $_.Matches[0].Groups[1].Value })
  }
}

# A6.3: the observer's own verdict
function Add-ObserverResult([string]$Id, $r, [string]$What) {
  $ok = $r.Ready -and $r.ObserverLine -and ($r.ObserverLine -match 'RESULT PASS')
  $evidence = if (-not $r.Ready) { 'server not ready' } elseif (-not $r.ObserverStarted) { 'the server never asked for the observer (actor did not reach the observer phase)' } `
      elseif ($r.ObserverLine) { ($r.ObserverLine -replace '^.*\[scripted/observer\] ', '').Trim() } else { 'no observer RESULT line (see athenaeum-scripted-observer*.log)' }
  Add-Result $Id $What ($(if ($ok) { 'PASS' } else { 'FAIL' })) $evidence
}

function Get-ScriptedEvidence($r, [int]$Expected) {
  if (-not $r.Ready) { return "dedicated server did not reach Done (see $($r.ServerLog))" }
  "server checks $($r.Passed)/$Expected PASS$(if ($r.Failed.Count) { '; FAIL: ' + ($r.Failed -join ', ') }); client: $(if ($r.ClientLine) { ($r.ClientLine -replace '^.*\[scripted/client\] ', '').Trim() } else { 'no RESULT line before timeout' })"
}

if ($Steps -contains 'scripted') {
  if (-not (Test-Eula $Ath)) {
    Add-Result 'V10' 'Scripted client vs dedicated server (interactions)' 'SKIPPED' 'run\eula.txt is not eula=true (accept the EULA or pass -AcceptEula)'
  } else {
    $r = Invoke-ScriptedPair '' @()
    $ready = $r.Ready
    $shotDir = $r.ShotDir
    $ok = $r.Ready -and $r.ClientLine -and ($r.ClientLine -match 'RESULT PASS') -and $r.Passed -eq 8 -and $r.Failed.Count -eq 0
    Add-Result 'V10' 'Scripted client vs dedicated server: right click insert/extract, observer phase (insert, scroll), block item not placed, sneak + scroll up/down, scroll without sneaking, no client simulation, outline pick, renderer registered, synced shelf contents' `
      ($(if ($ok) { 'PASS' } else { 'FAIL' })) (Get-ScriptedEvidence $r 8)
    Add-ObserverResult 'V10O' $r 'Observer client (A6.3, D-A54): late join receives the full state, the actor''s insert arrives as a delta, chunk unloads out of range, current state on re-entry'

    # A4.3: screenshots for review, render errors in the client log, informational frame time
    $shotOut = Join-Path $Out 'screenshots'
    New-Item -ItemType Directory -Force -Path $shotOut | Out-Null
    $shots = @()
    if (Test-Path $shotDir) { $shots = @(Get-ChildItem $shotDir -Filter 'a4_*.png'); $shots | Copy-Item -Destination $shotOut -Force }
    $clientLog = Join-Path $Out 'athenaeum-scripted-client-latest.log'
    $renderErrors = @(Select-String -Path $clientLog -Pattern 'Athenaeum/render|athenaeum\.(api|internal)\.client\.render|Exception rendering block entity|Rendering Block Entity' -ErrorAction SilentlyContinue |
        Where-Object { $_.Line -match 'WARN|ERROR|Exception|at com\.kuroneko87' })
    $frame = Select-String -Path $clientLog -Pattern '\[scripted/client\] INFO (frame time.*)$' -ErrorAction SilentlyContinue | Select-Object -Last 1
    $okRender = $ready -and $shots.Count -eq 6 -and $renderErrors.Count -eq 0
    Add-Result 'V11' 'Rendering (A4): 6 screenshots of fixed scenes written (review them), no render errors in the client log' `
      ($(if ($okRender) { 'PASS' } else { 'FAIL' })) ("screenshots $($shots.Count)/6 in screenshots\; render error lines: $($renderErrors.Count)" +
        $(if ($renderErrors.Count) { ' (first: ' + $renderErrors[0].Line.Trim() + ')' } else { '' }) +
        $(if ($frame) { '; ' + $frame.Matches[0].Groups[1].Value + ' [informational]' } else { '; no frame-time line' }))
  }
}

# GameStages adapter (A5.2): the same scripted pair with GameStages + Bookshelf at runtime only; the client adds the
# stage steps (acquire, remove, requirement change on /reload) when GameStages is loaded.
if ($Steps -contains 'stages') {
  if (-not (Test-Eula $Ath)) {
    Add-Result 'V12' 'GameStages adapter (scripted)' 'SKIPPED' 'run\eula.txt is not eula=true'
  } else {
    $r = Invoke-ScriptedPair '-gamestages' @('-Pathenaeum.gamestages=true')
    $ok = $r.Ready -and $r.ClientLine -and ($r.ClientLine -match 'RESULT PASS') -and $r.Passed -eq 11 -and $r.Failed.Count -eq 0
    Add-Result 'V12' 'GameStages adapter with a real player: refused without the stage, allowed after /gamestage add, refused after remove; client hints follow; requirement change on /reload synced (plus the whole V10 flow with GameStages installed)' `
      ($(if ($ok) { 'PASS' } else { 'FAIL' })) (Get-ScriptedEvidence $r 11)
    Add-ObserverResult 'V12O' $r 'Observer client with GameStages: the V10O checks plus per-player hints (actor with the stage allowed, observer without it denied)'
  }
}

# --------------------------------------------------------------------------- Pyrotech (sibling project)
if ($Steps -contains 'pyrotech') {
  $pyroBuildOk = $false
  if (-not $Pyro) { Add-Result 'V5' 'Pyrotech checks' 'SKIPPED' "Pyrotech folder not found at $PyrotechDir" }
  else {
    $rc = Invoke-Gradle $Pyro 'pyrotech-build.log' @('clean', 'build')
    $log = Join-Path $Out 'pyrotech-build.log'
    $sibling = Select-String -Path $log -Pattern 'Athenaeum source: local subproject' -Quiet
    $tool = Select-String -Path $log -Pattern 'checkToolchain' -Quiet
    $jar = Select-String -Path $log -Pattern '\[pyrotech\] verifyReleaseJar: OK' -Quiet
    Add-Result 'V5' 'Pyrotech build with sibling Athenaeum (checkToolchain, compile, reobf, verifyReleaseJar; also builds :athenaeum)' `
      ($(if ($rc -eq 0 -and $sibling -and $tool -and $jar) { 'PASS' } else { 'FAIL' })) "exit $rc; sibling=$sibling checkToolchain=$tool verifyReleaseJar=$jar"
    $pyroBuildOk = ($rc -eq 0 -and $sibling -and $tool -and $jar)
  }
  if ($Pyro -and -not $pyroBuildOk) {
    Add-Result 'V6' 'Pyrotech GameTests' 'SKIPPED' 'prerequisite V5 (Pyrotech build) failed in this run'
    Add-Result 'V6R' 'Pyrotech restart persistence' 'SKIPPED' 'prerequisite V5 (Pyrotech build) failed in this run'
  } elseif ($Pyro) {

    $rc = Invoke-Gradle $Pyro 'pyrotech-gametest.log' @('runGameTestServer')
    Save-GameLogs $Pyro 'run' 'pyrotech-gametest'
    $dbg = Join-Path $Out 'pyrotech-gametest-debug.log'
    $jarOnCp = Select-String -Path $dbg -Pattern 'candidate .*Athenaeum\\build\\libs\\' -ErrorAction SilentlyContinue
    $both = (Select-String -Path (Join-Path $Out 'pyrotech-gametest-latest.log') -Pattern 'Pyrotech \(Unofficial Port\) constructed' -Quiet) -and
            (Select-String -Path (Join-Path $Out 'pyrotech-gametest-latest.log') -Pattern 'Athenaeum Unofficial initialized' -Quiet)
    $r = Get-GameTestResult (Join-Path $Out 'pyrotech-gametest-latest.log')
    Add-Result 'V6' 'Pyrotech dev runtime loads both mods (Athenaeum from sibling classes, never its reobf jar, F9) and the crude drying rack GameTests pass' `
      ($(if ($rc -eq 0 -and $both -and -not $jarOnCp -and $r -and $r.Ok) { 'PASS' } else { 'FAIL' })) "exit $rc; both mods constructed=$both; reobf jar candidates=$(@($jarOnCp).Count); $(if ($r) { $r.Line } else { 'no GameTest summary found' })"

    $rc = Invoke-Gradle $Pyro 'pyrotech-gametest-restart.log' @('runGameTestServer')
    Save-GameLogs $Pyro 'run' 'pyrotech-gametest-restart'
    $latest = Join-Path $Out 'pyrotech-gametest-restart-latest.log'
    $r = Get-GameTestResult $latest
    $verified = Select-String -Path $latest -Pattern '\[restart\] VERIFIED crude drying rack' -ErrorAction SilentlyContinue | Select-Object -First 1
    Add-Result 'V6R' 'Pyrotech restart persistence: second GameTest server run finds the drying rack state saved by the first' `
      ($(if ($r -and $r.Ok -and $rc -eq 0 -and $verified) { 'PASS' } else { 'FAIL' })) "exit $rc; $(if ($verified) { $verified.Line.Trim() } else { 'no [restart] VERIFIED line' })"
    Add-RegistryWarnings 'R-pyro' @('pyrotech-gametest-latest.log', 'pyrotech-gametest-restart-latest.log')

    # A5.6: optional integrations stay optional in the compiled classes (constant-pool scan, same JDK as Gradle)
    $javaHome = $env:JAVA_HOME   # set at the top from -JavaHome (A7.2; gradle.properties no longer names the JDK)
    $java = (Join-Path $javaHome 'bin\java.exe') -replace '/', '\'
    $ibLog = Join-Path $Out 'integration-boundaries.log'
    # through cmd: with ErrorActionPreference Stop, PowerShell 5.1 would turn any stderr line of a native command into an error.
    # The command must not start with a quote (cmd /c would strip the outer quotes); the JDK path has no spaces.
    & cmd.exe /c "$java `"$(Join-Path $Ath 'tools\harness\IntegrationBoundaryHarness.java')`" `"$(Join-Path $Ath 'build\classes\java\main')`" `"$(Join-Path $Pyro 'build\classes\java\main')`" > `"$ibLog`" 2>&1"
    $ibRc = $LASTEXITCODE
    $jbLog = Join-Path $Out 'jei-boundary.log'
    & cmd.exe /c "$java `"$(Join-Path $Pyro 'tools\harness\JeiBoundaryHarness.java')`" `"$(Join-Path $Pyro 'build\classes\java\main')`" `"$(Join-Path $Pyro 'build\classes\java\gametest')`" > `"$jbLog`" 2>&1"
    $jbRc = $LASTEXITCODE
    # A6.1 (D-A49): consumer independence by structure (constant pools of the compiled classes and of the release jar)
    $dbLog = Join-Path $Out 'dependency-boundaries.log'
    $athJar = Get-ChildItem (Join-Path $Ath 'build\libs') -Filter 'athenaeum-*.jar' -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch 'sources|javadoc|api' } | Select-Object -First 1
    $jarArgs = if ($athJar) { "--lib `"$($athJar.FullName)`"" } else { '' }
    & cmd.exe /c "$java `"$(Join-Path $Ath 'tools\harness\DependencyBoundaryHarness.java')`" --lib `"$(Join-Path $Ath 'build\classes\java\main')`" --consumer `"$(Join-Path $Pyro 'build\classes\java\main')`" > `"$dbLog`" 2>&1"
    $dbRc = $LASTEXITCODE
    $dbJarRc = 0
    if ($athJar) {
      & cmd.exe /c "$java `"$(Join-Path $Ath 'tools\harness\DependencyBoundaryHarness.java')`" $jarArgs >> `"$dbLog`" 2>&1"
      $dbJarRc = $LASTEXITCODE
    }
    $dbPass = @(Select-String -Path $dbLog -Pattern '^PASS \d+ FAIL \d+' -ErrorAction SilentlyContinue | ForEach-Object { $_.Line }) -join '; '
    Add-Result 'V14' 'Consumer independence (D-A49): Athenaeum classes and release jar depend only on the platform, itself and (in integration packages) their optional mod; client types only in client packages; no consumer registry ids or reflective class names; Pyrotech uses no Athenaeum internal package' `
      ($(if ($dbRc -eq 0 -and $dbJarRc -eq 0 -and $athJar) { 'PASS' } else { 'FAIL' })) "classes exit $dbRc, jar $(if ($athJar) { $athJar.Name + ' exit ' + $dbJarRc } else { 'not found' }); $dbPass"
    $ibLast = (Get-Content $ibLog -ErrorAction SilentlyContinue | Select-Object -Last 1)
    $jbLast = (Get-Content $jbLog -ErrorAction SilentlyContinue | Select-Object -Last 1)
    Add-Result 'V13' 'Optional integration boundaries in the compiled classes: JEI and CraftTweaker types only in their integration packages, no GameStages/KubeJS types, nothing else refers to those packages (Athenaeum + Pyrotech); Pyrotech JEI boundary incl. the dev JEI check' `
      ($(if ($ibRc -eq 0 -and $jbRc -eq 0) { 'PASS' } else { 'FAIL' })) "IntegrationBoundaryHarness exit $ibRc ($ibLast); JeiBoundaryHarness exit $jbRc ($jbLast)"

    if ($Steps -contains 'server') {
      if (Test-Eula $Pyro) {
        $line = Invoke-GradleUntil $Pyro 'run' 'pyrotech-server.log' @('runServer') 'Done \(\d'
        Save-GameLogs $Pyro 'run' 'pyrotech-server'
        Add-Result 'V7' 'Pyrotech + Athenaeum dedicated server reaches "Done"' ($(if ($line) { 'PASS' } else { 'FAIL' })) "$(if ($line) { $line.Trim() } else { 'no Done line' })"
        Invoke-AllOptionalServer 'V7A' $Pyro 'pyrotech-server-all-optional' @('-Ppyrotech.lifecycle=both', '-Ppyrotech.gamestages=true', '-Ppyrotech.jei=true') `
          'Pyrotech + Athenaeum dedicated server with every optional mod at once (CraftTweaker, KubeJS, GameStages, JEI) reaches "Done", no wrong-side or class-loading errors (A6.3)'
      } else { Add-Result 'V7' 'Pyrotech dedicated server' 'SKIPPED' 'run\eula.txt is not eula=true' }
    }
    if ($Steps -contains 'client') {
      $line = Invoke-GradleUntil $Pyro 'run' 'pyrotech-client.log' @('runClient') 'Sound engine started'
      Save-GameLogs $Pyro 'run' 'pyrotech-client'
      $mods = Select-String -Path (Join-Path $Out 'pyrotech-client-debug.log') -Pattern 'with \{pyrotech\}|with \{athenaeum\}' -ErrorAction SilentlyContinue
      Add-Result 'V8' 'Pyrotech client starts to the title screen with pyrotech + athenaeum' `
        ($(if ($line -and @($mods).Count -ge 2) { 'PASS' } else { 'FAIL' })) "$(if ($line) { 'Sound engine started' } else { 'client did not finish loading' }); mod lines: $(@($mods).Count)"
    }
  }
}

# --------------------------------------------------------------------------- Pyrotech against the published jar
if ($Steps -contains 'maven' -and $Pyro) {
  $rc1 = Invoke-Gradle $Ath 'athenaeum-publish.log' @('publishToMavenLocal')
  $rc2 = Invoke-Gradle $Pyro 'pyrotech-maven-build.log' @('-Dpyrotech.useMavenAthenaeum=true', 'clean', 'build')
  $art = Select-String -Path (Join-Path $Out 'pyrotech-maven-build.log') -Pattern 'Athenaeum source: artifact' -Quiet
  $rc3 = Invoke-Gradle $Pyro 'pyrotech-maven-gametest.log' @('-Dpyrotech.useMavenAthenaeum=true', 'runGameTestServer')
  Save-GameLogs $Pyro 'run' 'pyrotech-maven-gametest'
  $fromJar = Select-String -Path (Join-Path $Out 'pyrotech-maven-gametest-debug.log') -Pattern 'Found valid mod file athenaeum-.*\.jar with \{athenaeum\}' -Quiet -ErrorAction SilentlyContinue
  $fromDirs = Select-String -Path (Join-Path $Out 'pyrotech-maven-gametest-debug.log') -Pattern 'Athenaeum\\build\\(classes|resources)' -Quiet -ErrorAction SilentlyContinue
  $ok = ($rc1 -eq 0 -and $rc2 -eq 0 -and $rc3 -eq 0 -and $art -and $fromJar -and -not $fromDirs)
  Add-Result 'V9' 'Pyrotech builds and runs against the compiled Athenaeum jar (publishToMavenLocal + useMavenAthenaeum)' `
    ($(if ($ok) { 'PASS' } else { 'FAIL' })) "exits $rc1/$rc2/$rc3; artifact mode=$art; loaded from jar=$fromJar; sibling dirs used=$fromDirs"
}

# --------------------------------------------------------------------------- Recipe lifecycle (D-A14)
if ($Steps -contains 'lifecycle') {
  foreach ($s in $Scenarios) {
    $runDir = "run\lifecycle-$s"
    $rc = Invoke-Gradle $Ath "lifecycle-$s-gametest.log" @("-Pathenaeum.lifecycle=$s", 'runGameTestServer')
    Save-GameLogs $Ath $runDir "lifecycle-$s-gametest"
    $r = Get-GameTestResult (Join-Path $Out "lifecycle-$s-gametest-latest.log")
    Add-Result "L-$s-server" "Lifecycle GameTests, scenario '$s' (final-state mirror, explicit overrides, rollback, reload round trip)" `
      ($(if ($r -and $r.Ok -and $rc -eq 0) { 'PASS' } else { 'FAIL' })) "exit $rc; $(if ($r) { $r.Line } else { 'no GameTest summary' })"

    if ($Steps -contains 'client') {
      $report = Join-Path $Ath "$runDir\athenaeum-lifecycle\client-$s.txt"
      $line = Invoke-GradleUntil $Ath $runDir "lifecycle-$s-client.log" @("-Pathenaeum.lifecycle=$s", 'runClient') 'lifecycle/client\] RESULT'
      Save-GameLogs $Ath $runDir "lifecycle-$s-client"
      if (Test-Path $report) { Copy-Item $report (Join-Path $Out "lifecycle-$s-client-report.txt") -Force }
      $pass = (Test-Path $report) -and (Select-String -Path $report -Pattern 'RESULT PASS' -Quiet)
      Add-Result "L-$s-client" "Lifecycle client + JEI visibility + block-entity sync, scenario '$s' (initial, reload with pack, reload without pack, placement state, delta packets, large stack)" `
        ($(if ($pass) { 'PASS' } else { 'FAIL' })) "$(if ($line) { $line.Trim() } else { 'no RESULT line before timeout' })"
    }
  }
}

# --------------------------------------------------------------------------- Pyrotech scripting (A5.4)
# $Sfx: '' (sibling Athenaeum) or '-rc' (the release-candidate jar, A7.3); $script:PyroArgs carries the Gradle switch.
function Invoke-PyrotechLifecycle([string]$Sfx) {
  if (-not $Pyro) { Add-Result "P-lifecycle$Sfx" 'Pyrotech scripting checks' 'SKIPPED' "Pyrotech folder not found at $PyrotechDir" }
  else {
    foreach ($s in $Scenarios) {
      $runDir = "run\lifecycle-$s"
      $rc = Invoke-Gradle $Pyro "pyrotech-lifecycle-$s$Sfx-gametest.log" ($script:PyroArgs + @("-Ppyrotech.lifecycle=$s", 'runGameTestServer'))
      Save-GameLogs $Pyro $runDir "pyrotech-lifecycle-$s$Sfx-gametest"
      $latest = Join-Path $Out "pyrotech-lifecycle-$s$Sfx-gametest-latest.log"
      $r = Get-GameTestResult $latest
      $done = (Test-Path $latest) -and (Select-String -Path $latest -Pattern "\[scripting\] RESULT PASS scenario $s" -Quiet)
      $first = if (Test-Path $latest) { Select-String -Path $latest -Pattern '\[scripting\] (?!ok |RESULT|scenario)' | Select-Object -First 1 } else { $null }
      Add-Result "P-$s$Sfx" "Pyrotech scripting, scenario '$s': full scripts, reduced scripts, none, full again through /reload (inherited and crude-only additions, source removal with descendants, exclusions, replacement by id, overlap by id, rule off, 1.12 removals, stages, biome speeds)" `
        ($(if ($rc -eq 0 -and $r -and $r.Ok -and $done) { 'PASS' } else { 'FAIL' })) "exit $rc; $(if ($r) { $r.Line } else { 'no GameTest summary' }); walkthrough complete=$done$(if ($first) { '; first problem: ' + $first.Line.Trim() })"
    }
  }
}
if ($Steps -contains 'pyrotech-lifecycle') { Invoke-PyrotechLifecycle '' }

# --------------------------------------------------------------------------- Pyrotech module switch (M2.2 closing, D-54)
# Three GameTest server runs on one world: tool module on (writes a chest of tool stacks), off, on again. Each run checks
# the module states, every Pyrotech recipe file against its module conditions, the creative tab and the registry; the
# second and third runs also that the stacks are unchanged. The logs must show no missing mappings or registry errors.
if ($Steps -contains 'pyrotech-modules') {
  if (-not $Pyro) { Add-Result 'M-tool' 'Pyrotech tool module switch' 'SKIPPED' "Pyrotech folder not found at $PyrotechDir" }
  else {
    $runDir = 'run\modules-tool'
    $full = Join-Path $Pyro $runDir
    if (Test-Path $full) { Remove-Item $full -Recurse -Force }
    $logs = @()
    $previousOk = $true
    foreach ($phase in 'on1', 'off', 'on2') {
      if (-not $previousOk) { Add-Result "M-tool-$phase" "Pyrotech tool module switch, phase $phase" 'SKIPPED' 'the previous phase failed'; continue }
      $rc = Invoke-Gradle $Pyro "pyrotech-modules-$phase.log" ($script:PyroArgs + @("-Ppyrotech.modules=$phase", 'runGameTestServer'))
      Save-GameLogs $Pyro $runDir "pyrotech-modules-$phase"
      $latest = Join-Path $Out "pyrotech-modules-$phase-latest.log"
      $logs += "pyrotech-modules-$phase-latest.log"
      $r = Get-GameTestResult $latest
      $enabled = $(if ($phase -eq 'off') { 'false' } else { 'true' })
      $state = (Test-Path $latest) -and (Select-String -Path $latest -Pattern "\[modules\] phase ${phase}: tool enabled=$enabled" -Quiet)
      $recipes = if (Test-Path $latest) { Select-String -Path $latest -Pattern "\[modules\] phase ${phase}: recipes ok" | Select-Object -First 1 } else { $null }
      $stacks = (Test-Path $latest) -and (Select-String -Path $latest -Pattern $(if ($phase -eq 'on1') { '\[modules\] phase on1: wrote' } else { "\[modules\] phase ${phase}: VERIFIED" }) -Quiet)
      $mapping = if (Test-Path $latest) { @(Select-String -Path $latest -Pattern 'Unidentified mapping|[Mm]issing mappings|Missing registry entr|registry.*corrupt') } else { @() }
      $ok = ($rc -eq 0 -and $r -and $r.Ok -and $state -and $recipes -and $stacks -and $mapping.Count -eq 0)
      $what = $(switch ($phase) { 'on1' { 'tool module on (fresh world, stacks written)' } 'off' { 'tool module off after a restart' } 'on2' { 'tool module on again after a restart' } })
      Add-Result "M-tool-$phase" "Pyrotech tool module switch, phase ${phase}: $what; module states, recipes per module condition (core hammers and stone tools kept), creative tab, registry, stored stacks, crafting" `
        ($(if ($ok) { 'PASS' } else { 'FAIL' })) "exit $rc; $(if ($r) { $r.Line } else { 'no GameTest summary' }); state=$state; $(if ($recipes) { $recipes.Line.Trim() -replace '^.*\[modules\]', '[modules]' } else { 'no recipe line' }); stacks=$stacks; missing-mapping/registry error lines=$($mapping.Count)"
      $previousOk = $ok
    }
    Add-RegistryWarnings 'R-modules' $logs
  }
}

# --------------------------------------------------------------------------- Pyrotech world generation (M2.5c, D-67)
# Two dedicated-server runs on fresh fixed-seed worlds, the world_gen module on, then off. WorldGenSmoke (Pyrotech's
# gametest source set) generates and scans a bounded chunk sample, writes pyrotech-worldgen-<phase>.txt, logs
# "[worldgen-smoke] RESULT PASS|FAIL" and stops the server. The logs must not show writes outside the generation region.
if ($Steps -contains 'pyrotech-worldgen') {
  if (-not $Pyro) { Add-Result 'W-worldgen' 'Pyrotech world generation smoke check' 'SKIPPED' "Pyrotech folder not found at $PyrotechDir" }
  elseif (-not (Test-Eula $Pyro)) { Add-Result 'W-worldgen' 'Pyrotech world generation smoke check' 'SKIPPED' 'run\eula.txt is not eula=true' }
  else {
    foreach ($phase in 'on', 'off') {
      $runRel = "run\worldgen-$phase"
      $dir = Join-Path $Pyro $runRel
      if (Test-Path $dir) { Remove-Item $dir -Recurse -Force }
      New-Item -ItemType Directory -Force -Path $dir | Out-Null
      Set-Content -Path (Join-Path $dir 'eula.txt') -Value 'eula=true' -Encoding ASCII
      Set-Content -Path (Join-Path $dir 'server.properties') -Encoding ASCII -Value @(
        'online-mode=false', 'enforce-secure-profile=false', 'server-port=25599', 'level-name=world', 'level-seed=20261209',
        'generate-structures=true', 'max-tick-time=-1', 'view-distance=4', 'simulation-distance=4', 'spawn-protection=0')
      $line = Invoke-GradleUntil $Pyro $runRel "pyrotech-worldgen-$phase.log" ($script:PyroArgs + @("-Ppyrotech.worldgen=$phase", 'runServer')) '\[worldgen-smoke\] RESULT'
      Save-GameLogs $Pyro $runRel "pyrotech-worldgen-$phase"
      $report = Join-Path $dir "pyrotech-worldgen-$phase.txt"
      if (Test-Path $report) { Copy-Item $report (Join-Path $Out "pyrotech-worldgen-$phase.txt") -Force }
      $latest = Join-Path $Out "pyrotech-worldgen-$phase-latest.log"
      $far = if (Test-Path $latest) { @(Select-String -Path $latest -Pattern 'far chunk|Detected setBlock|cascad' -ErrorAction SilentlyContinue) } else { @() }
      $errors = if (Test-Path $latest) { @(Select-String -Path $latest -CaseSensitive -Pattern 'Exception|ERROR' -ErrorAction SilentlyContinue | Where-Object { $_.Line -match 'pyrotech|kuroneko87|worldgen' }) } else { @() }
      $pass = $line -and ($line -match 'RESULT PASS')
      $ok = $pass -and $far.Count -eq 0 -and $errors.Count -eq 0
      $what = $(if ($phase -eq 'on') { 'module on: the eight 1.12 generators and the D-63 rocks generate in their dimensions, heights within the configured ranges, no unsupported or lit-generated placements' } else { 'module off: no Pyrotech block generated, vanilla ores still present' })
      Add-Result "W-worldgen-$phase" "Pyrotech world generation smoke check (fixed seed 20261209, bounded chunk sample), $what; no writes outside the generation region; report pyrotech-worldgen-$phase.txt" `
        ($(if ($ok) { 'PASS' } else { 'FAIL' })) "$(if ($line) { ($line -replace '^.*\[worldgen-smoke\] ', '').Trim() } else { 'no RESULT line before timeout' }); far-chunk write lines $($far.Count); Pyrotech error lines $($errors.Count)$(if ($errors.Count) { ' (first: ' + $errors[0].Line.Trim() + ')' })"
    }
  }
}

# --------------------------------------------------------------------------- Pyrotech JEI (A5.5)
function Invoke-PyrotechJei([string]$Sfx) {
  if (-not $Pyro) { Add-Result "J-jei$Sfx" 'Pyrotech JEI client checks' 'SKIPPED' "Pyrotech folder not found at $PyrotechDir" }
  else {
    # PNGs never travel through the cloud transfer (Pyrotech KI-16): restore the JEI background from the pinned archive.
    $restoreLog = Join-Path $Out "pyrotech-restore-textures$Sfx.log"
    & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $Pyro 'tools\restore-upstream-textures.ps1') *> $restoreLog
    $restoreRc = $LASTEXITCODE
    $restoreLast = (Get-Content $restoreLog -ErrorAction SilentlyContinue | Select-Object -Last 1)
    Add-Result "J-textures$Sfx" 'Upstream textures restored byte-for-byte from the pinned archive (incl. the JEI background textures/gui/jei9.png)' `
      ($(if ($restoreRc -eq 0) { 'PASS' } else { 'FAIL' })) "exit $restoreRc; $restoreLast"

    foreach ($s in $Scenarios) {
      $runDir = "run\lifecycle-$s"
      $report = Join-Path $Pyro "$runDir\pyrotech-jei\client-$s.txt"
      $shotDir = Join-Path $Pyro "$runDir\screenshots"
      if (Test-Path $report) { Remove-Item $report -Force }
      if (Test-Path $shotDir) { Get-ChildItem $shotDir -Filter 'a5_jei_*.png' | Remove-Item -Force }
      $line = Invoke-GradleUntil $Pyro $runDir "pyrotech-jei-$s$Sfx-client.log" ($script:PyroArgs + @("-Ppyrotech.lifecycle=$s", '-Ppyrotech.jei=true', 'runClient')) 'jei/client\] RESULT'
      Save-GameLogs $Pyro $runDir "pyrotech-jei-$s$Sfx-client"
      if (Test-Path $report) { Copy-Item $report (Join-Path $Out "pyrotech-jei-$s$Sfx-client-report.txt") -Force }
      $shotOut = Join-Path $Out "screenshots\pyrotech-jei-$s$Sfx"
      New-Item -ItemType Directory -Force -Path $shotOut | Out-Null
      $shots = @()
      if (Test-Path $shotDir) { $shots = @(Get-ChildItem $shotDir -Filter 'a5_jei_*.png'); $shots | Copy-Item -Destination $shotOut -Force }
      $pass = (Test-Path $report) -and (Select-String -Path $report -Pattern 'RESULT PASS' -Quiet)
      $phases = if (Test-Path $report) { @(Select-String -Path $report -Pattern '^PASS ').Count } else { 0 }
      $firstFail = if (Test-Path $report) { Select-String -Path $report -Pattern '^FAIL ' | Select-Object -First 1 } else { $null }
      $clientLog = Join-Path $Out "pyrotech-jei-$s$Sfx-client-latest.log"
      $errors = @(Select-String -Path $clientLog -Pattern 'integration\.jei|DryingRackCategory|PyrotechJeiPlugin' -ErrorAction SilentlyContinue |
          Where-Object { $_.Line -match 'ERROR|Exception' })
      $ok = $pass -and $shots.Count -eq 4 -and $errors.Count -eq 0
      Add-Result "J-$s$Sfx" "Pyrotech JEI client, scenario '$s': both categories show exactly the expected recipes (ids, order, inputs, outputs, durations with config modifiers, sources, tooltips, catalysts) through config change, scripts, test datapack, module off/on and reloads; screenshots (review them)" `
        ($(if ($ok) { 'PASS' } else { 'FAIL' })) ("$(if ($line) { $line.Trim() } else { 'no RESULT line before timeout' }); phases passed $phases; screenshots $($shots.Count)/4 in screenshots\pyrotech-jei-$s$Sfx\; Pyrotech JEI error lines $($errors.Count)" +
          $(if ($firstFail) { '; first failure: ' + $firstFail.Line.Trim() } else { '' }))
    }
  }
}
if ($Steps -contains 'pyrotech-jei') { Invoke-PyrotechJei '' }

# A6.3 (D-A54; Pyrotech KI-18 item 8): Pyrotech's scripted ladder check, a scripted client against a dedicated server.
function Invoke-PyrotechScripted([string]$Sfx) {
  if (-not $Pyro) { Add-Result "P-ladder$Sfx" 'Pyrotech scripted ladder climb' 'SKIPPED' "Pyrotech folder not found at $PyrotechDir" }
  elseif (-not (Test-Eula $Pyro)) { Add-Result "P-ladder$Sfx" 'Pyrotech scripted ladder climb' 'SKIPPED' 'run\eula.txt is not eula=true' }
  else {
    $srvRel = 'run\scripted-server'
    $cliRel = 'run\scripted-client'
    $srv = Join-Path $Pyro $srvRel
    New-Item -ItemType Directory -Force -Path $srv | Out-Null
    $world = Join-Path $srv 'scripted-world'
    if (Test-Path $world) { Remove-Item -Recurse -Force $world }
    Set-Content -Path (Join-Path $srv 'eula.txt') -Value 'eula=true' -Encoding ASCII
    Set-Content -Path (Join-Path $srv 'server.properties') -Encoding ASCII -Value @(
      'online-mode=false', 'enforce-secure-profile=false', 'server-port=25598', 'level-name=scripted-world',
      'level-type=minecraft\:flat', 'spawn-protection=0', 'gamemode=survival', 'difficulty=peaceful',
      'spawn-monsters=false', 'max-tick-time=-1', 'view-distance=4', 'simulation-distance=4')
    # bring the client's project cache up to date before any game runs (see Invoke-ScriptedPair)
    $prc = Invoke-Gradle $Pyro "pyrotech-scripted$Sfx-prime-client.log" ($script:PyroArgs + @('--project-cache-dir', '.gradle-scripted', '-Ppyrotech.scripted=client', 'gametestClasses', 'prepareRunClient'))
    if ($prc -ne 0) { Write-Host "  priming the client build cache failed (exit $prc); the launch will compile itself" -ForegroundColor Yellow }
    $srvLog = Join-Path $srv 'logs\latest.log'
    if (Test-Path $srvLog) { Remove-Item $srvLog -Force -ErrorAction SilentlyContinue }
    $ladderStart = Get-Date
    Write-Host "> $Pyro> gradlew $($script:PyroArgs -join ' ') -Ppyrotech.scripted=server runServer  (background)" -ForegroundColor Cyan
    $sp = Start-Process -FilePath cmd.exe -WorkingDirectory $Pyro -PassThru -WindowStyle Minimized `
        -ArgumentList "/c gradlew.bat --no-daemon --console=plain $($script:PyroArgs -join ' ') -Ppyrotech.scripted=server runServer > `"$(Join-Path $Out "pyrotech-scripted$Sfx-server.log")`" 2>&1"
    $deadline = (Get-Date).AddSeconds($StartupTimeoutSec)
    $ready = $null
    while ((Get-Date) -lt $deadline -and -not $sp.HasExited -and -not $ready) {
      Start-Sleep -Seconds 3
      if (Test-Path $srvLog) { $ready = Select-String -Path $srvLog -Pattern 'Done \(\d' -ErrorAction SilentlyContinue | Select-Object -First 1 }
    }
    $clientLine = $null
    if ($ready) {
      $clientLine = Invoke-GradleUntil $Pyro $cliRel "pyrotech-scripted$Sfx-client.log" `
          ($script:PyroArgs + @('--project-cache-dir', '.gradle-scripted', '-Ppyrotech.scripted=client', 'runClient')) '\[pyrotech-scripted/client\] RESULT'
    }
    if (-not $sp.HasExited) { & taskkill.exe /PID $sp.Id /T /F | Out-Null; Start-Sleep -Seconds 3 }
    Save-GameLogs $Pyro $srvRel "pyrotech-scripted$Sfx-server"
    Save-GameLogs $Pyro $cliRel "pyrotech-scripted$Sfx-client"
    $check = (Get-RunLogLines $Pyro $srvRel $ladderStart) | Select-String -Pattern '\[pyrotech-scripted/server\] CHECK ladder (PASS|FAIL).*$' -ErrorAction SilentlyContinue | Select-Object -Last 1
    $ok = $ready -and $clientLine -and ($clientLine -match 'RESULT PASS') -and $check -and $check.Matches[0].Groups[1].Value -eq 'PASS'
    $evidence = if (-not $ready) { 'dedicated server did not reach Done (see pyrotech-scripted$Sfx-server.log)' } else {
      "client: $(if ($clientLine) { ($clientLine -replace '^.*\[pyrotech-scripted/client\] ', '').Trim() } else { 'no RESULT line before timeout' }); server: $(if ($check) { ($check.Line -replace '^.*\[pyrotech-scripted/server\] ', '').Trim() } else { 'no CHECK line' })" }
    Add-Result "P-ladder$Sfx" 'Pyrotech drying-rack ladder with a scripted client on a dedicated server (KI-18 item 8): walking into a column of 4 racks climbs, sneaking holds, the descent is limited to the climb speed, the server accepts the height and no fall damage is taken' `
      ($(if ($ok) { 'PASS' } else { 'FAIL' })) $evidence
  }
}
if ($Steps -contains 'pyrotech-scripted') { Invoke-PyrotechScripted '' }

# --------------------------------------------------------------------------- A7.3: Pyrotech against the release candidate
# The release-candidate jar (reobfuscated, published to mavenLocal) instead of the sibling project, for every Pyrotech
# check: build, GameTests and restart, scripting walkthroughs, JEI clients, the scripted ladder pair (A7_PLAN R3.1).
function Get-AthenaeumVersion { (Get-Content (Join-Path $Ath 'gradle.properties') | Select-String '^mod_version=(.+)$').Matches[0].Groups[1].Value.Trim() }
if ($Steps -contains 'rc') {
  if (-not $Pyro) { Add-Result 'RC-pyrotech' 'Pyrotech against the release candidate' 'SKIPPED' "Pyrotech folder not found at $PyrotechDir" }
  else {
    $ver = Get-AthenaeumVersion
    $rc1 = Invoke-Gradle $Ath 'rc-athenaeum-publish.log' @('clean', 'publishToMavenLocal')
    $m2Jar = Join-Path $env:USERPROFILE ".m2\repository\com\kuroneko87\athenaeum\$ver\athenaeum-$ver.jar"
    $libJar = Join-Path $Ath "build\libs\athenaeum-$ver.jar"
    $same = (Test-Path $m2Jar) -and (Test-Path $libJar) -and ((Get-FileHash $m2Jar).Hash -eq (Get-FileHash $libJar).Hash)
    $rc2 = Invoke-Gradle $Pyro 'rc-pyrotech-build.log' @('-Dpyrotech.useMavenAthenaeum=true', 'clean', 'build')
    $art = Select-String -Path (Join-Path $Out 'rc-pyrotech-build.log') -Pattern 'Athenaeum source: artifact' -Quiet
    $rc3 = Invoke-Gradle $Pyro 'rc-pyrotech-gametest.log' @('-Dpyrotech.useMavenAthenaeum=true', 'runGameTestServer')
    Save-GameLogs $Pyro 'run' 'rc-pyrotech-gametest'
    $r = Get-GameTestResult (Join-Path $Out 'rc-pyrotech-gametest-latest.log')
    $debug = Join-Path $Out 'rc-pyrotech-gametest-debug.log'
    # fg.deobf loads the release candidate as its deobfuscated copy athenaeum-<ver>_mapped_official_1.20.1.jar
    # (run 20261206-144511: the exact-name pattern missed it; test defect)
    $fromJar = Select-String -Path $debug -Pattern ("Found valid mod file athenaeum-" + [regex]::Escape($ver) + "(_mapped_\S+)?\.jar with \{athenaeum\}") -Quiet -ErrorAction SilentlyContinue
    $fromDirs = Select-String -Path $debug -Pattern 'Athenaeum\\build\\(classes|resources)' -Quiet -ErrorAction SilentlyContinue
    $rc4 = Invoke-Gradle $Pyro 'rc-pyrotech-gametest-restart.log' @('-Dpyrotech.useMavenAthenaeum=true', 'runGameTestServer')
    Save-GameLogs $Pyro 'run' 'rc-pyrotech-gametest-restart'
    $restart = Select-String -Path (Join-Path $Out 'rc-pyrotech-gametest-restart-latest.log') -Pattern '\[restart\] VERIFIED' -Quiet -ErrorAction SilentlyContinue
    $ok = $rc1 -eq 0 -and $same -and $rc2 -eq 0 -and $art -and $rc3 -eq 0 -and $r -and $r.Ok -and $fromJar -and -not $fromDirs -and $rc4 -eq 0 -and $restart
    Add-Result 'RC-pyrotech' "Pyrotech built and tested against the release candidate athenaeum-$ver.jar (mavenLocal, reobfuscated; GameTests + restart; no sibling classes)" `
      ($(if ($ok) { 'PASS' } else { 'FAIL' })) "exits $rc1/$rc2/$rc3/$rc4; published jar = build jar: $same; artifact mode=$art; loaded from the jar=$fromJar; sibling dirs used=$fromDirs; $(if ($r) { $r.Line } else { 'no GameTest summary' }); restart verified=$restart"
    $script:PyroArgs = @('-Dpyrotech.useMavenAthenaeum=true')
    try {
      Invoke-PyrotechLifecycle '-rc'
      Invoke-PyrotechJei '-rc'
      Invoke-PyrotechScripted '-rc'
    } finally { $script:PyroArgs = @() }
  }
}

# --------------------------------------------------------------------------- A7.3: clean production servers
# The official Forge 1.20.1-47.3.0 installer builds a production server (SRG names, no dev runtime); only release jars go
# into mods\: Athenaeum alone; with Pyrotech (built against the release candidate); with Pyrotech and the optional
# integrations (CraftTweaker, KubeJS + Rhino + Architectury, GameStages + Bookshelf, JEI) as their published jars from
# the Gradle cache. The server starts, reaches Done, runs the queued `stop`, and its log is checked (A7_PLAN R3.3).
function Find-CachedJar([string]$Group, [string]$Artifact, [string]$Version) {
  $gradleHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $env:USERPROFILE '.gradle' }
  $root = Join-Path $gradleHome "caches\modules-2\files-2.1\$Group\$Artifact\$Version"
  if (-not (Test-Path $root)) { return $null }
  Get-ChildItem $root -Recurse -Filter '*.jar' | Where-Object { $_.Name -notmatch '-(sources|javadoc|api)\.jar$' } | Select-Object -First 1
}
if ($Steps -contains 'clean-server') {
  $csRoot = Join-Path $Ath 'run\clean-server'
  if (-not (Test-Eula $Ath)) { Add-Result 'CS-install' 'Clean Forge installation' 'SKIPPED' 'run\eula.txt is not eula=true (pass -AcceptEula)' }
  else {
    $ver = Get-AthenaeumVersion
    New-Item -ItemType Directory -Force -Path $csRoot | Out-Null
    # release artifacts with fresh checksums, then Pyrotech built against them
    $rcA = Invoke-Gradle $Ath 'clean-server-release.log' @('releaseArtifacts', 'publishToMavenLocal')
    $relDir = Join-Path $Ath 'build\release'
    if (Test-Path $relDir) { Copy-Item $relDir (Join-Path $Out 'release-candidate') -Recurse -Force }
    $athJar = Join-Path $relDir "athenaeum-$ver.jar"
    $rcP = Invoke-Gradle $Pyro 'clean-server-pyrotech-build.log' @('-Dpyrotech.useMavenAthenaeum=true', 'clean', 'build')
    $pyroJar = Get-ChildItem (Join-Path $Pyro 'build\libs') -Filter 'pyrotech-*.jar' -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch '-(sources|javadoc)\.jar$' } | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    # Forge installer (cached), production server installed once
    $installer = Join-Path $csRoot 'forge-1.20.1-47.3.0-installer.jar'
    $base = Join-Path $csRoot 'base'
    $installOk = $true
    try {
      if (-not (Test-Path $installer)) {
        Invoke-WebRequest -UseBasicParsing -Uri 'https://maven.minecraftforge.net/net/minecraftforge/forge/1.20.1-47.3.0/forge-1.20.1-47.3.0-installer.jar' -OutFile $installer
      }
      if (-not (Test-Path (Join-Path $base 'libraries\net\minecraftforge\forge\1.20.1-47.3.0\win_args.txt'))) {
        New-Item -ItemType Directory -Force -Path $base | Out-Null
        $installLog = Join-Path $Out 'clean-server-install.log'
        # the installer writes <installer>.log into its working directory: run it inside run\clean-server (git-ignored),
        # never the repository root (A7.6 audit finding F9)
        & cmd.exe /c "cd /d `"$csRoot`" && `"$env:JAVA_HOME\bin\java.exe`" -jar `"$installer`" --installServer `"$base`" > `"$installLog`" 2>&1"
        $installOk = $LASTEXITCODE -eq 0
      }
    } catch { $installOk = $false; Write-Host "  Forge installer: $($_.Exception.Message)" -ForegroundColor Yellow }
    $installOk = $installOk -and (Test-Path (Join-Path $base 'libraries\net\minecraftforge\forge\1.20.1-47.3.0\win_args.txt'))
    Add-Result 'CS-install' 'Release candidate artifacts (fresh checksums) and a clean Forge 1.20.1-47.3.0 server from the official installer' `
      ($(if ($rcA -eq 0 -and $rcP -eq 0 -and $installOk -and (Test-Path $athJar) -and $pyroJar) { 'PASS' } else { 'FAIL' })) `
      ("release exit $rcA; Pyrotech build exit $rcP; installer ok=$installOk; $(if (Test-Path (Join-Path $relDir 'SHA256SUMS')) { 'SHA-256: ' + ((Get-Content (Join-Path $relDir 'SHA256SUMS')) -join ' ; ') } else { 'no SHA256SUMS' }); Pyrotech jar: $(if ($pyroJar) { $pyroJar.Name } else { 'missing' })")
    if ($installOk -and (Test-Path $athJar) -and $pyroJar) {
      $optional = @(
        @('curse.maven', 'crafttweaker-239197', '6914010'), @('curse.maven', 'kubejs-238086', '5853326'),
        @('maven.modrinth', 'sk9knFPE', 'uNALdylI'), @('dev.architectury', 'architectury-forge', '9.2.14'),
        @('maven.modrinth', 'game-stages', 'El97XbC9'), @('maven.modrinth', 'bookshelf-lib', 'tNwsir0K'),
        @('mezz.jei', 'jei-1.20.1-forge', '15.20.0.130'))
      $optJars = @($optional | ForEach-Object { Find-CachedJar $_[0] $_[1] $_[2] } | Where-Object { $_ })
      if ($optJars.Count -lt $optional.Count -and $Pyro) {
        # A fresh machine has none of them cached (run 20261225-121117: 1/7): let Gradle download them by resolving
        # Pyrotech's runtime classpath with every optional mod, as V7A runs it (no game starts).
        $null = Invoke-Gradle $Pyro 'clean-server-optional-resolve.log' @('-Ppyrotech.lifecycle=both', '-Ppyrotech.gamestages=true',
          '-Ppyrotech.jei=true', 'dependencies', '--configuration', 'runtimeClasspath')
        $optJars = @($optional | ForEach-Object { Find-CachedJar $_[0] $_[1] $_[2] } | Where-Object { $_ })
      }
      $sets = [ordered]@{
        'athenaeum' = @(Get-Item $athJar)
        'pyrotech'  = @((Get-Item $athJar), $pyroJar)
        'optional'  = @((Get-Item $athJar), $pyroJar) + $optJars
      }
      foreach ($name in $sets.Keys) {
        $dir = Join-Path $csRoot $name
        if (Test-Path $dir) { Remove-Item -Recurse -Force $dir }
        Copy-Item $base $dir -Recurse
        $mods = Join-Path $dir 'mods'
        New-Item -ItemType Directory -Force -Path $mods | Out-Null
        $sets[$name] | ForEach-Object { Copy-Item $_.FullName $mods }
        Set-Content -Path (Join-Path $dir 'eula.txt') -Value 'eula=true' -Encoding ASCII
        Set-Content -Path (Join-Path $dir 'server.properties') -Encoding ASCII -Value @(
          'online-mode=false', 'server-port=25594', 'level-name=world', 'level-type=minecraft\:flat', 'view-distance=4', 'simulation-distance=4')
        $stdin = Join-Path $dir 'stop.txt'
        Set-Content -Path $stdin -Value 'stop' -Encoding ASCII
        Write-Host "> clean server '$name': $(($sets[$name] | ForEach-Object Name) -join ', ')" -ForegroundColor Cyan
        $proc = Start-Process -FilePath (Join-Path $env:JAVA_HOME 'bin\java.exe') -WorkingDirectory $dir -PassThru -WindowStyle Minimized `
            -ArgumentList '@user_jvm_args.txt', '@libraries/net/minecraftforge/forge/1.20.1-47.3.0/win_args.txt', 'nogui' `
            -RedirectStandardInput $stdin -RedirectStandardOutput (Join-Path $Out "clean-server-$name-console.log") -RedirectStandardError (Join-Path $Out "clean-server-$name-stderr.log")
        $null = $proc.Handle   # keeps the handle so ExitCode is available after the process ends
        if (-not $proc.WaitForExit($StartupTimeoutSec * 1000)) { & taskkill.exe /PID $proc.Id /T /F | Out-Null }
        Save-GameLogs $csRoot $name "clean-server-$name"
        $latest = Join-Path $Out "clean-server-$name-latest.log"
        $debug = Join-Path $Out "clean-server-$name-debug.log"
        $text = if (Test-Path $latest) { Get-Content $latest } else { @() }
        $done = $text | Select-String -Pattern 'Done \(\d' | Select-Object -First 1
        $athInit = $text | Select-String -SimpleMatch 'Athenaeum Unofficial initialized' -Quiet
        $scroll = $text | Select-String -Pattern 'Scroll protection: ' | Select-Object -First 1
        $post = $text | Select-String -Pattern 'Recipe post-processing: (\d+) processor\(s\) \((\d+) failed\), (\d+) added' | Select-Object -Last 1
        $pyroInit = $text | Select-String -Pattern 'Pyrotech \(Unofficial Port\) constructed with \d+ modules' | Select-Object -First 1
        $gs = $text | Select-String -SimpleMatch "[athenaeum] Integration 'gamestages' loaded" -Quiet
        $ourErrors = @($text | Select-String -Pattern '(?i)(athenaeum|pyrotech|kuroneko87)' | Where-Object { $_.Line -match '/ERROR\]|Exception|NoSuchMethod|NoClassDefFound|ClassNotFound|Mixin apply failed' } |
            Where-Object { $_.Line -notmatch 'malformed|intentional' })
        $loadFail = $text | Select-String -Pattern 'Mod loading has failed|Missing or unsupported mandatory dependencies|Failed to create mod instance' -Quiet
        $found = if (Test-Path $debug) { @(Select-String -Path $debug -Pattern 'Found valid mod file (\S+) with \{([^}]*)\}' | ForEach-Object { $_.Matches[0].Groups[2].Value }) } else { @() }
        $expectIds = switch ($name) { 'athenaeum' { @('athenaeum') } 'pyrotech' { @('athenaeum', 'pyrotech') } default { @('athenaeum', 'pyrotech', 'crafttweaker', 'kubejs', 'gamestages', 'jei') } }
        $missingIds = @($expectIds | Where-Object { $found -notcontains $_ })
        $ok = $done -and $athInit -and $scroll -and -not $loadFail -and $ourErrors.Count -eq 0 -and $missingIds.Count -eq 0
        # Athenaeum alone has no post-processor to run; with Pyrotech the crude -> drying rack inheritance must add recipes
        if ($name -ne 'athenaeum') { $ok = $ok -and $pyroInit -and $post -and $post.Matches[0].Groups[2].Value -eq '0' -and [int]$post.Matches[0].Groups[3].Value -gt 0 }
        if ($name -eq 'optional') { $ok = $ok -and $gs -and $optJars.Count -eq $optional.Count }
        Add-Result "CS-$name" "Clean production server, mods: $name (release jars only; reaches Done, our mods load, with Pyrotech the recipe inheritance adds recipes, no errors from our mods, stops cleanly)" `
          ($(if ($ok) { 'PASS' } else { 'FAIL' })) ("$(if ($done) { ($done.Line -replace '^.*\]: ', '').Trim() } else { 'no Done line' }); mods: $($found -join ', ')$(if ($missingIds.Count) { '; MISSING: ' + ($missingIds -join ', ') }); " +
            "Athenaeum init=$athInit; $(if ($scroll) { ($scroll.Line -replace '^.*\]: ', '').Trim() } else { 'no scroll-protection line' }); $(if ($post) { ($post.Line -replace '^.*\]: ', '').Trim() } else { 'no post-processing line' }); " +
            "$(if ($pyroInit) { 'Pyrotech init' } else { 'no Pyrotech init' }); gamestages integration=$gs; optional jars found $($optJars.Count)/$($optional.Count); error lines from our mods: $($ourErrors.Count)$(if ($ourErrors.Count) { ' (first: ' + $ourErrors[0].Line.Trim() + ')' }); load failure=$loadFail; exit $($proc.ExitCode)")
      }
    }
  }
}

# --------------------------------------------------------------------------- A7.6: final release artifacts
# After the version change (no -rc, no -SNAPSHOT): builds the release bundle and compares it with the validated release
# candidate (-CandidateDir). Every entry must be identical, or identical once the candidate version string is replaced by
# the final one (mods.toml, manifest, POM, javadoc titles); anything else is reported. Checks Pyrotech's declaration and
# the jar it built (run `clean-server` in the same call for the production smoke test).
if ($Steps -contains 'final') {
  Add-Type -AssemblyName System.IO.Compression.FileSystem
  $ver = Get-AthenaeumVersion
  $pyroProps = if ($Pyro) { Get-Content (Join-Path $Pyro 'gradle.properties') } else { @() }
  $pyroVer = ($pyroProps | Select-String '^athenaeum_version=(.+)$' | Select-Object -First 1)
  $pyroRange = ($pyroProps | Select-String '^athenaeum_version_range=(.+)$' | Select-Object -First 1)
  $pyroVer = if ($pyroVer) { $pyroVer.Matches[0].Groups[1].Value.Trim() } else { '' }
  $pyroRange = if ($pyroRange) { $pyroRange.Matches[0].Groups[1].Value.Trim() } else { '' }
  $stable = $ver -match '^1\.20\.1-\d+\.\d+\.\d+$'
  # the release itself as the lower bound, below the next major version (1.0.0: [1.20.1-1.0.0,1.20.1-2.0.0); D-A67)
  $nextMajor = if ($ver -match '^1\.20\.1-(\d+)\.') { [int]$Matches[1] + 1 } else { 2 }
  $expectedRange = "[$ver,1.20.1-$nextMajor.0.0)"
  Add-Result 'F-version' "Final version $ver (no pre-release suffix); Pyrotech declares athenaeum_version=$ver and $expectedRange" `
    ($(if ($stable -and $pyroVer -eq $ver -and $pyroRange -eq $expectedRange) { 'PASS' } else { 'FAIL' })) "mod_version=$ver; Pyrotech athenaeum_version=$pyroVer; range=$pyroRange"

  $rcF = Invoke-Gradle $Ath 'final-release.log' @('clean', 'releaseArtifacts')
  $finalDir = Join-Path $Out 'release-final'
  if (Test-Path (Join-Path $Ath 'build\release')) { Copy-Item (Join-Path $Ath 'build\release') $finalDir -Recurse -Force }
  if (-not $CandidateDir -or -not (Test-Path $CandidateDir)) {
    Add-Result 'F-diff' 'Final artifacts differ from the validated release candidate only by the version' 'FAIL' "candidate folder not found: '$CandidateDir' (pass -CandidateDir)"
  } elseif ($rcF -ne 0 -or -not (Test-Path $finalDir)) {
    Add-Result 'F-diff' 'Final artifacts differ from the validated release candidate only by the version' 'FAIL' "releaseArtifacts exit $rcF; see final-release.log"
  } else {
    $candJar = Get-ChildItem $CandidateDir -Filter 'athenaeum-*.jar' | Where-Object { $_.Name -notmatch '-(sources|javadoc)\.jar$' } | Select-Object -First 1
    $candVer = $candJar.BaseName -replace '^athenaeum-', ''
    $utf8 = New-Object System.Text.UTF8Encoding($false)
    $read = {
      param($path)
      $map = @{}
      $zip = [System.IO.Compression.ZipFile]::OpenRead($path)
      try {
        foreach ($e in $zip.Entries) {
          $st = $e.Open(); $ms = New-Object System.IO.MemoryStream; $st.CopyTo($ms); $st.Close(); $map[$e.FullName] = $ms.ToArray()
        }
      } finally { $zip.Dispose() }
      $map
    }
    $same = 0; $versionOnly = @(); $problems = @()
    foreach ($cf in Get-ChildItem $CandidateDir -File | Where-Object { $_.Name -notlike 'SHA*SUMS' }) {
      $fname = $cf.Name.Replace($candVer, $ver)
      $ff = Join-Path $finalDir $fname
      if (-not (Test-Path $ff)) { $problems += "missing in final: $fname"; continue }
      if ($cf.Extension -ne '.jar') {
        $a = [IO.File]::ReadAllText($cf.FullName).Replace($candVer, $ver); $b = [IO.File]::ReadAllText($ff)
        if ($a -ceq $b) { $versionOnly += $fname } else { $problems += "$fname differs beyond the version" }
        continue
      }
      $ca = & $read $cf.FullName; $fa = & $read $ff
      $names = @($ca.Keys | ForEach-Object { $_.Replace($candVer, $ver) })
      foreach ($n in @($fa.Keys | Where-Object { $names -notcontains $_ })) { $problems += "${fname}: new entry $n" }
      foreach ($k in $ca.Keys) {
        $n = $k.Replace($candVer, $ver)
        if (-not $fa.ContainsKey($n)) { $problems += "${fname}: entry removed $k"; continue }
        $x = $ca[$k]; $y = $fa[$n]
        if ([Convert]::ToBase64String($x) -ceq [Convert]::ToBase64String($y)) { $same++; continue }
        $tx = $utf8.GetString($x).Replace($candVer, $ver); $ty = $utf8.GetString($y)
        if ($k -notmatch '\.class$' -and $tx -ceq $ty) { $versionOnly += "${fname}!$n" } else { $problems += "${fname}: $n differs beyond the version" }
      }
    }
    Copy-Item $CandidateDir (Join-Path $Out 'release-candidate-compared') -Recurse -Force
    ($versionOnly + @('--- problems ---') + $problems) | Set-Content (Join-Path $Out 'final-diff.txt')
    Add-Result 'F-diff' "Final artifacts ($ver) differ from the validated release candidate ($candVer) only by the version string (A7.6)" `
      ($(if ($problems.Count -eq 0 -and ($versionOnly.Count -gt 0 -or $candVer -eq $ver)) { 'PASS' } else { 'FAIL' })) `
      ("identical entries: $same; version-only differences: $($versionOnly.Count) ($(($versionOnly | Select-Object -First 8) -join ', ')); other differences: $($problems.Count)$(if ($problems.Count) { ' (' + (($problems | Select-Object -First 5) -join '; ') + ')' }); full list: final-diff.txt; " +
       "SHA-256: $(if (Test-Path (Join-Path $finalDir 'SHA256SUMS')) { (Get-Content (Join-Path $finalDir 'SHA256SUMS')) -join ' ; ' } else { 'missing' })")
  }
  # Pyrotech's built jar declares the stable range (the jar from clean-server, or a fresh build against mavenLocal)
  if ($Pyro) {
    $pj = Get-ChildItem (Join-Path $Pyro 'build\libs') -Filter 'pyrotech-*.jar' -ErrorAction SilentlyContinue | Where-Object { $_.Name -notmatch '-(sources|javadoc)\.jar$' } | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    $toml = ''
    if ($pj) {
      $zip = [System.IO.Compression.ZipFile]::OpenRead($pj.FullName)
      try { $e = $zip.GetEntry('META-INF/mods.toml'); if ($e) { $r = New-Object IO.StreamReader($e.Open()); $toml = $r.ReadToEnd(); $r.Close() } } finally { $zip.Dispose() }
    }
    $declares = $toml -match [regex]::Escape("versionRange=`"$expectedRange`"")
    Add-Result 'F-pyrotech' "Pyrotech's built jar requires Athenaeum $expectedRange" ($(if ($declares) { 'PASS' } else { 'FAIL' })) "jar: $(if ($pj) { $pj.Name } else { 'none (run clean-server in the same call)' }); declared: $declares"
  }
}

# A6.4 (D-A51): performance measurement. A dedicated perf server with one client: tick time without and with 500 synced
# block entities (idle, changing), delta traffic (sent and received), initial-sync payload, reload / inheritance time and
# RecipeLookup over a generated 10,000-recipe datapack. The first complete run on this machine becomes the baseline
# (verification\perf-baseline.txt); later runs raise an ALARM for a metric above +50 % of it (and above a small absolute
# floor, so noise on tiny values does not alarm). An alarm is a signal to investigate, not a failure (D-A51).
if ($Steps -contains 'perf') {
  if (-not (Test-Eula $Ath)) { Add-Result 'P-perf' 'Performance measurement' 'SKIPPED' 'run\eula.txt is not eula=true' }
  else {
    $srvRel = 'run\perf-server'
    $cliRel = 'run\perf-client'
    $srv = Join-Path $Ath $srvRel
    New-Item -ItemType Directory -Force -Path $srv | Out-Null
    foreach ($d in 'perf-world', 'athenaeum-perf') { $p = Join-Path $srv $d; if (Test-Path $p) { Remove-Item -Recurse -Force $p } }
    Set-Content -Path (Join-Path $srv 'eula.txt') -Value 'eula=true' -Encoding ASCII
    Set-Content -Path (Join-Path $srv 'server.properties') -Encoding ASCII -Value @(
      'online-mode=false', 'enforce-secure-profile=false', 'server-port=25596', 'level-name=perf-world',
      'level-type=minecraft\:flat', 'spawn-protection=0', 'gamemode=creative', 'difficulty=peaceful',
      'spawn-monsters=false', 'spawn-animals=false', 'max-tick-time=-1', 'view-distance=6', 'simulation-distance=6')
    $prc = Invoke-Gradle $Ath 'athenaeum-perf-prime-client.log' @('--project-cache-dir', '.gradle-perf', '-Pathenaeum.perf=client', 'testmodClasses', 'prepareRunClient')
    if ($prc -ne 0) { Write-Host "  priming the perf client build cache failed (exit $prc)" -ForegroundColor Yellow }
    $srvLog = Join-Path $srv 'logs\latest.log'
    $cliLog = Join-Path $Ath "$cliRel\logs\latest.log"
    foreach ($l in $srvLog, $cliLog) { if (Test-Path $l) { Remove-Item $l -Force -ErrorAction SilentlyContinue } }
    Write-Host "> $Ath> gradlew -Pathenaeum.perf=server runServer  (background)" -ForegroundColor Cyan
    $sp = Start-Process -FilePath cmd.exe -WorkingDirectory $Ath -PassThru -WindowStyle Minimized `
        -ArgumentList "/c gradlew.bat --no-daemon --console=plain -Pathenaeum.perf=server runServer > `"$(Join-Path $Out 'athenaeum-perf-server.log')`" 2>&1"
    $deadline = (Get-Date).AddSeconds($StartupTimeoutSec)
    $ready = $null
    while ((Get-Date) -lt $deadline -and -not $sp.HasExited -and -not $ready) {
      Start-Sleep -Seconds 3
      # not "Done": the server loads the recipe workload cold right after it (blocking), and a client logging in meanwhile
      # would time out (run 20261206-013121)
      if (Test-Path $srvLog) { $ready = Select-String -Path $srvLog -Pattern '\[perf/server\] cold load of the recipe workload' -ErrorAction SilentlyContinue | Select-Object -First 1 }
    }
    $clientLine = $null
    $cp = $null
    if ($ready) {
      Write-Host "> $Ath> gradlew --project-cache-dir .gradle-perf -Pathenaeum.perf=client runClient  (background)" -ForegroundColor Cyan
      $cp = Start-Process -FilePath cmd.exe -WorkingDirectory $Ath -PassThru -WindowStyle Minimized `
          -ArgumentList "/c gradlew.bat --no-daemon --console=plain --project-cache-dir .gradle-perf -Pathenaeum.perf=client runClient > `"$(Join-Path $Out 'athenaeum-perf-client.log')`" 2>&1"
      $deadline = (Get-Date).AddSeconds(2 * $StartupTimeoutSec)
      while ((Get-Date) -lt $deadline -and -not $cp.HasExited) {
        Start-Sleep -Seconds 5
        if (Test-Path $cliLog) {
          $hit = Select-String -Path $cliLog -Pattern '\[perf/client\] RESULT' -ErrorAction SilentlyContinue | Select-Object -First 1
          if ($hit) { $clientLine = $hit.Line; break }
        }
      }
      Start-Sleep -Seconds 3
    }
    foreach ($proc in $cp, $sp) { if ($proc -and -not $proc.HasExited) { & taskkill.exe /PID $proc.Id /T /F | Out-Null } }
    Start-Sleep -Seconds 3
    Save-GameLogs $Ath $srvRel 'athenaeum-perf-server'
    Save-GameLogs $Ath $cliRel 'athenaeum-perf-client'

    $reportSrc = Join-Path $srv 'athenaeum-perf\report.txt'
    $report = Join-Path $Out 'perf-report.txt'
    $values = @{}
    if (Test-Path $reportSrc) {
      $cpu = (Get-CimInstance Win32_Processor -ErrorAction SilentlyContinue | Select-Object -First 1).Name
      $ramGb = [math]::Round(((Get-CimInstance Win32_ComputerSystem -ErrorAction SilentlyContinue).TotalPhysicalMemory) / 1GB, 1)
      $frame = Select-String -Path $cliLog -Pattern '\[perf/client\] INFO (.*)$' -ErrorAction SilentlyContinue | Select-Object -Last 1
      $lines = @(Get-Content $reportSrc) + @("env.cpu=$cpu", "env.ramGb=$ramGb", "client.frame=$(if ($frame) { $frame.Matches[0].Groups[1].Value } else { 'n/a' }) [informational]")
      Set-Content -Path $report -Value $lines -Encoding UTF8
      foreach ($l in $lines) { if ($l -match '^([^#=][^=]*)=(.*)$') { $values[$Matches[1]] = $Matches[2] } }
    }
    $complete = $values['result'] -eq 'complete'
    $tpsOk = $complete -and ([double]$values['tick.idle.avgMs'] -lt 50) -and ([double]$values['tick.changing.avgMs'] -lt 50)
    $ok = $ready -and $clientLine -and ($clientLine -match 'RESULT PASS') -and $tpsOk
    $evidence = if (-not $ready) { 'perf server did not finish starting (Done and the cold load of the recipe workload)' } elseif (-not $complete) { "no complete report (client: $(if ($clientLine) { ($clientLine -replace '^.*\[perf/client\] ', '').Trim() } else { 'no RESULT line' }))" } else {
      ("tick ms avg/p95: baseline {0}/{1}, idle {2}/{3}, changing {4}/{5} (TPS {6}); deltas changing {7} pkt/s, {8} B/s sent, {9} B/s received; idle {10} B/s; initial sync {11} B per block entity; reload {12} ms, inheritance {13} ms (+{14} recipes); lookup index {15} ms, steady {16} ns/lookup; see perf-report.txt" -f
        $values['tick.baseline.avgMs'], $values['tick.baseline.p95Ms'], $values['tick.idle.avgMs'], $values['tick.idle.p95Ms'], $values['tick.changing.avgMs'],
        $values['tick.changing.p95Ms'], $values['tick.changing.tps'], $values['sync.changing.packetsPerSec'], $values['sync.changing.bytesPerSec'],
        $values['sync.changing.client.bytesPerSec'], $values['sync.idle.bytesPerSec'], $values['sync.initial.updateTagBytesPerBlockEntity'],
        $values['reload.ms'], $values['inheritance.ms'], $values['inheritance.added'], $values['lookup.indexBuildMs'], $values['lookup.steadyNsPerLookup']) }
    Add-Result 'P-perf' 'Performance (A6.4, D-A51): 500 synced block entities idle and changing with one client, server keeps 20 TPS; traffic, reload, inheritance and lookup measured (medians of 3 windows)' `
      ($(if ($ok) { 'PASS' } else { 'FAIL' })) $evidence

    # baseline and +50 % alarm
    $baseline = Join-Path $Ath 'verification\perf-baseline.txt'
    if ($ok) {
      if (-not (Test-Path $baseline)) {
        Copy-Item $report $baseline
        Add-Result 'P-perf-baseline' 'Performance baseline (D-A51)' 'INFO' "first complete run recorded as the baseline: verification\perf-baseline.txt"
      } else {
        $base = @{}
        foreach ($l in Get-Content $baseline) { if ($l -match '^([^#=][^=]*)=(.*)$') { $base[$Matches[1]] = $Matches[2] } }
        $differs = @('env.cpu', 'env.cpus', 'env.java', 'env.viewDistance', 'workload.blockEntities', 'workload.recipeSources', 'workload.inheritedSources', 'workload.windows' |
            Where-Object { $base[$_] -ne $values[$_] })
        if ($differs.Count) {
          Add-Result 'P-perf-baseline' 'Performance against the baseline (D-A51)' 'INFO' "not comparable: $($differs -join ', ') differ from the baseline; replace verification\perf-baseline.txt to start a new one"
        } else {
          # metric = absolute floor below which a +50 % change is noise
          $metrics = [ordered]@{ 'tick.idle.avgMs' = 0.5; 'tick.changing.avgMs' = 0.5; 'tick.changing.p95Ms' = 1.0; 'sync.changing.bytesPerSec' = 1024;
            'sync.idle.bytesPerSec' = 1024; 'reload.ms' = 250; 'inheritance.ms' = 50; 'lookup.indexBuildMs' = 5; 'lookup.steadyNsPerLookup' = 200 }
          $alarms = @()
          $compared = @()
          foreach ($m in $metrics.Keys) {
            if (-not $base.ContainsKey($m) -or -not $values.ContainsKey($m)) { continue }
            $b = [double]$base[$m]; $c = [double]$values[$m]
            $compared += ("{0} {1} -> {2}" -f $m, $b, $c)
            # the percentage is computed first: `-f a, b, (x) * 100` multiplied the whole argument array (run 20261206-165643)
            $pct = (($c / [math]::Max($b, 1e-9)) - 1) * 100
            if ($c -gt 1.5 * $b -and ($c - $b) -gt $metrics[$m]) { $alarms += ("{0}: {1} -> {2} (+{3:N0} %)" -f $m, $b, $c, $pct) }
          }
          Add-Result 'P-perf-baseline' 'Performance against the baseline: +50 % regression alarm (D-A51)' ($(if ($alarms.Count) { 'ALARM' } else { 'PASS' })) `
            ($(if ($alarms.Count) { 'above +50 %: ' + ($alarms -join '; ') } else { 'no metric above +50 % of the baseline' }) + ' | ' + ($compared -join '; '))
        }
      }
    }
  }
}

# A6.5 (D-A52): scroll protection per claim mod. The observer owns a claim, the actor owns another; on a shelf in each and
# on one outside claims the actor scrolls up (insert) and down (take). Refused in the observer's claim with nothing
# changed, allowed in its own claim and outside; Athenaeum reports the adapter at startup and logs each refusal.
if ($Steps -contains 'claims') {
  $claimNames = @{ 'ftbchunks' = 'FTB Chunks'; 'openpac' = 'Open Parties and Claims' }
  $Claims = @($Claims | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim().ToLowerInvariant() } | Where-Object { $_ })
  foreach ($c in $Claims) {
    if (-not $claimNames.ContainsKey($c)) { Add-Result "C-$c" "Claim scenario '$c'" 'SKIPPED' 'unknown claim mod (ftbchunks, openpac)'; continue }
    if (-not (Test-Eula $Ath)) { Add-Result "C-$c" "Claim scenario $($claimNames[$c])" 'SKIPPED' 'run\eula.txt is not eula=true'; continue }
    $r = Invoke-ScriptedPair "-claims-$c" @("-Pathenaeum.claims=$c")
    $debug = Join-Path $Out "athenaeum-scripted-server-claims-$c-debug.log"
    $latest = Join-Path $Out "athenaeum-scripted-server-claims-$c-latest.log"
    $name = $claimNames[$c]
    $startup = Select-String -Path $latest -Pattern "Scroll protection: checked by .*$([regex]::Escape($name))" -ErrorAction SilentlyContinue | Select-Object -First 1
    $refused = @(Select-String -Path $debug -Pattern "scroll refused by $([regex]::Escape($name)) \(denied\)" -ErrorAction SilentlyContinue).Count
    $claimLines = @(Select-String -Path $latest -Pattern '\[scripted/server\] claims: .* -> ' -ErrorAction SilentlyContinue | ForEach-Object { ($_.Line -replace '^.*\[scripted/server\] claims: ', '').Trim() })
    $ok = $r.Ready -and $r.ClientLine -and ($r.ClientLine -match 'RESULT PASS') -and $r.Passed -eq 6 -and $r.Failed.Count -eq 0 -and
        $r.ObserverLine -and ($r.ObserverLine -match 'RESULT PASS') -and $startup -and $refused -ge 2
    Add-Result "C-$c" "Scroll protection with $name (A6.5, D-A52): insert and take refused in another player's claim with nothing changed, allowed in the player's own claim and outside claims; adapter reported at startup" `
      ($(if ($ok) { 'PASS' } else { 'FAIL' })) ("$(Get-ScriptedEvidence $r 6); observer: $(if ($r.ObserverLine) { ($r.ObserverLine -replace '^.*\[scripted/observer\] ', '').Trim() } else { 'no RESULT line' }); startup: $(if ($startup) { ($startup.Line -replace '^.*Scroll protection: ', '').Trim() } else { 'no scroll-protection line' }); refusals by $name in the debug log: $refused; claim commands: $($claimLines -join ' | ')")
  }
}

# --------------------------------------------------------------------------- JDK consistency (D-A63)
# Every game, server and GameTest JVM started by Gradle must be the JDK in JAVA_HOME (Gradle toolchains are pinned to
# JAVA_HOME in gradle.properties); ModLauncher logs "java version X by Vendor" at start.
$jdkRelease = Join-Path $env:JAVA_HOME 'release'
$expectedJava = if (Test-Path $jdkRelease) { ((Get-Content $jdkRelease | Select-String '^JAVA_VERSION="(.+)"$' | Select-Object -First 1).Matches[0].Groups[1].Value) } else { '' }
$seen = @{}
foreach ($l in Get-ChildItem $Out -Filter '*-latest.log' -ErrorAction SilentlyContinue) {
  $m = Select-String -Path $l.FullName -Pattern 'java version (\S+) by ([^;]+);' -ErrorAction SilentlyContinue | Select-Object -First 1
  if ($m) { $seen[$l.Name] = $m.Matches[0].Groups[1].Value + ' (' + $m.Matches[0].Groups[2].Value.Trim() + ')' }
}
if ($seen.Count -gt 0) {
  $versions = @($seen.Values | Sort-Object -Unique)
  $others = @($seen.GetEnumerator() | Where-Object { -not $_.Value.StartsWith("$expectedJava ") } | ForEach-Object { "$($_.Key)=$($_.Value)" })
  Add-Result 'V0-jdk' "Every game JVM started by Gradle runs the JDK in JAVA_HOME ($expectedJava; D-A63)" `
    ($(if ($expectedJava -and $others.Count -eq 0) { 'PASS' } else { 'FAIL' })) "logs checked: $($seen.Count); versions seen: $($versions -join ', ')$(if ($others.Count) { '; other: ' + ($others -join '; ') })"
}

# --------------------------------------------------------------------------- summary
$summary = Join-Path $Out 'summary.md'
$lines = @("# A1 verification run $Stamp", '', "Machine: $env:COMPUTERNAME  |  Java: $env:JAVA_HOME", '',
  '| Id | Check | Status | Evidence |', '|---|---|---|---|')
foreach ($r in $Results) { $lines += "| $($r.Id) | $($r.Check) | **$($r.Status)** | $($r.Evidence -replace '\|', '/') |" }
$lines += ''
$lines += "Logs and reports: $Out"
Set-Content -Path $summary -Value $lines -Encoding UTF8
Write-Host ''
Write-Host "Summary: $summary" -ForegroundColor Cyan
$failed = @($Results | Where-Object { $_.Status -eq 'FAIL' }).Count
if ($Results.Count -eq 0) { Write-Host 'No checks ran: nothing was verified.' -ForegroundColor Red; exit 2 }
if ($failed -gt 0) { Write-Host "$failed check(s) FAILED" -ForegroundColor Red; exit 1 } else { Write-Host 'No failures.' -ForegroundColor Green; exit 0 }
