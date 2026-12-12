#!/usr/bin/env sh
if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle 8.13 is not installed or not on PATH." >&2
  echo "Install Gradle 8.13 or open this project in Android Studio and sync Gradle." >&2
  exit 1
fi
exec gradle "$@"
