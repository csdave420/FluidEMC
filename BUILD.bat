@echo off
setlocal
cd /d "%~dp0"
title Building Fluid EMC

rem The build needs Java 17 or newer to start. CurseForge already has one, so use that if it is there.
set "CFJAVA=%USERPROFILE%\curseforge\minecraft\Install\runtime\java-runtime-gamma\windows-x64\java-runtime-gamma"
if exist "%CFJAVA%\bin\java.exe" set "JAVA_HOME=%CFJAVA%"

echo Building the mod. The first time downloads Minecraft and Forge, so it can take a while.
echo.
call gradlew.bat build
if errorlevel 1 (
    echo.
    echo The build failed. The text above says why.
    pause
    exit /b 1
)

echo.
echo Done. Put the jar from the folder that just opened into your pack's mods folder.
start "" explorer "%~dp0build\libs"
pause
