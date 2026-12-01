@echo off
rem Windows: build.bat [build|test|run|clean] [program options]   (the work is done by Build.java)
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 (
  echo Java was not found. Install a JDK version 17 or newer and open a new window.
  exit /b 1
)
java Build.java %*
exit /b %errorlevel%
