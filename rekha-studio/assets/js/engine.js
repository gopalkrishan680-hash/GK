/* Rekha Studio — the drawing engine.
   plan(project) → timeline (scenes, item times, smart-erase, transitions, camera keys, sound cues)
   render(ctx, W, H, t) → one frame at time t. Everything is a pure function of t, so preview and export match frame for frame. */
'use strict';
const ENGINE = (() => {
  const DIMS = { '16:9': [1920, 1080], '9:16': [1080, 1920], '1:1': [1080, 1080], '4:5': [1080, 1350] };
  const dims = P => DIMS[P.settings.aspect] || DIMS['16:9'];
  const TRANS = { cut: 'Cut', fade: 'Fade', erase: 'Erase the board (eraser rubbing must be on)', 'slide-left': 'Slide left', 'slide-up': 'Slide up', push: 'Push', zoom: 'Zoom through', wipe: 'Wipe', circle: 'Circle reveal', pan: 'Camera moves to a new board' };
  const ENTERS = { draw: 'Draw (hand draws it)', fade: 'Fade in', pop: 'Pop in', move: 'Move in', zoom: 'Zoom in', bounce: 'Bounce in', hand: 'Hand moves it in', none: 'Just appear' };
  const EXITS = { none: 'Stay', erase: 'Erase', fade: 'Fade out', move: 'Move out', zoom: 'Zoom out', pop: 'Pop out' };
  const ERASE_MODES = { off: 'Off', overlap: 'Erase pictures it overlaps', covered: 'Erase pictures it fully covers', all: 'Erase everything before it' };
  // eraser rubbing (the hand rubs old drawings out) is OFF unless the video asks for it; then they fade out instead
  const rubOn = P => !!(P && P.settings && P.settings.rub === true);
  const exitType = (P, ty) => ty === 'erase' && !rubOn(P) ? 'fade' : ty;
  const COLOR_MODES = { line: 'Line art only', after: 'Draw lines, then colour in', with: 'Colour each part as it is drawn' };

  /* ---------- defaults ---------- */
  function defaultSettings() {
    return {
      aspect: '16:9', board: 'white', customColor: '#ffffff', customImageId: null, ink: null, strokeStyle: 'auto',
      hand: { kind: 'real', side: 'right', gender: 'male', skin: 1, sleeve: 'long', sleeveColor: '#3f6fb5', tool: 'auto', glove: false, size: 1 },
      colorMode: 'after', transition: { type: 'fade', dur: 1 }, eraseMode: 'overlap', endMode: 'both', speed: 1, rub: false,
      subtitles: { on: false, size: 1, style: 'bar' }, watermark: { on: false, text: '', imageId: null, pos: 'br', opacity: 0.55, size: 1 },
      drawSound: true, sfxVol: 0.5, duck: true,
    };
  }
  function newScene(name) { return { id: 's' + uid(), name: name || 'Scene', own: false, board: 'white', customColor: '#ffffff', customImageId: null, hand: null, transition: null, extra: 1.5, subtitle: '', camera: { mode: 'static', blocks: [] }, items: [] }; }
  function newItem(type, o = {}) {
    const it = { id: 'i' + uid(), type, x: 960, y: 540, w: 360, rot: 0, flipX: false, flipY: false, opacity: 1, z: 0, group: null, color: null, colorMode: null,
      enter: { type: 'draw', dir: 'left', dur: 2 }, delay: 0, together: false, hold: 0, exit: { type: 'none', dir: 'right', dur: 0.8, when: 'end', after: 1 },
      smartErase: true, draw: { mode: 'auto', paths: [], brush: 0.08 }, imgMode: 'auto' };
    if (type === 'text') { it.text = { s: 'Your text', font: 'Kalam', size: 96, weight: 700, color: null, accent: '#e8504a', accent2: '#4a90d9', align: 'center', rtl: false, lineH: 1.2 }; it.w = 900; it.enter.dur = 2; }
    if (type === 'char') { it.char = { ...PEOPLE.PRESETS[0][1], pose: 'stand', face: 'smile' }; it.w = 260; it.enter.dur = 3; }
    if (type === 'image') { it.enter.dur = 3; it.w = 600; }
    return Object.assign(it, o);
  }
  function newProject(name) { return { id: 'p' + uid(), name: name || 'My video', folder: '', v: 1, created: Date.now(), updated: Date.now(), settings: defaultSettings(), scenes: [newScene('Scene 1')], audio: { tracks: [{ id: 't' + uid(), name: 'Voice', kind: 'voice', vol: 1, mute: false, clips: [] }, { id: 't' + uid(), name: 'Music', kind: 'music', vol: 0.35, mute: false, clips: [] }] } }; }

  /* ---------- per-scene look ---------- */
  function sceneLook(P, sc) {
    const s = P.settings, own = sc.own;
    const b = { board: own ? sc.board : s.board, customColor: own ? sc.customColor : s.customColor, customImageId: own ? sc.customImageId : s.customImageId, ink: s.ink, strokeStyle: s.strokeStyle };
    const lk = BOARD.look(b); lk.board = b; lk.bg = b.board === 'custom' ? (b.customColor || '#fff') : (BOARDS[b.board] || BOARDS.white).bg;
    const h = { ...s.hand, ...(own && sc.hand ? sc.hand : {}) };
    if (!h.tool || h.tool === 'auto') h.tool = lk.style === 'chalk' ? 'chalk' : lk.style === 'neon' ? 'neon' : lk.style === 'pencil' ? 'pencil' : lk.style === 'pen' ? 'pen' : 'marker';
    h.ink = lk.style === 'neon' ? '#38d9ff' : lk.ink;
    lk.hand = h; return lk;
  }

  /* ---------- item geometry ---------- */
  function vecFor(it) {
    if (it.type === 'prop') { const p = PROPS[it.ref]; return p ? VEC.build('prop:' + it.ref, p.parts) : null; }
    if (it.type === 'char') { const k = 'char:' + JSON.stringify(it.char); return VEC.build(k, PEOPLE.make(it.char), { step: 0.9, box: [-30, -12, 130, 206] }); }
    if (it.type === 'svg') { const a = ASSETS.get(it.ref); return a && a.parts ? VEC.build('svg:' + it.ref, a.parts, { wobble: 0 }) : null; }
    return null;
  }
  const textCache = new Map();
  function layoutText(it, look) {
    const T = it.text, key = [T.s, T.font, T.size, T.weight, T.align, T.rtl, T.lineH, it.w, T.color, T.accent, T.accent2, look.ink, look.style].join('|');
    if (textCache.has(key)) return textCache.get(key);
    const font = `${T.weight || 400} ${T.size}px "${T.font}", "Kalam", sans-serif`;
    const fontReady = document.fonts.check(`${T.weight || 400} ${T.size}px "${T.font}"`, T.s.replace(/[*~]/g, '') || 'A');
    if (!fontReady) document.fonts.load(`${T.weight || 400} ${T.size}px "${T.font}"`, T.s.replace(/[*~]/g, '') || 'A').then(() => { textCache.clear(); if (window.onFontReady) window.onFontReady(); });
    const c = document.createElement('canvas'), x = c.getContext('2d'); x.font = font;
    // runs: *accent*, ~accent2~
    const runs = []; let mode = 0, buf = '';
    for (const ch of T.s) { if (ch === '*' || ch === '~') { if (buf) runs.push([buf, mode]); buf = ''; const m = ch === '*' ? 1 : 2; mode = mode === m ? 0 : m; continue; } buf += ch; }
    if (buf) runs.push([buf, mode]);
    // words with colours, wrapped to the item width
    const words = []; for (const [s, m] of runs) for (const part of s.split(/(\s+|\n)/)) if (part) words.push([part, m]);
    const lines = [[]], maxW = Math.max(40, it.w), lh = T.size * (T.lineH || 1.2); let lw = 0;
    for (const [w, m] of words) {
      if (w === '\n' || /\n/.test(w)) { lines.push([]); lw = 0; continue; }
      const ww = x.measureText(w).width;
      if (lw + ww > maxW && lines[lines.length - 1].length && !/^\s+$/.test(w)) { lines.push([]); lw = 0; }
      if (!lines[lines.length - 1].length && /^\s+$/.test(w)) continue;
      lines[lines.length - 1].push([w, m, ww]); lw += ww;
    }
    const H = Math.max(lh, lines.length * lh), W = maxW, pad = Math.ceil(T.size * 0.35);
    c.width = Math.ceil(W + pad * 2); c.height = Math.ceil(H + pad * 2);
    const ink = T.color || look.ink, cols = [ink, T.accent || '#e8504a', T.accent2 || '#4a90d9'];
    x.font = font; x.textBaseline = 'alphabetic'; x.direction = T.rtl ? 'rtl' : 'ltr';
    const glyphs = []; // reveal boxes in drawing order
    lines.forEach((ln, li) => {
      const width = ln.reduce((a, w) => a + w[2], 0);
      let cx = T.align === 'left' ? 0 : T.align === 'right' ? W - width : (W - width) / 2;
      const base = pad + li * lh + T.size * 0.95;
      const order = T.rtl ? [...ln].reverse() : ln;
      for (const [w, m] of order) {
        const col = cols[m];
        if (look.style === 'chalk') x.fillStyle = BOARD.chalkPattern(x, col); else x.fillStyle = col;
        if (look.style === 'neon') { x.shadowColor = col; x.shadowBlur = T.size * 0.12; } else x.shadowBlur = 0;
        x.fillText(w, pad + cx, base);
        // per-character boxes (grapheme-ish: split by code point, combine Devanagari marks with the previous box)
        let gx = pad + cx; const chars = [...w];
        for (const ch of chars) { const cw = x.measureText(ch).width; if (/\s/.test(ch)) { gx += cw; continue; } if (/[\u0900-\u0903\u093a-\u094f\u0951-\u0957\u0962\u0963]/.test(ch) && glyphs.length) { glyphs[glyphs.length - 1].w += Math.max(0, cw * 0.4); continue; } glyphs.push({ x: gx, y: base - T.size * 1.05, w: Math.max(cw, T.size * 0.15), h: T.size * 1.35 }); gx += cw; }
        cx += x.measureText(w).width;
      }
    });
    if (T.rtl) glyphs.reverse();
    let gx0 = 1e9, gy0 = 1e9, gx1 = -1e9, gy1 = -1e9; for (const g of glyphs) { gx0 = Math.min(gx0, g.x); gy0 = Math.min(gy0, g.y); gx1 = Math.max(gx1, g.x + g.w); gy1 = Math.max(gy1, g.y + g.h); }
    const cb = glyphs.length ? [gx0 - c.width / 2, gy0 - c.height / 2, gx1 - c.width / 2, gy1 - c.height / 2] : [-10, -10, 10, 10];
    const out = { canvas: c, glyphs, w: c.width, h: c.height, pad, boxW: W, boxH: H, cb };
    if (fontReady) textCache.set(key, out); if (textCache.size > 200) textCache.delete(textCache.keys().next().value);
    return out;
  }
  // world size of an item (design px) — width given, height from the art
  function itemSize(it, look) {
    if (it.type === 'text') { const L = layoutText(it, look || { ink: '#000', style: 'marker' }); return [L.w, L.h]; }
    if (it.type === 'image') { const im = ASSETS.img(it.ref); const r = im ? im.height / im.width : 0.75; return [it.w, it.w * r]; }
    const v = vecFor(it); if (!v) return [it.w, it.w];
    const [x0, y0, x1, y1] = v.box; return [it.w, it.w * (y1 - y0) / (x1 - x0)];
  }
  function itemBox(it, look) { const [w, h] = itemSize(it, look); return [it.x - w / 2, it.y - h / 2, it.x + w / 2, it.y + h / 2]; }
  // what is really drawn (text: the letters, not the wrap width) — used by smart erase
  function contentBox(it, look) { if (it.type === 'text') { const L = layoutText(it, look), b = L.cb; return [it.x + b[0], it.y + b[1], it.x + b[2], it.y + b[3]]; } return itemBox(it, look); }
  const overlapArea = (a, b) => Math.max(0, Math.min(a[2], b[2]) - Math.max(a[0], b[0])) * Math.max(0, Math.min(a[3], b[3]) - Math.max(a[1], b[1]));
  const area = a => (a[2] - a[0]) * (a[3] - a[1]);

  /* ---------- planning ---------- */
  function drawDur(it) { return Math.max(0.1, +it.enter.dur || 2); }
  // sc.lock (seconds) = the scene is tied to its part of the voice-over: it lasts exactly that long and its
  // drawings speed up to fit. it.at (seconds in the scene) = the moment its word is spoken.
  function planScene(P, sc) {
    let ps = planSceneK(P, sc, 1); const L = +sc.lock || 0;
    if (L > 0 && ps.contentEnd > L - 0.25) { const free = sc.items.filter(i => i.at == null).length; if (free) { const k = clamp((L - 0.6) / Math.max(0.5, ps.contentEnd - 0.35), 0.15, 1); ps = planSceneK(P, sc, k); } }
    return ps;
  }
  function planSceneK(P, sc, k) {
    const look = sceneLook(P, sc), sp = 1 / (P.settings.speed || 1), mode = P.settings.eraseMode || 'off', L = +sc.lock || 0;
    const items = sc.items, T = new Map(); let cursor = 0.35, prev = null, drawEnd = 0;
    const sounds = [];
    for (const it of items) {
      const fixed = it.at != null && L > 0;
      let start = fixed ? Math.max(0.05, +it.at) : it.together && prev ? T.get(prev.id).start : cursor + (+it.delay || 0) * sp;
      const box = contentBox(it, look);
      // smart erase: wipe older pictures this one lands on
      if (mode !== 'off' && ['draw', 'hand'].includes(it.enter.type) && !it.together) {
        const victims = [];
        for (const o of items) {
          if (o === it) break; const ot = T.get(o.id); if (!ot || ot.gone <= start || o.smartErase === false) continue;
          const ob = contentBox(o, look), ov = overlapArea(ob, box);
          if (mode === 'all' || (mode === 'overlap' && ov > 0.35 * area(ob)) || (mode === 'covered' && ov > 0.85 * area(ob))) victims.push(o);
        }
        if (victims.length) {
          const ed = Math.min(1.4, 0.55 + 0.18 * victims.length) * sp;
          const e0 = fixed ? Math.max(0.02, start - ed) : start;
          for (const o of victims) { const ot = T.get(o.id); ot.exit = { type: exitType(P, 'erase'), t0: e0, t1: e0 + ed, smart: true }; ot.gone = e0 + ed; }
          if (rubOn(P)) sounds.push({ t: e0, dur: ed, kind: 'erase' });
          if (!fixed) start += ed;
        }
      }
      const dur = (it.enter.type === 'none' ? 0.05 : drawDur(it)) * (fixed ? 1 : sp * k), end = start + dur;
      const rec = { start, end, gone: Infinity, exit: null };
      if (it.exit && it.exit.type !== 'none' && it.exit.when === 'after') { const t0 = end + (+it.exit.after || 0) * sp, d = (+it.exit.dur || 0.8) * sp; rec.exit = { type: exitType(P, it.exit.type), t0, t1: t0 + d }; rec.gone = t0 + d; }
      T.set(it.id, rec);
      if (it.enter.type === 'draw' || it.enter.type === 'hand') sounds.push({ t: start, dur, kind: it.type === 'text' ? 'write' : 'draw' });
      else if (['pop', 'bounce', 'zoom'].includes(it.enter.type)) sounds.push({ t: start, dur: 0.3, kind: 'pop' });
      else if (it.enter.type === 'move') sounds.push({ t: start, dur: 0.4, kind: 'whoosh' });
      cursor = Math.max(cursor, end + (+it.hold || 0) * sp); drawEnd = Math.max(drawEnd, end, rec.exit ? rec.exit.t1 : 0); prev = it;
    }
    let contentEnd = Math.max(cursor, drawEnd, 0.5);
    // exits "at the end of the scene"
    const extra = Math.max(0, +sc.extra || 0);
    let endExit = 0;
    for (const it of items) { if (it.exit && it.exit.type !== 'none' && it.exit.when !== 'after') { const r = T.get(it.id); if (r.exit) continue; const d = (+it.exit.dur || 0.8) * sp, t0 = L > 0 ? L - d : contentEnd + extra; r.exit = { type: exitType(P, it.exit.type), t0, t1: t0 + d }; r.gone = r.exit.t1; endExit = Math.max(endExit, d); } }
    const dur = L > 0 ? Math.max(0.3, L) : contentEnd + extra + endExit;
    // camera keys
    const cam = planCamera(P, sc, T, look, contentEnd);
    return { sc, look, T, dur, contentEnd, sounds, cam };
  }
  function planCamera(P, sc, T, look, contentEnd) {
    const [DW, DH] = dims(P), full = { x: DW / 2, y: DH / 2, z: 1 }, keys = [];
    const c = sc.camera || { mode: 'static', blocks: [] };
    if (c.mode === 'follow' && sc.items.length) {
      let last = full;
      for (const it of sc.items) {
        const r = T.get(it.id); if (!r) continue; const b = itemBox(it, look);
        const bw = b[2] - b[0], bh = b[3] - b[1], z = clamp(Math.min(DW / (bw * 1.6), DH / (bh * 1.6)), 1, 1.9);
        const tgt = { x: clamp((b[0] + b[2]) / 2, DW / 2 / z, DW - DW / 2 / z), y: clamp((b[1] + b[3]) / 2, DH / 2 / z, DH - DH / 2 / z), z };
        keys.push({ t0: Math.max(0, r.start - 0.6), t1: r.start, from: last, to: tgt }); last = tgt;
      }
      const L = +sc.lock || 0, back = L > 0 ? Math.max(contentEnd, L - 1) : contentEnd;
      keys.push({ t0: back, t1: back + Math.min(1.2, L > 0 ? Math.max(0.05, L - back) : (+sc.extra || 0) + 0.01), from: last, to: full });
    }
    for (const b of (c.blocks || [])) {
      const from = b.unlock ? { x: b.sx, y: b.sy, z: b.sz } : null;
      keys.push({ t0: +b.start, t1: +b.start + Math.max(0.05, +b.dur), from, to: { x: +b.x, y: +b.y, z: +b.z } });
    }
    keys.sort((a, b) => a.t0 - b.t0);
    let st = full; for (const k of keys) { if (!k.from) k.from = st; st = k.to; }
    return keys;
  }
  function camAt(keys, t, P) {
    const [DW, DH] = dims(P); let st = { x: DW / 2, y: DH / 2, z: 1 };
    for (const k of keys) { if (t < k.t0) break; if (t >= k.t1) { st = k.to; continue; } const e = Ease.inOut((t - k.t0) / (k.t1 - k.t0)); return { x: lerp(k.from.x, k.to.x, e), y: lerp(k.from.y, k.to.y, e), z: lerp(k.from.z, k.to.z, e) }; }
    return st;
  }
  function transOf(P, sc) { const t = sc.transition || P.settings.transition || { type: 'cut', dur: 0 }, ty = exitType(P, t.type || 'cut'); return { type: ty, dur: ty === 'cut' ? 0 : Math.max(0.2, +t.dur || 1) }; }
  function plan(P) {
    const scenes = []; let t = 0;
    P.scenes.forEach((sc, i) => {
      const ps = planScene(P, sc); ps.t0 = t; ps.t1 = t + ps.dur; t = ps.t1;
      const tr = i < P.scenes.length - 1 ? transOf(P, sc) : { type: 'cut', dur: 0 };
      ps.trans = { ...tr, t0: t, t1: t + tr.dur }; t += tr.dur;
      scenes.push(ps);
    });
    const animEnd = t;
    // audio end
    let audioEnd = 0; for (const tr of P.audio.tracks) for (const c of tr.clips) { if (tr.kind === 'music' && c.loop) continue; audioEnd = Math.max(audioEnd, c.start + clipLen(c)); }
    let total = animEnd; const em = P.settings.endMode;
    if (em === 'audio' && audioEnd > 0) total = audioEnd; else if (em === 'both') total = Math.max(animEnd, audioEnd);
    if (scenes.length && total > animEnd) { const last = scenes[scenes.length - 1]; last.t1 += total - animEnd; last.dur += total - animEnd; last.trans.t0 = last.trans.t1 = total; }
    return { scenes, total: Math.max(0.5, total), animEnd, audioEnd, P };
  }
  function clipLen(c) { const a = ASSETS.get(c.ref) || (c.gen && typeof MUSIC !== 'undefined' && MUSIC.cached(c.gen)); const full = a && (a.dur || a.duration) || c.dur || 0; return c.dur != null ? c.dur : Math.max(0, full - (c.offset || 0)); }
  function soundCues(pl) {
    const out = [];
    for (const ps of pl.scenes) {
      for (const s of ps.sounds) out.push({ t: ps.t0 + s.t, dur: s.dur, kind: s.kind });
      if (ps.trans.dur > 0) out.push({ t: ps.trans.t0, dur: ps.trans.dur, kind: ps.trans.type === 'erase' ? 'erase' : 'whoosh' });
    }
    return out;
  }

  /* ---------- drawing helpers ---------- */
  function strokeCum(s) { if (s.cum) return s.cum; const n = s.pts.length / 2, c = new Float32Array(n); for (let i = 1; i < n; i++) c[i] = c[i - 1] + Math.hypot(s.pts[i * 2] - s.pts[i * 2 - 2], s.pts[i * 2 + 1] - s.pts[i * 2 - 1]); s.cum = c; return c; }
  // draw the first `len` units of a stroke; returns the pen tip
  function partialStroke(ctx, s, len) {
    const p = s.pts, c = strokeCum(s), n = p.length / 2; ctx.beginPath(); ctx.moveTo(p[0], p[1]);
    let tip = [p[0], p[1]];
    for (let i = 1; i < n; i++) {
      if (c[i] <= len) { ctx.lineTo(p[i * 2], p[i * 2 + 1]); tip = [p[i * 2], p[i * 2 + 1]]; }
      else { const k = (len - c[i - 1]) / Math.max(1e-6, c[i] - c[i - 1]); const x = lerp(p[i * 2 - 2], p[i * 2], k), y = lerp(p[i * 2 - 1], p[i * 2 + 1], k); ctx.lineTo(x, y); tip = [x, y]; break; }
    }
    ctx.stroke(); return tip;
  }
  function fullStroke(ctx, s) { const p = s.pts; ctx.beginPath(); ctx.moveTo(p[0], p[1]); for (let i = 2; i < p.length; i += 2) ctx.lineTo(p[i], p[i + 1]); ctx.stroke(); }
  function lineWidthFor(it, w) { return clamp(1.8 + w * 0.0105, 2.4, 11) * (it.lineScale || 1); }

  // vector art at progress p (0..1). Returns the pen tip in local art units (or null)
  function drawVec(ctx, v, it, look, p, cm) {
    const [x0, y0, x1, y1] = v.box, k = it.w / (x1 - x0);
    ctx.save(); ctx.scale(k, k); ctx.translate(-(x0 + x1) / 2, -(y0 + y1) / 2);
    const ink = it.color || look.ink, lw = lineWidthFor(it, it.w) / k;
    const hasFill = v.parts.some(q => q.fill), linePhase = cm === 'after' && hasFill ? 0.8 : 1;
    const lp = clamp(p / linePhase, 0, 1), cp = cm === 'after' && hasFill ? clamp((p - linePhase) / (1 - linePhase), 0, 1) : 0;
    if (!v.order) revealOrder(v, it.type === 'char');
    const shownTotal = lp * v.total; let tip = null, tipPart = null;
    const fillable = v.parts.filter(q => q.fill).length; let fi = 0;
    for (const part of v.parts) {
      let budget = clamp(shownTotal - part.rs, 0, part.len + 1e-6);
      const partDone = budget >= part.len - 1e-6;
      // fill (occluding background for line art, colour otherwise)
      if (part.fill && part.path) {
        const reached = budget > 0 && partDone;
        if (reached || p >= 1) {
          let col = null, a = 1;
          if (cm === 'line') col = look.bg;
          else if (cm === 'with') col = part.fill;
          else { const ci = clamp(cp * fillable - fi, 0, 1); col = look.bg; if (ci > 0) { ctx.save(); BOARD.fillStyle(ctx, look, look.bg); ctx.fill(part.path); ctx.restore(); col = part.fill; a = ci; } }
          if (look.style === 'chalk' && col === look.bg) col = null;  // chalk boards: line art stays see-through like real chalk
          if (col && look.dark && col !== look.bg && luminance(col) > 0.93) col = look.style === 'chalk' ? null : look.bg;  // white paper parts on dark boards
          if (col) { ctx.save(); ctx.globalAlpha *= a; ctx.shadowBlur = 0; BOARD.fillStyle(ctx, look, col); ctx.fill(part.path); ctx.restore(); }
        }
        fi++;
      }
      ctx.save(); BOARD.inkStyle(ctx, look, ink, lw);
      for (const s of part.strokes) {
        if (budget <= 0) break;
        if (budget >= s.len) { fullStroke(ctx, s); budget -= s.len; }
        else { const tp = partialStroke(ctx, s, budget); budget = 0; if (!partDone) { tip = tp; tipPart = part; } }
      }
      ctx.restore();
      if (!partDone && !tip && part.rs <= shownTotal && part.strokes.length) { /* reveal sits exactly at a stroke joint */ const s = part.strokes[0]; tip = [s.pts[0], s.pts[1]]; }
    }
    // colouring phase: the hand hovers over the part being coloured
    if (cp > 0 && cp < 1 && fillable) { const idx = Math.min(fillable - 1, Math.floor(cp * fillable)), part = v.parts.filter(q => q.fill)[idx]; const s = part.strokes[0]; if (s) { const j = Math.floor(((cp * fillable) % 1) * (s.pts.length / 2 - 1)); tip = [s.pts[j * 2], s.pts[j * 2 + 1]]; } }
    ctx.restore();
    if (!tip) return null; return [(tip[0] - (x0 + x1) / 2) * k, (tip[1] - (y0 + y1) / 2) * k];
  }

  // characters draw from the head down; layering (fills) still follows the art's own order
  function revealOrder(v, topDown) {
    const idx = v.parts.map((p, i) => i);
    if (topDown) { const top = p => { let m = 1e9; for (const s of p.strokes) for (let k = 1; k < s.pts.length; k += 2) m = Math.min(m, s.pts[k]); return m; }; const tops = v.parts.map(top); idx.sort((a, b) => tops[a] - tops[b] || a - b); }
    let acc = 0; for (const i of idx) { v.parts[i].rs = acc; acc += v.parts[i].len; }
    v.order = idx;
  }
  // bitmaps: processed (normal / ink / invert) copy, cached
  const procCache = new Map();
  function imageFor(it, look) {
    const a = ASSETS.get(it.ref); if (!a || !a.img) return null;
    let mode = it.imgMode || 'auto'; if (mode === 'auto') mode = a.white > 0.55 ? (look.dark ? 'ink' : 'clear') : 'normal';
    if (mode === 'normal') return a.img;
    const key = it.ref + mode + look.ink; if (procCache.has(key)) return procCache.get(key);
    const c = VEC.inkify(a.img, it.color || look.ink, mode); procCache.set(key, c); return c;
  }
  const chainCache = new Map();
  function chainsFor(it) {
    const mode = drawModeOf(it);
    if (mode === 'custom' && it.draw.paths && it.draw.paths.length) return { chains: it.draw.paths, brush: it.draw.brush || 0.08, rest: 'fade' };
    if (mode === 'smart') { if (!chainCache.has(it.ref)) { const a = ASSETS.get(it.ref); chainCache.set(it.ref, a && a.img ? VEC.traceChains(a.img) : [[0, .5, 1, .5]]); } return { chains: chainCache.get(it.ref), brush: 0.03, rest: 'fade' }; }
    const a = ASSETS.get(it.ref), r = a && a.img ? a.img.width / a.img.height : 1;
    const sw = VEC.sweepPath(r); return { chains: sw.chains, brush: sw.brush, rest: 'none' };
  }
  function drawModeOf(it) { const m = it.draw && it.draw.mode || 'auto'; if (m !== 'auto') return m; if (it.type === 'image') { const a = ASSETS.get(it.ref); return a && a.white > 0.55 ? 'smart' : 'sweep'; } return 'svg'; }
  let scratch = null, scratch2 = null;
  function scratchCanvas(w, h, two) { let c = two ? scratch2 : scratch; if (!c) { c = document.createElement('canvas'); if (two) scratch2 = c; else scratch = c; } if (c.width < w) c.width = w; if (c.height < h) c.height = h; return c; }
  // reveal along chains (in 0..1 image space) up to progress p, as a mask. Returns tip in 0..1 space
  function chainMask(mx, chains, brush, p, w, h) {
    let total = 0; const lens = chains.map(c => { const L = VEC.polyLen(c.map((v, i) => i % 2 ? v * h : v * w)); total += L; return L; });
    let budget = p * total, tip = null;
    mx.lineCap = 'round'; mx.lineJoin = 'round'; mx.strokeStyle = '#000'; mx.lineWidth = Math.max(2, brush * Math.max(w, h));
    for (let i = 0; i < chains.length && budget > 0; i++) {
      const c = chains[i]; mx.beginPath(); mx.moveTo(c[0] * w, c[1] * h); tip = [c[0], c[1]];
      for (let j = 2; j < c.length; j += 2) {
        const sx = c[j - 2] * w, sy = c[j - 1] * h, ex = c[j] * w, ey = c[j + 1] * h, L = Math.hypot(ex - sx, ey - sy);
        if (L <= budget) { mx.lineTo(ex, ey); budget -= L; tip = [c[j], c[j + 1]]; }
        else { const k = budget / L; mx.lineTo(sx + (ex - sx) * k, sy + (ey - sy) * k); tip = [(sx + (ex - sx) * k) / w, (sy + (ey - sy) * k) / h]; budget = 0; break; }
      }
      if (c.length === 2) mx.lineTo(c[0] * w + 0.1, c[1] * h);
      mx.stroke();
    }
    return tip;
  }
  function drawImageItem(ctx, it, look, p, scale) {
    const img = imageFor(it, look); if (!img) return null;
    const [w, h] = itemSize(it, look);
    if (p >= 1) { ctx.drawImage(img, -w / 2, -h / 2, w, h); return null; }
    if (p <= 0) return null;
    const mode = drawModeOf(it);
    if (mode === 'none') { ctx.globalAlpha *= clamp(p * 4, 0, 1); ctx.drawImage(img, -w / 2, -h / 2, w, h); return null; }
    const { chains, brush, rest } = chainsFor(it);
    const linePart = rest === 'fade' ? 0.78 : 1, lp = clamp(p / linePart, 0, 1), fp = rest === 'fade' ? clamp((p - linePart) / (1 - linePart), 0, 1) : 0;
    const pw = Math.max(8, Math.min(1600, Math.round(w * scale))), ph = Math.max(8, Math.min(1600, Math.round(h * scale)));
    const c = scratchCanvas(pw, ph), x = c.getContext('2d'); x.setTransform(1, 0, 0, 1, 0, 0); x.globalCompositeOperation = 'source-over'; x.globalAlpha = 1; x.clearRect(0, 0, pw, ph);
    const tip = chainMask(x, chains, brush, lp, pw, ph);
    x.globalCompositeOperation = 'source-in'; x.drawImage(img, 0, 0, pw, ph);
    x.globalCompositeOperation = 'source-over';
    if (fp > 0) { x.globalAlpha = fp; x.drawImage(img, 0, 0, pw, ph); x.globalAlpha = 1; }
    ctx.drawImage(c, 0, 0, pw, ph, -w / 2, -h / 2, w, h);
    if (fp > 0) { const a = Math.min(fp, 0.999); return [(-0.5 + ((a * 7) % 1)) * w * 0.8, (-0.4 + a * 0.8) * h]; }
    return tip ? [(tip[0] - 0.5) * w, (tip[1] - 0.5) * h] : null;
  }
  function drawTextItem(ctx, it, look, p) {
    const L = layoutText(it, look), n = L.glyphs.length, w = L.w, h = L.h;
    if (p >= 1 || !n) { ctx.drawImage(L.canvas, -w / 2, -h / 2); return null; }
    if (p <= 0) return null;
    const f = p * n, done = Math.floor(f), part = f - done;
    ctx.save(); ctx.beginPath();
    for (let i = 0; i < done; i++) { const g = L.glyphs[i]; ctx.rect(g.x - w / 2 - 2, g.y - h / 2, g.w + 4, g.h); }
    let tip = null;
    if (done < n) { const g = L.glyphs[done], rtl = it.text.rtl; const gw = (g.w + 4) * part; ctx.rect(rtl ? g.x + g.w + 2 - gw - w / 2 : g.x - 2 - w / 2, g.y - h / 2, gw, g.h); tip = [(rtl ? g.x + g.w - gw : g.x + gw) - w / 2, g.y - h / 2 + g.h * (0.55 + 0.22 * Math.sin(part * Math.PI * 4))]; }
    ctx.clip(); ctx.drawImage(L.canvas, -w / 2, -h / 2); ctx.restore();
    return tip;
  }
  // full item at progress p, in item-local space; returns tip (local) or null
  function drawItemBody(ctx, it, look, p, cm, scale) {
    if (it.type === 'text') return drawTextItem(ctx, it, look, p);
    if (it.type === 'image') return drawImageItem(ctx, it, look, p, scale);
    const v = vecFor(it); if (!v) return null;
    return drawVec(ctx, v, it, look, p, cm);
  }
  function zigzag(bw, bh, rows) { const pts = []; for (let r = 0; r < rows; r++) { const y = -bh / 2 + (r + 0.5) * bh / rows; if (r % 2 === 0) pts.push([-bw / 2 - 10, y], [bw / 2 + 10, y]); else pts.push([bw / 2 + 10, y], [-bw / 2 - 10, y]); } return pts; }
  function along(pts, k) { let L = 0; const seg = []; for (let i = 1; i < pts.length; i++) { const l = Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]); seg.push(l); L += l; } let b = k * L; for (let i = 1; i < pts.length; i++) { if (b <= seg[i - 1]) { const f = b / seg[i - 1]; return [lerp(pts[i - 1][0], pts[i][0], f), lerp(pts[i - 1][1], pts[i][1], f), i]; } b -= seg[i - 1]; } const l = pts[pts.length - 1]; return [l[0], l[1], pts.length - 1]; }

  /* ---------- one scene at local time t (world space; camera already applied) ---------- */
  function drawScene(ctx, P, ps, t, scale) {
    const { sc, look, T } = ps, cm0 = P.settings.colorMode || 'after';
    const order = [...sc.items].sort((a, b) => (a.z || 0) - (b.z || 0));
    let hand = null;   // { x, y, tool } in world space
    for (const it of order) {
      const r = T.get(it.id); if (!r) continue;
      if (t < r.start && it.enter.type !== 'none') continue;
      if (t < r.start) continue;
      if (t >= r.gone) continue;
      const cm = it.colorMode || cm0;
      const [w, h] = itemSize(it, look);
      let p = r.end > r.start ? clamp((t - r.start) / (r.end - r.start), 0, 1) : 1;
      ctx.save(); ctx.translate(it.x, it.y);
      let alpha = it.opacity ?? 1, sx = 1, sy = 1, dx = 0, dy = 0, drawP = 1;
      const et = it.enter.type, DW = dims(P)[0], DH = dims(P)[1];
      if (et === 'draw') drawP = p;
      else if (et === 'fade') alpha *= Ease.inOut(p);
      else if (et === 'pop') { const e = Ease.back(p); sx = sy = Math.max(0, e); }
      else if (et === 'zoom') { const e = Ease.out(p); sx = sy = e; alpha *= clamp(p * 3, 0, 1); }
      else if (et === 'bounce') { const e = Ease.bounce(p); dy = -(1 - e) * (it.y + h); }
      else if (et === 'move' || et === 'hand') {
        const e = et === 'hand' ? Ease.inOut(p) : Ease.out(p), dir = it.enter.dir || 'left';
        const off = { left: [-(it.x + w), 0], right: [DW - it.x + w, 0], top: [0, -(it.y + h)], bottom: [0, DH - it.y + h] }[dir] || [0, 0];
        dx = off[0] * (1 - e); dy = off[1] * (1 - e);
        if (et === 'hand' && p < 1) hand = { grab: [w * 0.1, h * 0.25] };
      }
      // exit
      let ex = null;
      if (r.exit && t >= r.exit.t0) {
        const q = clamp((t - r.exit.t0) / Math.max(1e-3, r.exit.t1 - r.exit.t0), 0, 1), typ = r.exit.type;
        if (typ === 'fade') alpha *= 1 - Ease.inOut(q);
        else if (typ === 'zoom') { sx *= 1 - Ease.in(q); sy *= 1 - Ease.in(q); }
        else if (typ === 'pop') { const e = q < 0.3 ? 1 + q : (1.3 * (1 - (q - 0.3) / 0.7)); sx *= e; sy *= e; }
        else if (typ === 'move') { const dir = it.exit.dir || 'right'; const e = Ease.in(q); const off = { left: [-(it.x + w), 0], right: [DW - it.x + w, 0], top: [0, -(it.y + h)], bottom: [0, DH - it.y + h] }[dir] || [0, 0]; dx += off[0] * e; dy += off[1] * e; }
        else if (typ === 'erase') ex = q;
      }
      ctx.translate(dx, dy);
      if (hand && hand.grab) { const m = ctx.getTransform(), wp = new DOMPoint(hand.grab[0], hand.grab[1]).matrixTransform(m); hand = { sx: wp.x, sy: wp.y, tool: 'pen' }; }
      ctx.rotate((it.rot || 0) * Math.PI / 180); ctx.scale((it.flipX ? -1 : 1) * sx, (it.flipY ? -1 : 1) * sy); ctx.globalAlpha *= alpha;
      let tip = null;
      if (ex != null) {
        // draw into a scratch canvas, then wipe it away along a zigzag
        const pw = Math.max(8, Math.min(1800, Math.round((w + 40) * scale))), ph = Math.max(8, Math.min(1800, Math.round((h + 40) * scale)));
        const c = scratchCanvas(pw, ph, true), x = c.getContext('2d'); x.setTransform(1, 0, 0, 1, 0, 0); x.globalCompositeOperation = 'source-over'; x.globalAlpha = 1; x.clearRect(0, 0, pw, ph);
        x.setTransform(pw / (w + 40), 0, 0, ph / (h + 40), pw / 2, ph / 2); drawItemBody(x, it, look, drawP, cm, scale);
        const rows = clamp(Math.round(h / Math.max(60, Math.min(w, h) / 3)), 2, 6), zz = zigzag(w, h, rows), pos = along(zz, ex);
        x.globalCompositeOperation = 'destination-out'; x.lineCap = 'round'; x.lineJoin = 'round'; x.lineWidth = h / rows * 1.25; x.beginPath(); x.moveTo(zz[0][0], zz[0][1]); for (let i = 1; i < pos[2]; i++) x.lineTo(zz[i][0], zz[i][1]); x.lineTo(pos[0], pos[1]); x.stroke();
        x.globalCompositeOperation = 'source-over';
        ctx.drawImage(c, 0, 0, pw, ph, -(w + 40) / 2, -(h + 40) / 2, w + 40, h + 40);
        if (ex < 1) { const m = ctx.getTransform(); const wp = new DOMPoint(pos[0], pos[1]).matrixTransform(m); hand = { sx: wp.x, sy: wp.y, tool: 'eraser' }; }
      } else {
        tip = drawItemBody(ctx, it, look, drawP, cm, scale);
        if (et === 'draw' && p > 0 && p < 1 && tip) { const m = ctx.getTransform(); const wp = new DOMPoint(tip[0], tip[1]).matrixTransform(m); hand = { sx: wp.x, sy: wp.y, tool: 'pen' }; }
      }
      ctx.restore();
    }
    return hand;
  }

  /* ---------- frame ---------- */
  function sceneAt(pl, t) { for (const ps of pl.scenes) { if (t < ps.t1) return { ps, local: t - ps.t0, trans: null }; if (t < ps.trans.t1 && ps.trans.dur > 0) return { ps, local: ps.dur, trans: { q: (t - ps.trans.t0) / ps.trans.dur, ...ps.trans } }; } const last = pl.scenes[pl.scenes.length - 1]; return { ps: last, local: last ? last.dur : 0, trans: null }; }
  function renderSceneTo(ctx, W, H, P, ps, local, opts = {}) {
    const [DW, DH] = dims(P), base = W / DW, cam = camAt(ps.cam, local, P);
    const bg = BOARD.bgLayer(ps.look.board.board, W, H, ps.look.board);
    ctx.save();
    if (cam.z !== 1 || cam.x !== DW / 2 || cam.y !== DH / 2) { ctx.translate(W / 2, H / 2); ctx.scale(cam.z, cam.z); ctx.translate(-cam.x * base, -cam.y * base); ctx.drawImage(bg, 0, 0, W, H); }
    else ctx.drawImage(bg, 0, 0, W, H);
    ctx.scale(base, base);
    const hand = ps.sc.items.length ? drawScene(ctx, P, ps, local, base * cam.z) : null;
    const m = ctx.getTransform(); ctx.restore();
    return { hand, cam, worldToScreen: m };
  }
  // hand path planning (screen space) — smooth travel between drawings, enters and leaves the frame
  function handPos(ps, local, W, H, P, live, cam) {
    if (live) return live;
    // find previous and next drawing segments
    const segs = [];
    for (const it of ps.sc.items) { const r = ps.T.get(it.id); if (!r) continue; if (it.enter.type === 'draw') segs.push([r.start, r.end, it]); if (r.exit && r.exit.type === 'erase') segs.push([r.exit.t0, r.exit.t1, it]); }
    segs.sort((a, b) => a[0] - b[0]);
    if (!segs.length) return null;
    const away = { sx: W * 1.15, sy: H * 1.25 };
    let prev = null, next = null; for (const s of segs) { if (s[1] <= local) prev = s; else if (s[0] > local && !next) next = s; }
    const [DW] = dims(P), base = W / DW;
    const toScr = (wx, wy) => { const [DW2, DH2] = dims(P); return { sx: (wx - cam.x) * base * cam.z + W / 2, sy: (wy - cam.y) * base * cam.z + H / 2 }; };
    const ptOf = (s, end) => { const it = s[2]; return toScr(it.x + (end ? itemW(it) * 0.3 : -itemW(it) * 0.3), it.y); };
    function itemW(it) { return it.w || 200; }
    const travel = 0.45;
    if (!prev && next) { if (next[0] - local > travel) return null; const k = Ease.out(1 - (next[0] - local) / travel), a = ptOf(next, false); return { sx: lerp(away.sx, a.sx, k), sy: lerp(away.sy, a.sy, k), tool: 'pen' }; }
    if (prev && !next) { const k = clamp((local - prev[1]) / travel, 0, 1); if (k >= 1) return null; const a = ptOf(prev, true); return { sx: lerp(a.sx, away.sx, Ease.in(k)), sy: lerp(a.sy, away.sy, Ease.in(k)), tool: 'pen' }; }
    if (prev && next) {
      const gap = next[0] - prev[1], a = ptOf(prev, true), b = ptOf(next, false);
      if (gap > 1.6) { // leave and come back for long pauses
        if (local - prev[1] < travel) { const k = Ease.in((local - prev[1]) / travel); return { sx: lerp(a.sx, away.sx, k), sy: lerp(a.sy, away.sy, k), tool: 'pen' }; }
        if (next[0] - local < travel) { const k = Ease.out(1 - (next[0] - local) / travel); return { sx: lerp(away.sx, b.sx, k), sy: lerp(away.sy, b.sy, k), tool: 'pen' }; }
        return null;
      }
      const k = Ease.inOut(clamp((local - prev[1]) / Math.max(0.05, gap), 0, 1)); return { sx: lerp(a.sx, b.sx, k), sy: lerp(a.sy, b.sy, k) - Math.sin(k * Math.PI) * H * 0.04, tool: 'pen' };
    }
    return null;
  }
  function drawHand(ctx, P, ps, h, W, H, t) {
    if (!h) return;
    const ho = { ...ps.look.hand }; if (ho.kind === 'none') return;
    if (h.tool === 'eraser') ho.tool = 'eraser';
    const size = H * 0.42 * (ho.size || 1) * (P.settings.aspect === '9:16' ? 0.75 : 1);
    const wob = Math.sin(t * 7.3) * 0.025 + Math.sin(t * 3.1) * 0.02;
    HANDS.draw(ctx, ho, h.sx, h.sy, size, wob);
  }
  // subtitles timed to the spoken words (scenes made from a script + voice-over): the word being said lights up
  const chunkCache = new WeakMap();
  function wordChunks(words) {
    const out = []; let cur = [];
    for (const w of words) { cur.push(w); const len = cur.reduce((a, x) => a + x.w.length + 1, 0); if (len > 40 || /[.!?।]$/.test(w.w)) { out.push(cur); cur = []; } }
    if (cur.length) out.push(cur); return out;
  }
  function drawWordSubtitle(ctx, P, ps, local, W, H) {
    const S = P.settings.subtitles, sc = ps.sc; let ch = chunkCache.get(sc.words); if (!ch) chunkCache.set(sc.words, ch = wordChunks(sc.words));
    if (!ch.length) return;
    let show = ch[0]; for (const c of ch) { if (c[0].t <= local + 0.05) show = c; else break; }
    let cur = -1; show.forEach((w, i) => { if (w.t <= local + 0.05) cur = i; });
    const fs = Math.round(Math.min(W, H) * 0.044 * (S.size || 1));
    ctx.save(); ctx.font = `700 ${fs}px "Mukta", "Hind", sans-serif`; ctx.textBaseline = 'middle'; ctx.textAlign = 'left';
    const sp = ctx.measureText(' ').width, ws = show.map(w => ctx.measureText(w.w).width), tw = ws.reduce((a, b) => a + b, 0) + sp * (show.length - 1), y = H - fs * 1.6;
    let x = W / 2 - tw / 2;
    if (S.style !== 'outline') { ctx.fillStyle = 'rgba(0,0,0,0.62)'; const pw = tw + fs * 1.2, ph = fs * 1.55; roundRect(ctx, W / 2 - pw / 2, y - ph / 2, pw, ph, fs * 0.3); ctx.fill(); }
    show.forEach((w, i) => {
      if (S.style === 'outline') { ctx.lineWidth = fs * 0.16; ctx.strokeStyle = '#000'; ctx.lineJoin = 'round'; ctx.strokeText(w.w, x, y); }
      ctx.fillStyle = i === cur ? '#ffd84a' : '#fff'; ctx.fillText(w.w, x, y + fs * 0.04); x += ws[i] + sp;
    });
    ctx.restore();
  }
  function drawSubtitle(ctx, P, ps, local, W, H) {
    const S = P.settings.subtitles; if (!S || !S.on) return;
    if (ps.sc.words && ps.sc.words.length) return drawWordSubtitle(ctx, P, ps, local, W, H);
    if (!ps.sc.subtitle) return;
    const text = ps.sc.subtitle.trim(); if (!text) return;
    const words = text.split(/\s+/), chunks = []; let cur = [];
    for (const w of words) { cur.push(w); if (cur.join(' ').length > 46 || /[.!?।]$/.test(w)) { chunks.push(cur.join(' ')); cur = []; } }
    if (cur.length) chunks.push(cur.join(' '));
    const total = chunks.reduce((a, c) => a + c.length, 0), span = ps.dur; let acc = 0, show = chunks[chunks.length - 1];
    for (const c of chunks) { if (local < (acc + c.length) / total * span) { show = c; break; } acc += c.length; }
    const fs = Math.round(Math.min(W, H) * 0.042 * (S.size || 1));
    ctx.save(); ctx.font = `700 ${fs}px "Mukta", "Hind", sans-serif`; ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
    const tw = ctx.measureText(show).width, y = H - fs * 1.6;
    if (S.style !== 'outline') { ctx.fillStyle = 'rgba(0,0,0,0.62)'; const pw = tw + fs * 1.2, ph = fs * 1.55; roundRect(ctx, W / 2 - pw / 2, y - ph / 2, pw, ph, fs * 0.3); ctx.fill(); ctx.fillStyle = '#fff'; ctx.fillText(show, W / 2, y + fs * 0.04); }
    else { ctx.lineWidth = fs * 0.16; ctx.strokeStyle = '#000'; ctx.lineJoin = 'round'; ctx.strokeText(show, W / 2, y); ctx.fillStyle = '#fff'; ctx.fillText(show, W / 2, y); }
    ctx.restore();
  }
  function roundRect(ctx, x, y, w, h, r) { ctx.beginPath(); ctx.moveTo(x + r, y); ctx.arcTo(x + w, y, x + w, y + h, r); ctx.arcTo(x + w, y + h, x, y + h, r); ctx.arcTo(x, y + h, x, y, r); ctx.arcTo(x, y, x + w, y, r); ctx.closePath(); }
  function drawWatermark(ctx, P, W, H) {
    const M = P.settings.watermark; if (!M || !M.on) return;
    const img = M.imageId && ASSETS.img(M.imageId), s = Math.min(W, H) * 0.12 * (M.size || 1), pad = Math.min(W, H) * 0.03;
    ctx.save(); ctx.globalAlpha = M.opacity ?? 0.5;
    let w = s, h = s; if (img) { const r = img.width / img.height; if (r > 1) h = s / r; else w = s * r; }
    else { ctx.font = `700 ${Math.round(s * 0.32)}px "Poppins", sans-serif`; w = ctx.measureText(M.text || '').width; h = s * 0.4; }
    const x = M.pos.includes('r') ? W - pad - w : pad, y = M.pos.includes('b') ? H - pad - h : pad;
    if (img) ctx.drawImage(img, x, y, w, h); else if (M.text) { ctx.fillStyle = '#ffffff'; ctx.strokeStyle = 'rgba(0,0,0,0.6)'; ctx.lineWidth = s * 0.03; ctx.textBaseline = 'top'; ctx.strokeText(M.text, x, y); ctx.fillText(M.text, x, y); }
    ctx.restore();
  }
  let off1 = null, off2 = null;
  function offscreen(i, W, H) { let c = i ? off2 : off1; if (!c) { c = document.createElement('canvas'); if (i) off2 = c; else off1 = c; } if (c.width !== W || c.height !== H) { c.width = W; c.height = H; } return c; }
  function render(ctx, W, H, pl, t, opts = {}) {
    const P = pl.P; ctx.save(); ctx.setTransform(1, 0, 0, 1, 0, 0); ctx.globalAlpha = 1; ctx.globalCompositeOperation = 'source-over'; ctx.shadowBlur = 0;
    if (!pl.scenes.length) { ctx.fillStyle = '#fff'; ctx.fillRect(0, 0, W, H); ctx.restore(); return; }
    const { ps, local, trans } = sceneAt(pl, Math.min(t, pl.total - 1e-4));
    if (!trans) {
      const r = renderSceneTo(ctx, W, H, P, ps, local, opts);
      if (!opts.noHand) drawHand(ctx, P, ps, handPos(ps, local, W, H, P, r.hand, r.cam), W, H, t);
    } else {
      const i = pl.scenes.indexOf(ps), nx = pl.scenes[i + 1], q = clamp(trans.q, 0, 1), e = Ease.inOut(q);
      const A = offscreen(0, W, H), ax = A.getContext('2d'); ax.setTransform(1, 0, 0, 1, 0, 0); renderSceneTo(ax, W, H, P, ps, ps.dur);
      const B = offscreen(1, W, H), bx = B.getContext('2d'); bx.setTransform(1, 0, 0, 1, 0, 0); if (nx) renderSceneTo(bx, W, H, P, nx, 0); else { bx.fillStyle = '#fff'; bx.fillRect(0, 0, W, H); }
      const ty = trans.type;
      if (ty === 'fade') { ctx.drawImage(A, 0, 0); ctx.globalAlpha = e; ctx.drawImage(B, 0, 0); ctx.globalAlpha = 1; }
      else if (ty === 'slide-left') { ctx.drawImage(A, 0, 0); ctx.drawImage(B, W * (1 - e), 0); }
      else if (ty === 'slide-up') { ctx.drawImage(A, 0, 0); ctx.drawImage(B, 0, H * (1 - e)); }
      else if (ty === 'push' || ty === 'pan') { ctx.drawImage(A, -W * e, ty === 'pan' ? -H * 0.12 * Math.sin(e * Math.PI) : 0); ctx.drawImage(B, W * (1 - e), ty === 'pan' ? -H * 0.12 * Math.sin(e * Math.PI) : 0); }
      else if (ty === 'zoom') { if (q < 0.5) { const z = 1 + Ease.in(q * 2) * 2.5; ctx.translate(W / 2, H / 2); ctx.scale(z, z); ctx.globalAlpha = 1 - q * 2 * 0.6; ctx.drawImage(A, -W / 2, -H / 2); } else { const z = 0.6 + Ease.out((q - 0.5) * 2) * 0.4; ctx.drawImage(A, 0, 0); ctx.globalAlpha = (q - 0.5) * 2; ctx.translate(W / 2, H / 2); ctx.scale(z, z); ctx.drawImage(B, -W / 2, -H / 2); } }
      else if (ty === 'wipe') { ctx.drawImage(A, 0, 0); ctx.save(); ctx.beginPath(); ctx.rect(0, 0, W * e, H); ctx.clip(); ctx.drawImage(B, 0, 0); ctx.restore(); }
      else if (ty === 'circle') { ctx.drawImage(A, 0, 0); ctx.save(); ctx.beginPath(); ctx.arc(W / 2, H / 2, Math.hypot(W, H) / 2 * e, 0, Math.PI * 2); ctx.clip(); ctx.drawImage(B, 0, 0); ctx.restore(); }
      else if (ty === 'erase') {
        // the eraser wipes the old board clean, row by row; the new board shows through
        ctx.drawImage(B, 0, 0);
        const rows = 4, zz = zigzag(W * 1.02, H, rows).map(p => [p[0] + W / 2, p[1] + H / 2]), pos = along(zz, q);
        ax.save(); ax.globalCompositeOperation = 'destination-out'; ax.lineCap = 'round'; ax.lineJoin = 'round'; ax.lineWidth = H / rows * 1.3; ax.beginPath(); ax.moveTo(zz[0][0], zz[0][1]); for (let k = 1; k < pos[2]; k++) ax.lineTo(zz[k][0], zz[k][1]); ax.lineTo(pos[0], pos[1]); ax.stroke(); ax.restore();
        ctx.drawImage(A, 0, 0);
        if (!opts.noHand && q < 0.98) drawHand(ctx, P, ps, { sx: pos[0], sy: pos[1], tool: 'eraser' }, W, H, t);
      }
      else { ctx.drawImage(q < 0.5 ? A : B, 0, 0); }
      ctx.globalAlpha = 1; ctx.setTransform(1, 0, 0, 1, 0, 0);
    }
    if (!opts.noOverlay) { ctx.setTransform(1, 0, 0, 1, 0, 0); drawSubtitle(ctx, P, trans ? (pl.scenes[pl.scenes.indexOf(ps) + 1] || ps) : ps, trans ? 0 : local, W, H); drawWatermark(ctx, P, W, H); }
    ctx.restore();
  }
  // final look of one scene (thumbnails, editor background)
  function renderSceneEnd(ctx, W, H, P, sc, opts = {}) {
    const ps = planScene(P, sc); ps.t0 = 0; ps.t1 = ps.dur;
    ctx.save(); ctx.setTransform(1, 0, 0, 1, 0, 0);
    const [DW] = dims(P), base = W / DW, bg = BOARD.bgLayer(ps.look.board.board, W, H, ps.look.board); ctx.drawImage(bg, 0, 0, W, H);
    if (!opts.boardOnly) { ctx.scale(base, base); drawScene(ctx, P, ps, opts.t ?? ps.contentEnd + 0.01, base); }
    ctx.restore(); return ps;
  }
  return { rubOn, contentBox, DIMS, dims, TRANS, ENTERS, EXITS, ERASE_MODES, COLOR_MODES, defaultSettings, newScene, newItem, newProject, sceneLook, plan, planScene, render, renderSceneEnd, itemSize, itemBox, layoutText, soundCues, vecFor, clipLen, drawModeOf, sceneAt, clearCaches: () => { textCache.clear(); procCache.clear(); chainCache.clear(); } };
})();
