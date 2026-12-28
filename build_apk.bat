@echo off
setlocal EnableExtensions EnableDelayedExpansion
cd /d "%~dp0"
title Semicircle build

rem Builds a signed APK into dist\ and installs it on a phone connected over USB, if there is one.
rem distribute.bat runs this with "nopause", which skips the phone and the final pause.

rem Fingerprint (not a secret) of the key that signed the app on her phone.
set "SIGNER_SHA256=5f352528efa316e3f282926f3c1f374bcfc62d3718d4179b64fd3a527485e644"
set "APK_SRC=app\build\outputs\apk\release\app-release.apk"
set "RESULT=1"

call scripts\find_tools.bat
if errorlevel 1 goto :end

findstr /b /c:"sdk.dir=" local.properties >nul 2>nul
if errorlevel 1 >>local.properties echo sdk.dir=%SDK_DIR:\=/%

findstr /r /c:"^ptracker.updateRepo=[A-Za-z0-9]" gradle.properties >nul
if errorlevel 1 (
    echo.
    echo STOP: ptracker.updateRepo in gradle.properties is empty.
    echo An app built like this could never find another update. Set it to owner/repo first.
    goto :end
)

echo.
echo Running the tests and building. The first time takes a few minutes.
echo.
if exist "%APK_SRC%" del "%APK_SRC%"
call gradlew.bat testDebugUnitTest assembleRelease
if errorlevel 1 (
    echo.
    echo BUILD FAILED. Scroll up to see the error.
    goto :end
)
if not exist "%APK_SRC%" (
    echo.
    echo BUILD FAILED: no signed APK. The signing key is missing from this PC, see README.md.
    goto :end
)

if not defined APKSIGNER (
    echo ERROR: apksigner not found, so the signature can't be checked. Install Android SDK Build-Tools.
    goto :end
)
call "%APKSIGNER%" verify --print-certs "%APK_SRC%" > "%TEMP%\ptracker-cert.txt" 2>&1
findstr /c:"%SIGNER_SHA256%" "%TEMP%\ptracker-cert.txt" >nul
if errorlevel 1 (
    echo.
    echo STOP: this APK is signed with a different key from the app on her phone.
    echo It would not install there. Do not uninstall her app, that deletes her data.
    echo Restore the original key first, see README.md.
    goto :end
)

set "VER="
for /f "tokens=2 delims=:, " %%V in ('findstr /c:"versionName" app\build\outputs\apk\release\output-metadata.json') do set "VER=%%~V"
if not defined VER (
    echo ERROR: couldn't read the version of the new APK.
    goto :end
)
if not exist dist mkdir dist
set "APK=dist\semicircle-%VER%.apk"
copy /y "%APK_SRC%" "%APK%" >nul
if errorlevel 1 goto :end
>"dist\latest.txt" echo %APK%
set "RESULT=0"
echo.
echo BUILD SUCCESSFUL: %APK%

if /i "%~1"=="nopause" goto :end
if not exist "%ADB%" goto :end
set "DEVICES=0"
for /f "skip=1 tokens=1,2" %%A in ('call "%ADB%" devices') do if "%%B"=="device" (
    set /a DEVICES+=1
    echo.
    echo Installing on %%A ...
    "%ADB%" -s %%A install -r "%APK%"
    if errorlevel 1 echo Install failed on %%A. The APK is still in dist. Do not uninstall to fix it.
)
if "!DEVICES!"=="0" echo No phone connected over USB, so nothing was installed.

:end
if /i not "%~1"=="nopause" (
    echo.
    pause
)
exit /b %RESULT%
