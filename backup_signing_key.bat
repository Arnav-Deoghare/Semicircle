@echo off
setlocal EnableExtensions EnableDelayedExpansion
cd /d "%~dp0"
title Semicircle signing key

rem Copies the key that signs Semicircle somewhere safe, and prepares it for GitHub Actions.

set "FROM=%USERPROFILE%\.android\debug.keystore"
set "KEYDIR=%USERPROFILE%\.ptracker-keys"
set "KEY=%KEYDIR%\ptracker-signing.keystore"
set "SECRET=%KEYDIR%\github-secret.b64.txt"
rem Fingerprint (not a secret) of the key that signed the app on her phone.
set "SIGNER_SHA256=5F:35:25:28:EF:A3:16:E3:F2:82:92:6F:3C:1F:37:4B:CF:C6:2D:37:18:D4:17:9B:64:FD:3A:52:74:85:E6:44"

call scripts\find_tools.bat
if errorlevel 1 goto :fail
echo.

set "CHECK=%KEY%"
if not exist "%KEY%" set "CHECK=%FROM%"
if not exist "!CHECK!" (
    echo ERROR: no key found at %FROM%
    goto :fail
)
"%JAVA_HOME%\bin\keytool.exe" -list -v -keystore "!CHECK!" -storepass android > "%TEMP%\ptracker-key.txt" 2>&1
findstr /c:"%SIGNER_SHA256%" "%TEMP%\ptracker-key.txt" >nul
if errorlevel 1 (
    echo STOP: !CHECK!
    echo is not the key that signed the app on her phone, so it was not copied.
    goto :fail
)

if not exist "%KEYDIR%" mkdir "%KEYDIR%"
if not exist "%KEY%" copy "%FROM%" "%KEY%" >nul
if not exist "%KEY%" (
    echo ERROR: couldn't copy the key to %KEY%
    goto :fail
)
powershell -NoProfile -Command "[IO.File]::WriteAllText($env:SECRET, [Convert]::ToBase64String([IO.File]::ReadAllBytes($env:KEY)))"
if errorlevel 1 goto :fail

echo This is the right key. It is now saved in:
echo   %KEYDIR%
echo.
echo 1. Copy that folder to two safe places, such as a USB stick and a private cloud drive.
echo    If the key is lost, her app can never be updated without deleting its data.
echo 2. On GitHub, open the repository's Settings, Secrets and variables, Actions.
echo    Add a repository secret named PTRACKER_KEYSTORE_BASE64 and paste in everything from:
echo      %SECRET%
echo.
echo Never commit or share these files.
start "" explorer "%KEYDIR%"
echo.
pause
exit /b 0

:fail
echo.
pause
exit /b 1
