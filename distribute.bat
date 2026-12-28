@echo off
setlocal EnableExtensions EnableDelayedExpansion
cd /d "%~dp0"
title Semicircle: last Firebase update

rem Sends ONE update through Firebase: the one that moves her phone to GitHub updates. The app on
rem her phone today only knows Firebase. After she installs this version, push to GitHub instead.

echo This sends Semicircle to her phone through Firebase.
echo Use it only for the update that switches her app to GitHub updates.
echo.

if not exist "app\google-services.json" (
    echo ERROR: app\google-services.json is missing. Download it from the Firebase console.
    goto :fail
)
where firebase >nul 2>nul
if errorlevel 1 (
    echo ERROR: Firebase CLI not found. Run: npm install -g firebase-tools
    goto :fail
)
call firebase projects:list >nul 2>nul
if errorlevel 1 (
    echo ERROR: not signed in to Firebase. Run: firebase login
    goto :fail
)
set "APP_ID="
for /f "delims=" %%I in ('powershell -NoProfile -Command "(Get-Content -Raw 'app\google-services.json' | ConvertFrom-Json).client[0].client_info.mobilesdk_app_id"') do set "APP_ID=%%I"
if not defined APP_ID (
    echo ERROR: couldn't read the app id from app\google-services.json.
    goto :fail
)

call build_apk.bat nopause
if errorlevel 1 goto :fail
set "APK="
set /p APK=<"dist\latest.txt"

echo.
echo Who gets it? Type the Google email her phone uses for app updates.
echo For more than one person, separate the emails with commas. Nothing is saved.
set "TESTERS="
set /p "TESTERS=Email: "
if not defined TESTERS (
    echo No email given, so nothing was sent.
    goto :fail
)
set "TESTERS=!TESTERS: =!"
echo.
echo Sending !APK! to !TESTERS!
set "SURE="
set /p "SURE=Type Y to send it: "
if /i not "!SURE!"=="Y" (
    echo Nothing was sent.
    goto :fail
)
call firebase appdistribution:distribute "!APK!" --app "!APP_ID!" --testers "!TESTERS!" --release-notes "A new look, better predictions and reminders, and easier updates."
if errorlevel 1 (
    echo.
    echo UPLOAD FAILED. Scroll up to see the error.
    goto :fail
)
echo.
echo SENT. She opens the app, still called P-Tracker there, taps Update, then Install. Her data stays.
echo From now on, push to GitHub to update her phone. You can delete this script then.
echo.
pause
exit /b 0

:fail
echo.
pause
exit /b 1
