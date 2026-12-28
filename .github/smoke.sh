mkdir -p smoke
P=app.androidfarming
adb install -g app/build/outputs/apk/debug/app-debug.apk
adb root; sleep 5; adb wait-for-device
adb logcat -c
shot(){ sleep "$2"; adb exec-out screencap -p > smoke/$1.png; adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml > smoke/$1.xml; }
adb shell am start -W -n $P/.DesktopActivity; shot computer 6
adb shell input keyevent BACK; sleep 2
adb shell am start -W -n $P/.DesktopActivity; shot computer2 5
adb shell am start -W -n $P/.HistoryActivity; shot history 5
adb shell am start -W -n $P/.MainActivity; shot main 5
adb logcat -d > smoke/logcat.txt
echo "---- crashes ----"
grep -A30 'FATAL EXCEPTION' smoke/logcat.txt || echo "NO FATAL EXCEPTION"
for f in smoke/*.xml; do echo "== $f"; grep -o 'text="[^"]\+"' $f | tr '\n' ' '; echo; done
