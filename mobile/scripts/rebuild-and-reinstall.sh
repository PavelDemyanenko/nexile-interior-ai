#!/usr/bin/env bash
# Пересобирает debug APK, устанавливает его в эмулятор emulator-5554,
# настраивает adb reverse и запускает приложение.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK="/mnt/c/Users/Pavel/AppData/Local/Android/Sdk"
ADB="$SDK/platform-tools/adb.exe"
APK="$ROOT/androidApp/build/outputs/apk/debug/androidApp-debug.apk"
PKG="com.app.designgen"
ACTIVITY="$PKG/com.app.MainActivity"

cd "$ROOT"

echo "==> ./gradlew :androidApp:assembleDebug"
./gradlew :androidApp:assembleDebug

echo "==> adb install -r"
"$ADB" -s emulator-5554 install -r "$APK"

echo "==> adb reverse tcp:8080 tcp:8080"
"$ADB" -s emulator-5554 reverse tcp:8080 tcp:8080

echo "==> adb shell am start"
"$ADB" -s emulator-5554 logcat -c
"$ADB" -s emulator-5554 shell am start -n "$ACTIVITY"

sleep 3
PID=$("$ADB" -s emulator-5554 shell pidof "$PKG" 2>/dev/null || true)
if [ -n "$PID" ]; then
  echo "==> OK: $PKG запущен (pid $PID)"
  echo "==> adb reverse: emulator localhost:8080 → backend localhost:8080"
else
  echo "==> WARN: процесс $PKG не найден — проверь логи:"
  echo "    $ADB -s emulator-5554 logcat -d | grep -iE '$PKG|AndroidRuntime|FATAL'"
  exit 1
fi
