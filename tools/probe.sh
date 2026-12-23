#!/usr/bin/env bash
# Checks that every model page linked in the app exists, and prints its license.
for m in Supertone/supertonic-3 rhasspy/piper-voices OpenVoiceOS/pipertts_ar-SA_miro_V2 oddadmix/Nabra-82M-v0.1 hexgrad/Kokoro-82M KittenML/kitten-tts-nano-0.8-int8 KittenML/kitten-tts-mini-0.8 k2-fsa/ZipVoice kyutai/pocket-tts openai/whisper-tiny openai/whisper-base openai/whisper-small openai/whisper-large-v3-turbo UsefulSensors/moonshine UsefulSensors/moonshine-streaming-tiny nvidia/parakeet-tdt-0.6b-v3 nvidia/parakeet-tdt-0.6b-ultra nvidia/parakeet-tdt-0.6b-redux nvidia/nemotron-3.5-asr-streaming-0.6b CohereLabs/cohere-transcribe-2.0-nano Qwen/Qwen3-ASR-0.6B facebook/omniASR-CTC-300M-v2 moonbox-dev/OpenVoiceV2-ONNX; do
  echo "PAGE $m $(curl -s -o /dev/null -w '%{http_code}' https://huggingface.co/$m) $(curl -s https://huggingface.co/api/models/$m | jq -c '[.cardData.license,.cardData.license_name,(.cardData.language|if type=="array" then (length|tostring)+(if index("ar") then "+ar" else "" end) else . end),.error]')"
done
for q in "moonshine arabic" "moonshine-base" "piper miro ar" "parakeet-tdt redux" "parakeet ultra" "cohere-transcribe" "omniASR" "kroko" "kitten-tts"; do echo "SEARCH $q: $(curl -s -G https://huggingface.co/api/models --data-urlencode "search=$q" -d limit=12 | jq -r '[.[].id]|join(" ")')"; done
G=https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models
for b in sherpa-onnx-moonshine-base-ar-quantized-2026-02-27 sherpa-onnx-moonshine-tiny-en-quantized-2026-02-27 sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06 sherpa-onnx-cohere-transcribe-2.0-nano-int8 sherpa-onnx-nemo-parakeet-tdt-0.6b-redux-int8 sherpa-onnx-nemo-parakeet-tdt-0.6b-ultra-int8; do
  curl -sL $G/$b.tar.bz2 | tar xj --wildcards '*README*' '*LICENSE*' 2>/dev/null; echo "README $b"; head -c 700 $b/README.md 2>/dev/null; echo; head -c 300 $b/LICENSE 2>/dev/null; echo
done
curl -sL https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-ar_JO-SA_miro_V2-high.tar.bz2 | tar xj --wildcards '*README*'; head -c 900 vits-piper-ar_JO-SA_miro_V2-high/README.md
