@echo off
setlocal
cd /d "%~dp0"

where java >nul 2>nul || (echo Java not found. Install JDK 25, then run this again. & goto :fail)

set "GV=9.5.1"
set "GRADLE=%~dp0.tools\gradle-%GV%\bin\gradle.bat"

if not exist "%GRADLE%" (
    echo Downloading Gradle %GV%...
    if not exist ".tools" mkdir ".tools"
    curl -fL -o ".tools\gradle.zip" "https://services.gradle.org/distributions/gradle-%GV%-bin.zip" || goto :fail
    echo Extracting...
    tar -xf ".tools\gradle.zip" -C ".tools" || goto :fail
    del ".tools\gradle.zip"
)

if exist "build\libs" (
    del /q "build\libs\*.tmp" 2>nul
    del /q "build\libs\*.jar" 2>nul
)

call "%GRADLE%" build --stacktrace || goto :fail

if not exist "dist" mkdir "dist"
copy /y "build\libs\LostSky-1.1.0.jar" "dist\LostSky-1.1.0.jar" >nul

echo.
echo Done. Your jar is in dist
pause
exit /b 0

:fail
echo.
echo Build failed. Copy the error above.
pause
exit /b 1