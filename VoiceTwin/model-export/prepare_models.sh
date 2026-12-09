#!/usr/bin/env bash
# Downloads the free OpenVoice V2 converter (MIT) and exports it to ONNX into app/src/main/assets/models.
# Needs: python3 with torch, onnx, numpy (pip install torch onnx numpy).
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
WORK="${WORK:-$(mktemp -d)}"
OUT="$HERE/../app/src/main/assets/models"
mkdir -p "$WORK" "$OUT"
cd "$WORK"
HF=https://huggingface.co/myshell-ai/OpenVoiceV2/resolve/main/converter
[ -f checkpoint.pth ] || curl -fsSL -o checkpoint.pth "$HF/checkpoint.pth"
[ -f config.json ] || curl -fsSL -o config.json "$HF/config.json"
if [ ! -d ovcode ]; then
  python3 -m pip download --no-deps openvoice-cli==0.0.5 -d dl
  python3 -c "import zipfile,glob; zipfile.ZipFile(glob.glob('dl/*.whl')[0]).extractall('ovcode')"
fi
PYTHONPATH=ovcode python3 "$HERE/export_openvoice_onnx.py" checkpoint.pth config.json "$OUT"
ls -la "$OUT"
