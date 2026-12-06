@echo off
rem Double-click: runs SmartQueue with PostgreSQL (see run-postgres.ps1).
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-postgres.ps1"
pause
