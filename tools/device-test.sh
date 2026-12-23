#!/usr/bin/env bash
# Runs on the emulator: real models first, then every screen.
P=com.ab0x.localmlsound
adb install -r -g app/build/outputs/apk/debug/app-debug.apk && adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell settings put global hide_error_dialogs 1; adb logcat -G 16M; adb logcat -c
calm() { adb shell am force-stop com.google.android.apps.nexuslauncher; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null; } # the emulator's own launcher sometimes hangs and covers the app
run() { calm; adb shell am instrument -w -r -e class $P.$1 $P.test/androidx.test.runner.AndroidJUnitRunner | grep -vE '^INSTRUMENTATION_STATUS: (id|numtests|class|current|stream)=|STATUS_CODE: 1' | tee -a out.txt | cut -c1-600; }
run RealModelTest; run CloneFlowTest; run ScreensTest
adb shell dumpsys activity exit-info $P | grep -E 'timestamp|reason|description|pss' | head -24
adb logcat -d | grep -E 'LMSTEST|FATAL|E AndroidRuntime|sherpa-onnx|Fatal signal|F DEBUG|lowmemorykiller.*localml|Abort message' | cut -c1-900 > device.log; grep LMSTEST device.log | sed 's/.*LMSTEST *: //'
grep -E 'FATAL|AndroidRuntime|Fatal signal|F DEBUG|lowmemorykiller|Abort' device.log | head -60
mkdir -p shots; adb pull /sdcard/Android/data/$P/files/shots/. shots/ >/dev/null; ls shots | wc -l
! grep -qE 'STATUS_CODE: -[12]|INSTRUMENTATION_FAILED|Process crashed' out.txt && [ "$(grep -c '^OK (' out.txt)" = 3 ]
