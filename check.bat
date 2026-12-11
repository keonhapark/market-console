@echo off
rem Windows wrapper for scripts\check.ps1 (same subcommands as check.sh).
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check.ps1 %*
exit /b %errorlevel%
