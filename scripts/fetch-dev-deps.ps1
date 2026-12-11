# Windows: downloads test/lint jars into lib/dev. Same versions as fetch-dev-deps.sh. ASCII-only on purpose.
$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)
New-Item -ItemType Directory -Force lib/dev | Out-Null
Set-Location lib/dev
$mc = "https://repo1.maven.org/maven2"
$deps = @(
  @("$mc/org/junit/platform/junit-platform-console-standalone/1.14.5/junit-platform-console-standalone-1.14.5.jar", "junit-platform-console-standalone-1.14.5.jar"),
  @("$mc/com/tngtech/archunit/archunit/1.5.1/archunit-1.5.1.jar", "archunit-1.5.1.jar"),
  @("$mc/com/tngtech/archunit/archunit-junit5-api/1.5.1/archunit-junit5-api-1.5.1.jar", "archunit-junit5-api-1.5.1.jar"),
  @("$mc/com/tngtech/archunit/archunit-junit5-engine/1.5.1/archunit-junit5-engine-1.5.1.jar", "archunit-junit5-engine-1.5.1.jar"),
  @("$mc/com/tngtech/archunit/archunit-junit5-engine-api/1.5.1/archunit-junit5-engine-api-1.5.1.jar", "archunit-junit5-engine-api-1.5.1.jar"),
  @("$mc/org/slf4j/slf4j-api/2.0.19/slf4j-api-2.0.19.jar", "slf4j-api-2.0.19.jar"),
  @("https://github.com/google/google-java-format/releases/download/v2.0.0/google-java-format-2.0.0-all-deps.jar", "google-java-format-2.0.0-all-deps.jar"),
  @("https://github.com/checkstyle/checkstyle/releases/download/checkstyle-14.5.0/checkstyle-14.5.0-all.jar", "checkstyle-14.5.0-all.jar")
)
foreach ($d in $deps) {
  if (-not (Test-Path $d[1])) { Write-Host "downloading: $($d[1])"; Invoke-WebRequest -UseBasicParsing -Uri $d[0] -OutFile $d[1] }
}
if (-not (Test-Path pmd)) {
  Invoke-WebRequest -UseBasicParsing -Uri "https://github.com/pmd/pmd/releases/download/pmd_releases/7.30.0/pmd-dist-7.30.0-bin.zip" -OutFile pmd.zip
  Expand-Archive pmd.zip -DestinationPath . ; Rename-Item pmd-bin-7.30.0 pmd ; Remove-Item pmd.zip
}
Write-Host "lib/dev ready"
