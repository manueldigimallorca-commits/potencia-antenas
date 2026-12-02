@echo off
REM Envuelve el script de PowerShell para equipos con ExecutionPolicy restringida.
REM Uso: scripts\publish.bat https://github.com/TU_USUARIO/TU_REPO.git
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0publish.ps1" -Remote %*
pause
