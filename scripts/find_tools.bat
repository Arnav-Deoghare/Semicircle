@echo off
rem Shared by the other scripts. Sets SDK_DIR, JAVA_HOME, ADB and APKSIGNER for the caller, which
rem must have delayed expansion on. Returns errorlevel 1 after explaining what is missing.

set "SDK_DIR="
if defined ANDROID_HOME if exist "%ANDROID_HOME%\build-tools" set "SDK_DIR=%ANDROID_HOME%"
if not defined SDK_DIR if defined ANDROID_SDK_ROOT if exist "%ANDROID_SDK_ROOT%\build-tools" set "SDK_DIR=%ANDROID_SDK_ROOT%"
if not defined SDK_DIR if exist "%LOCALAPPDATA%\Android\Sdk" set "SDK_DIR=%LOCALAPPDATA%\Android\Sdk"
if not defined SDK_DIR (
    echo ERROR: Android SDK not found. Expected it in %LOCALAPPDATA%\Android\Sdk
    echo Install Android Studio and open it once so it downloads the SDK, then run this again.
    exit /b 1
)

rem A JDK 17 first, then Android Studio's own Java, then whatever java is on PATH.
set "FOUND_JAVA="
for /d %%D in ("%ProgramFiles%\Microsoft\jdk-17*" "%ProgramFiles%\Eclipse Adoptium\jdk-17*" "%ProgramFiles%\Java\jdk-17*" "%LOCALAPPDATA%\Programs\Eclipse Adoptium\jdk-17*") do (
    if not defined FOUND_JAVA if exist "%%~fD\bin\java.exe" set "FOUND_JAVA=%%~fD"
)
if not defined FOUND_JAVA if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "FOUND_JAVA=%ProgramFiles%\Android\Android Studio\jbr"
if not defined FOUND_JAVA for /f "delims=" %%J in ('where java 2^>nul') do (
    if not defined FOUND_JAVA for %%K in ("%%~dpJ..") do if exist "%%~fK\bin\java.exe" set "FOUND_JAVA=%%~fK"
)
if not defined FOUND_JAVA (
    echo ERROR: Java 17 was not found. Install it with:
    echo   winget install --id Microsoft.OpenJDK.17 --exact
    exit /b 1
)
set "JAVA_HOME=%FOUND_JAVA%"

set "ADB=%SDK_DIR%\platform-tools\adb.exe"
set "APKSIGNER="
for /d %%D in ("%SDK_DIR%\build-tools\*") do if exist "%%~fD\apksigner.bat" set "APKSIGNER=%%~fD\apksigner.bat"

echo Android SDK: %SDK_DIR%
echo Java:        %JAVA_HOME%
exit /b 0
