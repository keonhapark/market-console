# Windows BOM/password scan. Same rules as scan-secrets.sh. ASCII-only on purpose.
$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)
$targets = "src", "test", "tools", "res", "sql", "legacy", "config", "scripts", "docs" | Where-Object { Test-Path $_ }
$exts = ".java", ".sql", ".properties", ".md", ".xml", ".sh", ".bat", ".txt", ".example", ".ps1"
$fail = $false
$files = $targets | ForEach-Object { Get-ChildItem $_ -Recurse -File } | Where-Object { $exts -contains $_.Extension }
$secret = "1234" + "56789"
foreach ($f in $files) {
  $bytes = [System.IO.File]::ReadAllBytes($f.FullName)
  if ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF) { Write-Host "BOM found: $($f.FullName)"; $fail = $true }
  if ($f.Name -notlike "scan-secrets.*" -and ([System.Text.Encoding]::UTF8.GetString($bytes)).Contains($secret)) { Write-Host "real MySQL password found: $($f.FullName)"; $fail = $true }
}
if ($fail) { exit 1 }
Write-Host "secret/BOM scan OK"
