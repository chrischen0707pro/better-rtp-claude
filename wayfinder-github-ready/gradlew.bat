@echo off
setlocal EnableExtensions
for /f "tokens=3" %%v in ('java -XshowSettings:properties -version 2^>^&1 ^| findstr "java.specification.version"') do set "JAVA_MAJOR=%%v"
if not defined JAVA_MAJOR (
  echo Java was not found. Install a JDK 25 or newer and try again.
  exit /b 1
)
if %JAVA_MAJOR% LSS 25 (
  echo Minecraft 26.2 requires Java 25 or newer. Your current Java is too old.
  echo Install JDK 25, set JAVA_HOME, and run this script again.
  exit /b 1
)
set "GRADLE_VERSION=9.5.1"
set "GRADLE_HOME=%USERPROFILE%\.gradle\wayfinder\gradle-%GRADLE_VERSION%"
set "GRADLE_ZIP=%USERPROFILE%\.gradle\wayfinder\gradle-%GRADLE_VERSION%-bin.zip"
if not exist "%GRADLE_HOME%\bin\gradle.bat" (
  if not exist "%USERPROFILE%\.gradle\wayfinder" mkdir "%USERPROFILE%\.gradle\wayfinder"
  echo Downloading Gradle %GRADLE_VERSION%...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '%GRADLE_ZIP%'"
  if errorlevel 1 exit /b 1
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Expand-Archive -LiteralPath '%GRADLE_ZIP%' -DestinationPath '%USERPROFILE%\.gradle\wayfinder' -Force"
  if errorlevel 1 exit /b 1
)
call "%GRADLE_HOME%\bin\gradle.bat" %*
exit /b %ERRORLEVEL%
