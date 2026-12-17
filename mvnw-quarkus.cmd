@echo off
setlocal

set "REPOSITORY_ROOT=%~dp0"
set "MAVEN3_HOME=%REPOSITORY_ROOT%.mvn\maven3-home"
set "GLOBAL_SETTINGS=%MAVEN3_HOME%\conf\settings.xml"

if not exist "%GLOBAL_SETTINGS%" (
  echo Missing Quarkus Maven compatibility settings: %GLOBAL_SETTINGS% 1>&2
  endlocal & exit /b 2
)

rem SHIFT changes numbered parameters but preserves all original arguments for the wrapper.
set "AUTH_MODE="
set "PROFILE_ARG="
:scan_profiles
if "%~1"=="" goto run_maven
if "%~1"=="-Pauth-lite" set "AUTH_MODE=-Dddd4j.auth.lite=true"
if defined PROFILE_ARG if "%~1"=="auth-lite" set "AUTH_MODE=-Dddd4j.auth.lite=true"
set "PROFILE_ARG="
if "%~1"=="-P" set "PROFILE_ARG=1"
if "%~1"=="--activate-profiles" set "PROFILE_ARG=1"
shift
goto scan_profiles
:run_maven
call "%REPOSITORY_ROOT%mvnw.cmd" --install-settings "%GLOBAL_SETTINGS%" "-Dddd4j.maven.home=%MAVEN3_HOME%" %AUTH_MODE% %*
set "MAVEN_EXIT_CODE=%ERRORLEVEL%"
endlocal & exit /b %MAVEN_EXIT_CODE%
