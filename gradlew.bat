@echo off
setlocal
set GRADLE_VERSION=9.6
if "%GRADLE_USER_HOME%"=="" set GRADLE_USER_HOME=%USERPROFILE%\.gradle
set GRADLE_HOME_BASE=%GRADLE_USER_HOME%\ogx-bootstrap
set GRADLE_DIR=%GRADLE_HOME_BASE%\gradle-%GRADLE_VERSION%
set GRADLE_BIN=%GRADLE_DIR%\bin\gradle.bat
if not exist "%GRADLE_BIN%" (
  if not exist "%GRADLE_HOME_BASE%" mkdir "%GRADLE_HOME_BASE%"
  echo Downloading Gradle %GRADLE_VERSION%...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '%GRADLE_HOME_BASE%\gradle.zip'; Expand-Archive -Force '%GRADLE_HOME_BASE%\gradle.zip' '%GRADLE_HOME_BASE%'; Remove-Item '%GRADLE_HOME_BASE%\gradle.zip'"
  if errorlevel 1 exit /b 1
)
call "%GRADLE_BIN%" %*
endlocal
