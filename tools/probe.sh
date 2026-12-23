#!/usr/bin/env bash
# Lists real sizes and file layouts of the candidate models used in the app catalog.
set -u
R=repos/k2-fsa/sherpa-onnx/releases/tags
echo "== TTS"; gh api "$R/tts-models" --jq .id > id; gh api --paginate "repos/k2-fsa/sherpa-onnx/releases/$(cat id)/assets?per_page=100" --jq '.[]|"\(.size) \(.name)"' | grep -Ei 'ar_JO|en_US-(lessac|amy|ryan|libritts_r)|en_GB|kokoro|nabra|kitten|supertonic|pocket|zipvoice|vocos|inflect|lexicon|english-tn|arab|catt' 
echo "== ASR"; gh api "$R/asr-models" --jq .id > id; gh api --paginate "repos/k2-fsa/sherpa-onnx/releases/$(cat id)/assets?per_page=100" --jq '.[]|"\(.size) \(.name)"' | grep -Ei 'whisper|moonshine|-ar|arab|cohere|qwen3|nemotron|omni|parakeet-(tdt|unified)|vad|zipformer-en-20M|streaming-zipformer-en' | grep -vi qnn 
echo "== DENOISE"; gh api "$R/speech-enhancement-models" --jq '.assets[]|"\(.size) \(.name)"'
echo "== AAR"; gh api "$R/v2.0.4" --jq '.assets[]|select(.name|test("aar|android"))|"\(.size) \(.name)"'
for m in marwanelamami/nabra-82m-sherpa-onnx moonbox-dev/OpenVoiceV2-ONNX onnx-community/chatterbox-multilingual-ONNX csukuangfj/sherpa-onnx-moonshine-base-ar-quantized-2026-02-27 ; do echo "== HF $m"; curl -s "https://huggingface.co/api/models/$m/tree/main?recursive=true" | jq -r '.[]|select(.type=="file")|"\(.size) \(.path)"' | head -40; curl -s "https://huggingface.co/api/models/$m" | jq -c '{license:.cardData.license,gated,language:.cardData.language}'; done
echo "== HF search"; for q in "zipvoice arabic" "sherpa-onnx arabic" "openvoice onnx" "pocket-tts onnx" "chatterbox onnx" "arabic tts onnx"; do echo "-- $q"; curl -s -G https://huggingface.co/api/models --data-urlencode "search=$q" -d limit=15 | jq -r '.[].id'; done
echo "== OV pipeline"; for f in README.md; do curl -sL https://huggingface.co/moonbox-dev/OpenVoiceV2-ONNX/raw/main/$f | head -150; done
P=$(curl -s "https://huggingface.co/api/models/moonbox-dev/OpenVoiceV2-ONNX/tree/main?recursive=true" | jq -r '.[].path' | grep pipeline.py | head -1); echo "$P"; curl -sL "https://huggingface.co/moonbox-dev/OpenVoiceV2-ONNX/raw/main/$P"
echo "== MAVEN"; curl -s https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/maven-metadata.xml | grep '<version>' | tail -6
curl -sI https://jitpack.io/com/github/csukuangfj/piper-phonemize/piper-phonemize/v1.6.1/piper-phonemize-v1.6.1.aar | head -5
curl -sL -o s.aar https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar && unzip -l s.aar
mkdir x && cd x && unzip -q ../s.aar && readelf -V jni/arm64-v8a/libsherpa-onnx-jni.so | grep -i vers_ | head; strings jni/arm64-v8a/libonnxruntime.so | grep -E '^1\.[0-9]+\.[0-9]+$' | head -3
