@echo off
setlocal
cd /d "%~dp0" || exit /b 1
echo Testing Antonio with one synthetic question. This may use your Codex allowance.
python -I -X utf8 worker\check_connection.py --report
set "result=%errorlevel%"
pause
exit /b %result%
