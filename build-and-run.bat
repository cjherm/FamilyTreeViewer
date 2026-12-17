@echo off
rem Builds FamilyTreeViewer, updates the .exe and launches it.
setlocal
cd /d "%~dp0"

set "APP=FamilyTreeViewer.exe"
set "EXE=%~dp0build\jpackage\FamilyTreeViewer\%APP%"

rem The .exe cannot be replaced while it is running.
call :isRunning
if not errorlevel 1 (
    echo FamilyTreeViewer is still running and must be closed before building.
    choice /C YN /M "Close it now"
    if errorlevel 2 (
        echo Build cancelled.
        exit /b 1
    )
    taskkill /IM %APP% >nul 2>&1
    timeout /t 3 /nobreak >nul
    call :isRunning
    if not errorlevel 1 taskkill /F /IM %APP% >nul 2>&1
    timeout /t 1 /nobreak >nul
)

echo Building FamilyTreeViewer ...
call "%~dp0gradlew.bat" jpackage
if errorlevel 1 (
    echo.
    echo Build FAILED.
    pause
    exit /b 1
)

echo Starting %EXE%
start "" "%EXE%"
exit /b 0

:isRunning
rem Windows' own find.exe: in Git Bash a Unix "find" comes first in the PATH.
tasklist /FI "IMAGENAME eq %APP%" 2>nul | "%SystemRoot%\System32\find.exe" /I "%APP%" >nul
exit /b %errorlevel%
