@echo off
rem Starts Spider Ludo on Windows: double click this file.
rem Builds spider_ludo.jar first if it is not there yet (needs Java 17 or newer).
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 (
  echo Java 17 or newer is needed to run Spider Ludo. Get it from https://adoptium.net
  pause
  exit /b 1
)
if not exist spider_ludo.jar (
  call build.bat
  if errorlevel 1 ( pause & exit /b 1 )
)
java -jar spider_ludo.jar
if errorlevel 1 pause
