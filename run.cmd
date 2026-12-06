@echo off
rem Double-click: starts SmartQueue in demo mode (in-memory database, no PostgreSQL needed) and opens the browser.
rem Pages: /index.html (client), /staff.html (employee), /admin.html (admin: admin@test.local / AdminPass123), /demo.html (scripted demo)
cd /d "%~dp0"
start "" powershell -NoProfile -Command "Start-Sleep 15; Start-Process 'http://localhost:8090/'"
mvn spring-boot:run -Dspring-boot.run.useTestClasspath=true -Dspring-boot.run.profiles=demo
pause
