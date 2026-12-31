@echo off
setlocal
set "root=%~dp0.."
set "work=%TEMP%\atlas-verify-%RANDOM%-%RANDOM%"
mkdir "%work%" || exit /b 1
echo Verification copy and results in "%work%"
copy /y "%root%\pom.xml" "%work%\" >nul || exit /b 1
xcopy "%root%\src" "%work%\src\" /E /I /H /Q >nul || exit /b 1
pushd "%work%" || exit /b 1
call mvn --version || goto failed
call mvn clean verify %* > build.log 2>&1
if errorlevel 1 goto failed
findstr /C:"Tests run:" /C:"BUILD SUCCESS" build.log
git -c core.autocrlf=false diff --no-index --exit-code --stat -- "%root%\src" src || goto failed
fc /b "%root%\pom.xml" pom.xml >nul || goto failed
popd
exit /b 0
:failed
echo Verification failed or source changed. See "%work%\build.log"
if exist build.log findstr /L /C:"[ERROR]" build.log
popd
exit /b 1
