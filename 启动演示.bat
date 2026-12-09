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
echo [3/3] Browser opens when both services are ready
echo.
echo Two windows will open. Close a window to stop that service.
echo.

start "EasyStock-Backend"  cmd /k "%~dp0_start_backend.bat"
start "EasyStock-Frontend" cmd /k "%~dp0_start_frontend.bat"

REM Poll until both ports are LISTENING; cap is overridable via ES_WAIT_LIMIT=<seconds>.
if not defined ES_WAIT_LIMIT set "ES_WAIT_LIMIT=90"
echo(%ES_WAIT_LIMIT%| findstr /r "^[0-9][0-9]*$" >nul 2>&1
if errorlevel 1 set "ES_WAIT_LIMIT=90"
set "ES_WAITED=0"
echo Waiting for 8080 and 5173 (limit %ES_WAIT_LIMIT%s, set ES_WAIT_LIMIT to override) ...

:ES_POLL
netstat -ano | findstr ":8080 " | findstr "LISTENING" >nul 2>&1
if errorlevel 1 goto ES_DELAY
netstat -ano | findstr ":5173 " | findstr "LISTENING" >nul 2>&1
if errorlevel 1 goto ES_DELAY
goto ES_READY

:ES_DELAY
if %ES_WAITED% GEQ %ES_WAIT_LIMIT% goto ES_TIMEOUT
ping -n 2 127.0.0.1 >nul 2>&1
set /a "ES_WAITED+=1"
goto ES_POLL

:ES_TIMEOUT
echo.
echo [FAIL]    Services NOT ready within %ES_WAIT_LIMIT%s.
echo           Backend 8080 / Frontend 5173 are not both LISTENING.
echo           Check the two service windows. Browser will NOT open.
echo           Waited %ES_WAITED%s; raise ES_WAIT_LIMIT if a cold start is slow.
echo.
pause
exit /b 1

:ES_READY
echo [OK]      Backend  8080 is listening.
echo [OK]      Frontend 5173 is listening.
echo [OK]      Both services ready after %ES_WAITED%s.
echo.

start "" "http://localhost:5173"

echo Opened http://localhost:5173
echo Login page: enter your account manually (see docs/user-manual.md).
echo API docs:   http://localhost:8080/doc.html
echo.
pause
