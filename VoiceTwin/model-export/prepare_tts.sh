#!/usr/bin/env bash
# Fetches the free offline text-to-speech pieces:
#   - sherpa-onnx Android library (Apache-2.0), without its own onnxruntime (the app ships ONNX Runtime 1.32)
#   - Kokoro-82M multi-language int8 model (Apache-2.0) + espeak-ng data trimmed to English & Hindi
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
APP="$HERE/../app"
WORK="${WORK:-$(mktemp -d)}"
SHERPA=1.13.8
mkdir -p "$WORK" "$APP/libs" "$APP/src/main/assets/tts"
cd "$WORK"

# 1) sherpa-onnx AAR (ARM only, no bundled onnxruntime)
[ -f sherpa.aar ] || curl -fsSL -o sherpa.aar "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$SHERPA/sherpa-onnx-$SHERPA.aar"
rm -rf aar && mkdir aar && (cd aar && unzip -q ../sherpa.aar)
rm -rf aar/jni/x86 aar/jni/x86_64
# sherpa needs ONNX Runtime 1.28.2 exactly (versioned symbols), the app's AI engine uses its own ONNX Runtime.
# Rename sherpa's copy so both can live in one app (needs `pip install patchelf`).
for abi in aar/jni/*; do
  mv "$abi/libonnxruntime.so" "$abi/libsherpa-ort.so"
  patchelf --set-soname libsherpa-ort.so "$abi/libsherpa-ort.so"
  for f in "$abi"/libsherpa-onnx-*.so; do patchelf --replace-needed libonnxruntime.so libsherpa-ort.so "$f"; done
done
(cd aar && rm -f "$APP/libs/sherpa-onnx.aar" && zip -qr "$APP/libs/sherpa-onnx.aar" .)

# 2) Kokoro model
[ -f kokoro.tar.bz2 ] || curl -fsSL -o kokoro.tar.bz2 https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-int8-multi-lang-v1_0.tar.bz2
rm -rf kk && mkdir kk && tar xjf kokoro.tar.bz2 -C kk
K=kk/kokoro-int8-multi-lang-v1_0
OUT="$APP/src/main/assets/tts"
rm -rf "$OUT" && mkdir -p "$OUT"
cp "$K/model.int8.onnx" "$K/voices.bin" "$K/tokens.txt" "$K/lexicon-us-en.txt" "$K/LICENSE" "$OUT/"
cp -r "$K/espeak-ng-data" "$OUT/"
# Zero the speakers VoiceTwin does not use: same file layout (IDs unchanged), but it compresses to ~6 MB in the APK.
python3 - "$OUT/voices.bin" <<'PY'
import sys
KEEP = set(range(0, 28)) | {31, 32, 33, 34}   # all English (US + UK) and Hindi speakers
per = 510 * 256 * 4
b = bytearray(open(sys.argv[1], "rb").read())
assert len(b) % per == 0, len(b)
for sid in range(len(b) // per):
    if sid not in KEEP:
        b[sid * per:(sid + 1) * per] = bytes(per)
open(sys.argv[1], "wb").write(bytes(b))
PY
# keep only English + Hindi dictionaries (others are ~15 MB we do not need)
find "$OUT/espeak-ng-data" -maxdepth 1 -name "*_dict" ! -name "en_dict" ! -name "hi_dict" -delete
du -sh "$OUT" "$APP/libs/sherpa-onnx.aar"
