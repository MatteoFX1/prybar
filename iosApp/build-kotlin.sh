#!/bin/sh
# Xcode runs this before compiling: it builds the shared Kotlin code (screens and logic) into Shared.framework.
set -e
cd "$SRCROOT/.."
# Java: use JAVA_HOME if set, else the Mac's Java 17 (Homebrew), else whatever java_home finds.
if [ -z "$JAVA_HOME" ]; then
  for j in /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home "$(/usr/libexec/java_home -v 17 2>/dev/null)"; do
    if [ -n "$j" ] && [ -x "$j/bin/java" ]; then export JAVA_HOME="$j"; break; fi
  done
fi
if [ -n "$PRYBAR_SKIP_KOTLIN" ]; then
  echo "Skipping the Kotlin build."
  exit 0
fi
./gradlew :shared:embedAndSignAppleFrameworkForXcode
