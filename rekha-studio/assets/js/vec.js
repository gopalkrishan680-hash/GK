/* Rekha Studio — turns pictures into drawable strokes.
   Vector art (library + SVG uploads): every path is sampled into polylines, so the pen can follow it.
   Bitmaps (PNG/JPG): ink version for dark boards, edge chains for "Smart trace", zigzag for "Sweep". */
'use strict';
const VEC = (() => {
  const NS = 'http://www.w3.org/2000/svg';
  let host = null, pathEl = null;
  function ensure() {
    if (host) return;
    host = document.createElementNS(NS, 'svg'); host.setAttribute('width', '0'); host.setAttribute('height', '0');
    host.style.cssText = 'position:absolute;left:-9999px;top:-9999px;visibility:hidden';
    pathEl = document.createElementNS(NS, 'path'); host.appendChild(pathEl); document.body.appendChild(host);
  }
  // sample one path string → array of polylines [[x,y,x,y...], ...] split at pen-up jumps
  function samplePath(d, step = 0.8, wobble = 0, seed = 1) {
    ensure(); pathEl.setAttribute('d', d);
    let total = 0; try { total = pathEl.getTotalLength(); } catch (_) { return []; }
    if (!total) return [];
    const n = Math.max(2, Math.ceil(total / step)), out = []; let cur = [], px = null, py = null;
    const r = rng(seed); const ph = r() * 6.28, ph2 = r() * 6.28;
    for (let i = 0; i <= n; i++) {
      const p = pathEl.getPointAtLength(i / n * total);
      if (px !== null && Math.hypot(p.x - px, p.y - py) > step * 3.2) { if (cur.length >= 4) out.push(cur); cur = []; }
      let x = p.x, y = p.y;
      if (wobble) { const k = i / n * total; x += Math.sin(k * 0.11 + ph) * wobble; y += Math.cos(k * 0.09 + ph2) * wobble; }
      cur.push(x, y); px = p.x; py = p.y;
    }
    if (cur.length >= 4) out.push(cur);
    return out;
  }
  function polyLen(pts) { let L = 0; for (let i = 2; i < pts.length; i += 2) L += Math.hypot(pts[i] - pts[i - 2], pts[i + 1] - pts[i - 1]); return L; }
  const cache = new Map();
  // parts: [[d, fill], ...] → drawable vector asset
  function build(key, parts, opts = {}) {
    if (cache.has(key)) return cache.get(key);
    const step = opts.step || 0.8, wob = opts.wobble ?? 0.25;
    let x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9, total = 0;
    const P = parts.map(([d, fill], i) => {
      const strokes = samplePath(d, step, wob, hashStr(key) + i * 31).map(pts => { for (let k = 0; k < pts.length; k += 2) { x0 = Math.min(x0, pts[k]); x1 = Math.max(x1, pts[k]); y0 = Math.min(y0, pts[k + 1]); y1 = Math.max(y1, pts[k + 1]); } const len = polyLen(pts); total += len; return { pts, len }; });
      let p2 = null; try { p2 = new Path2D(d); } catch (_) {}
      return { d, fill: fill ? (PAL[fill] || fill) : null, strokes, len: strokes.reduce((a, s) => a + s.len, 0), path: p2 };
    });
    if (x0 > x1) { x0 = 0; y0 = 0; x1 = 100; y1 = 100; }
    const pad = 3; const v = { kind: 'vec', parts: P, total: total || 1, box: opts.box || [x0 - pad, y0 - pad, x1 + pad, y1 + pad], lw: opts.lw || 2.6 };
    cache.set(key, v); return v;
  }
  /* ---------- SVG upload → parts (keeps the file's own drawing order = its draw path) ---------- */
  function svgToParts(text) {
    ensure();
    const doc = new DOMParser().parseFromString(text, 'image/svg+xml'), root = doc.documentElement;
    if (!root || root.nodeName.toLowerCase() !== 'svg') throw new Error('Not an SVG file');
    const holder = document.createElement('div'); holder.style.cssText = 'position:absolute;left:-9999px;top:-9999px;width:800px;height:800px;opacity:0;pointer-events:none';
    const svg = document.importNode(root, true); holder.appendChild(svg); document.body.appendChild(holder);
    let vb = svg.viewBox && svg.viewBox.baseVal && svg.viewBox.baseVal.width ? svg.viewBox.baseVal : null;
    const W = vb ? vb.width : (parseFloat(svg.getAttribute('width')) || 100), H = vb ? vb.height : (parseFloat(svg.getAttribute('height')) || 100);
    if (!vb) svg.setAttribute('viewBox', `0 0 ${W} ${H}`);
    const k = 100 / Math.max(W, H), parts = [];
    const rootInv = svg.getScreenCTM().inverse();
    for (const el of svg.querySelectorAll('path,rect,circle,ellipse,line,polyline,polygon')) {
      if (!el.getTotalLength) continue;
      const cs = getComputedStyle(el); if (cs.display === 'none' || cs.visibility === 'hidden') continue;
      let len = 0; try { len = el.getTotalLength(); } catch (_) {} if (!len) continue;
      const m = rootInv.multiply(el.getScreenCTM()), n = Math.min(1500, Math.max(8, Math.ceil(len * k / 0.8)));
      let d = '', px = null, py = null;
      for (let i = 0; i <= n; i++) {
        const p = el.getPointAtLength(i / n * len), x = (m.a * p.x + m.c * p.y + m.e - (vb ? vb.x : 0)) * k, y = (m.b * p.x + m.d * p.y + m.f - (vb ? vb.y : 0)) * k;
        const jump = px !== null && Math.hypot(x - px, y - py) > 4; d += (i === 0 || jump ? 'M' : 'L') + x.toFixed(2) + ' ' + y.toFixed(2); px = x; py = y;
      }
      const tag = el.tagName.toLowerCase(), closed = tag !== 'line' && tag !== 'polyline' && (tag !== 'path' || /z\s*$/i.test(el.getAttribute('d') || ''));
      let fill = cs.fill; if (!fill || fill === 'none' || fill.startsWith('url')) fill = null; else fill = rgbToHex(fill);
      if (closed && d) d += 'z';
      parts.push([d, fill]);
    }
    holder.remove();
    if (!parts.length) throw new Error('No drawable shapes found in this SVG');
    return parts;
  }
  function rgbToHex(c) { const m = c.match(/\d+(\.\d+)?/g); if (!m) return c; return '#' + m.slice(0, 3).map(v => (+v | 0).toString(16).padStart(2, '0')).join(''); }

  /* ---------- bitmaps ---------- */
  function imgLum(img, max = 220) {
    const s = Math.min(1, max / Math.max(img.width, img.height)), w = Math.max(2, Math.round(img.width * s)), h = Math.max(2, Math.round(img.height * s));
    const c = document.createElement('canvas'); c.width = w; c.height = h; const x = c.getContext('2d', { willReadFrequently: true }); x.fillStyle = '#fff'; x.fillRect(0, 0, w, h); x.drawImage(img, 0, 0, w, h);
    const d = x.getImageData(0, 0, w, h).data, L = new Float32Array(w * h);
    // transparent pixels count as white paper
    const dc = document.createElement('canvas'); dc.width = w; dc.height = h; const dx = dc.getContext('2d', { willReadFrequently: true }); dx.drawImage(img, 0, 0, w, h); const a = dx.getImageData(0, 0, w, h).data;
    for (let i = 0; i < w * h; i++) { const al = a[i * 4 + 3] / 255; L[i] = al < 0.05 ? 1 : (0.299 * d[i * 4] + 0.587 * d[i * 4 + 1] + 0.114 * d[i * 4 + 2]) / 255; }
    return { L, w, h };
  }
  // how much of the picture is white paper (line art) vs a full photo
  function whiteShare(img) { const { L } = imgLum(img, 90); let n = 0; for (const v of L) if (v > 0.88) n++; return n / L.length; }
  // "Ink" version: dark lines become the board's ink colour, white paper becomes see-through
  function inkify(img, color, mode = 'ink') {
    const c = document.createElement('canvas'); c.width = img.width; c.height = img.height; const x = c.getContext('2d', { willReadFrequently: true });
    x.drawImage(img, 0, 0);
    const id = x.getImageData(0, 0, c.width, c.height), d = id.data, [r, g, b] = hexToRgb(color);
    for (let i = 0; i < d.length; i += 4) {
      const lum = (0.299 * d[i] + 0.587 * d[i + 1] + 0.114 * d[i + 2]) / 255, al = d[i + 3] / 255;
      if (mode === 'invert') { d[i] = 255 - d[i]; d[i + 1] = 255 - d[i + 1]; d[i + 2] = 255 - d[i + 2]; continue; }
      if (mode === 'clear') { const dist = Math.max(255 - d[i], 255 - d[i + 1], 255 - d[i + 2]) / 255; d[i + 3] = Math.round(255 * al * clamp((dist - 0.03) * 7, 0, 1)); continue; }
      const ink = Math.pow(clamp((1 - lum) * 1.25, 0, 1), 0.9);
      if (mode === 'ink') { d[i] = r; d[i + 1] = g; d[i + 2] = b; d[i + 3] = Math.round(255 * ink * al); }
      else if (mode === 'chalk') { const keep = clamp((1 - lum) * 1.4, 0, 1); d[i + 3] = Math.round(255 * keep * al); }
    }
    x.putImageData(id, 0, 0); return c;
  }
  // edge chains for "Smart trace": dark edge pixels → nearest-neighbour chains, in 0..1 image space
  function traceChains(img) {
    const { L, w, h } = imgLum(img, 200);
    let mean = 0; for (const v of L) mean += v; mean /= L.length;
    const thr = Math.min(0.62, mean - 0.12), pts = [];
    for (let y = 1; y < h - 1; y++) for (let x = 1; x < w - 1; x++) {
      const i = y * w + x, v = L[i]; if (v > thr) continue;
      const gx = L[i + 1] - L[i - 1], gy = L[i + w] - L[i - w];
      const edge = Math.abs(gx) + Math.abs(gy) > 0.12 || L[i - 1] > thr || L[i + 1] > thr || L[i - w] > thr || L[i + w] > thr;
      if (edge && ((x + y) & 1) === 0) pts.push(x, y);
    }
    // grid hash for nearest search
    const cell = 6, grid = new Map(), used = new Uint8Array(pts.length / 2), key = (cx, cy) => cx * 4096 + cy;
    for (let k = 0; k < pts.length / 2; k++) { const kk = key(pts[k * 2] / cell | 0, pts[k * 2 + 1] / cell | 0); (grid.get(kk) || grid.set(kk, []).get(kk)).push(k); }
    function nearest(x, y, maxD) {
      const cx = x / cell | 0, cy = y / cell | 0; let best = -1, bd = maxD * maxD;
      for (let ox = -1; ox <= 1; ox++) for (let oy = -1; oy <= 1; oy++) { const a = grid.get(key(cx + ox, cy + oy)); if (!a) continue; for (const k of a) { if (used[k]) continue; const dx = pts[k * 2] - x, dy = pts[k * 2 + 1] - y, dd = dx * dx + dy * dy; if (dd < bd) { bd = dd; best = k; } } }
      return best;
    }
    const chains = []; let start = 0;
    const order = [...Array(pts.length / 2).keys()].sort((a, b) => (pts[a * 2 + 1] - pts[b * 2 + 1]) * 0.6 + (pts[a * 2] - pts[b * 2]) * 0.4);
    for (const s of order) {
      if (used[s]) continue; used[s] = 1; let cx = pts[s * 2], cy = pts[s * 2 + 1]; const ch = [cx / w, cy / h];
      for (;;) { const n = nearest(cx, cy, 4.5); if (n < 0) break; used[n] = 1; cx = pts[n * 2]; cy = pts[n * 2 + 1]; ch.push(cx / w, cy / h); }
      if (ch.length >= 6) chains.push(ch);
    }
    // sort chains by their first point, top-left first, then join tiny ones
    chains.sort((a, b) => (a[1] - b[1]) * 0.7 + (a[0] - b[0]) * 0.3);
    return chains.length ? chains : [[0, 0.5, 1, 0.5]];
  }
  // zigzag rows for "Sweep" (Doodly's default wide sweeping motion)
  function sweepPath(aspect, rows) {
    rows = rows || clamp(Math.round(6 / Math.sqrt(aspect)), 3, 9);
    const pts = []; for (let r = 0; r < rows; r++) { const y = (r + 0.5) / rows; if (r % 2 === 0) pts.push(-0.04, y, 1.04, y); else pts.push(1.04, y, -0.04, y); }
    return { chains: [pts], brush: 1 / rows * 0.78 };
  }
  return { build, samplePath, polyLen, svgToParts, inkify, traceChains, sweepPath, whiteShare, cache };
})();
