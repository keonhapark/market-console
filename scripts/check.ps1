# Windows build/check script called by check.bat. Same subcommands as check.sh.
# Kept ASCII-only because Windows PowerShell 5.1 reads BOM-less files as ANSI.
param([string]$Cmd = "all", [Parameter(ValueFromRemainingArguments = $true)][string[]]$Rest)
$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)

$JavacOpts = @("--release", "17", "-encoding", "UTF-8", "-Xlint:all,-path", "-Werror", "-proc:none")
$Gjf = "lib/dev/google-java-format-2.0.0-all-deps.jar"
$GjfExports = "api", "code", "file", "parser", "tree", "util" | ForEach-Object { "--add-exports=jdk.compiler/com.sun.tools.javac.$_=ALL-UNNAMED" }

function JavaFiles([string[]]$Dirs) {
  $Dirs | Where-Object { Test-Path $_ } | ForEach-Object { Get-ChildItem $_ -Recurse -Filter *.java } | ForEach-Object { $_.FullName }
}
function Invoke-Checked([string]$Exe, [string[]]$ArgList) {
  & $Exe @ArgList
  if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
function Compile([string]$Src, [string]$Out, [string]$Cp) {
  $files = @(JavaFiles @($Src))
  if ($files.Count -eq 0) { return }
  New-Item -ItemType Directory -Force $Out | Out-Null
  $argfile = Join-Path $env:TEMP "market-javac-$([guid]::NewGuid()).txt"
  $files | ForEach-Object { '"' + ($_ -replace '\\', '/') + '"' } | Set-Content -Encoding ascii $argfile
  Invoke-Checked "javac" ($JavacOpts + @("-d", $Out, "-cp", $Cp, "@$argfile"))
  Remove-Item $argfile
}
function Build {
  if (Test-Path out) { Remove-Item -Recurse -Force out }
  Compile "src" "out/main" "lib/*"
  Compile "tools" "out/tools" "out/main;res;lib/*"
  Compile "test" "out/test" "out/main;out/tools;res;lib/*;lib/dev/*"
  Write-Host "build OK"
}
function RunTests([string[]]$Classes) {
  if (-not (Test-Path out/test)) { Write-Host "no tests yet"; return }
  $a = @("--disable-banner", "--details=tree", "--reports-dir=build/test-reports")
  if ($Classes -and $Classes.Count -gt 0) { $Classes | ForEach-Object { $a += "--select-class=$_" } } else { $a += "--scan-class-path=out/test" }
  if ($env:MARKET_SKIP_DB_TESTS -eq "1") { $a += "--exclude-tag=db" }
  Invoke-Checked "java" (@("-cp", "out/test;out/main;out/tools;res;lib/*;lib/dev/*", "org.junit.platform.console.ConsoleLauncher", "execute") + $a)
}
function Lint {
  Invoke-Checked "powershell" @("-ExecutionPolicy", "Bypass", "-File", "scripts/scan-secrets.ps1")
  $files = @(JavaFiles @("src", "test", "tools"))
  if ($files.Count -gt 0) {
    Invoke-Checked "java" ($GjfExports + @("-jar", $Gjf, "--dry-run", "--set-exit-if-changed") + $files)
    # Checkstyle and PMD check src and tools only (not tests). PMD fails on a missing dir, so filter.
    $dirs = @("src", "tools" | Where-Object { Test-Path $_ })
    if ((Test-Path config/checkstyle.xml) -and $dirs.Count -gt 0) { Invoke-Checked "java" (@("-jar", "lib/dev/checkstyle-14.5.0-all.jar", "-c", "config/checkstyle.xml") + $dirs) }
    if ((Test-Path config/pmd.xml) -and $dirs.Count -gt 0) { Invoke-Checked "lib/dev/pmd/bin/pmd.bat" @("check", "--no-progress", "--no-cache", "-d", ($dirs -join ","), "-R", "config/pmd.xml", "-f", "text") }
  }
  Write-Host "lint OK"
}

switch ($Cmd) {
  "build" { Build }
  "test" { if (-not (Test-Path out/main)) { Build }; RunTests $Rest }
  "lint" { Lint }
  "fmt" { $files = @(JavaFiles @("src", "test", "tools")); if ($files.Count -gt 0) { Invoke-Checked "java" ($GjfExports + @("-jar", $Gjf, "--replace") + $files) } }
  "all" { Build; Lint; RunTests @() }
  "snapshots" { Build; Invoke-Checked "java" @("-Djava.awt.headless=true", "-cp", "out/tools;out/main;res;lib/*", "market.tools.SnapshotRunner", "build/snapshots") }
  "perf" { Build; Invoke-Checked "java" @("-cp", "out/tools;out/main;res;lib/*", "market.tools.GlassPerf") }
  default { Write-Host "usage: check.bat {build|test [Class...]|lint|fmt|all|snapshots|perf}"; exit 2 }
}
