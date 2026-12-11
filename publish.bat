@echo off
setlocal
pushd "%~dp0" || exit /b 1
where go.exe >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Go is required to run the publisher.
    popd
    exit /b 1
)
rem Default: only upload the APK to pan. Add -update-manifest to change the app's JSON.
go run "%~dp0publish.go" %* -pan
set "PUBLISH_RESULT=%ERRORLEVEL%"
popd
exit /b %PUBLISH_RESULT%
