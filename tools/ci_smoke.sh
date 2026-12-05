#!/usr/bin/env bash
# CI: installs an R8-shrunk APK (nightly or release) on the booted emulator, makes it the default
# SMS app, opens it, and fails if it crashes or dies while it loads the inbox. Assembling a
# release build never runs it, so a class R8 removed that reflection, serialization or the
# manifest still needs only shows up here, or on users' phones.
# Usage: tools/ci_smoke.sh APK PACKAGE
set -euo pipefail

apk=$1
pkg=$2
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
export PATH="$SDK/platform-tools:$PATH"

# Never touch a real phone.
[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || { echo "refusing: not an emulator"; exit 1; }
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true

adb install -r -g "$apk" >/dev/null
adb shell cmd role add-role-holder android.app.role.SMS "$pkg" 0
adb logcat -b crash -c
adb shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1 >/dev/null

resumed() { adb shell dumpsys activity activities | grep -E "(mResumedActivity|topResumedActivity).*$pkg/" >/dev/null; }
for _ in $(seq 60); do resumed && break; sleep 1; done
resumed || { echo "::error::$pkg never reached the foreground"; adb logcat -d -b crash; exit 1; }
# The first launch reconciles the inbox from the provider in the background; give it time to run.
sleep 15

crashes=$(adb logcat -d -b crash | grep -c "Process: $pkg" || true)
pid=$(adb shell pidof "$pkg" | tr -d '\r' || true)
if [ "$crashes" != 0 ] || [ -z "$pid" ]; then
  echo "::error::$pkg crashed or died after launch"
  adb logcat -d -b crash
  exit 1
fi
echo "== $pkg started and stayed up"
