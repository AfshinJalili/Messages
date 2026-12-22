#!/usr/bin/env bash
# Records the demo scenarios of one part on the running emulator. See demo-recording.yml.
set -uo pipefail
part=$1
APP=com.afsh.messages.debug
out=.scratch/demo; mkdir -p $out
export PATH="$ANDROID_HOME/platform-tools:$PATH"
adb shell settings put secure user_setup_complete 1
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; adb shell svc power stayon true
adb shell pm uninstall --user 0 $APP >/dev/null 2>&1; adb uninstall $APP >/dev/null 2>&1
adb install -r -g app/build/outputs/apk/debug/*.apk && adb install -r -g app/build/outputs/apk/androidTest/debug/*.apk
adb shell cmd role add-role-holder android.app.role.SMS $APP 0
adb shell appops set $APP SYSTEM_ALERT_WINDOW allow
adb shell wm size 720x1600; adb shell wm density 300
if [ "$part" = probe ]; then
  adb shell getprop | grep -iE "sim|multisim|radio|gsm" > $out/props.txt
  adb shell cmd phone help > $out/phone_help.txt 2>&1
  adb shell cmd phone get-sim-count > $out/simcount.txt 2>&1
  adb shell service list | grep -i radio >> $out/simcount.txt
  adb emu help sms > $out/emu.txt 2>&1; adb emu help >> $out/emu.txt 2>&1; adb emu help gsm >> $out/emu.txt 2>&1
  adb emu sms send +989121234567 "سلام، این یک پیام آزمایشی است" >> $out/emu.txt 2>&1
  sleep 4; adb shell content query --uri content://sms --projection address:body >> $out/emu.txt
fi
adb shell am instrument --user 0 -w -r -e class com.afsh.messages.demo.Demo$( [ "$part" = probe ] && echo Probe || echo "$part") $APP.test/androidx.test.runner.AndroidJUnitRunner | tee $out/instrument.txt | grep -E "test=|OK|FAIL|stack|Error" | uniq | head -100
adb shell ls -la /sdcard/demo
adb pull /sdcard/demo $out/ || true
adb exec-out screencap -p > $out/last.png
adb logcat -d | grep -E "AndroidRuntime|DEMO|screenrecord|afsh" | tail -400 > $out/logcat.txt
if [ "$part" = probe ]; then
  adb root; sleep 3; adb shell setprop persist.radio.multisim.config dsds; adb shell cmd phone set-sim-count 2 >> $out/simcount.txt 2>&1
  adb shell getprop persist.radio.multisim.config >> $out/simcount.txt
  adb shell stop; adb shell start; sleep 60; adb shell getprop | grep -iE "sim\.|multisim|gsm" > $out/props2.txt
  adb shell dumpsys isub | head -60 > $out/isub.txt
fi
exit 0
