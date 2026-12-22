/* Rekha Studio — AI pictures from your script.
   1. Writes image-generation prompts from the script: one picture per sentence (or per 2), packed into 3×2 or 3×3
      grid sheets, so one generated image gives 6 or 9 pictures.
   2. You paste (or upload / share) the generated grid back; the cutter finds the gaps between the panels by itself
      (you can drag the cut lines), trims the borders and gives each picture to its sentence.
   Works with any image tool (Gemini, ChatGPT, Meta AI, Ideogram, Leonardo, Midjourney…). */
'use strict';
const PICS = (() => {
  const STYLES = {
    doodle: { n: 'Whiteboard doodle', white: true, s: 'whiteboard explainer doodle: clean hand-drawn black marker outlines with a few flat soft colours, plenty of empty pure white background around the drawing, simple and easy to understand at a glance' },
    cartoon: { n: '2D cartoon', s: 'bright 2D flat cartoon illustration with bold clean outlines, cheerful colours and a simple uncluttered background' },
    '3d': { n: '3D animation', s: 'cute 3D animated-film style, soft studio lighting, rich colours, expressive characters' },
    real: { n: 'Realistic photo', s: 'photorealistic cinematic photograph, natural light, shallow depth of field, sharp detail' },
    comic: { n: 'Comic book', s: 'comic-book style with bold ink lines, halftone shading and vivid colours' },
    water: { n: 'Watercolour', white: true, s: 'soft watercolour storybook illustration, gentle colours, white paper background' },
    sketch: { n: 'Pencil sketch', white: true, s: 'hand-drawn pencil sketch, graphite shading on plain white paper' },
    chalk: { n: 'Chalkboard', s: 'chalk drawing: white and pastel chalk lines on a dark green-black chalkboard, hand-drawn and simple' },
    anime: { n: 'Anime', s: 'clean anime illustration, crisp line art, soft cel shading, vibrant colours' },
  };
  const GRIDS = { '3x2': [3, 2], '3x3': [3, 3] };
  const PANEL = { '16:9': 16 / 9, '9:16': 9 / 16, '1:1': 1, '4:5': 4 / 5 };
  const SHAPES = [['21:9', 21 / 9], ['16:9', 16 / 9], ['3:2', 3 / 2], ['4:3', 4 / 3], ['5:4', 5 / 4], ['1:1', 1], ['4:5', 4 / 5], ['3:4', 3 / 4], ['2:3', 2 / 3], ['9:16', 9 / 16]];
  const shapeFor = (aspect, cols, rows) => { const want = (PANEL[aspect] || 16 / 9) * cols / rows; return SHAPES.reduce((b, s) => Math.abs(Math.log(s[1] / want)) < Math.abs(Math.log(b[1] / want)) ? s : b)[0]; };
  const COLW = ['left', 'middle', 'right'], ROWW = ['top', 'middle', 'bottom'];
  const where = (i, cols, rows) => `row ${Math.floor(i / cols) + 1}${rows === 3 ? ' (' + ROWW[Math.floor(i / cols)] + ')' : Math.floor(i / cols) ? ' (bottom)' : ' (top)'}, ${COLW[i % cols]}`;

  /* ---------- slots and prompts ---------- */
  // one slot = the picture for sentence j×every (and the sentences after it, up to every)
  function slots(script, every) {
    const texts = AUTO.splitSentences(script), e = Math.max(1, +every || 1), out = [];
    for (let i = 0; i < texts.length; i += e) out.push({ i: out.length, first: i, text: texts.slice(i, i + e).join(' ') });
    return out;
  }
  const MOOD = { 'big-smile': 'happy and excited', smile: 'friendly', sad: 'sad / worried', worried: 'confused', angry: 'angry', surprised: 'surprised', thinking: 'thoughtful, wondering' };
  function describe(slot, o) {
    const h = AUTO.hints(slot.text), bits = [];
    if (h.things.length) bits.push('show ' + h.things.map(t => t.toLowerCase()).join(', '));
    if (h.person) bits.push('person: ' + h.person.toLowerCase()); else if (h.people && o.character) bits.push('include the main character');
    if (h.mood && MOOD[h.mood]) bits.push('mood: ' + MOOD[h.mood]);
    return `Illustrate the meaning of: "${slot.text.replace(/["“”]/g, "'").replace(/\s+/g, ' ').trim()}"${bits.length ? ' — ' + bits.join('; ') : ''}.`;
  }
  function sheets(o) {
    const [cols, rows] = GRIDS[o.picGrid] || GRIDS['3x3'], per = cols * rows, sl = slots(o.script, o.picEvery), out = [];
    for (let s = 0; s * per < sl.length; s++) out.push({ n: s, cols, rows, slots: sl.slice(s * per, s * per + per) });
    for (const sh of out) sh.prompt = prompt(sh, o, out.length);
    return out;
  }
  function prompt(sh, o, total) {
    const { cols, rows } = sh, per = cols * rows, st = STYLES[o.picStyle] || STYLES.doodle, aspect = o.aspect || '16:9';
    const panel = { '16:9': 'landscape 16:9', '9:16': 'tall portrait 9:16', '1:1': 'square 1:1', '4:5': 'portrait 4:5' }[aspect] || 'landscape 16:9';
    const gap = st.white ? 'thin, perfectly straight, solid black divider lines' : 'thin, perfectly straight, pure white gaps';
    const L = [];
    L.push(`Create ONE image: a storyboard grid of exactly ${per} separate illustration panels — ${cols} columns × ${rows} rows${total > 1 ? ` (sheet ${sh.n + 1} of ${total})` : ''}.`);
    L.push('');
    L.push('GRID RULES (very important):');
    L.push(`- Exactly ${cols} equal columns and ${rows} equal rows; every panel the same size and shape (each panel ${panel}).`);
    L.push(`- Panels separated by ${gap}; no outer frame, no rounded corners, no shadows, no panel numbers.`);
    L.push(`- Whole image aspect ratio: ${shapeFor(aspect, cols, rows)}.`);
    L.push('- NO text, letters, words, numbers, captions, speech bubbles, logos or watermarks anywhere.');
    L.push('- Each panel is a complete picture on its own; keep the main subject in the centre with a little space around it.');
    L.push('');
    L.push(`STYLE (same in every panel): ${st.s}.${o.picIndian !== false ? ' People, clothes, places and everyday objects look Indian.' : ''}${o.picNotes ? ' ' + o.picNotes.trim() : ''}`);
    if (o.character && o.character.trim()) L.push(`MAIN CHARACTER (keep exactly the same face, hair and clothes in every panel where they appear): ${o.character.trim()}.`);
    L.push('');
    L.push('PANELS (left to right, top to bottom):');
    for (let i = 0; i < per; i++) {
      const s = sh.slots[i];
      L.push(`${i + 1}. [${where(i, cols, rows)}] ${s ? describe(s, o) : `Empty — a plain ${st.white ? 'white' : 'dark'} panel with nothing in it.`}`);
    }
    return L.join('\n');
  }
  function allText(list, o) {
    const head = `Rekha Studio — picture prompts (${list.length} sheet${list.length > 1 ? 's' : ''}). Paste each prompt into your image tool, then paste each grid image back into Rekha Studio on the same sheet.\n`;
    return head + list.map(sh => `\n========== SHEET ${sh.n + 1} — pictures ${sh.slots[0].i + 1} to ${sh.slots[sh.slots.length - 1].i + 1} ==========\n\n${sh.prompt}\n`).join('');
  }

  /* ---------- clipboard ---------- */
  async function copy(text) {
    try { if (APP && RekhaAndroid.copyText) { RekhaAndroid.copyText(text); return true; } } catch (_) {}
    try { await navigator.clipboard.writeText(text); return true; } catch (_) {}
    const t = document.createElement('textarea'); t.value = text; t.style.cssText = 'position:fixed;left:-9999px'; document.body.appendChild(t); t.select();
    let ok = false; try { ok = document.execCommand('copy'); } catch (_) {} t.remove(); return ok;
  }
  async function clipImage() {
    try {
      if (APP && RekhaAndroid.clipboardImage) {
        const s = RekhaAndroid.clipboardImage(); if (s && s.includes(';')) { const k = s.indexOf(';'), mime = s.slice(0, k), b = atob(s.slice(k + 1)); const u = new Uint8Array(b.length); for (let i = 0; i < b.length; i++) u[i] = b.charCodeAt(i); return new Blob([u], { type: mime }); }
      }
    } catch (e) { console.warn(e); }
    try { if (navigator.clipboard && navigator.clipboard.read) for (const it of await navigator.clipboard.read()) { const ty = it.types.find(t => t.startsWith('image/')); if (ty) return await it.getType(ty); } } catch (_) {}
    return null;
  }
  const loadImg = blob => new Promise((res, rej) => { const i = new Image(); i.onload = () => res(i); i.onerror = () => rej(new Error('Could not read the picture')); i.src = URL.createObjectURL(blob); });

  /* ---------- grid detection ---------- */
  // luminance copy, long side ≤ 900 px
  function lumOf(img) {
    const k = Math.min(1, 900 / Math.max(img.width, img.height)), w = Math.max(8, Math.round(img.width * k)), h = Math.max(8, Math.round(img.height * k));
    const c = document.createElement('canvas'); c.width = w; c.height = h; const x = c.getContext('2d', { willReadFrequently: true }); x.drawImage(img, 0, 0, w, h);
    const d = x.getImageData(0, 0, w, h).data, L = new Float32Array(w * h);
    for (let i = 0; i < w * h; i++) L[i] = 0.299 * d[i * 4] + 0.587 * d[i * 4 + 1] + 0.114 * d[i * 4 + 2];
    return { L, w, h, k: img.width / w };
  }
  // a line is "flat" (a gap or a divider) when nearly all of it is one colour — a few stray pixels are allowed
  function lineFlat(G, vert, pos, a, b, need = 0.93) {
    const hist = new Uint32Array(64); let n = 0;
    for (let q = a; q < b; q++) { const v = vert ? G.L[q * G.w + pos] : G.L[pos * G.w + q]; hist[Math.min(63, v >> 2)]++; n++; }
    let best = 0, bi = 0; for (let i = 0; i < 64; i++) { const c = hist[i] + (hist[i - 1] || 0) + (hist[i + 1] || 0) + (hist[i - 2] || 0) + (hist[i + 2] || 0); if (c > best) { best = c; bi = i; } }
    return { flat: best >= need * Math.max(1, n), med: bi * 4 + 2 };
  }
  const flatAt = (G, vert, pos, a, b) => lineFlat(G, vert, pos, a, b).flat;
  // trimming inside a panel: only white / black / gap-coloured borders, never a flat sky or wall
  const borderAt = (G, vert, pos, a, b, gapC) => { const f = lineFlat(G, vert, pos, a, b, 0.96); return f.flat && (f.med > 226 || f.med < 42 || (gapC != null && Math.abs(f.med - gapC) < 16)); };
  // one split between panels near `e`: a flat run (gap / divider line) if there is one, else the strongest edge
  function findSplit(G, vert, e, win, a, b) {
    const N = vert ? G.w : G.h, lo = Math.max(1, Math.round(e - win)), hi = Math.min(N - 2, Math.round(e + win));
    const fl = []; for (let p = lo; p <= hi; p++) fl.push(flatAt(G, vert, p, a, b));
    let best = null;
    for (let i = 0; i < fl.length;) {
      if (!fl[i]) { i++; continue; }
      let j = i; while (j + 1 < fl.length && fl[j + 1]) j++;
      const s0 = lo + i, s1 = lo + j, c = (s0 + s1) / 2, len = s1 - s0 + 1, score = len * (1.15 - Math.abs(c - e) / (win + 1));
      if (!best || score > best.score) best = { a: s0, b: s1 + 1, score };
      i = j + 1;
    }
    if (best) {
      const ra = best.a, rb = best.b, meds = []; for (let p = ra; p < rb; p++) meds.push(lineFlat(G, vert, p, a, b, 0).med);
      // the flat run in pieces of one colour; a divider (black / white stripe) among them is cut on its own
      const segs = []; meds.forEach((m, i) => { const l = segs[segs.length - 1]; if (l && Math.abs(m - l.m) < 22) { l.b = ra + i + 1; } else segs.push({ a: ra + i, b: ra + i + 1, m }); });
      if (segs.length > 1) {
        const pick = segs.map((g, i) => ({ g, sc: (g.m < 45 || g.m > 220 ? 2 : 0) + (i > 0 && i < segs.length - 1 ? 1 : 0) - Math.abs((g.a + g.b) / 2 - e) / (win + 1) })).sort((x, y) => y.sc - x.sc)[0].g;
        return { a: pick.a, b: pick.b };
      }
      // one wide plain area (gap + plain panel edges): cut only its middle, the panels keep their own margins
      const maxG = Math.max(2, Math.round(win / 0.14 * 0.08));
      if (rb - ra > maxG) { const c = (ra + rb) / 2; return { a: Math.round(c - maxG / 2), b: Math.round(c + maxG / 2) }; }
      return { a: ra, b: rb };
    }
    // panels touching: the line where the picture changes most
    let bp = Math.round(e), bd = -1; const diffs = [];
    for (let p = lo; p <= hi; p++) {
      let d = 0, n = 0; for (let q = a; q < b; q += 2) { const i0 = vert ? q * G.w + p : p * G.w + q, i1 = vert ? i0 - 1 : i0 - G.w; d += Math.abs(G.L[i0] - G.L[i1]); n++; }
      d /= Math.max(1, n); diffs.push(d); if (d > bd) { bd = d; bp = p; }
    }
    const med = diffs.slice().sort((x, y) => x - y)[diffs.length >> 1] || 0;
    if (bd > med * 2.2 + 4) return { a: bp, b: bp };
    return { a: Math.round(e), b: Math.round(e) };
  }
  function detect(img, cols, rows) {
    const G = lumOf(img), W = G.w, H = G.h;
    // outer margins (a flat border all round)
    let L = 0, R = W, T = 0, B = H;
    // walk in while the edge stays one flat colour (the same colour it started with), at most 4 %
    const edge = (vert, from, step, lim, len) => { const f0 = lineFlat(G, vert, from, 0, len); if (!f0.flat) return from; let p = from; while (Math.abs(p - from) < lim) { const f = lineFlat(G, vert, p, 0, len); if (!f.flat || Math.abs(f.med - f0.med) > 20) break; p += step; } return p; };
    L = edge(true, 0, 1, W * 0.04, H); R = edge(true, W - 1, -1, W * 0.04, H) + 1; T = edge(false, 0, 1, H * 0.04, W); B = edge(false, H - 1, -1, H * 0.04, W) + 1;
    const cw = (R - L) / cols, ch = (B - T) / rows, vs = [], hs = [];
    for (let k = 1; k < cols; k++) vs.push(findSplit(G, true, L + k * cw, cw * 0.14, T, B));
    for (let k = 1; k < rows; k++) hs.push(findSplit(G, false, T + k * ch, ch * 0.14, L, R));
    const s = G.k, sc = v => ({ a: v.a * s, b: v.b * s });
    // the gap colour (from the widest split found), used when trimming
    const wide = [...vs, ...hs].sort((x, y) => (y.b - y.a) - (x.b - x.a))[0], gapC = wide && wide.b - wide.a >= 2 ? lineFlat(G, vs.includes(wide), Math.round((wide.a + wide.b) / 2), 0, vs.includes(wide) ? H : W, 0.5).med : null;
    return { L: L * s, R: R * s, T: T * s, B: B * s, vs: vs.map(sc), hs: hs.map(sc), G, gapC };
  }
  // cell rectangles (original pixels) from the cut layout, each trimmed of flat borders + an extra margin
  function cells(lay, img, autoTrim, extra) {
    const xs = [[lay.L, 0]], ys = [[lay.T, 0]];
    const xe = [...lay.vs.map(v => [v.a, v.b]), [lay.R, lay.R]], ye = [...lay.hs.map(v => [v.a, v.b]), [lay.B, lay.B]];
    const colR = [], rowR = []; let x0 = lay.L, y0 = lay.T;
    for (const [a, b] of xe) { colR.push([x0, a]); x0 = b; } for (const [a, b] of ye) { rowR.push([y0, a]); y0 = b; }
    const G = lay.G, k = G.k, out = [];
    for (const [r0, r1] of rowR) for (const [c0, c1] of colR) {
      let x = c0, y = r0, X = c1, Y = r1;
      if (autoTrim && X - x > 20 && Y - y > 20) {
        const gx = v => clamp(Math.round(v / k), 0, G.w - 1), gy = v => clamp(Math.round(v / k), 0, G.h - 1);
        let a = gx(x), b = gx(X) - 1, c = gy(y), d = gy(Y) - 1; const mx = Math.round((b - a) * 0.06), my = Math.round((d - c) * 0.06), a0 = a, b0 = b, c0 = c, d0 = d;
        const g = lay.gapC;
        while (a < a0 + mx && borderAt(G, true, a, c, d, g)) a++;
        while (b > b0 - mx && borderAt(G, true, b, c, d, g)) b--;
        while (c < c0 + my && borderAt(G, false, c, a, b, g)) c++;
        while (d > d0 - my && borderAt(G, false, d, a, b, g)) d--;
        x = Math.max(x, a * k); X = Math.min(X, (b + 1) * k); y = Math.max(y, c * k); Y = Math.min(Y, (d + 1) * k);
      }
      const ex = (X - x) * extra, ey = (Y - y) * extra; x += ex; X -= ex; y += ey; Y -= ey;
      out.push([Math.max(0, x), Math.max(0, y), Math.min(img.width, X), Math.min(img.height, Y)]);
    }
    return out;
  }
  function cellCanvas(img, r, maxSide = 1600) {
    const w = r[2] - r[0], h = r[3] - r[1], k = Math.min(1, maxSide / Math.max(w, h)), c = document.createElement('canvas');
    c.width = Math.max(4, Math.round(w * k)); c.height = Math.max(4, Math.round(h * k));
    const x = c.getContext('2d'); x.imageSmoothingQuality = 'high'; x.drawImage(img, r[0], r[1], w, h, 0, 0, c.width, c.height); return c;
  }
  const toBlob = c => new Promise(res => c.toBlob(b => res(b), 'image/jpeg', 0.93));

  /* ---------- the cutter (its own layer above the open dialog) ---------- */
  // resolves to [{ blob, canvas }] in reading order (only `need` cells), or null when cancelled
  function cutter(blob, cols, rows, opts = {}) {
    return new Promise(async done => {
      let img; try { img = await loadImg(blob); } catch (e) { toast(e.message); return done(null); }
      const labels = opts.labels || [], needN = () => opts.need || cols * rows;
      const ov = document.createElement('div'); ov.className = 'modal ov2';
      ov.innerHTML = `<div class="dlg" style="max-width:980px"><h2>✂ Cut the grid into pictures</h2>
        <p class="muted small" style="margin:-6px 0 8px">The cut lines are found by themselves. If one is off, drag it (the red parts are thrown away). Then press <b>Cut and use</b>.</p>
        <div class="row" style="margin-bottom:8px"><span class="small muted">Grid</span><div class="seg" id="cuGrid">${[[3, 2], [2, 3], [3, 3], [2, 2], [4, 2], [4, 4]].map(([c, r]) => `<button data-v="${c}x${r}" class="${c === cols && r === rows ? 'on' : ''}">${c}×${r}</button>`).join('')}</div>
          <label class="chk small"><input type="checkbox" id="cuTrim" checked> Trim borders</label><label class="small">Extra trim <input type="range" id="cuEx" min="0" max="0.06" step="0.005" value="0.008" style="width:90px"></label><button class="btn small" id="cuAuto">↺ Find lines again</button></div>
        <div class="cut-wrap"><canvas id="cuCv"></canvas></div>
        <div class="small muted" style="margin:8px 0 4px" id="cuInfo"></div><div class="cut-cells" id="cuCells"></div>
        <div class="foot"><button class="btn" id="cuNo">Cancel</button><button class="btn primary" id="cuGo">✂ Cut and use</button></div></div>`;
      document.body.appendChild(ov);
      const cv = ov.querySelector('#cuCv'), cx = cv.getContext('2d');
      let lay = detect(img, cols, rows), view = 1, drag = null, rt = 0;
      const fit = () => { const box = ov.querySelector('.cut-wrap'), mw = Math.max(200, box.clientWidth), mh = Math.max(200, innerHeight * 0.5); view = Math.min(mw / img.width, mh / img.height); cv.width = Math.round(img.width * view * devicePixelRatio); cv.height = Math.round(img.height * view * devicePixelRatio); cv.style.width = Math.round(img.width * view) + 'px'; cv.style.height = Math.round(img.height * view) + 'px'; };
      const trimOn = () => ov.querySelector('#cuTrim').checked, extra = () => +ov.querySelector('#cuEx').value;
      function draw() {
        const s = view * devicePixelRatio; cx.setTransform(1, 0, 0, 1, 0, 0); cx.clearRect(0, 0, cv.width, cv.height); cx.drawImage(img, 0, 0, cv.width, cv.height); cx.setTransform(s, 0, 0, s, 0, 0);
        const cs = cells(lay, img, trimOn(), extra());
        // everything outside the cells is shaded red
        cx.save(); cx.beginPath(); cx.rect(0, 0, img.width, img.height); cs.forEach(r => cx.rect(r[0], r[1], r[2] - r[0], r[3] - r[1])); cx.fillStyle = 'rgba(232,60,60,0.38)'; cx.fill('evenodd'); cx.restore();
        cx.lineWidth = 2 / view; cx.font = `700 ${Math.round(22 / view)}px Poppins, sans-serif`;
        cs.forEach((r, i) => { cx.strokeStyle = i < needN() ? '#22c55e' : '#999'; cx.strokeRect(r[0], r[1], r[2] - r[0], r[3] - r[1]); cx.fillStyle = 'rgba(0,0,0,0.65)'; const t = String(i + 1), tw = cx.measureText(t).width; cx.fillRect(r[0] + 4 / view, r[1] + 4 / view, tw + 12 / view, 28 / view); cx.fillStyle = '#fff'; cx.fillText(t, r[0] + 10 / view, r[1] + 26 / view); });
        // draggable lines
        cx.strokeStyle = '#2f8cff'; cx.setLineDash([8 / view, 6 / view]); cx.lineWidth = 3 / view;
        for (const v of lay.vs) { const m = (v.a + v.b) / 2; cx.beginPath(); cx.moveTo(m, lay.T); cx.lineTo(m, lay.B); cx.stroke(); }
        for (const v of lay.hs) { const m = (v.a + v.b) / 2; cx.beginPath(); cx.moveTo(lay.L, m); cx.lineTo(lay.R, m); cx.stroke(); }
        cx.setLineDash([]); cx.strokeStyle = '#f59e0b'; cx.strokeRect(lay.L, lay.T, lay.R - lay.L, lay.B - lay.T);
        clearTimeout(rt); rt = setTimeout(() => preview(cs), 120);
      }
      function preview(cs) {
        const box = ov.querySelector('#cuCells'); if (!box) return; box.innerHTML = '';
        cs.slice(0, needN()).forEach((r, i) => { const c = cellCanvas(img, r, 240), d = document.createElement('div'); d.className = 'cut-cell'; d.appendChild(c); d.insertAdjacentHTML('beforeend', `<span><b>${i + 1}</b> ${esc((labels[i] || '').slice(0, 60))}</span>`); box.appendChild(d); });
        const sz = cs[0] ? `${Math.round(cs[0][2] - cs[0][0])}×${Math.round(cs[0][3] - cs[0][1])}px` : '';
        ov.querySelector('#cuInfo').textContent = `${cols}×${rows} grid · ${cs.length} panels (about ${sz} each)${needN() < cs.length ? ` · the first ${needN()} are used, the grey ones are left out` : ''}`;
      }
      const pt = e => { const r = cv.getBoundingClientRect(); return [(e.clientX - r.left) / view, (e.clientY - r.top) / view]; };
      cv.onpointerdown = e => {
        const [x, y] = pt(e), tol = 16 / view; let best = null;
        const tryL = (d, o) => { if (d < tol && (!best || d < best.d)) best = { d, ...o }; };
        lay.vs.forEach((v, i) => tryL(Math.abs(x - (v.a + v.b) / 2), { k: 'v', i })); lay.hs.forEach((v, i) => tryL(Math.abs(y - (v.a + v.b) / 2), { k: 'h', i }));
        tryL(Math.abs(x - lay.L), { k: 'L' }); tryL(Math.abs(x - lay.R), { k: 'R' }); tryL(Math.abs(y - lay.T), { k: 'T' }); tryL(Math.abs(y - lay.B), { k: 'B' });
        if (!best) return; drag = { ...best, x, y }; cv.setPointerCapture(e.pointerId); e.preventDefault();
      };
      cv.onpointermove = e => {
        if (!drag) { const [x, y] = pt(e), tol = 16 / view; const nearV = lay.vs.some(v => Math.abs(x - (v.a + v.b) / 2) < tol) || Math.abs(x - lay.L) < tol || Math.abs(x - lay.R) < tol, nearH = lay.hs.some(v => Math.abs(y - (v.a + v.b) / 2) < tol) || Math.abs(y - lay.T) < tol || Math.abs(y - lay.B) < tol; cv.style.cursor = nearV ? 'ew-resize' : nearH ? 'ns-resize' : 'default'; return; }
        const [x, y] = pt(e), dx = x - drag.x, dy = y - drag.y; drag.x = x; drag.y = y;
        if (drag.k === 'v') { const v = lay.vs[drag.i]; v.a = clamp(v.a + dx, lay.L + 10, lay.R - 10); v.b = clamp(v.b + dx, v.a, lay.R - 10); }
        else if (drag.k === 'h') { const v = lay.hs[drag.i]; v.a = clamp(v.a + dy, lay.T + 10, lay.B - 10); v.b = clamp(v.b + dy, v.a, lay.B - 10); }
        else if (drag.k === 'L') lay.L = clamp(lay.L + dx, 0, img.width * 0.4); else if (drag.k === 'R') lay.R = clamp(lay.R + dx, img.width * 0.6, img.width);
        else if (drag.k === 'T') lay.T = clamp(lay.T + dy, 0, img.height * 0.4); else if (drag.k === 'B') lay.B = clamp(lay.B + dy, img.height * 0.6, img.height);
        draw();
      };
      cv.onpointerup = cv.onpointercancel = () => { drag = null; };
      const close = r => { ov.remove(); removeEventListener('resize', onRs); done(r); }, onRs = () => { fit(); draw(); };
      addEventListener('resize', onRs);
      segBind(ov.querySelector('#cuGrid'), v => { [cols, rows] = v.split('x').map(Number); lay = detect(img, cols, rows); draw(); });
      ov.querySelector('#cuTrim').onchange = draw; ov.querySelector('#cuEx').oninput = draw; ov.querySelector('#cuAuto').onclick = () => { lay = detect(img, cols, rows); draw(); };
      ov.querySelector('#cuNo').onclick = () => close(null);
      ov.querySelector('#cuGo').onclick = async () => {
        const b = ov.querySelector('#cuGo'); b.disabled = true; b.textContent = 'Cutting…';
        const cs = cells(lay, img, trimOn(), extra()).slice(0, needN()), out = [];
        for (const r of cs) { const c = cellCanvas(img, r); out.push({ blob: await toBlob(c), w: c.width, h: c.height }); }
        URL.revokeObjectURL(img.src); close(out);
      };
      fit(); draw();
    });
  }

  /* ---------- the "AI pictures" part of the Script dialog ---------- */
  // o = the dialog's options (script, aspect, pics…); host = an element to fill; getScript() = the live script text
  function panel(host, o, getScript, save) {
    o.pics = o.pics || {};
    if (!o.picGrid) o.picGrid = '3x3'; if (!o.picStyle) o.picStyle = ['chalk', 'black'].includes(o.board) ? 'chalk' : 'doodle';
    if (!o.picMode) o.picMode = 'board'; if (!o.picEvery) o.picEvery = 1; if (o.picIndian == null) o.picIndian = true;
    const seg = (id, list, cur) => `<div class="seg" id="${id}">${list.map(([v, n]) => `<button data-v="${v}" class="${String(v) === String(cur) ? 'on' : ''}">${n}</button>`).join('')}</div>`;
    host.innerHTML = `<p class="muted small" style="margin:0 0 8px">Get ready-made prompts for any AI image tool. Each prompt makes one grid image with 6 or 9 pictures for your sentences. Paste the grid back here — it is cut into pictures and each one is drawn when its sentence is spoken.</p>
      <div class="f2 pf2"><div class="f"><label>Grid in one image</label>${seg('pcGrid', [['3x2', '3×2 · 6 pictures'], ['3x3', '3×3 · 9 pictures']], o.picGrid)}</div>
        <div class="f"><label>One picture for</label>${seg('pcEvery', [[1, 'Every sentence'], [2, 'Every 2 sentences']], o.picEvery)}</div></div>
      <div class="f2 pf2"><div class="f"><label>Picture style</label><select id="pcStyle">${Object.entries(STYLES).map(([k, v]) => `<option value="${k}" ${k === o.picStyle ? 'selected' : ''}>${esc(v.n)}</option>`).join('')}</select></div>
        <div class="f"><label>Pictures in the video</label>${seg('pcMode', [['board', 'On the board — the hand draws them'], ['full', 'Full screen — slow zoom']], o.picMode)}</div></div>
      <div class="f"><label>Main character, same in every picture (optional)</label><input type="text" id="pcChar" placeholder="e.g. a cheerful Indian man, about 30, short black hair, blue shirt" value="${esc(o.character || '')}"></div>
      <div class="f"><label>Extra style notes (optional)</label><input type="text" id="pcNotes" placeholder="e.g. warm colours, village background" value="${esc(o.picNotes || '')}"></div>
      <label class="chk small" style="margin-bottom:8px"><input type="checkbox" id="pcInd" ${o.picIndian !== false ? 'checked' : ''}> Indian people and places</label>
      <div class="row"><button class="btn primary" id="pcMake">✨ Make picture prompts</button><button class="btn" id="pcAll" hidden>📋 Copy all</button><button class="btn" id="pcTxt" hidden>💾 Save as text</button><button class="btn danger" id="pcClear" hidden>Remove all pictures</button></div>
      <div class="small" id="pcWarn" style="color:#c0392b;margin-top:6px"></div><div id="pcSheets"></div>`;
    let list = [];
    const keep = () => { o.character = $('#pcChar').value; o.picNotes = $('#pcNotes').value; o.picIndian = $('#pcInd').checked; o.picStyle = $('#pcStyle').value; save && save(); };
    const count = () => Object.values(o.pics).filter(Boolean).length;
    const make = () => {
      keep(); const s = getScript(); if (!s.trim()) { list = []; render(); return toast('Paste your script first'); }
      list = sheets({ ...o, script: s }); o.picTexts = list.flatMap(sh => sh.slots.map(x => x.text)); save && save(); render();
    };
    function render() {
      const box = $('#pcSheets'); if (!box) return;
      $('#pcAll').hidden = $('#pcTxt').hidden = !list.length; $('#pcClear').hidden = !count();
      const now = slots(getScript(), o.picEvery).map(x => x.text);
      $('#pcWarn').textContent = o.picTexts && o.picTexts.length && count() && now.join('|') !== o.picTexts.join('|') ? 'The script changed after the prompts were made — press Make picture prompts again and check the pictures still fit.' : '';
      box.innerHTML = list.map(sh => {
        const got = sh.slots.filter(x => o.pics[x.i]).length;
        return `<div class="pic-sheet" data-n="${sh.n}"><div class="row"><b>Sheet ${sh.n + 1}</b><span class="muted small">pictures ${sh.slots[0].i + 1}–${sh.slots[sh.slots.length - 1].i + 1} · ${sh.cols}×${sh.rows}</span><span class="small ${got === sh.slots.length ? 'ok' : 'muted'}">${got === sh.slots.length ? '✓ all ' + got + ' pictures added' : got + ' of ' + sh.slots.length + ' added'}</span></div>
          <div class="row" style="margin-top:6px"><button class="btn small primary" data-a="copy">📋 Copy prompt</button><button class="btn small" data-a="paste">📥 Paste grid</button><button class="btn small" data-a="up">⬆ Upload grid</button></div>
          <details><summary class="small muted" style="cursor:pointer;margin-top:6px">See the prompt</summary><textarea readonly rows="8" class="pic-prompt">${esc(sh.prompt)}</textarea></details>
          <div class="pic-thumbs">${sh.slots.map(x => { const a = o.pics[x.i] && ASSETS.get(o.pics[x.i]); return `<button class="pic-th ${a ? 'has' : ''}" data-i="${x.i}" title="${esc(x.text)}">${a && a.img ? `<img src="${a.img.src}" alt="">` : `<span>${x.i + 1}</span>`}${a ? '<i data-x="1">✕</i>' : ''}</button>`; }).join('')}</div></div>`;
      }).join('');
      $$('.pic-sheet', box).forEach(el => {
        const sh = list[+el.dataset.n];
        el.querySelector('[data-a=copy]').onclick = async () => { toast(await copy(sh.prompt) ? `Prompt ${sh.n + 1} copied — paste it into your image tool` : 'Could not copy — open “See the prompt” and copy it by hand'); };
        el.querySelector('[data-a=paste]').onclick = async () => { const b = await clipImage(); if (!b) return toast('No picture in the clipboard. In your image tool, long-press the grid → Copy image, then press Paste grid.', 5000); useGrid(sh, b); };
        el.querySelector('[data-a=up]').onclick = async () => { const f = await pickFile('image/*'); if (f) useGrid(sh, f); };
        $$('.pic-th', el).forEach(t => t.onclick = async e => {
          const i = +t.dataset.i;
          if (e.target.dataset.x) { delete o.pics[i]; save && save(); return render(); }
          const f = await pickFile('image/*'); if (!f) return; const a = await ASSETS.add('image', f, `Pic ${i + 1} · ${f.name}`, { aipic: true }); if (a.error) return toast(a.error);
          o.pics[i] = a.id; save && save(); render();
        });
      });
    }
    async function useGrid(sh, blob) {
      const cut = await cutter(blob, sh.cols, sh.rows, { need: sh.slots.length, labels: sh.slots.map(x => x.text) }); if (!cut) return;
      let n = 0;
      for (let q = 0; q < cut.length && q < sh.slots.length; q++) { const x = sh.slots[q], a = await ASSETS.add('image', cut[q].blob, `Pic ${x.i + 1} · ${x.text.slice(0, 24)}`, { aipic: true }); if (!a.error) { o.pics[x.i] = a.id; n++; } }
      save && save(); render(); toast(`${n} pictures added for sheet ${sh.n + 1}`);
    }
    // a grid shared into the app from the gallery or an AI app goes to the first sheet still missing pictures
    UI.picsReceive = blob => { if (!list.length) make(); const sh = list.find(s => s.slots.some(x => !o.pics[x.i])) || list[0]; if (!sh) return toast('Paste your script first'); useGrid(sh, blob); };
    host.addEventListener('paste', e => { const f = [...(e.clipboardData && e.clipboardData.files || [])].find(f => f.type.startsWith('image/')); if (f) { e.preventDefault(); UI.picsReceive(f); } });
    segBind($('#pcGrid'), v => { o.picGrid = v; if (list.length) make(); });
    segBind($('#pcEvery'), v => { if (count() && !confirm('Changing this moves which picture goes with which sentence. Keep going?')) { render(); return; } o.picEvery = +v; if (list.length) make(); });
    segBind($('#pcMode'), v => { o.picMode = v; save && save(); });
    ['#pcStyle', '#pcChar', '#pcNotes', '#pcInd'].forEach(s => $(s).onchange = () => { keep(); if (list.length) make(); });
    $('#pcMake').onclick = make;
    $('#pcAll').onclick = async () => toast(await copy(allText(list, o)) ? 'All prompts copied' : 'Could not copy');
    $('#pcTxt').onclick = () => download(new Blob([allText(list, o)], { type: 'text/plain' }), 'picture-prompts.txt');
    $('#pcClear').onclick = () => { if (!confirm('Remove all pictures from this script? (They stay in Uploads.)')) return; o.pics = {}; save && save(); render(); };
    // pictures already chosen (an earlier visit): show their sheets straight away
    if (count() && getScript().trim()) make();
    return { refresh: () => { if (list.length) make(); }, count };
  }

  // Uploads tab helper: cut any grid picture into separate uploads
  async function cutToUploads() {
    const f = await pickFile('image/*'); if (!f) return 0;
    const cut = await cutter(f, 3, 3, {}); if (!cut) return 0;
    let n = 0; for (let i = 0; i < cut.length; i++) { const a = await ASSETS.add('image', cut[i].blob, `${(f.name || 'grid').replace(/\.[a-z0-9]+$/i, '')} ${i + 1}`, { aipic: true }); if (!a.error) n++; }
    toast(`${n} pictures added to Uploads`); return n;
  }

  return { STYLES, GRIDS, slots, sheets, prompt, allText, detect, cells, cutter, panel, cutToUploads, shapeFor };
})();
