#!/bin/bash
# Runs inside the emulator. Never aborts: always leaves a report in test-out/
OUT="$PWD/test-out"; mkdir -p "$OUT"
R="$OUT/report.txt"; : > "$R"
note() { echo "$*" | tee -a "$R"; }
snap() { adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null; }
ui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml 2>/dev/null | sed 's/></>\n</g' | grep -o 'text="[^"]\+"' | head -80 > "$OUT/$1_ui.txt"; }
top() { adb shell dumpsys activity activities 2>/dev/null | grep -E "topResumedActivity|mResumedActivity" | head -1 | sed 's/^ *//'; }
crashes() { adb logcat -d 2>/dev/null | grep -E "FATAL EXCEPTION|AndroidRuntime: |Process: com.norottube|Abort background activity|ActivityNotFound" | head -30; }

note "== device =="; note "$(adb shell getprop ro.build.version.release) / sdk $(adb shell getprop ro.build.version.sdk) / $(adb shell getprop ro.product.cpu.abi)"
adb shell settings put global window_animation_scale 0 >/dev/null 2>&1
adb install -r -g NoRotTube-universal.apk 2>&1 | tail -1 | tee -a "$R"
adb install -r -g Bridge.apk 2>&1 | tail -1 | tee -a "$R"
adb logcat -c

note ""; note "== TEST 1: open NoRot Tube directly (cold) =="
adb shell am start -n com.norottube.tv/com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity >/dev/null 2>&1
sleep 30
note "top: $(top)"; note "process alive: $(adb shell pidof com.norottube.tv)"
snap t1_direct; ui t1_direct
note "crashes:"; note "$(crashes)"

note ""; note "== TEST 2: dashboard API on :6767 =="
adb forward tcp:6767 tcp:6767 >/dev/null
note "login page http: $(curl -s -o /dev/null -w '%{http_code}' -m 10 http://localhost:6767/)"
note "wrong pin: $(curl -s -m 10 -X POST -d '{"pin":"1111"}' http://localhost:6767/api/login)"
TOKEN=$(curl -s -m 10 -X POST -d '{"pin":"0000"}' http://localhost:6767/api/login | python3 -c "import sys,json; print(json.load(sys.stdin).get('token',''))" 2>/dev/null)
note "token received: $([ -n "$TOKEN" ] && echo yes || echo NO)"
api() { curl -s -m 60 -H "X-Token: $TOKEN" "$@"; }
note "status: $(api http://localhost:6767/api/status)"
note "find 'Numberblocks': $(api 'http://localhost:6767/api/find?q=Numberblocks' | python3 -c "
import sys,json
d=json.load(sys.stdin); print('channels:',[(c['name'],c['channelId'],c['allowed']) for c in d['channels']][:4],'| videos:',len(d['videos']))" 2>&1)"
note "find '@officialalphablocks': $(api 'http://localhost:6767/api/find?q=%40officialalphablocks' | python3 -c "
import sys,json
d=json.load(sys.stdin); print([(c['name'],c['channelId'],c['allowed']) for c in d['channels']][:3])" 2>&1)"
note "find arabic (سبيستون): $(api 'http://localhost:6767/api/find?q=%D8%B3%D8%A8%D9%8A%D8%B3%D8%AA%D9%88%D9%86' | python3 -c "
import sys,json
d=json.load(sys.stdin); print([(c['name'],c['allowed']) for c in d['channels']][:3],len(d['videos']))" 2>&1)"
sleep 20
note "allowed list after id resolve: $(api http://localhost:6767/api/lists | python3 -c "
import sys,json
d=json.load(sys.stdin); print([(c['display'],c['id'] or '-') for c in d['allowed']])" 2>&1)"

note ""; note "== TEST 3: Bridge cold start (force-stop app, HOME, open Bridge like the tile) =="
adb shell am force-stop com.norottube.tv; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 3
adb logcat -c
adb shell monkey -p com.norottube.bridge -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 4; snap t3_bridge_early; note "top after 4s: $(top)"
sleep 25
note "top after 29s: $(top)"; note "NoRot process alive: $(adb shell pidof com.norottube.tv)"
snap t3_bridge; ui t3_bridge
note "crashes:"; note "$(crashes)"

note ""; note "== TEST 4: Bridge with a YouTube link (must open home, not the video) =="
adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell am force-stop com.norottube.tv; sleep 1; adb logcat -c
adb shell am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=dQw4w9WgXcQ" -n com.norottube.bridge/.RedirectActivity >/dev/null 2>&1
sleep 30
note "top: $(top)"; snap t4_link; ui t4_link
note "crashes:"; note "$(crashes)"

note ""; note "== TEST 5: app lock =="
adb forward tcp:6767 tcp:6767 >/dev/null
TOKEN=$(curl -s -m 10 -X POST -d '{"pin":"0000"}' http://localhost:6767/api/login | python3 -c "import sys,json; print(json.load(sys.stdin).get('token',''))" 2>/dev/null)
note "lock: $(api -X POST -d '{"locked":true}' http://localhost:6767/api/applock)"
sleep 5; note "top while locked: $(top)"; snap t5_locked; ui t5_locked
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell am start -n com.norottube.tv/com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity >/dev/null 2>&1; sleep 8
note "top after relaunch while locked: $(top)"
note "unlock: $(api -X POST -d '{"locked":false}' http://localhost:6767/api/applock)"
sleep 4; note "top after unlock: $(top)"; snap t5_unlocked
note "crash report on dashboard: $(api http://localhost:6767/api/crash | head -c 600)"

adb logcat -d > "$OUT/logcat_full.txt" 2>/dev/null
note ""; note "== DONE =="
