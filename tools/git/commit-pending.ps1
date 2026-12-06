<#
  Commits the pending change set of Athenaeum and Pyrotech (sibling folders).

  Each change set's message is written to `.commitmsg` in the root of every repository it changed (the file is
  git-ignored). This script, run by the maintainer, creates the repository on first use (branch `main`), stages
  everything not ignored, commits with that message and deletes the message file. Repositories without a pending
  message are left untouched.

  Usage (from the Athenaeum folder):
    powershell -ExecutionPolicy Bypass -File tools\git\commit-pending.ps1
#>
param(
  [string] $PyrotechDir = (Join-Path $PSScriptRoot '..\..\..\Pyrotech')
)
$ErrorActionPreference = 'Stop'

if (-not (Get-Command git -ErrorAction SilentlyContinue)) { Write-Host 'git is not on PATH.' -ForegroundColor Red; exit 2 }
$name = & git config --get user.name
$mail = & git config --get user.email
if (-not $name -or -not $mail) {
  Write-Host 'Set your git identity first: git config --global user.name "KuroNeko87"; git config --global user.email "<email>"' -ForegroundColor Red
  exit 2
}

$repos = @((Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path)
if (Test-Path $PyrotechDir) { $repos += (Resolve-Path $PyrotechDir).Path }

$failed = 0
foreach ($repo in $repos) {
  $label = Split-Path $repo -Leaf
  $msg = Join-Path $repo '.commitmsg'
  if (-not (Test-Path $msg)) { Write-Host "[$label] no pending commit message: nothing to do"; continue }
  Push-Location $repo
  try {
    if (-not (Test-Path (Join-Path $repo '.git'))) {
      & git init -b main | Out-Host
      if ($LASTEXITCODE -ne 0) { throw 'git init failed' }
    }
    & git add -A
    if ($LASTEXITCODE -ne 0) { throw 'git add failed' }
    & git diff --cached --quiet
    if ($LASTEXITCODE -eq 0) {
      Write-Host "[$label] nothing changed since the last commit; message discarded" -ForegroundColor Yellow
      Remove-Item $msg
      continue
    }
    & git commit -q -F $msg
    if ($LASTEXITCODE -ne 0) { throw 'git commit failed' }
    Remove-Item $msg
    Write-Host "[$label] committed: $(& git log -1 --format='%h %s')" -ForegroundColor Green
    Write-Host "[$label] $(& git show --stat --format='' HEAD | Select-Object -Last 1)"
  } catch {
    Write-Host "[$label] $($_.Exception.Message); the message file is kept" -ForegroundColor Red
    $failed++
  } finally { Pop-Location }
}
exit $failed
