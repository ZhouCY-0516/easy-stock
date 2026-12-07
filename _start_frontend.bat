@echo off
cd /d "%~dp0easy-stock-web"

echo Starting Vite PREVIEW on port 5173 (prebuilt dist, REAL backend) ...
echo.

set "VITE_USE_MOCK=false"
set "NODE_OPTIONS="
set "CODEBUDDY_SAFE_DELETE_BULK_THRESHOLD=100000"

REM Preview serves prebuilt dist/: no on-the-fly SFC compile, so page switches feel instant.
REM --port 5173 keeps the port and the CORS origin unchanged.
REM /api still goes to 8080 via preview.proxy in vite.config.ts; mock is dev-only.
REM If src/ changes, run "npm run build" once before starting preview.
npm run preview -- --host 127.0.0.1 --port 5173 --strictPort
