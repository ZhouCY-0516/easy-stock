@echo off
setlocal EnableExtensions
cd /d "%~dp0"

rem ============================================================
rem  EasyStock Demo - top-level launcher (dispatcher only)
rem
rem  Why polling instead of a fixed sleep:
rem    a cold "mvn spring-boot:run" needs 10-30s (resolve + compile +
rem    Spring context). The old fixed ~15s window printed
rem    [FAIL] Backend NOT listening while the backend was still
rem    starting, which looked like a real failure.
rem    This version polls both ports until they listen, then reports.
rem
rem  Optional: set ES_WAIT_LIMIT=<seconds> before calling to change
rem  the timeout (default 90).
rem
rem  Keep every message pure ASCII: Chinese text garbles in cmd.
rem ============================================================

if not defined ES_WAIT_LIMIT set "ES_WAIT_LIMIT=90"

echo.
echo ============================================================
echo   EasyStock Demo - Starting
echo ============================================================
echo.
echo [1/3] Backend  - http://localhost:8080
echo [2/3] Frontend - http://localhost:5173  (REAL backend, no mock)
echo [3/3] Browser opens as soon as 5173 is ready
echo.
echo Two windows will open. Close a window to stop that service.
echo.

start "EasyStock-Backend"  cmd /k "%~dp0_start_backend.bat"
start "EasyStock-Frontend" cmd /k "%~dp0_start_frontend.bat"

set "BACKEND_OK=0"
set "FRONTEND_OK=0"
set "ELAPSED=0"

echo Checking services (polling every 2s, limit %ES_WAIT_LIMIT%s) ...
:es_wait
netstat -ano | findstr ":8080 " | findstr "LISTENING" >nul 2>&1
if %errorlevel%==0 set "BACKEND_OK=1"
netstat -ano | findstr ":5173 " | findstr "LISTENING" >nul 2>&1
if %errorlevel%==0 set "FRONTEND_OK=1"
if "%BACKEND_OK%%FRONTEND_OK%"=="11" goto es_ready
if %ELAPSED% GEQ %ES_WAIT_LIMIT% goto es_ready
ping -n 3 127.0.0.1 >nul 2>&1
set /a ELAPSED+=2 >nul
goto es_wait

:es_ready
echo.
if "%BACKEND_OK%"=="1" echo [OK]      Backend  8080 is listening.
if not "%BACKEND_OK%"=="1" echo [FAIL]    Backend  8080 NOT listening - see the backend window.
if "%FRONTEND_OK%"=="1" echo [OK]      Frontend 5173 is listening.
if not "%FRONTEND_OK%"=="1" echo [FAIL]    Frontend 5173 NOT listening - see the frontend window.
echo Waited %ELAPSED%s (limit %ES_WAIT_LIMIT%s^).
echo.

if not "%FRONTEND_OK%"=="1" goto es_no_browser
start "" "http://localhost:5173"
echo Opened http://localhost:5173
goto es_hints

:es_no_browser
echo Frontend not ready - browser not opened. Check the frontend window.

:es_hints
echo Login page: type the account and password by hand.
echo   This launcher serves the prebuilt dist, and
echo   VITE_DEMO_ACCOUNT_ENABLED=false there, so the demo-account
echo   fill buttons are not rendered. Use "npm run dev" to get them.
echo API docs:   http://localhost:8080/doc.html
echo.
pause
