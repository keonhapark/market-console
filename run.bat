@echo off
rem Market Console launcher. No argument: GUI. "console": legacy console menu.
setlocal
cd /d "%~dp0"
if exist out\main rmdir /s /q out\main
mkdir out\main
dir /s /b src\*.java > out\sources.txt
javac --release 17 -encoding UTF-8 -proc:none -d out\main -cp "lib/*" @out\sources.txt
if errorlevel 1 exit /b 1
java -cp "out/main;res;lib/*" market.Main %*
