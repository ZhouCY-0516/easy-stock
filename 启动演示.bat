@echo off
setlocal
cd /d "%~dp0"

echo.
echo ============================================================
echo   EasyStock Demo - Starting
echo ============================================================
echo.
echo [1/3] Backend  - http://localhost:8080
echo [2/3] Frontend - http://localhost:5173  (REAL backend, no mock)
echo [3/3] Browser opens in ~15 seconds
echo.
echo Two windows will open. Close a window to stop that service.
echo.

start "EasyStock-Backend"  cmd /k "%~dp0_start_backend.bat"
start "EasyStock-Frontend" cmd /k "%~dp0_start_frontend.bat"

REM use ping for a ~15s delay (timeout.exe is unreliable in some shells)
ping -n 16 127.0.0.1 >nul 2>&1

echo Checking services ...
netstat -ano | findstr ":8080 " >nul 2>&1
if %errorlevel%==0 (echo [OK]      Backend  8080 is listening.) else (echo [FAIL]    Backend  8080 NOT listening - see the backend window.)
netstat -ano | findstr ":5173 " >nul 2>&1
if %errorlevel%==0 (echo [OK]      Frontend 5173 is listening.) else (echo [FAIL]    Frontend 5173 NOT listening - see the frontend window.)
echo.

start "" "http://localhost:5173"

echo Opened http://localhost:5173
echo Login page: enter your account manually (see docs/user-manual.md).
echo API docs:   http://localhost:8080/doc.html
echo.
pause
