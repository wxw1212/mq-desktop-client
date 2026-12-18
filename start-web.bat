@echo off
powershell -ExecutionPolicy Bypass -File "%~dp0start-web.ps1"
if %ERRORLEVEL% NEQ 0 pause
