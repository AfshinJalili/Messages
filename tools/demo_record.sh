#!/usr/bin/env bash
# Records the demo scenarios of one part on the running emulator. See demo-recording.yml.
set -uo pipefail
part=$1
APP=com.afsh.messages.debug
out=.scratch/demo; mkdir -p $out
export PATH="$ANDROID_HOME/platform-tools:$PATH"
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; adb shell svc power stayon true
adb uninstall $APP >/dev/null 2>&1
adb install -r -g app/build/outputs/apk/debug/*.apk && adb install -r -g app/build/outputs/apk/androidTest/debug/*.apk
adb shell cmd role add-role-holder android.app.role.SMS $APP 0
adb shell appops set $APP SYSTEM_ALERT_WINDOW allow
adb shell appops set $APP SCHEDULE_EXACT_ALARM allow
adb shell wm size 720x1600; adb shell wm density 300
adb shell cmd locale set-app-locales $APP --user 0 --locales fa-IR
adb shell settings put global heads_up_notifications_enabled 1
adb shell settings put system screen_off_timeout 1800000
# A clean status bar: a fixed clock, full signal and battery, no other icons.
adb shell settings put global sysui_demo_allowed 1
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell mkdir -p /sdcard/Documents/Backups
adb logcat -c
adb shell am instrument --user 0 -w -r -e class com.afsh.messages.demo.Demo$part $APP.test/androidx.test.runner.AndroidJUnitRunner > $out/instrument.txt
grep -E "INSTRUMENTATION_STATUS: (test|stack)=|^OK|^FAILURES|Tests run|not on|Not on" $out/instrument.txt | sort | uniq | cut -c1-300 | head -80
adb pull /sdcard/demo $out/ || true
adb pull /sdcard/Android/data/$APP/files $out/fail >/dev/null 2>&1 || true
adb exec-out screencap -p > $out/last.png
adb shell ls -l /sdcard/Documents > $out/documents.txt
adb pull /sdcard/Documents $out/documents >/dev/null 2>&1 || true
adb logcat -d | grep -E "AndroidRuntime|DEMO|FATAL|MessagesExporter|WeeklyBackup" | tail -600 > $out/logcat.txt
exit 0
