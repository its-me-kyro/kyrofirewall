@echo off
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle 8.13 is not installed or not on PATH.
  echo Install Gradle 8.13 or open this project in Android Studio and sync Gradle.
  exit /b 1
)
gradle %*
