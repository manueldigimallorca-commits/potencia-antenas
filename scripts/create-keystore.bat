@echo off
REM Envuelve el script de PowerShell para equipos con ExecutionPolicy restringida.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0create-keystore.ps1" %*
pause
