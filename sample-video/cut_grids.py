"""Cut 3x2 grid images into 6 panels by detecting white gutters."""
import sys, numpy as np
from PIL import Image

def runs(mask):
    """Return (start,end) of contiguous non-white runs."""
    out, start = [], None
    for i, v in enumerate(mask):
        if v and start is None: start = i
        if not v and start is not None: out.append((start, i)); start = None
    if start is not None: out.append((start, len(mask)))
    return out

def bands(white_frac, n):
    r = runs(white_frac < 0.9)
    r = sorted(r, key=lambda x: x[1]-x[0], reverse=True)[:n]
    return sorted(r)

files, outdir = sys.argv[1:-1], sys.argv[-1]
k = 0
for f in files:
    a = np.asarray(Image.open(f).convert('RGB')).astype(int)
    white = (a.min(axis=2) > 235)
    cols = bands(white.mean(axis=0), 3)
    rows = bands(white.mean(axis=1), 2)
    im = Image.open(f).convert('RGB')
    for (y0, y1) in rows:
        for (x0, x1) in cols:
            k += 1
            m = 3  # trim edge antialiasing
            im.crop((x0+m, y0+m, x1-m, y1-m)).save(f"{outdir}/p{k:02d}.jpg", quality=93)
    print(f, 'cols', cols, 'rows', rows)
