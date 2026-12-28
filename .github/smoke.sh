mkdir -p smoke
P=app.androidfarming
adb install -g app/build/outputs/apk/debug/app-debug.apk
adb root; sleep 5; adb wait-for-device
adb logcat -c
dump(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml; }
shot(){ sleep "$2"; adb exec-out screencap -p > smoke/$1.png; dump > smoke/$1.xml; echo "== $1"; grep -o 'text="[^"]\+"' smoke/$1.xml | tr '\n' ' '; echo
  python3 -c "from PIL import Image; i=Image.open('smoke/$1.png').convert('RGB'); i.thumbnail((900,900)); i.save('smoke/$1.jpg', quality=55)"; echo "B64 $1 $(base64 -w0 smoke/$1.jpg)" ; }
tap(){ xy=$(dump | tr '>' '\n' | grep -m1 -E "text=\"[^\"]*$1[^\"]*\"" | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/'); set -- $xy; adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); }
adb shell am start -W -n $P/.DesktopActivity; shot computer 6
tap 'facebook.com'; sleep 1; adb shell input text 'https://www.facebook.com/testpage'; sleep 1; adb shell input keyevent 66; sleep 2
shot typed 2
tap 'Start '; shot running 6
shot running2 25
tap 'Stop'; shot stopping 3
shot report 60
tap 'New order'; shot after 3
adb shell input keyevent BACK; sleep 2
adb shell am start -W -n $P/.HistoryActivity; shot history 5
adb shell am start -W -n $P/.MainActivity; sleep 4; tap 'Not now'; sleep 1; adb shell input tap 100 200; shot drawer 3
adb logcat -d > smoke/logcat.txt
echo "---- crashes ----"
grep -A30 'FATAL EXCEPTION' smoke/logcat.txt || echo "NO FATAL EXCEPTION"
