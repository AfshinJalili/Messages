#!/usr/bin/env bash
# Host checks, build, emulator instrumentation and screenshots. Runs locally and in CI.
# Usage: tools/verify.sh [TestClass ...]   (HEADLESS=0 shows the emulator, API/AVD override the image,
# SHARD_COUNT/SHARD_INDEX run one hash-based shard of the selected tests, as CI does)
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
API=${API:-35}
AVD=${AVD:-openline-api$API}
IMAGE="system-images;android-$API;google_apis;x86_64"
APP=com.afsh.messages.debug
RUNNER=$APP.test/androidx.test.runner.AndroidJUnitRunner
export PATH="$SDK/emulator:$SDK/platform-tools:$SDK/cmdline-tools/latest/bin:$PATH"

branch=$(git rev-parse --abbrev-ref HEAD)
out=.scratch/qa/${branch//\//-}
rm -rf "$out" && mkdir -p "$out/screenshots"

failed=()
# CI's fast-checks job runs the host checks, so the emulator shards skip them.
if [ "${VERIFY_SKIP_HOST_CHECKS:-}" = 1 ]; then
  echo "== host checks (skipped; VERIFY_SKIP_HOST_CHECKS=1)"
else
  echo "== host checks"
  for check in tests/check_*.py; do
    name=$(basename "$check" .py); name=${name#check_}; name=${name//_/-}
    python3 "$check" > "$out/$name.txt" 2>&1 || { failed+=("$name"); tail -1 "$out/$name.txt"; }
  done
fi

# CI builds assembleDebug, assembleDebugAndroidTest and testDebugUnitTest before this
# script so the emulator step does not pay for Gradle twice. Local runs still build here.
if [ "${VERIFY_SKIP_BUILD:-}" = 1 ]; then
  echo "== build (skipped; VERIFY_SKIP_BUILD=1)"
  echo "== unit tests (skipped; VERIFY_SKIP_BUILD=1)"
else
  echo "== build"
  ./gradlew -q :app:assembleDebug :app:assembleDebugAndroidTest

  echo "== unit tests"
  ./gradlew -q :app:testDebugUnitTest || failed+=(unit-tests)
fi

emulators() { adb devices | awk '/^emulator-[0-9]+\tdevice/{print $1}'; }
matching() { for e in $(emulators); do [ "$(adb -s "$e" emu avd name 2>/dev/null | head -n1 | tr -d '\r')" = "$AVD" ] && echo "$e"; done; true; }
serial=$(matching | head -n1)
[ -z "$serial" ] && [ -n "${CI:-}" ] && serial=$(emulators | head -n1)
if [ -z "$serial" ]; then
  if [ ! -d "$SDK/system-images/android-$API/google_apis/x86_64" ] || [ ! -x "$SDK/emulator/emulator" ]; then
    echo "== installing $IMAGE"
    { yes || true; } | sdkmanager --sdk_root="$SDK" emulator platform-tools "$IMAGE" >/dev/null
  fi
  if ! avdmanager list avd -c | grep -qx "$AVD"; then
    echo "== creating AVD $AVD"
    echo no | avdmanager create avd -n "$AVD" -k "$IMAGE" -d pixel_7 >/dev/null
  fi
  echo "== booting $AVD"
  flags=(-no-snapshot-save -no-audio -no-boot-anim -gpu swiftshader_indirect)
  [ "${HEADLESS:-1}" = 1 ] && flags+=(-no-window)
  emulator -avd "$AVD" "${flags[@]}" >"$out/emulator.log" 2>&1 &
  for _ in $(seq 120); do serial=$(matching | head -n1); [ -n "$serial" ] && break; sleep 2; done
  [ -n "$serial" ] || { echo "emulator did not start, see $out/emulator.log"; exit 1; }
fi
export ANDROID_SERIAL=$serial
adb wait-for-device
deadline=$((SECONDS + ${BOOT_TIMEOUT:-600}))
until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
  [ $SECONDS -lt $deadline ] || { echo "emulator did not finish booting"; [ -f "$out/emulator.log" ] && tail -20 "$out/emulator.log"; exit 1; }
  sleep 2
done

# Never touch a real phone: the target must report itself as an emulator.
[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || { echo "refusing: $serial is not an emulator"; exit 1; }
sdk=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
[ "$sdk" = "$API" ] || { echo "refusing: $serial runs API $sdk, expected $API (delete or rename AVD $AVD)"; exit 1; }

echo "== preparing $serial"
for s in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $s 0; done
# A slow software-rendered emulator often reports the launcher as not responding; that system
# dialog would sit over every screenshot. Hide error dialogs and close any already shown.
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
# A screen that sleeps mid-run brings the keyguard back: AppPresence then reports Locked, notification
# checks change behaviour and screenshots turn black. Keep it on while plugged in, for the whole run.
adb shell svc power stayon true
# Cached AVD snapshots may retain an older APK signed with a different debug key.
adb shell cmd role remove-role-holder --user 0 android.app.role.SMS "$APP" 2>/dev/null || true
adb shell pm uninstall --user 0 "$APP" >/dev/null 2>&1 || true
adb shell pm uninstall --user 0 "$APP.test" >/dev/null 2>&1 || true
adb uninstall "$APP" >/dev/null 2>&1 || true
adb uninstall "$APP.test" >/dev/null 2>&1 || true
adb install -r -g app/build/outputs/apk/debug/*.apk >/dev/null
adb install -r -g app/build/outputs/apk/androidTest/debug/*.apk >/dev/null
if [ "$sdk" -ge 29 ]; then adb shell cmd role add-role-holder android.app.role.SMS $APP 0
else adb shell settings put secure sms_default_application $APP; adb shell appops set $APP WRITE_SMS allow; fi
adb shell run-as $APP rm -rf files/screenshots
adb shell rm -rf /data/local/tmp/recordings

classes=()
for c in "$@"; do classes+=("com.afsh.messages.$c"); done
args=()
[ ${#classes[@]} -gt 0 ] && args=(-e class "$(IFS=,; echo "${classes[*]}")")
shard=
if [ -n "${SHARD_COUNT:-}" ]; then
  args+=(-e numShards "$SHARD_COUNT" -e shardIndex "${SHARD_INDEX:?SHARD_INDEX is required with SHARD_COUNT}")
  shard=" (shard $SHARD_INDEX of $SHARD_COUNT)"
fi

echo "== instrumenting ${*:-all classes}$shard"
# Line-buffered so CI logs show each test as it runs, not all of them at the end.
adb shell am instrument --user 0 -w -r "${args[@]}" $RUNNER | tee "$out/instrument.txt" \
  | grep --line-buffered -E "^(OK|FAILURES|Tests run)|INSTRUMENTATION_STATUS: test=" \
  | awk '$0 != last { print; fflush() } { last = $0 }' || true
adb exec-out "run-as $APP sh -c 'cd files/screenshots && tar cf - .'" | tar xf - -C "$out/screenshots" 2>/dev/null || true
# Videos of flows, from the checks that make them (ScreenRecording.kt).
adb pull /data/local/tmp/recordings "$out/" >/dev/null 2>&1 || true
adb logcat -d > "$out/logcat.txt"

echo "== results in $out ($(ls "$out/screenshots" | wc -l) screenshots)"
if grep -q "^OK (" "$out/instrument.txt"; then grep "^OK (" "$out/instrument.txt"; else
  failed+=(instrumentation); grep -E "^(FAILURES|Tests run)" "$out/instrument.txt" || tail -20 "$out/instrument.txt"
  # Each failure's test and the head of its trace, so CI logs say what broke.
  awk '/^INSTRUMENTATION_STATUS: test=/ { test = $0 } /^INSTRUMENTATION_STATUS: stack=/ { print test; n = 8 } n > 0 { print; n-- }' "$out/instrument.txt"; fi
[ ${#failed[@]} -eq 0 ] || { echo "FAILED: ${failed[*]}"; exit 1; }
echo PASSED
