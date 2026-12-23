P=com.ab0x.localmlsound
adb root; sleep 3; adb install -r -g app/build/outputs/apk/debug/app-debug.apk && adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell settings put global hide_error_dialogs 1; adb logcat -G 32M; adb logcat -c
for n in 1 2 3 4 5; do echo "== round $n"; adb shell am instrument -w -r -e class $P.CloneFlowTest $P.test/androidx.test.runner.AndroidJUnitRunner | grep -E '^OK|FAILURES|shortMsg|STATUS: stack' | cut -c1-200; adb shell free -m | sed -n 2p; done
adb shell dumpsys activity exit-info $P | grep -E 'timestamp|reason|description|pss' | head -30
adb logcat -d | grep -E 'spoke|FATAL|Fatal signal|lowmemorykiller|Abort message|lmkd' | cut -c1-260 | tail -60
for t in $(adb shell ls /data/tombstones | grep -v pb | tr -d '\r'); do echo "== $t"; adb shell cat /data/tombstones/$t | sed -n 1,60p | cut -c1-200; done
