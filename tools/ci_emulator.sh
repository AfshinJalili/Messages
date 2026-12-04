#!/usr/bin/env bash
# CI: boot the test emulator while Gradle builds, so tools/verify.sh finds it ready.
# testing-build.yml caches the AVD with its quick-boot snapshot. On a cache miss this creates
# the AVD, cold boots it once to save the snapshot, then boots again from that snapshot.
# Returns once the emulator has finished booting; the emulator keeps running.
set -euo pipefail

SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
API=${API:-35}
AVD=ci-api$API
# Pinned so the AVD lands where testing-build.yml caches it; newer avdmanager defaults elsewhere.
export ANDROID_AVD_HOME=${ANDROID_AVD_HOME:-$HOME/.android/avd}
IMAGE="system-images;android-$API;google_apis;x86_64"
LOG=${EMULATOR_LOG:-emulator.log}
export PATH="$SDK/emulator:$SDK/platform-tools:$SDK/cmdline-tools/latest/bin:$PATH"
trap 'status=$?; [ $status = 0 ] || { echo "== failed after ${SECONDS}s; emulator log:"; tail -40 "$LOG" 2>/dev/null; }' EXIT
# The runner has 4 vCPUs. The emulator gets all of them: once it boots, the build is done.
flags=(-no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -camera-back none -cores 4)

wait_for_boot() {
  timeout 300 adb wait-for-device || { echo "emulator did not connect to adb"; exit 1; }
  local deadline=$((SECONDS + 600))
  until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
    [ $SECONDS -lt $deadline ] || { echo "emulator did not finish booting"; exit 1; }
    sleep 2
  done
}

if [ ! -d "$SDK/system-images/android-$API/google_apis/x86_64" ] || [ ! -x "$SDK/emulator/emulator" ]; then
  echo "== installing $IMAGE"
  { yes 2>/dev/null || true; } | sdkmanager --sdk_root="$SDK" emulator "$IMAGE" >/dev/null
  echo "== installed in ${SECONDS}s"
fi
adb start-server >/dev/null

if [ ! -f "$ANDROID_AVD_HOME/$AVD.ini" ]; then
  echo "== creating $AVD and its quick-boot snapshot"
  mkdir -p "$ANDROID_AVD_HOME"
  echo no | avdmanager create avd -n "$AVD" -k "$IMAGE" -d pixel_7 >/dev/null
  emulator -avd "$AVD" "${flags[@]}" >>"$LOG" 2>&1 &
  wait_for_boot
  # A clean exit writes the default_boot snapshot that later boots load.
  adb emu kill >/dev/null
  wait
  echo "== snapshot saved after ${SECONDS}s"
fi

echo "== booting $AVD"
emulator -avd "$AVD" -no-snapshot-save "${flags[@]}" >>"$LOG" 2>&1 &
wait_for_boot
echo "== $AVD booted in ${SECONDS}s"
