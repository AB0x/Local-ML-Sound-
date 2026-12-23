#!/usr/bin/env bash
# Which accelerators are possible on a phone, and which ready-made speech models exist for them.
H=https://huggingface.co/api/models
for a in manaf11987 manaf Manaf manaf11987-ai; do echo "AUTHOR $a: $(curl -s "$H?author=$a&limit=50&full=true" | jq -r '[.[]|"\(.id) [\(.pipeline_tag)]"]|join(" ; ")')"; done
echo "SEARCH manaf: $(curl -s "$H?search=manaf&limit=60" | jq -r '[.[]|"\(.id) [\(.pipeline_tag)]"]|join(" ; ")')"
echo "ORT $(curl -s https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/maven-metadata.xml | grep -oE '[0-9]+\.[0-9]+\.[0-9]+' | tr '\n' ' ')"
echo "LITERT $(curl -s https://dl.google.com/android/maven2/com/google/ai/edge/litert/litert/maven-metadata.xml | grep -oE '<version>[^<]+' | tail -5 | tr '\n' ' ')"
V=1.28.2; for v in 1.28.2 1.28.1 1.28.0; do curl -sfL -o o.aar https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/$v/onnxruntime-android-$v.aar && { V=$v; break; }; done
mkdir o s; (cd o; unzip -q ../o.aar); curl -sL -o s.aar https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar; (cd s; unzip -q ../s.aar)
for x in "maven-$V o" "sherpa s"; do set -- $x; L=$2/jni/arm64-v8a/libonnxruntime.so; echo "SO $1 $(stat -c %s $L) $(readelf -V $L | grep -oE 'VERS_[0-9.]+' | sort -u | tr '\n' ' ') $(strings $L | grep -oE '^(Nnapi|Xnnpack|WebGpu|QNN|CoreML)ExecutionProvider$' | sort -u | tr '\n' ' ')"; done
readelf -V o/jni/arm64-v8a/libonnxruntime4j_jni.so | grep -oE 'VERS_[0-9.]+' | sort -u
for q in "" ; do for t in text-to-speech automatic-speech-recognition; do echo "LITERT $t: $(curl -s "$H?author=litert-community&pipeline_tag=$t&limit=60" | jq -r '[.[].id]|join(" ")')"; done; done
for m in litert-community/cohere-transcribe-2.0-nano; do echo "== $m"; curl -s "$H/$m/tree/main?recursive=true" | jq -r '.[]|select(.type=="file")|"\(.size) \(.path)"'; curl -sL https://huggingface.co/$m/raw/main/README.md | head -c 7000; done
