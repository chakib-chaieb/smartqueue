@echo off
rem Starts SmartQueue with an in-memory H2 database and test-only credentials (admin@test.local) for the demo.
rem Then open http://localhost:8090/demo.html
cd /d "%~dp0"
mvn spring-boot:run -Dspring-boot.run.useTestClasspath=true -Dspring-boot.run.profiles=demo
