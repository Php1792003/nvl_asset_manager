@echo off
REM Native Windows make launcher (works in CMD & PowerShell via .\make up)
setlocal
set ACTION=%1
if "%ACTION%"=="" set ACTION=up
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\local.ps1" %ACTION%
exit /b %ERRORLEVEL%
