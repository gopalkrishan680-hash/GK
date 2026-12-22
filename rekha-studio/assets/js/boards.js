/* Rekha Studio — boards (backgrounds) and how ink looks on each one */
'use strict';
const BOARDS = {
  white: { n: 'Whiteboard', bg: '#fbfbf8', ink: '#1f1f22', style: 'marker', dark: false },
  black: { n: 'Blackboard', bg: '#23292b', ink: '#f4f3ee', style: 'chalk', dark: true },
  green: { n: 'Green chalkboard', bg: '#2d5644', ink: '#f2f1e8', style: 'chalk', dark: true },
  glass: { n: 'Glassboard', bg: '#151b24', ink: '#ffffff', style: 'neon', dark: true },
  greenscreen: { n: 'Green screen', bg: '#00b140', ink: '#111111', style: 'marker', dark: false },
  paper: { n: 'Paper', bg: '#f6efdf', ink: '#2c2620', style: 'pencil', dark: false },
  blueprint: { n: 'Blueprint', bg: '#1d4e89', ink: '#eaf4ff', style: 'chalk', dark: true },
  notebook: { n: 'Notebook', bg: '#fdfdf9', ink: '#1d2f6f', style: 'pen', dark: false },
  custom: { n: 'Custom colour / image', bg: '#ffffff', ink: '#1f1f22', style: 'marker', dark: false },
};
const BOARD = (() => {
  const texCache = new Map();
  function noiseCanvas(w, h, seed, fn) { const c = document.createElement('canvas'); c.width = w; c.height = h; const x = c.getContext('2d'); fn(x, w, h, rng(seed)); return c; }
  // chalk grain used as the stroke pattern on chalk boards
  let chalkPat = null;
  function chalkPattern(ctx, color) {
    const key = 'chalk' + color; if (texCache.has(key)) return ctx.createPattern(texCache.get(key), 'repeat');
    const c = noiseCanvas(128, 128, 7, (x, w, h, r) => { const [R, G, B] = hexToRgb(color); const id = x.createImageData(w, h); for (let i = 0; i < w * h; i++) { const v = r(); id.data[i * 4] = R; id.data[i * 4 + 1] = G; id.data[i * 4 + 2] = B; id.data[i * 4 + 3] = v < 0.16 ? 0 : v < 0.3 ? 120 : 235; } x.putImageData(id, 0, 0); });
    texCache.set(key, c); return ctx.createPattern(c, 'repeat');
  }
  function bgLayer(id, W, H, s) {
    const key = [id, W, H, s.customColor, s.customImageId || ''].join('|'); if (texCache.has(key)) return texCache.get(key);
    const b = BOARDS[id] || BOARDS.white, c = document.createElement('canvas'); c.width = W; c.height = H; const x = c.getContext('2d'), r = rng(11), u = Math.min(W, H) / 1080;
    if (id === 'custom') {
      x.fillStyle = s.customColor || '#ffffff'; x.fillRect(0, 0, W, H);
      const im = s.customImageId && ASSETS.img(s.customImageId);
      if (im) { const k = Math.max(W / im.width, H / im.height); x.drawImage(im, (W - im.width * k) / 2, (H - im.height * k) / 2, im.width * k, im.height * k); }
      else if (s.customImageId) return c; // not loaded yet: do not cache
    } else if (id === 'white' || id === 'greenscreen' || id === 'notebook') {
      x.fillStyle = b.bg; x.fillRect(0, 0, W, H);
      if (id === 'white') { const g = x.createRadialGradient(W * .3, H * .2, 0, W * .5, H * .5, Math.max(W, H) * .8); g.addColorStop(0, 'rgba(255,255,255,0.9)'); g.addColorStop(1, 'rgba(225,228,232,0.55)'); x.fillStyle = g; x.fillRect(0, 0, W, H); }
      if (id === 'notebook') { x.strokeStyle = 'rgba(90,140,210,0.35)'; x.lineWidth = 2 * u; for (let y = 120 * u; y < H; y += 54 * u) { x.beginPath(); x.moveTo(0, y); x.lineTo(W, y); x.stroke(); } x.strokeStyle = 'rgba(220,70,70,0.45)'; x.beginPath(); x.moveTo(150 * u, 0); x.lineTo(150 * u, H); x.stroke(); }
    } else if (id === 'black' || id === 'green' || id === 'blueprint') {
      x.fillStyle = b.bg; x.fillRect(0, 0, W, H);
      // chalk dust smudges
      for (let i = 0; i < 46; i++) { const cx = r() * W, cy = r() * H, rr = (80 + r() * 260) * u; const g = x.createRadialGradient(cx, cy, 0, cx, cy, rr); g.addColorStop(0, `rgba(255,255,255,${0.018 + r() * 0.03})`); g.addColorStop(1, 'rgba(255,255,255,0)'); x.fillStyle = g; x.fillRect(cx - rr, cy - rr, rr * 2, rr * 2); }
      x.strokeStyle = '#fff'; x.lineCap = 'round'; for (let i = 0; i < 22; i++) { x.globalAlpha = 0.012 + r() * 0.022; x.lineWidth = (30 + r() * 90) * u; x.beginPath(); const cx = r() * W, cy = r() * H, L = (120 + r() * 380) * u, a = (r() - .5) * 0.5; x.moveTo(cx - Math.cos(a) * L, cy - Math.sin(a) * L); x.quadraticCurveTo(cx + (r() - .5) * 80 * u, cy + (r() - .5) * 80 * u, cx + Math.cos(a) * L, cy + Math.sin(a) * L); x.stroke(); } x.globalAlpha = 1;
      if (id === 'blueprint') { x.strokeStyle = 'rgba(255,255,255,0.10)'; x.lineWidth = 1.2 * u; for (let g2 = 0; g2 < W; g2 += 40 * u) { x.beginPath(); x.moveTo(g2, 0); x.lineTo(g2, H); x.stroke(); } for (let g2 = 0; g2 < H; g2 += 40 * u) { x.beginPath(); x.moveTo(0, g2); x.lineTo(W, g2); x.stroke(); } }
      const v = x.createRadialGradient(W / 2, H / 2, Math.min(W, H) * .3, W / 2, H / 2, Math.max(W, H) * .75); v.addColorStop(0, 'rgba(0,0,0,0)'); v.addColorStop(1, 'rgba(0,0,0,0.35)'); x.fillStyle = v; x.fillRect(0, 0, W, H);
    } else if (id === 'glass') {
      // an out-of-focus room behind the glass + soft reflections
      const g = x.createLinearGradient(0, 0, W, H); g.addColorStop(0, '#1d2633'); g.addColorStop(.6, '#121820'); g.addColorStop(1, '#0b0f15'); x.fillStyle = g; x.fillRect(0, 0, W, H);
      for (let i = 0; i < 26; i++) { const cx = r() * W, cy = r() * H * .8, rr = (30 + r() * 120) * u; const hue = [205, 30, 190, 45][i % 4]; const gg = x.createRadialGradient(cx, cy, 0, cx, cy, rr); gg.addColorStop(0, `hsla(${hue},70%,70%,${0.05 + r() * 0.08})`); gg.addColorStop(1, `hsla(${hue},70%,60%,0)`); x.fillStyle = gg; x.fillRect(cx - rr, cy - rr, rr * 2, rr * 2); }
      const sh = x.createLinearGradient(0, 0, W, 0); sh.addColorStop(0, 'rgba(255,255,255,0)'); sh.addColorStop(.45, 'rgba(255,255,255,0.05)'); sh.addColorStop(.5, 'rgba(255,255,255,0)'); sh.addColorStop(.7, 'rgba(255,255,255,0.035)'); sh.addColorStop(1, 'rgba(255,255,255,0)'); x.fillStyle = sh; x.fillRect(0, 0, W, H);
    } else if (id === 'paper') {
      x.fillStyle = b.bg; x.fillRect(0, 0, W, H);
      const id2 = x.getImageData(0, 0, W, H), d = id2.data; for (let i = 0; i < d.length; i += 4) { const n = (r() - .5) * 14; d[i] += n; d[i + 1] += n; d[i + 2] += n; } x.putImageData(id2, 0, 0);
      const v = x.createRadialGradient(W / 2, H / 2, Math.min(W, H) * .35, W / 2, H / 2, Math.max(W, H) * .8); v.addColorStop(0, 'rgba(120,90,40,0)'); v.addColorStop(1, 'rgba(120,90,40,0.16)'); x.fillStyle = v; x.fillRect(0, 0, W, H);
    }
    texCache.set(key, c); if (texCache.size > 40) texCache.delete(texCache.keys().next().value);
    // full-screen pictures: keep only a few big picture boards in memory (phones run out of memory otherwise)
    if (id === 'custom' && s.customImageId) { const pics = [...texCache.keys()].filter(k => k.startsWith('custom|') && !k.endsWith('|')); if (pics.length > 6) texCache.delete(pics[0]); }
    return c;
  }
  // resolved look for a scene: board id + ink colour + stroke style
  function look(s) { const b = BOARDS[s.board] || BOARDS.white; let ink = s.ink || b.ink, dark = b.dark; if (s.board === 'custom') { dark = luminance(s.customColor || '#fff') < 0.45; if (!s.ink) ink = dark ? '#f5f5f5' : '#1f1f22'; } return { id: s.board, ink, style: s.strokeStyle && s.strokeStyle !== 'auto' ? s.strokeStyle : b.style, dark }; }
  // set the context up to draw ink lines
  function inkStyle(ctx, lk, color, lw) {
    ctx.lineCap = 'round'; ctx.lineJoin = 'round'; ctx.lineWidth = lw;
    if (lk.style === 'chalk') { ctx.strokeStyle = chalkPattern(ctx, color); ctx.lineWidth = lw * 1.15; }
    else ctx.strokeStyle = color;
    if (lk.style === 'neon') { ctx.shadowColor = color; ctx.shadowBlur = lw * 2.2; } else ctx.shadowBlur = 0;
    if (lk.style === 'pencil') ctx.globalAlpha *= 0.86;
  }
  // fills: chalk boards get a softer, grainy fill
  function fillStyle(ctx, lk, color) {
    if (lk.style === 'chalk') { ctx.fillStyle = chalkPattern(ctx, color); ctx.globalAlpha *= 0.72; }
    else if (lk.style === 'neon') { ctx.fillStyle = rgba(color, 0.55); }
    else ctx.fillStyle = color;
  }
  return { bgLayer, look, inkStyle, fillStyle, chalkPattern, clear: () => texCache.clear() };
})();
