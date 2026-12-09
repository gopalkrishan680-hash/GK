"""
Exports the free, MIT-licensed OpenVoice V2 tone-color converter to two ONNX files
that the VoiceTwin Android app runs fully offline with ONNX Runtime:

  ov_ref_enc.onnx    spec [1, T, 513]                         -> speaker embedding [1, 256]
  ov_converter.onnx  spec [1, 513, T], g_src, g_tgt [1,256,1],
                     tau [1]                                   -> audio [1, T*256] @ 22050 Hz

Usage:
  pip download --no-deps openvoice-cli==0.0.5 -d dl && unzip dl/*.whl -d ovcode
  PYTHONPATH=ovcode python export_openvoice_onnx.py checkpoint.pth config.json out_dir
(checkpoint.pth / config.json: https://huggingface.co/myshell-ai/OpenVoiceV2/tree/main/converter)
"""
import json
import os
import sys

import torch
from torch import nn
from openvoice_cli.models import SynthesizerTrn

ckpt, cfg_path, out_dir = sys.argv[1], sys.argv[2], sys.argv[3]
os.makedirs(out_dir, exist_ok=True)
cfg = json.load(open(cfg_path))
d, m = cfg["data"], cfg["model"]
model = SynthesizerTrn(0, d["filter_length"] // 2 + 1, n_speakers=d["n_speakers"], **m)
state = torch.load(ckpt, map_location="cpu", weights_only=False)
missing, unexpected = model.load_state_dict(state["model"], strict=False)
print("missing:", missing, "\nunexpected:", unexpected)
model.eval()
# Bake weight norm into plain weights (smaller, simpler graph).
for mod in model.modules():
    try:
        torch.nn.utils.remove_weight_norm(mod)
    except (ValueError, AttributeError):
        pass


class RefEnc(nn.Module):
    def __init__(self, m):
        super().__init__()
        self.m = m

    def forward(self, spec):  # [1, T, 513]
        return self.m.ref_enc(spec)


class Converter(nn.Module):
    def __init__(self, m):
        super().__init__()
        self.m = m

    def forward(self, spec, g_src, g_tgt, tau):
        lengths = torch.ones(1, dtype=torch.long) * spec.shape[2]
        return self.m.voice_conversion(spec, lengths, sid_src=g_src, sid_tgt=g_tgt, tau=tau)[0][:, 0, :]


T = 200
spec = torch.rand(1, 513, T) + 0.01
with torch.no_grad():
    torch.onnx.export(RefEnc(model), (spec.transpose(1, 2),), f"{out_dir}/ov_ref_enc.onnx",
                      input_names=["spec"], output_names=["g"], dynamic_axes={"spec": {1: "T"}},
                      opset_version=17, dynamo=False)
    g = torch.randn(1, 256, 1)
    torch.onnx.export(Converter(model), (spec, g, g, torch.tensor([0.3])), f"{out_dir}/ov_converter.onnx",
                      input_names=["spec", "g_src", "g_tgt", "tau"], output_names=["audio"],
                      dynamic_axes={"spec": {2: "T"}, "audio": {1: "S"}}, opset_version=17, dynamo=False)
print("exported to", out_dir)
