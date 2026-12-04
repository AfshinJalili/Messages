#!/usr/bin/env bash
# CI: the test emulator for testing-build.yml, in two background steps so neither waits on Gradle.
#
#   tools/ci_emulator.sh fetch   Downloads the pinned emulator and system image from Google and
#                                checks their SHA-1. The runner has neither.
#   tools/ci_emulator.sh boot    Boots the AVD from its quick-boot snapshot and returns once the
#                                emulator has finished booting; the emulator keeps running.
#
# The workflow caches the AVD, its snapshot and the adb key the snapshot trusts in the emulator
# cache directory. Without them, boot creates the AVD from tools/ci_emulator_config.ini, cold
# boots, waits for the first-boot work to finish, saves the snapshot, and copies the AVD into that
# directory before the test boot changes it, so the workflow can save a clean copy. A snapshot
# only loads in the emulator build and image that wrote it, so both are pinned here and the cache
# key hashes this file.
set -euo pipefail

SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
export ANDROID_HOME=$SDK ANDROID_SDK_ROOT=$SDK
REPO=https://dl.google.com/android/repository
EMULATOR_ZIP=emulator-linux_x64-16970787.zip # emulator 37.3.10, stable channel
EMULATOR_SHA1=5f7314368fc6c05c937f6991bb4106214dc389e7
IMAGE_ZIP=sys-img/google_apis/x86_64-35_r09.zip # system-images;android-35;google_apis;x86_64 r09
IMAGE_SHA1=0103e6dab21290c4b9d16550a3ce99476f884eef
IMAGE_DIR=$SDK/system-images/android-35/google_apis/x86_64
AVD=ci-api35
# testing-build.yml caches this directory as ~/.cache/afsh-emulator.
CACHE=${EMULATOR_CACHE:-$HOME/.cache/afsh-emulator}
LOG=${EMULATOR_LOG:-emulator.log}
# Pinned so the AVD lands in one known place.
export ANDROID_AVD_HOME=$HOME/.android/avd
export PATH="$SDK/emulator:$SDK/platform-tools:$PATH"
flags=(-no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -camera-back none -cores 4)

# Downloads, checks and extracts one archive from Google's SDK repository: get ZIP SHA1 DIR UNZIP.
# aria2c (eight connections) and 7z (a faster inflater than unzip) both come with the runner.
# The emulator keeps unzip, which restores its executable bits.
get() {
  local tmp start=$SECONDS
  tmp=$(mktemp -d)
  aria2c -q -x 8 -s 8 -k 16M --checksum="sha-1=$2" -d "$tmp" -o archive.zip "$REPO/$1"
  local fetched=$SECONDS
  case $4 in
    7z) 7z x -y -bd -o"$3" "$tmp/archive.zip" >/dev/null ;;
    unzip) unzip -q "$tmp/archive.zip" -d "$3" ;;
  esac
  rm -r "$tmp"
  echo "== $1: downloaded in $((fetched - start))s, extracted in $((SECONDS - fetched))s"
}

fetch() {
  rm -rf "$SDK/emulator" "$IMAGE_DIR"
  mkdir -p "$(dirname "$IMAGE_DIR")"
  get "$EMULATOR_ZIP" "$EMULATOR_SHA1" "$SDK" unzip &
  local emulator=$!
  get "$IMAGE_ZIP" "$IMAGE_SHA1" "$(dirname "$IMAGE_DIR")" 7z &
  local image=$!
  wait $emulator && wait $image
  echo "== emulator and image ready after ${SECONDS}s"
}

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

boot() {
  trap 'status=$?; [ $status = 0 ] || { echo "== failed after ${SECONDS}s; emulator log:"; tail -40 "$LOG" 2>/dev/null; }' EXIT
  mkdir -p "$ANDROID_AVD_HOME"
  if [ -d "$CACHE/avd" ]; then
    echo "== using the cached AVD"
    mv "$CACHE/avd/"* "$ANDROID_AVD_HOME/"
    cp "$CACHE"/adbkey* "$HOME/.android/"
    adb start-server >/dev/null
  else
    adb start-server >/dev/null
    echo "== creating $AVD and its quick-boot snapshot"
    mkdir -p "$ANDROID_AVD_HOME/$AVD.avd"
    printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-35\n' "$ANDROID_AVD_HOME/$AVD.avd" > "$ANDROID_AVD_HOME/$AVD.ini"
    grep -v '^#' "$(dirname "$0")/ci_emulator_config.ini" > "$ANDROID_AVD_HOME/$AVD.avd/config.ini"
    emulator -avd "$AVD" "${flags[@]}" >>"$LOG" 2>&1 &
    wait_for_boot
    settle
    # A clean exit writes the default_boot snapshot that later boots load.
    adb emu kill >/dev/null
    wait
    echo "== snapshot saved after ${SECONDS}s"
    rm -rf "$CACHE" && mkdir -p "$CACHE/avd"
    cp -a "$ANDROID_AVD_HOME/$AVD.ini" "$ANDROID_AVD_HOME/$AVD.avd" "$CACHE/avd/"
    cp "$HOME/.android"/adbkey* "$CACHE/"
    echo "== cache prepared after ${SECONDS}s"
  fi

  echo "== booting $AVD"
  emulator -avd "$AVD" -no-snapshot-save "${flags[@]}" >>"$LOG" 2>&1 &
  wait_for_boot
  echo "== $AVD booted after ${SECONDS}s"
}

case ${1:-} in
  fetch) fetch ;;
  boot) boot ;;
  *) echo "usage: $0 fetch|boot"; exit 2 ;;
esac
