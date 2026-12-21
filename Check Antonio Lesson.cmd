@echo off
setlocal
cd /d "%~dp0" || exit /b 1
echo Testing a disposable LFL lesson. Up to three Codex requests may use your allowance.
python -I -X utf8 worker\check_lesson.py
set "result=%errorlevel%"
pause
exit /b %result%
