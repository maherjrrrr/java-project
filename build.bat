@echo off
rem Windows version of build.sh. Usage: build.bat [build|test|run] [program options]
setlocal
cd /d "%~dp0"
if not exist out mkdir out
javac -Xlint:all -d out src\main\java\trivnix\*.java || exit /b 1
if "%1"=="test" (
  javac -Xlint:all -cp out -d out src\test\java\trivnix\*.java || exit /b 1
  java -cp out trivnix.TestRunner docs\test-results.md
  exit /b %errorlevel%
)
if "%1"=="run" (
  shift
  java -cp out trivnix.Main %*
  exit /b %errorlevel%
)
echo Built into out
