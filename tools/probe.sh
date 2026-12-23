#!/usr/bin/env bash
# Published GPU / CPU timings of LiteRT speech models on Tensor G3 phones (Pixel 8 family).
for m in Kokoro-82M Kokoro-G2P-en-US kitten-tts-nano-0.8 Matcha-TTS pocket-tts phonon-31m-en Qwen3-TTS-12Hz-0.6B-Base whisper-base whisper-tiny whisper-large-v3-turbo whisper-medium whisper-acft parakeet-tdt-0.6b-v3 parakeet-ctc-0.6b parakeet-ultra parakeet-redux moonshine-tiny Qwen3-ASR-0.6B nemotron-3.5-asr-streaming-0.6b SenseVoiceSmall quran-recitation-align-litert Speaker-Diarization-LiteRT; do
 r=$(curl -sL https://huggingface.co/litert-community/$m/raw/main/README.md); echo "== $m | $(echo "$r" | grep -m1 -i '^license') | $(curl -s "https://huggingface.co/api/models/litert-community/$m/tree/main?recursive=true" | jq -r '[.[]|select(.type=="file" and .size>1000000)|"\(.path):\(.size/1000000|floor)MB"]|join(", ")' | cut -c1-700)"
 echo "$r" | grep -iE 'pixel 8|tensor g3|arabic' | cut -c1-600 | head -8
done
echo "== KOKORO README"; curl -sL https://huggingface.co/litert-community/Kokoro-82M/raw/main/README.md | head -c 9000
