"""Upscale panels and synthesize SFX + ambient music (no external downloads)."""
import glob, os, numpy as np, wave
from PIL import Image, ImageFilter

os.makedirs('public/hd', exist_ok=True)
for f in sorted(glob.glob('public/panels/p*.jpg')):
    im = Image.open(f).convert('RGB').resize((1600, 1600), Image.LANCZOS)
    im = im.filter(ImageFilter.UnsharpMask(radius=2, percent=60, threshold=2))
    im.save('public/hd/' + os.path.basename(f), quality=92)

SR = 44100
def save(name, x):
    x = np.clip(x, -1, 1)
    if x.ndim == 1: x = np.stack([x, x], 1)
    with wave.open(f'public/sfx/{name}.wav', 'wb') as w:
        w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((x * 32767).astype(np.int16).tobytes())

def lowpass(x, a):
    y = np.zeros_like(x); acc = 0.0
    for i, v in enumerate(x):
        acc += a[i] * (v - acc) if hasattr(a, '__len__') else a * (v - acc); y[i] = acc
    return y

os.makedirs('public/sfx', exist_ok=True)
rng = np.random.default_rng(1)
# whoosh: noise with sweeping lowpass and swelling envelope
n = int(SR * 0.6); t = np.linspace(0, 1, n)
cut = 0.02 + 0.25 * np.sin(np.pi * t) ** 2
w = lowpass(rng.standard_normal(n), cut)
w *= np.sin(np.pi * t) ** 1.5; save('whoosh', 0.9 * w / np.abs(w).max())
# boom: pitched-down sine + click
n = int(SR * 1.4); t = np.arange(n) / SR
f = 55 + 60 * np.exp(-t * 18)
b = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 3.2)
b[:200] += rng.standard_normal(200) * np.linspace(0.6, 0, 200)
save('boom', 0.95 * b / np.abs(b).max())
# click/tick
n = int(SR * 0.08); t = np.arange(n) / SR
c = np.sin(2 * np.pi * 2200 * t) * np.exp(-t * 90); save('click', 0.6 * c)
# riser (for rewind): rising noise
n = int(SR * 1.2); t = np.linspace(0, 1, n)
r = lowpass(rng.standard_normal(n), 0.03 + 0.4 * t) * t ** 2; save('riser', 0.8 * r / np.abs(r).max())

# ambient music: soft detuned pad on Am-F-C-G + gentle pulse, 90 s
dur = 90; n = SR * dur; t = np.arange(n) / SR
chords = [[220, 261.6, 329.6], [174.6, 220, 261.6], [130.8, 196, 261.6], [196, 246.9, 293.7]]
seg = 6.0
pad = np.zeros(n)
for i in range(int(dur / seg) + 1):
    s, e = int(i * seg * SR), min(n, int((i + 1) * seg * SR + SR))
    if s >= n: break
    tt = t[s:e] - i * seg
    env = np.clip(tt / 1.5, 0, 1) * np.clip((seg + 1 - tt) / 1.5, 0, 1)
    for fr in chords[i % 4]:
        for d in (-0.6, 0.6):
            pad[s:e] += np.sin(2 * np.pi * (fr + d) * tt) * env * 0.08
bass = np.zeros(n)
beat = 60 / 90
for k in range(int(dur / beat)):
    s = int(k * beat * SR); e = min(n, s + int(SR * 0.5)); tt = t[s:e] - k * beat
    root = chords[int(k * beat / seg) % 4][0] / 2
    bass[s:e] += np.sin(2 * np.pi * root * tt) * np.exp(-tt * 7) * 0.35
hat = np.zeros(n)
for k in range(int(dur / (beat / 2))):
    s = int(k * beat / 2 * SR) + int(SR * beat / 4); e = min(n, s + 1500)
    if s < n: hat[s:e] += rng.standard_normal(e - s) * np.exp(-np.arange(e - s) / 200) * 0.05
music = pad + bass + np.diff(np.concatenate([[0], hat]))
music = lowpass(music, 0.25)
music *= np.clip(t / 2, 0, 1) * np.clip((dur - t) / 3, 0, 1)
save('music', 0.8 * music / np.abs(music).max())
print('done')
