#!/usr/bin/env bash
# Tries ways to split the screen, and prints what happened.
A=$ANDROID_HOME/platform-tools/adb; P=com.nagopy.android.aplin.foss
token=$(cat $HOME/.emulator_console_auth_token)
hinge() { printf 'auth %s\n%s\nquit\n' "$token" "$1" | timeout 5 nc localhost 5554 | tail -1; sleep 6; $A shell input keyevent WAKEUP; $A shell wm dismiss-keyguard; sleep 2; }
look() {
  echo "--- $1"
  $A shell dumpsys activity activities | grep -E "^ *\* Task\{.*visible=true|topResumedActivity|ResumedActivity:" | cut -c1-230
  $A shell uiautomator dump --windows /sdcard/w.xml > /dev/null 2>&1; $A pull /sdcard/w.xml w.xml > /dev/null 2>&1
  python3 - <<'P'
import re
s=open('w.xml',encoding='utf8').read(); d={}
for t,p,b in re.findall(r'text="([^"]*)"[^>]*?package="([^"]*)"[^>]*?bounds="([^"]*)"',s): d.setdefault(p,[b,[]]); d[p][1]+=[t] if t else []
for p,(b,t) in d.items(): print('  ui',p,b,t[:12])
P
  $A exec-out screencap -p > s.png
  python3 -c "
from PIL import Image as I; import base64
i=I.open('s.png').convert('RGB'); i.thumbnail((420,420)); i.save('s.jpg',quality=45); print('IMG $1',base64.b64encode(open('s.jpg','rb').read()).decode())"
}
start() { $A shell am start -W "$@" | tr '\n' ' '; echo; sleep 4; }
aplin="-n $P/com.nagopy.android.aplin.ui.main.MainActivity"
other="-a android.intent.action.MAIN -c android.intent.category.APP_CALENDAR"
clean() { $A shell am force-stop $P; $A shell am force-stop com.android.settings; $A shell input keyevent HOME; sleep 3; }
tapname() { # taps the first app of the first list
  xy=$(python3 - <<'P'
import re
for p,b in re.findall(r'text="com\.nagopy\.android\.aplin\.foss"[^>]*?package="([^"]*)"[^>]*?bounds="([^"]*)"',open('w.xml',encoding='utf8').read()):
    a=list(map(int,re.findall(r'\d+',b))); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
P
); echo "tap $xy"; [ -z "$xy" ] || $A shell input tap $xy; sleep 6; }
$A install -r app.apk; python3 -c 'import PIL' || sudo apt-get install -y -qq python3-pil
$A shell dumpsys activity service SystemUIService WMShell help | grep -iA25 split
for posture in fold unfold; do
  hinge $posture
  clean; start $other; start -f 0x10001000 $aplin; look "$posture-A-adjacent"; tapname; look "$posture-A-tapped"
  clean; start -f 0x10000000 $aplin; start -f 0x10001000 $other; look "$posture-B-adjacent"; tapname; look "$posture-B-tapped"
  clean; start $other; start -f 0x10000000 $aplin; $A shell input keycombination 117 113 21; sleep 4; look "$posture-C-keys"
done
hinge fold
clean; start $other; start -f 0x10000000 $aplin; $A shell input keyevent APP_SWITCH; sleep 4; look "D-recents"
clean; start $other; start -f 0x10000000 $aplin
id=$($A shell dumpsys activity activities | grep -oE "\* Task\{[^}]*#[0-9]+ [^}]*$P" | grep -oE '#[0-9]+' | head -1 | tr -d '#'); echo "task $id"
$A shell dumpsys activity service SystemUIService WMShell splitscreen moveToSideStage $id 1; sleep 4; look "E-shell"
true
