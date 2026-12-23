#!/usr/bin/env bash
# MediaPipe text-to-speech: which Android package, which CPU types, which Kotlin calls.
B=https://dl.google.com/android/maven2/com/google/mediapipe/tasks-audio; V=$(curl -s $B/maven-metadata.xml | grep -oE '<version>[^<]+' | sed 's/<version>//' | sort -V | tail -1); echo "VER $V"
curl -s $B/$V/tasks-audio-$V.pom | grep -A3 '<dependency>' | grep -E 'groupId|artifactId|version' | tr -d '\n '; echo
curl -sL -o a.aar $B/$V/tasks-audio-$V.aar; unzip -l a.aar | grep -vE 'res/' | head -30; mkdir a; cd a; unzip -q ../a.aar; cat AndroidManifest.xml
J='com.google.mediapipe.tasks.audio.texttospeech'; unzip -l classes.jar | grep -o 'com/google/mediapipe/tasks/audio/texttospeech/[A-Za-z$]*.class' | grep -v '\$[0-9a-z]' 
for c in TextToSpeech TextToSpeechOptions SynthesisOptions AudioResult VoiceInfo; do javap -cp classes.jar $J.$c 2>/dev/null; done
D=https://dl.google.com/android/maven2/com/google/mediapipe/tasks-core; W=$(curl -s $D/maven-metadata.xml | grep -oE '<version>[^<]+' | sed 's/<version>//' | sort -V | tail -1); curl -sL -o c.aar $D/$W/tasks-core-$W.aar; mkdir c; cd c; unzip -q ../c.aar; echo "CORE $W"; ls -R jni 2>/dev/null; cat AndroidManifest.xml; javap -cp classes.jar 'com.google.mediapipe.tasks.core.BaseOptions$Builder'
