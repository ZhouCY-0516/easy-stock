@echo off
cd /d "%~dp0easy-stock-server"

set "JAVA_HOME=D:\dev\jdk-17.0.20.1+1"
set "MVN=D:\dev\apache-maven-3.9.16\bin\mvn.cmd"
set "M2REPO=D:\dev\maven-repo"

echo Starting Spring Boot on port 8080 ...
echo.

"%MVN%" -o -Dmaven.repo.local="%M2REPO%" spring-boot:run
