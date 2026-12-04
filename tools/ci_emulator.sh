#!/usr/bin/env bash
# CI: boot the test emulator while Gradle builds, so tools/verify.sh finds it ready.
#
# testing-build.yml restores the emulator cache directory: the emulator, the system image, the AVD
# with its quick-boot snapshot, and the adb key the snapshot trusts. The runner has none of them.
# Without the cache, this installs the emulator and image, creates the AVD, cold boots once to save
# the snapshot, and copies all of it into that directory before the test boot changes the AVD, so
# the workflow can save a clean copy. A snapshot only loads in the emulator that wrote it, so the
# two are cached together.
# Returns once the emulator has finished booting; the emulator keeps running.
set -euo pipefail

SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
API=${API:-35}
AVD=ci-api$API
IMAGE="system-images;android-$API;google_apis;x86_64"
IMAGE_DIR=$SDK/system-images/android-$API/google_apis/x86_64
# testing-build.yml caches this directory as ~/.cache/afsh-emulator.
CACHE=${EMULATOR_CACHE:-$HOME/.cache/afsh-emulator}
LOG=${EMULATOR_LOG:-emulator.log}
# Pinned so the AVD lands in one known place; newer avdmanager defaults elsewhere.
export ANDROID_AVD_HOME=$HOME/.android/avd
export PATH="$SDK/emulator:$SDK/platform-tools:$SDK/cmdline-tools/latest/bin:$PATH"
trap 'status=$?; [ $status = 0 ] || { echo "== failed after ${SECONDS}s; emulator log:"; tail -40 "$LOG" 2>/dev/null; }' EXIT
# The runner has 4 vCPUs. The emulator gets all of them: once it boots, the build is done.
flags=(-no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -camera-back none -cores 4)

wait_for_boot() {
  timeout 300 adb wait-for-device || { echo "emulator did not connect to adb"; exit 1; }
  local deadline=$((SECONDS + 600))
  until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
    [ $SECONDS -lt $deadline ] || { echo "emulator did not finish booting"; exit 1; }
    sleep 1
  done
}

# Google apps keep the first boot busy for minutes. A snapshot saved before that work ends would
# replay it in every test run, so wait (up to 10 minutes) until the guest's 1-minute load average
# stays under 1 for three samples in a row.
settle() {
  local quiet=0 load
  for _ in $(seq 60); do
    load=$(adb shell cat /proc/loadavg | cut -d' ' -f1)
    echo "   load $load at ${SECONDS}s"
    if awk -v l="$load" 'BEGIN { exit !(l < 1) }'; then quiet=$((quiet + 1)); else quiet=0; fi
    [ $quiet -lt 3 ] || { echo "== settled at load $load after ${SECONDS}s"; return; }
    sleep 10
  done
  echo "== still at load $load after ${SECONDS}s; saving the snapshot anyway"
}

mkdir -p "$ANDROID_AVD_HOME" "$(dirname "$IMAGE_DIR")"
if [ -d "$CACHE/avd" ]; then
  echo "== using the cached emulator, image and AVD"
  # Same filesystem, so these moves are instant. The emulator and image are only read, so they stay links.
  rm -rf "$SDK/emulator" "$IMAGE_DIR"
  ln -s "$CACHE/emulator" "$SDK/emulator"
  ln -s "$CACHE/image" "$IMAGE_DIR"
  mv "$CACHE/avd/"* "$ANDROID_AVD_HOME/"
  cp "$CACHE"/adbkey* "$HOME/.android/"
  adb start-server >/dev/null
else
  if [ ! -d "$IMAGE_DIR" ] || [ ! -x "$SDK/emulator/emulator" ]; then
    echo "== installing $IMAGE"
    { yes 2>/dev/null || true; } | sdkmanager --sdk_root="$SDK" emulator "$IMAGE" >/dev/null
    echo "== installed after ${SECONDS}s"
  fi
  adb start-server >/dev/null
  echo "== creating $AVD and its quick-boot snapshot"
  echo no | avdmanager create avd -n "$AVD" -k "$IMAGE" -d pixel_7 >/dev/null
  emulator -avd "$AVD" "${flags[@]}" >>"$LOG" 2>&1 &
  wait_for_boot
  settle
  # A clean exit writes the default_boot snapshot that later boots load.
  adb emu kill >/dev/null
  wait
  echo "== snapshot saved after ${SECONDS}s"
  rm -rf "$CACHE" && mkdir -p "$CACHE/avd"
  cp -a "$SDK/emulator/." "$CACHE/emulator"
  cp -a "$IMAGE_DIR/." "$CACHE/image"
  cp -a "$ANDROID_AVD_HOME/$AVD.ini" "$ANDROID_AVD_HOME/$AVD.avd" "$CACHE/avd/"
  cp "$HOME/.android"/adbkey* "$CACHE/"
  echo "== cache prepared after ${SECONDS}s"
fi

echo "== booting $AVD"
emulator -avd "$AVD" -no-snapshot-save "${flags[@]}" >>"$LOG" 2>&1 &
wait_for_boot
echo "== $AVD booted after ${SECONDS}s"
