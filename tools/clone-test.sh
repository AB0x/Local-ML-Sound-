#!/usr/bin/env bash
P=com.ab0x.localmlsound
adb install -r -g app/build/outputs/apk/debug/app-debug.apk && adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell settings put global hide_error_dialogs 1; adb logcat -G 16M; adb logcat -c
for t in a_everyRatePlays a_recentTestsExpire a_microphone b_arabicVoice c_pocket d_zipvoice; do echo "== $t"; adb shell am instrument -w -r -e class $P.CloneFlowTest#$t $P.test/androidx.test.runner.AndroidJUnitRunner | grep -vE '^INSTRUMENTATION_STATUS: (id|numtests|class|current|stream)=|STATUS_CODE: 1' | tee -a out.txt | cut -c1-900 | head -40; done
adb logcat -d | grep -E 'LMSTEST|AndroidRuntime|FATAL|DEBUG  *:|libc *:|ForegroundService' | cut -c1-400 | head -150
! grep -qE 'STATUS_CODE: -[12]|INSTRUMENTATION_FAILED|Process crashed' out.txt
