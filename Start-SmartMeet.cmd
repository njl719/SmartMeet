@echo off
cd /d "%~dp0"
pwsh.exe -NoLogo -NoProfile -File "%~dp0scripts\start-smartmeet.ps1"
if errorlevel 1 pause
