/* Rekha Studio — Script + voice-over → a whole video.
   The script is cut into sentences; the voice-over's pauses (or, when asked, Whisper listening to every word) give
   each sentence its moment; every sentence gets drawings picked from its own words (Hindi, Hinglish and English),
   a person with a fitting pose, and its key words written on the board. Every drawing starts when its word is
   spoken, and every scene lasts exactly as long as its part of the voice. */
'use strict';
const AUTO = (() => {
  /* ================= text ================= */
  const plain = s => String(s || '').replace(/[*~]/g, '').replace(/\s{2,}/g, ' ').trim();
  const isWord = w => /[\p{L}\p{N}]/u.test(w);
  const tokens = s => plain(s).replace(/[-–—/]/g, ' ').split(/\s+/).filter(isWord);
  const speechWeight = s => Math.max(2, (plain(s).match(/[\p{L}\p{N}\p{M}]/gu) || []).length);
  const hasDeva = s => /[\u0900-\u097F]/.test(s);
  const bare = w => String(w || '').toLowerCase().normalize('NFC').replace(/^[^\p{L}\p{N}]+|[^\p{L}\p{N}\p{M}]+$/gu, '').replace(/[०-९]/g, d => '०१२३४५६७८९'.indexOf(d));
  function splitSentences(text, minW = 3, maxW = 24) {
    const P = '.!?।|…', CLOSE = '"\'”’)»';
    const t = String(text || '').replace(/\r/g, '').replace(/(\d)\.(\d)/g, '$1․$2').replace(/\.\.\./g, '…');
    const pieces = []; let cur = '';
    const push = () => { const s = cur.trim(); cur = ''; if (!s) return; if (isWord(s)) pieces.push(s); else if (pieces.length) pieces[pieces.length - 1] += s; };
    for (let i = 0; i < t.length; i++) {
      const ch = t[i]; if (ch === '\n') { push(); continue; }
      cur += ch; if (P.includes(ch)) { while (i + 1 < t.length && (P.includes(t[i + 1]) || CLOSE.includes(t[i + 1]))) cur += t[++i]; push(); }
    }
    push();
    const merged = []; let carry = '';
    for (const p of pieces) { const s = carry ? carry + ' ' + p : p; if (tokens(s).length < minW) carry = s; else { merged.push(s); carry = ''; } }
    if (carry) { if (merged.length) merged[merged.length - 1] += ' ' + carry; else merged.push(carry); }
    const out = [];
    for (const s of merged) {
      const words = s.split(/\s+/), n = tokens(s).length; if (n <= maxW) { out.push(s); continue; }
      // a long sentence is cut at its commas first, else into equal parts
      const byComma = s.split(/(?<=[,;:])\s+/); let acc = '';
      if (byComma.length > 1) { for (const c of byComma) { const nx = acc ? acc + ' ' + c : c; if (acc && tokens(nx).length > maxW) { out.push(acc); acc = c; } else acc = nx; } if (acc) out.push(acc); continue; }
      const parts = Math.ceil(n / maxW), size = Math.ceil(words.length / parts);
      for (let i = 0; i < words.length; i += size) out.push(words.slice(i, i + size).join(' '));
    }
    return out.map(s => s.replace(/․/g, '.'));
  }

  /* ================= voice: pauses ================= */
  function analyzeAudio(buf) {
    const sr = buf.sampleRate, len = buf.length, chs = buf.numberOfChannels;
    const data = buf.getChannelData(0), data2 = chs > 1 ? buf.getChannelData(1) : null;
    const fr = Math.round(sr * 0.01), nf = Math.floor(len / fr), rms = new Float32Array(nf);
    for (let f = 0; f < nf; f++) { let s = 0; const o = f * fr; for (let j = 0; j < fr; j++) { let v = data[o + j]; if (data2) v = (v + data2[o + j]) * 0.5; s += v * v; } rms[f] = Math.sqrt(s / fr); }
    const sm = new Float32Array(nf); for (let f = 0; f < nf; f++) { let s = 0, c = 0; for (let k = -1; k <= 1; k++) { const g = f + k; if (g >= 0 && g < nf) { s += rms[g]; c++; } } sm[f] = s / c; }
    const sorted = Float32Array.from(sm).sort(); const pct = q => sorted[Math.floor(q * (sorted.length - 1))] || 0;
    const noise = pct(0.1), speech = pct(0.9), thr = noise + 0.12 * (speech - noise), silent = f => sm[f] < thr;
    let a = 0; while (a < nf && silent(a)) a++;
    let b = nf - 1; while (b > 0 && silent(b)) b--;
    const BL = 5, nb = Math.ceil(nf / BL), blk = new Float32Array(nb);
    for (let k = 0; k < nb; k++) { let s2 = 0, c = 0; for (let f = k * BL; f < Math.min(nf, k * BL + BL); f++) { s2 += sm[f]; c++; } blk[k] = s2 / c; }
    const lo = new Float32Array(nb), hi = new Float32Array(nb), RW = 20;
    for (let k = 0; k < nb; k++) { const win = Array.from(blk.subarray(Math.max(0, k - RW), Math.min(nb, k + RW + 1))).sort((x, y) => x - y); lo[k] = win[Math.floor(win.length * 0.1)]; hi[k] = win[Math.floor((win.length - 1) * 0.9)]; }
    const gthr = f => { const k = Math.floor(f / BL); return Math.max(thr * 0.6, lo[k] + 0.22 * (hi[k] - lo[k])); };
    const gaps = []; let f = 0;
    while (f < nf) {
      if (sm[f] < gthr(f)) {
        let g = f, mn = sm[f]; while (g + 1 < nf && sm[g + 1] < gthr(g + 1)) { g++; if (sm[g] < mn) mn = sm[g]; }
        const dur = (g - f + 1) * 0.01;
        if (dur >= 0.04) { const k = Math.floor(f / BL); gaps.push({ start: f * 0.01, end: (g + 1) * 0.01, mid: (f + g + 1) * 0.005, dur, depth: clamp((hi[k] - mn) / Math.max(1e-6, hi[k] - lo[k]), 0, 1.5) }); }
        f = g + 1;
      } else f++;
    }
    return { gaps, speechStart: a * 0.01, speechEnd: (b + 1) * 0.01, dur: buf.duration };
  }
  // sentences are pinned to the clear pauses of the voice, chosen for the whole script at once (dynamic programming:
  // every sentence should take about as long as its letters need; a cut may also fall where no pause was heard)
  function sceneCut(g) { return g.virtual ? g.start - 0.03 : Math.max(g.start + 0.02, g.end - 0.12); }
  function alignUnits(w, C, s0, s1, rate) {
    const n = w.length; if (n < 2) return []; if (C.length < n - 1) return null;
    const wMean = w.reduce((a, b) => a + b, 0) / n; let pick = null;
    for (let iter = 0; iter < 3; iter++) {
      const res = alignOnce(w, C, s0, s1, rate, wMean); if (!res) break; pick = res;
      let sp = C[res[0]].start - s0; for (let k = 1; k < res.length; k++) sp += C[res[k]].start - C[res[k - 1]].end; sp += s1 - C[res[res.length - 1]].end;
      rate = Math.max(0.005, sp / w.reduce((a, b) => a + b, 0));
    }
    return pick;
  }
  function alignOnce(w, C, s0, s1, rate, wMean) {
    const n = w.length, P = C.length, INF = 1e18;
    const cost = (u, d) => d <= 0.04 ? 1e6 : Math.log(d / (w[u] * rate)) ** 2 * Math.sqrt(w[u] / wMean);
    const maxD = u => w[u] * rate * 4 + 2;
    let prev = new Float64Array(P).fill(INF); const back = [];
    for (let j = 0; j < P && j <= P - (n - 1); j++) { const d = C[j].start - s0; if (d > maxD(0)) break; prev[j] = cost(0, d) - C[j].bonus; }
    for (let i = 2; i < n; i++) {
      const cur = new Float64Array(P).fill(INF), bk = new Int32Array(P).fill(-1), u = i - 1, md = maxD(u);
      for (let j = i - 1; j <= P - 1 - (n - 1 - i); j++) {
        let best = INF, bi = -1;
        for (let k = j - 1; k >= 0; k--) { const d = C[j].start - C[k].end; if (d > md) break; if (prev[k] >= INF) continue; const v = prev[k] + cost(u, d); if (v < best) { best = v; bi = k; } }
        if (bi >= 0) { cur[j] = best - C[j].bonus; bk[j] = bi; }
      }
      back.push(bk); prev = cur;
    }
    let best = INF, bj = -1;
    for (let j = 0; j < P; j++) { if (prev[j] >= INF) continue; const v = prev[j] + cost(n - 1, s1 - C[j].end); if (v < best) { best = v; bj = j; } }
    if (bj < 0) return null;
    const out = [bj]; for (let k = back.length - 1; k >= 0; k--) out.push(back[k][out[out.length - 1]]);
    out.reverse(); return out.some(x => x < 0) ? null : out;
  }
  function withGrid(gaps, a, b, step, pen) {
    const C = gaps.slice(); let gi = 0; const sorted = gaps.slice().sort((x, y) => x.start - y.start);
    for (let t = a + step; t < b - step / 2; t += step) {
      while (gi < sorted.length && sorted[gi].end < t) gi++;
      if (gi < sorted.length && sorted[gi].start <= t + 0.03 && sorted[gi].end >= t - 0.03) continue;
      C.push({ start: t, end: t, dur: 0, bonus: -pen, virtual: true });
    }
    return C.sort((x, y) => x.start - y.start);
  }
  // → for every sentence: start (where its scene begins) and its speech [a, b]
  function pauseTiming(texts, an) {
    const n = texts.length, s0 = an.speechStart, s1 = Math.min(an.dur, an.speechEnd), w = texts.map(speechWeight);
    const ratio = () => { const tot = w.reduce((a, b) => a + b, 0); let acc = s0; const st = [], sp = []; for (let i = 0; i < n; i++) { const d = (s1 - s0) * w[i] / tot; st.push(i ? acc : 0); sp.push([acc, acc + d]); acc += d; } return { starts: st, spans: sp }; };
    if (n < 2) return { starts: [0], spans: [[s0, s1]] };
    const gaps = an.gaps.filter(g => g.start > s0 + 0.03 && g.end < s1 - 0.03);
    const longGaps = gaps.filter(g => g.dur >= 0.1).reduce((a, g) => a + g.dur, 0), W = w.reduce((a, b) => a + b, 0);
    const rate0 = Math.max(0.005, (s1 - s0 - longGaps) / W);
    const C = withGrid(gaps.map(g => ({ ...g, bonus: g.dur >= 0.12 ? 1.2 * Math.min(g.dur, 0.7) + 0.4 * g.depth : 0.15 * g.depth })), s0, s1, 0.25, 0.9);
    let pick = null; try { pick = alignUnits(w, C, s0, s1, rate0); } catch (_) { pick = null; }
    if (!pick) return ratio();
    const starts = [0], spans = [];
    for (let k = 0; k < n; k++) { if (k) starts.push(sceneCut(C[pick[k - 1]])); spans.push([k ? C[pick[k - 1]].end : s0, k < n - 1 ? C[pick[k]].start : s1]); }
    for (let i = 1; i < n; i++) if (starts[i] <= starts[i - 1] + 0.3) starts[i] = starts[i - 1] + 0.3;
    return { starts, spans };
  }
  // the words of a sentence spread over its speech by their length (used when Whisper has not listened)
  function spreadWords(text, a, b) {
    const tk = tokens(text), w = tk.map(x => speechWeight(x) + 1), tot = w.reduce((x, y) => x + y, 0) || 1; let acc = 0;
    return tk.map((x, i) => { const t = a + (b - a) * 0.94 * acc / tot; acc += w[i]; return { w: x, t }; });
  }

  /* ================= voice: Whisper (exact words, optional) ================= */
  const DEVA = { 'क': 'K', 'ख': 'K', 'ग': 'G', 'घ': 'G', 'ङ': 'N', 'च': 'C', 'छ': 'C', 'ज': 'J', 'झ': 'J', 'ञ': 'N', 'ट': 'T', 'ठ': 'T', 'ड': 'D', 'ढ': 'D', 'ण': 'N', 'त': 'T', 'थ': 'T', 'द': 'D', 'ध': 'D', 'न': 'N', 'प': 'P', 'फ': 'P', 'ब': 'B', 'भ': 'B', 'म': 'M', 'र': 'R', 'ल': 'L', 'ळ': 'L', 'श': 'S', 'ष': 'S', 'स': 'S', 'ं': 'N', 'ँ': 'N', 'ऋ': 'R', 'ृ': 'R', 'ज़': 'J', 'फ़': 'P', 'क़': 'K', 'ख़': 'K', 'ग़': 'G', 'ड़': 'R', 'ढ़': 'R', '़': '' };
  const ARAB = { 'ک': 'K', 'ك': 'K', 'ق': 'K', 'خ': 'K', 'گ': 'G', 'غ': 'G', 'چ': 'C', 'ج': 'J', 'ز': 'J', 'ذ': 'J', 'ض': 'J', 'ظ': 'J', 'ژ': 'J', 'ٹ': 'T', 'ت': 'T', 'ط': 'T', 'ث': 'S', 'ڈ': 'D', 'د': 'D', 'ن': 'N', 'ں': 'N', 'م': 'M', 'پ': 'P', 'ف': 'P', 'ب': 'B', 'ر': 'R', 'ڑ': 'R', 'ل': 'L', 'س': 'S', 'ش': 'S', 'ص': 'S' };
  const LAT = { k: 'K', q: 'K', x: 'KS', g: 'G', c: 'C', j: 'J', z: 'J', t: 'T', d: 'D', n: 'N', m: 'M', p: 'P', f: 'P', b: 'B', r: 'R', l: 'L', s: 'S' };
  const DIGITS = { '0': 'ZR', '1': 'N', '2': 'T', '3': 'TR', '4': 'PR', '5': 'PB', '6': 'SKS', '7': 'SBN', '8': 'T', '9': 'NN' };
  function skeleton(word) {
    let w = String(word || '').normalize('NFC').toLowerCase(), out = '';
    w = w.replace(/ch/g, 'c').replace(/sh/g, 's').replace(/ph/g, 'p').replace(/ck/g, 'k');
    for (const ch of w) {
      let v = DEVA[ch]; if (v === undefined) v = ARAB[ch]; if (v === undefined) v = LAT[ch];
      if (v === undefined && /[0-9०-९]/.test(ch)) v = DIGITS[String('0123456789०१२३४५६७८९'.indexOf(ch) % 10)] || '';
      if (v) out += v;
    }
    return out.replace(/(.)\1+/g, '$1');
  }
  function lev(a, b) {
    if (a === b) return 0; const n = a.length, m = b.length; if (!n) return m; if (!m) return n;
    let prev = new Array(m + 1), cur = new Array(m + 1); for (let j = 0; j <= m; j++) prev[j] = j;
    for (let i = 1; i <= n; i++) { cur[0] = i; for (let j = 1; j <= m; j++) cur[j] = Math.min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1)); [prev, cur] = [cur, prev]; }
    return prev[m];
  }
  function soundSim(a, b) { if (!a && !b) return 0.45; if (!a || !b) return 0.1; return 1 - lev(a, b) / Math.max(a.length, b.length); }
  function alignWords(scriptToks, heard) {
    const n = scriptToks.length, m = heard.length; if (!n || !m) return new Array(n).fill(-1);
    const A = scriptToks.map(skeleton), B = heard.map(h => skeleton(h.w));
    const GAP = -0.35, W = m + 1, back = new Uint8Array((n + 1) * W);
    let prev = new Float32Array(W), cur = new Float32Array(W);
    for (let j = 1; j <= m; j++) { prev[j] = prev[j - 1] + GAP; back[j] = 2; }
    for (let i = 1; i <= n; i++) {
      cur[0] = prev[0] + GAP; back[i * W] = 1;
      const diag = i * m / n, band = Math.max(60, Math.round(Math.max(n, m) * 0.12)), j0 = Math.max(1, Math.floor(diag - band)), j1 = Math.min(m, Math.ceil(diag + band));
      for (let j = 1; j < j0; j++) { cur[j] = -1e9; back[i * W + j] = 1; }
      for (let j = j0; j <= j1; j++) {
        const s = soundSim(A[i - 1], B[j - 1]), sc = s >= 0.5 ? s * 2 - 0.6 : -0.7;
        let best = prev[j - 1] + sc, bk = 0;
        const up = prev[j] + GAP; if (up > best) { best = up; bk = 1; }
        const lf = cur[j - 1] + GAP; if (lf > best) { best = lf; bk = 2; }
        cur[j] = best; back[i * W + j] = bk;
      }
      for (let j = j1 + 1; j <= m; j++) { cur[j] = -1e9; back[i * W + j] = 2; }
      [prev, cur] = [cur, prev];
    }
    const match = new Array(n).fill(-1); let i = n, j = m;
    while (i > 0 && j > 0) { const bk = back[i * W + j]; if (bk === 0) { if (soundSim(A[i - 1], B[j - 1]) >= 0.5) match[i - 1] = j - 1; i--; j--; } else if (bk === 1) i--; else j--; }
    return match;
  }
  // exact timing: every script word gets the time Whisper heard it (unheard words are spread between heard ones);
  // a sentence starts where its first word is spoken, moved back into the pause before it
  function wordTiming(texts, heard, an) {
    const list = []; texts.forEach((s, i) => tokens(s).forEach(w => list.push({ w, line: i })));
    const toks = list.map(x => x.w), match = alignWords(toks, heard), n = toks.length, t = new Array(n).fill(null);
    match.forEach((j, i) => { if (j >= 0) t[i] = heard[j].s; });
    const wgt = toks.map(w => Math.max(1, speechWeight(w))), first = heard.length ? heard[0].s : an.speechStart, last = heard.length ? heard[heard.length - 1].e : an.speechEnd;
    let i = 0;
    while (i < n) {
      if (t[i] != null) { i++; continue; }
      let k = i; while (k < n && t[k] == null) k++;
      const a = i > 0 ? t[i - 1] : first, b = k < n ? t[k] : last, seg = wgt.slice(i > 0 ? i - 1 : i, k), tot = seg.reduce((x, y) => x + y, 0) || 1;
      let acc = i > 0 ? wgt[i - 1] : 0; for (let q = i; q < k; q++) { t[q] = a + (b - a) * acc / tot; acc += wgt[q]; }
      i = k;
    }
    for (let q = 1; q < n; q++) t[q] = Math.max(t[q], t[q - 1] + 0.02);
    const starts = [], words = texts.map(() => []);
    list.forEach((x, q) => { words[x.line].push({ w: x.w, t: t[q] }); if (starts[x.line] == null) starts[x.line] = t[q]; });
    for (let k = 0; k < texts.length; k++) if (starts[k] == null) starts[k] = k ? starts[k - 1] + 0.3 : 0;
    for (let k = 1; k < texts.length; k++) {
      let s = starts[k], best = null, bd = 1e9;
      for (const g of an.gaps) { if (g.end < s - 0.35 || g.start > s + 0.45) continue; const d = s < g.start ? g.start - s : s > g.end ? s - g.end : 0; const sc = d - Math.min(g.dur, 0.5) * 0.3; if (sc < bd) { bd = sc; best = g; } }
      starts[k] = best ? Math.max(best.start + 0.02, best.end - 0.1) : s - 0.05;
      starts[k] = Math.max(starts[k], starts[k - 1] + 0.3);
    }
    starts[0] = 0;
    return { starts, words, matched: match.filter(x => x >= 0).length, total: n };
  }
  const ASR_MODEL = 'onnx-community/whisper-base_timestamped', TF_URL = 'https://cdn.jsdelivr.net/npm/@huggingface/transformers@3.5.1';
  let asrPipe = null;
  const ASR_WORKER = `
let pipe = null;
self.onmessage = async e => {
  const m = e.data;
  try {
    if (m.type === 'load') {
      const TF = await import(m.url); try { TF.env.allowLocalModels = false; } catch (_) {}
      const files = {};
      const opts = { dtype: 'q8', device: 'wasm', progress_callback: p => { if (p.status === 'progress' && p.total > 2e6) { files[p.file] = [p.loaded, p.total]; let L = 0, T = 0; for (const f of Object.values(files)) { L += f[0]; T += f[1]; } self.postMessage({ type: 'progress', L, T }); } } };
      try { pipe = await TF.pipeline('automatic-speech-recognition', m.model, opts); }
      catch (err) { try { TF.env.useBrowserCache = false; } catch (_) {} pipe = await TF.pipeline('automatic-speech-recognition', m.model, opts); }
      self.postMessage({ type: 'done', id: m.id });
    } else if (m.type === 'hear') {
      const out = await pipe(m.pcm, m.opt);
      self.postMessage({ type: 'done', id: m.id, chunks: out.chunks || [] });
    }
  } catch (err) { self.postMessage({ type: 'error', id: m.id, msg: String(err && err.message || err) }); }
};`;
  async function loadAsr(onMsg) {
    if (asrPipe) return asrPipe;
    onMsg('Loading the listening model (about 85 MB, only the first time)…');
    const prog = (L, T) => onMsg(`Downloading the listening model… ${Math.round(L / 1048576)} / ${Math.round(T / 1048576)} MB`);
    try {
      const url = URL.createObjectURL(new Blob([ASR_WORKER], { type: 'text/javascript' }));
      const w = new Worker(url, { type: 'module' }), waits = new Map(); let n = 0;
      w.onmessage = e => { const m = e.data; if (m.type === 'progress') return prog(m.L, m.T); const p = waits.get(m.id); if (!p) return; waits.delete(m.id); m.type === 'error' ? p.rej(new Error(m.msg)) : p.res(m); };
      w.onerror = e => { for (const p of waits.values()) p.rej(new Error(e.message || 'worker error')); waits.clear(); };
      const call = (msg, tr) => new Promise((res, rej) => { const id = ++n; waits.set(id, { res, rej }); w.postMessage({ ...msg, id }, tr || []); });
      await call({ type: 'load', url: TF_URL, model: ASR_MODEL });
      asrPipe = async (pcm, opt) => { const copy = pcm.slice(); const r = await call({ type: 'hear', pcm: copy, opt }, [copy.buffer]); return { chunks: r.chunks }; };
    } catch (e) {
      console.warn('worker listening failed, using the page', e);
      const TF = await import(TF_URL); try { TF.env.allowLocalModels = false; } catch (_) {}
      const files = {}, opts = { dtype: 'q8', device: 'wasm', progress_callback: p => { if (p.status === 'progress' && p.total > 2e6) { files[p.file] = [p.loaded, p.total]; let L = 0, T = 0; for (const f of Object.values(files)) { L += f[0]; T += f[1]; } prog(L, T); } } };
      let pipe; try { pipe = await TF.pipeline('automatic-speech-recognition', ASR_MODEL, opts); } catch (_) { try { TF.env.useBrowserCache = false; } catch (__) {} pipe = await TF.pipeline('automatic-speech-recognition', ASR_MODEL, opts); }
      asrPipe = pipe;
    }
    return asrPipe;
  }
  const looksStuck = (words, dur) => { let run = 1, maxRun = 1; for (let i = 1; i < words.length; i++) { run = words[i].w === words[i - 1].w ? run + 1 : 1; if (run > maxRun) maxRun = run; } return maxRun >= 5 || words.length > dur * 7; };
  async function hearPart(asr, pcm, a, b, lang, strict) {
    const sr = 16000, part = pcm.subarray(Math.floor(a * sr), Math.min(pcm.length, Math.ceil(b * sr))), words = [];
    const opt = { language: lang, task: 'transcribe', return_timestamps: 'word', chunk_length_s: 30 };
    if (strict) { opt.no_repeat_ngram_size = 3; opt.repetition_penalty = 1.15; }
    let out; try { out = await asr(part, opt); } catch (e) { if (!strict) throw e; return words; }
    for (const c of out.chunks || []) { const w = String(c.text || '').trim(); if (!w || !isWord(w)) continue; const ts = c.timestamp || []; const s = a + (ts[0] ?? 0), e = a + (ts[1] ?? ts[0] ?? 0); words.push({ w, s: Math.min(s, b), e: Math.min(Math.max(e, s), b) }); }
    return words;
  }
  async function listen(buf, an, script, onMsg) {
    const asr = await loadAsr(onMsg), sr = 16000;
    const oc = new OfflineAudioContext(1, Math.ceil(buf.duration * sr), sr), src = oc.createBufferSource(); src.buffer = buf; src.connect(oc.destination); src.start(0);
    const pcm = (await oc.startRendering()).getChannelData(0), D = buf.duration;
    const hi = (script.toLowerCase().match(/\b(hai|hain|ka|ki|ke|mein|aur|nahi|nahin|kya|toh|bhi|tha|thi|ho|se|ko|yeh|woh|ek)\b/g) || []).length;
    const lang = hasDeva(script) || hi > script.split(/\s+/).length * 0.06 ? 'hindi' : 'english';
    const wins = []; let a = 0;
    while (a < D - 0.05) { let b = Math.min(D, a + 28); if (b < D) { const c = an.gaps.filter(g => g.mid > a + 18 && g.mid < a + 28).sort((x, y) => y.dur - x.dur)[0]; if (c) b = c.mid; } wins.push([a, b]); a = b; }
    const heard = [], t0 = performance.now();
    for (let k = 0; k < wins.length; k++) {
      const [x, y] = wins[k], el = (performance.now() - t0) / 1000, eta = k ? el / k * (wins.length - k) : 0;
      onMsg(`Listening to the voice… ${fmtT(x)} / ${fmtT(D)}${eta ? ` · about ${Math.ceil(eta)} s left` : ''}`);
      let words = await hearPart(asr, pcm, x, y, lang, false);
      if (looksStuck(words, y - x)) { const mid = (x + y) / 2, w1 = await hearPart(asr, pcm, x, mid, lang, true), w2 = await hearPart(asr, pcm, mid, y, lang, true); if (!looksStuck(w1, mid - x) || !looksStuck(w2, y - mid)) words = w1.concat(w2); }
      heard.push(...words);
    }
    return heard;
  }

  /* ================= picking drawings from words ================= */
  const STOP = new Set(('the a an and or but of to in on at for with from by is are was were be been being it its this that these those i you he she we they my your our their me him her us them as so if then than very just also not no yes do does did done have has had will would can could should may might must there here what which who whom whose when where why how all any some more most such only own same too again into over under out off about after before above below between because while each every other another one two get got make made take go going come back way thing things really lot lots ' +
    'hai hain ho hota hoti hote tha thi the hua hui hue ka ki ke ko se me mein main par pe aur ya ek ye yeh wo woh vo is us in un jo to toh bhi hi na nahi nahin kya kyun kyon kaise kab kahan koi kuch sab apna apni apne aap hum tum unka uska iska inka unki uski iski jab tab agar lekin magar phir fir bahut zyada jyada kam abhi ab raha rahi rahe gaya gayi gaye kar karo karna karte karta karti kiya diya liya wala wali wale hona hoga hogi honge sakta sakti sakte chahiye jaise waise aisa aise waisa yaha yahan waha wahan bas sirf' +
    ' है हैं हो होता होती होते था थी थे का की के को से में मैं पर और या एक ये यह वो वह इस उस इन उन जो तो भी ही ना नहीं क्या क्यों कैसे कब कहाँ कहां कोई कुछ सब अपना अपनी अपने आप हम तुम जब तब अगर लेकिन मगर फिर बहुत ज़्यादा ज्यादा कम अभी अब रहा रही रहे गया गई गए कर करो करना करते करता करती किया दिया लिया वाला वाली वाले होना होगा होगी सकता सकती सकते चाहिए जैसे ऐसे यहाँ वहाँ बस सिर्फ').split(/\s+/));
  // extra words → drawing (English, Roman Hindi/Hinglish, Devanagari)
  const SYN = {
    'piggy': 'save saving savings bachat bachao bachana बचत बचाओ', 'chart-up': 'invest investment nivesh profit munafa fayda growth grow badhna badhta badhti increase rise निवेश मुनाफा फायदा बढ़ना बढ़ोतरी',
    'chart-down': 'loss nuksan nuksaan ghata fall decline girna gira नुकसान घाटा गिरावट', 'money-bag': 'money paisa paise rupay rupaye rupees salary income kamai tankhwah dhan rich ameer amir पैसा पैसे रुपये रुपया धन कमाई अमीर तनख्वाह',
    'coins': 'earn kamana kamate coins sikke सिक्के', 'wallet': 'spend kharch kharcha expense expenses poor gareeb garib खर्च गरीब', 'bank': 'loan karz karza debt bank emi कर्ज़ कर्ज बैंक लोन',
    'document': 'tax document report data file rule niyam kagaz kaagaz दस्तावेज़ नियम टैक्स', 'tag': 'price keemat kimat daam cost sasta mehnga कीमत दाम सस्ता महंगा', 'cart': 'buy kharid kharidna shopping order खरीद खरीदना',
    'shop': 'sell bech bechna market bazaar bazar dukaan dukan store बाजार बाज़ार दुकान बेचना', 'briefcase': 'business vyapar dhandha job naukri career व्यापार धंधा नौकरी', 'building': 'company office daftar government sarkar sarkaar कंपनी ऑफिस सरकार',
    'gears': 'work kaam process system tarika tareeka method काम तरीका सिस्टम', 'trophy': 'success safalta kamyabi win jeet jeetna champion सफलता कामयाबी जीत', 'target': 'goal lakshya aim focus लक्ष्य',
    'thought': 'dream sapna sapne imagine socho सपना सपने', 'brain': 'think thinking sochna soch mind dimag dimaag smart intelligent दिमाग दिमाग़ सोच सोचना', 'bulb': 'idea ideas upay vichar tip tips आइडिया विचार उपाय',
    'warning': 'problem problems samasya pareshani dikkat mushkil danger khatra risk समस्या परेशानी दिक्कत मुश्किल खतरा ख़तरा', 'key': 'solution hal samadhan secret raaz raz हल समाधान राज़', 'question': 'question sawal sawaal prashn doubt सवाल प्रश्न',
    'check': 'answer jawab uttar right sahi correct true सही जवाब', 'cross': 'wrong galat mistake galti false ग़लत गलत गलती', 'shield': 'safe safety surakshit suraksha protect protection police सुरक्षा सुरक्षित पुलिस', 'lock': 'secure security lock taala ताला',
    'clock': 'time samay waqt vakt minute minutes ghanta समय वक्त वक़्त घंटा', 'calendar': 'year years saal varsh month months mahina mahine week date साल महीना महीने तारीख', 'sun': 'day din morning subah sun suraj dhoop सुबह सूरज दिन',
    'moon': 'night raat raat chand रात चाँद', 'rocket': 'fast tez jaldi speed quick future bhavishya startup launch तेज़ तेज जल्दी भविष्य', 'hourglass': 'slow dheere wait intezaar intezar patience sabar धीरे इंतज़ार सब्र',
    'arrow-up': 'up upar high zyada ऊपर', 'arrow-down': 'down neeche niche low decrease नीचे', 'globe': 'world duniya vishwa global earth prithvi दुनिया विश्व पृथ्वी', 'tricolour': 'india bharat hindustan desh country national भारत देश हिंदुस्तान',
    'city': 'city shahar sheher shehar urban शहर', 'house': 'home ghar makan makaan village gaon gaanv घर मकान गाँव गांव', 'school': 'school vidyalaya class student students chhatra स्कूल विद्यालय छात्र',
    'book': 'book books kitab kitaab study padhna padhai padho knowledge gyan gyaan learn seekh seekhna sikhna किताब पढ़ाई पढ़ना ज्ञान सीखना', 'graduate': 'college university degree graduate कॉलेज डिग्री',
    'clipboard': 'exam pariksha test list checklist plan planning yojana परीक्षा योजना', 'medal': 'result natija rank first pehla पहला नतीजा', 'flask': 'science vigyan experiment lab विज्ञान',
    'hospital': 'doctor hospital aspatal डॉक्टर अस्पताल', 'pill': 'medicine dawa dawai दवा दवाई', 'heartbeat': 'health sehat swasthya disease bimari बीमारी सेहत स्वास्थ्य', 'heart': 'heart dil love pyaar pyar prem दिल प्यार प्रेम',
    'family': 'family parivar parivaar parents mata pita परिवार', 'handshake': 'friend friends dost dosti deal partner trust bharosa दोस्त दोस्ती भरोसा', 'group': 'team people log janta society samaj लोग जनता समाज',
    'baby': 'child children bachcha bacche baccha बच्चा बच्चे', 'phone': 'mobile phone smartphone call फोन फ़ोन मोबाइल', 'wifi': 'internet online wifi network इंटरनेट', 'laptop': 'computer laptop कंप्यूटर लैपटॉप',
    'robot': 'ai robot machine automation रोबोट मशीन', 'code': 'app apps software code coding program ऐप', 'play': 'video youtube watch वीडियो', 'camera': 'photo camera picture फोटो', 'newspaper': 'news khabar akhbar media ख़बर खबर अख़बार',
    'music': 'music gaana gana song songs गाना संगीत', 'bread': 'food khana khaana bhojan roti meal खाना भोजन रोटी', 'chai': 'tea chai चाय', 'drop': 'water pani paani jal पानी जल', 'fire': 'fire aag आग',
    'rain': 'rain barish baarish monsoon बारिश', 'tree': 'tree trees ped jungle forest पेड़ जंगल', 'leaf': 'nature prakriti environment paryavaran green प्रकृति पर्यावरण', 'earth-plant': 'farmer kisan kheti farming crop crops fasal किसान खेती फसल',
    'car': 'car gaadi gadi vehicle गाड़ी कार', 'plane': 'travel yatra safar flight यात्रा सफर सफ़र', 'train': 'train rail railway ट्रेन', 'arrow-zig': 'road rasta raasta path journey step steps kadam रास्ता सफ़र कदम',
    'map': 'map naksha नक्शा', 'pin': 'place jagah location जगह', 'temple': 'temple mandir मंदिर', 'lamp': 'god bhagwan ishwar festival tyohar diwali भगवान त्योहार दिवाली दीया', 'dome': 'history itihas itihaas ancient purana इतिहास',
    'crown': 'king raja samrat queen rani best राजा रानी', 'lightning': 'power shakti bijli electricity बिजली शक्ति ताकत', 'battery': 'energy urja ऊर्जा', 'scale': 'law kanoon court adalat nyay justice decision faisla balance कानून अदालत न्याय फैसला',
    'checkbox': 'vote chunav election चुनाव', 'gift': 'gift tohfa uphaar उपहार तोहफा', 'party': 'party celebration jashn celebrate जश्न', 'cake': 'birthday janamdin जन्मदिन', 'football': 'sport sports khel game खेल',
    'cricket': 'cricket क्रिकेट', 'dumbbell': 'gym exercise fitness vyayam kasrat व्यायाम कसरत', 'eye': 'see dekh dekho dekhna look attention dhyan देखो देखना ध्यान', 'headphones': 'listen suno sunna सुनो सुनना',
    'bubble': 'speak bolo bolna baat talk say kehna बोलो बात', 'megaphone': 'announce ghoshna marketing advertising vigyapan विज्ञापन', 'magnifier': 'search dhundh dhoondh khoj research खोज', 'envelope': 'letter email mail chitthi चिट्ठी',
    'bell': 'notification alert subscribe', 'thumbs-up': 'like good accha achha अच्छा', 'thumbs-down': 'dislike bad bura बुरा', 'star': 'star rating review', 'diamond': 'diamond heera value keemti precious हीरा कीमती',
    'coin': 'gold sona सोना', 'arrow-loop': 'change badlav badlaav cycle repeat habit aadat बदलाव आदत', 'flag': 'start shuru shuruaat begin milestone शुरू शुरुआत', 'percent': 'percent pratishat प्रतिशत', 'vs': 'compare versus muqabla tulna मुकाबला तुलना',
    'scribble': 'stress tension chinta confusion confuse uljhan चिंता तनाव उलझन',
  };
  let INDEX = null;
  const stem = w => { let x = bare(w); if (/^[a-z]+$/.test(x)) { if (x.length > 4) x = x.replace(/(ing|ed|es)$/, ''); if (x.length > 3 && /s$/.test(x) && !/(ss|us)$/.test(x)) x = x.slice(0, -1); if (x.length >= 5) x = x.replace(/[aeiou]+$/, '') || x; } return x; };
  function index() {
    if (INDEX) return INDEX; INDEX = new Map();
    const add = (w, id, strong) => { const k = stem(w); if (!k || k.length < 2 || STOP.has(bare(w))) return; let l = INDEX.get(k); if (!l) INDEX.set(k, l = []); if (!l.some(e => e.id === id)) l[strong ? 'unshift' : 'push']({ id }); };
    for (const id in SYN) if (PROPS[id]) for (const w of SYN[id].split(/\s+/)) add(w, id, true);
    for (const p of Object.values(PROPS)) for (const w of p.tags.split(/\s+/)) add(w, p.id, false);
    return INDEX;
  }
  const PEOPLE_WORDS = { 6: 'doctor डॉक्टर', 8: 'farmer kisan किसान', 4: 'teacher shikshak madam ma\'am शिक्षक टीचर', 5: 'professor scientist vaigyanik वैज्ञानिक', 2: 'boy ladka student chhatra लड़का छात्र विद्यार्थी', 3: 'girl ladki लड़की',
    12: 'worker mazdoor labour मजदूर मज़दूर', 13: 'chef cook rasoiya', 16: 'boss manager malik मालिक बॉस', 17: 'kid kids bachcha bacche baccha बच्चा बच्चे', 20: 'police पुलिस', 21: 'engineer इंजीनियर', 22: 'customer grahak ग्राहक',
    23: 'coder programmer developer', 19: 'shopkeeper dukandar दुकानदार', 11: 'grandma dadi nani दादी नानी', 10: 'grandpa dada nana दादा नाना', 9: 'mother maa mummy mom माँ मां मम्मी', 0: 'father papa pita dad पिता पापा', 15: 'woman aurat mahila lady औरत महिला', 14: 'man aadmi admi आदमी' };
  const roleOf = new Map(); for (const k in PEOPLE_WORDS) for (const w of PEOPLE_WORDS[k].split(/\s+/)) roleOf.set(bare(w), +k);
  const PERSON = new Set('i me my you your we our people person log insaan insan aap tum hum main mai mera meri tera teri hamara humara आप तुम हम मैं मेरा मेरी लोग इंसान'.split(' '));
  const FEEL = [
    [/\?|\b(why|how|what|kyun|kyon|kaise|kya|socho|sochiye|think)\b|क्यों|कैसे|क्या|सोचो/i, 'think', 'thinking'],
    [/\b(confus\w*|uljhan|samajh nahi)\b|उलझन/i, 'confused', 'worried'],
    [/\b(happy|khush|khushi|success\w*|win|won|jeet\w*|great|amazing|best|kamyab\w*|celebrat\w*)\b|खुश|ख़ुश|जीत|सफल/i, 'celebrate', 'big-smile'],
    [/\b(sad|dukh\w*|udaas|problem\w*|loss|nuksaan|nuksan|fail\w*|galti|mistake|mushkil|pareshan\w*)\b|दुख|उदास|समस्या|नुकसान|परेशान|मुश्किल/i, 'sad', 'sad'],
    [/\b(angry|gussa|naraz)\b|गुस्सा|नाराज़/i, 'cross', 'angry'],
    [/\b(wow|shock\w*|surpris\w*|achanak|hairan)\b|अचानक|हैरान/i, 'shrug', 'surprised'],
    [/\b(idea|upay|tip|tips|solution)\b|उपाय|आइडिया/i, 'point-up', 'big-smile'],
    [/\b(run|bhaag\w*|daud\w*|fast|jaldi)\b|भाग|दौड़|जल्दी/i, 'run', 'smile'],
    [/\b(walk|chal\w*)\b|चल/i, 'walk', 'smile'],
    [/\b(phone|mobile|call)\b|फोन|फ़ोन|मोबाइल/i, 'phone', 'smile'],
    [/\b(laptop|computer|online)\b|कंप्यूटर|लैपटॉप/i, 'laptop', 'smile'],
    [/\b(money|paisa|paise|rich|success|good|accha|achha)\b|पैसा|अच्छा/i, 'thumbs-up', 'big-smile'],
  ];
  const UNIT = /^(%|percent|pratishat|lakh|lac|crore|cr|hazar|hazaar|thousand|million|billion|saal|sal|years?|months?|mahine|mahina|weeks?|hafte|din|days?|hours?|ghante|minutes?|rupees?|rupaye|rs|km|kg|steps?|tarike|ways?|प्रतिशत|लाख|करोड़|हज़ार|हजार|साल|दिन|रुपये|रुपया|गुना|guna|times|x)$/i;
  const NUMW = {}; ('one 1 two 2 three 3 four 4 five 5 six 6 seven 7 eight 8 nine 9 ten 10 eleven 11 twelve 12 fifteen 15 twenty 20 thirty 30 forty 40 fifty 50 sixty 60 seventy 70 eighty 80 ninety 90 hundred 100 thousand 1000 ' +
    'ek 1 do 2 teen 3 tin 3 char 4 chaar 4 paanch 5 panch 5 chhe 6 chah 6 saat 7 sat 7 aath 8 nau 9 das 10 bees 20 tees 30 chalis 40 pachas 50 pachaas 50 sau 100 hazaar 1000 hazar 1000 ' +
    'एक 1 दो 2 तीन 3 चार 4 पांच 5 पाँच 5 छह 6 छः 6 सात 7 आठ 8 नौ 9 दस 10 बीस 20 तीस 30 चालीस 40 पचास 50 सौ 100 हज़ार 1000 हजार 1000').replace(/(\S+) (\d+)/g, (m, w, n) => { NUMW[w] = n; return ''; });
  function findNumber(words) {
    for (let i = 0; i < words.length; i++) {
      const w0 = bare(words[i].w), nx0 = words[i + 1] && bare(words[i + 1].w);
      if (NUMW[w0] && nx0 && UNIT.test(nx0)) { const s = NUMW[w0] + (/^(%|percent|pratishat|प्रतिशत)$/i.test(nx0) ? '%' : ' ' + words[i + 1].w.replace(/[^\p{L}\p{M}]/gu, '')); return { text: s, t: words[i].t, i }; }
      const w = w0; if (!/^[₹$]?\d[\d,.]*%?$/.test(w.replace(/^rs\.?/, ''))) continue;
      let s = words[i].w.replace(/[^\d₹$%.,]/g, '').replace(/[.,]$/, ''); const nx = words[i + 1] && bare(words[i + 1].w);
      if (nx && UNIT.test(nx)) s += (/^(%|percent|pratishat|प्रतिशत)$/i.test(nx) ? '%' : ' ' + words[i + 1].w.replace(/[^\p{L}\p{M}]/gu, ''));
      return { text: s, t: words[i].t, i };
    }
    return null;
  }
  // drawings for a sentence: each word that names one (least used first, so the video does not repeat itself)
  function pickProps(words, used, own) {
    const idx = index(), out = [], seen = new Set();
    for (let i = 0; i < words.length; i++) {
      const b = bare(words[i].w); if (!b || STOP.has(b) || b.length < 2) continue;
      const mine = own.find(a => a.key === b || (b.length > 3 && a.key === stem(b))); if (mine && !seen.has('a:' + mine.id)) { seen.add('a:' + mine.id); out.push({ asset: mine, t: words[i].t, i, w: words[i].w }); continue; }
      const l = idx.get(stem(words[i].w)); if (!l) continue;
      const cands = l.filter(e => !seen.has(e.id)); if (!cands.length) continue;
      const best = cands.slice(0, 4).sort((x, y) => (used.get(x.id) || 0) - (used.get(y.id) || 0))[0];
      seen.add(best.id); out.push({ id: best.id, t: words[i].t, i, w: words[i].w });
    }
    return out;
  }
  function feelOf(text) { for (const [rx, pose, face] of FEEL) if (rx.test(text)) return { pose, face }; return null; }
  function keyPhrase(words, hits, num, n0) {
    const W = words.slice(0, n0 || words.length), hit = new Set(hits.map(h => h.i)), clean = w => w.replace(/^[^\p{L}\p{N}₹$]+|[^\p{L}\p{N}\p{M}%?!]+$/gu, '');
    const fmt = (a, b) => W.slice(a, b).map((w, k) => { const x = clean(w.w); return hit.has(a + k) && x ? `*${x}*` : x; }).filter(Boolean).join(' ');
    if (W.length <= 6) return fmt(0, W.length);
    const stop = i => STOP.has(bare(W[i].w)), brk = i => /[,;:.!?।]$/.test(W[i].w);
    let best = null;
    for (let a = 0; a < W.length; a++) {
      if (stop(a)) continue;
      for (let b = a + 1; b <= Math.min(W.length, a + 5); b++) {
        if (b - 1 > a && brk(b - 2)) break;
        if (stop(b - 1)) continue;
        let sc = 0; for (let i = a; i < b; i++) sc += hit.has(i) ? 2.2 : stop(i) ? -0.35 : 1;
        if (num && num.i >= a && num.i < b) sc += 1.5;
        if (!best || sc > best.sc) best = { a, b, sc };
      }
    }
    return best ? fmt(best.a, best.b) : fmt(0, Math.min(4, W.length));
  }

  /* ================= building the video ================= */
  // groups of sentences → scenes: 'each' = one per sentence; 'mid' / 'long' join sentences up to ~6 / ~10 s
  function groupScenes(starts, D, mode) {
    const n = starts.length, end = i => i < n - 1 ? starts[i + 1] : D, groups = []; let cur = [];
    const want = mode === 'long' ? 9 : mode === 'mid' ? 5.5 : 0, maxLen = mode === 'long' ? 14 : mode === 'mid' ? 9 : 99;
    for (let i = 0; i < n; i++) {
      if (cur.length) { const len = end(i - 1) - starts[cur[0]], nl = end(i) - starts[cur[0]]; if ((len >= want && end(i - 1) - starts[cur[0]] >= 1.6) || nl > maxLen) { groups.push(cur); cur = []; } }
      cur.push(i);
    }
    if (cur.length) { const len = D - starts[cur[0]]; if (groups.length && len < 1.6) groups[groups.length - 1].push(...cur); else groups.push(cur); }
    return groups;
  }
  function layoutScene(P, o, sentText, words, sceneLen, k, used, own, firstLen, pics) {
    pics = pics || [];
    const hits = pics.length ? [] : pickProps(words, used, own), num = pics.length ? null : findNumber(words), feel = feelOf(sentText);
    let role = null; for (const w of words) { const r = roleOf.get(bare(w.w)); if (r != null) { role = r; break; } }
    const wantsPerson = o.person !== 'none' && pics.length < 2 && (role != null || words.some(w => PERSON.has(bare(w.w))) || feel || (!hits.length && !pics.length) || k === 0);
    const person = wantsPerson, maxVis = Math.min(person ? 3 : 4, sceneLen < 2.5 ? 1 : sceneLen < 4 ? 2 : sceneLen < 7 ? 3 : 4);
    const vis = []; if (num) vis.push({ kind: 'num', t: num.t, num });
    // when a scene names more things than fit, take them spread over the scene (first, middle, last…)
    const pool = hits.filter(h => !(num && (h.i === num.i + 1 || h.i === num.i))), room = maxVis - vis.length;
    const chosen = pool.length <= room ? pool : Array.from({ length: room }, (_, q) => pool[Math.round(q * (pool.length - 1) / Math.max(1, room - 1))]);
    for (const h of new Set(chosen)) vis.push({ kind: 'prop', t: h.t, h });
    // your AI pictures (from the grid) take the place of the built-in drawings: at most 2 side by side
    for (const pc of pics.slice(0, 2)) vis.push({ kind: 'pic', t: pc.t, ref: pc.ref });
    vis.sort((a, b) => a.t - b.t);
    const [DW, DH] = ENGINE.dims(P), tall = DH > DW * 1.05, flip = k % 2 === 1, specs = [];
    const px = flip ? 0.82 : 0.18, area = person ? (flip ? [0.04, 0.64] : [0.36, 0.96]) : [0.04, 0.96], cx = (area[0] + area[1]) / 2, aw = area[1] - area[0];
    // text: the key words (or the whole sentence) at the top of the picture area
    const phrase = o.text === 'full' ? plain(sentText) : o.text === 'keys' ? keyPhrase(words, hits, num, firstLen) : '';
    const font = o.font || 'Kalam';
    if (tall) return layoutTall(P, o, specs, phrase, font, person, vis, role, feel, k, used);
    if (person) {
      const ch = { type: 'char', preset: role != null ? role : +o.person || 0, pose: feel ? feel.pose : ['present', 'point', 'wave', 'hips'][k % 4], face: feel ? feel.face : 'smile', x: px, y: 0.58, w: DW < 1900 ? 0.27 : 0.2, t: 0 };
      if (flip && /point$/.test(ch.pose)) ch.pose = 'point-left'; else if (!flip && ch.pose === 'point-left') ch.pose = 'point';
      specs.push(ch);
    }
    const n = vis.length, row = vis.length ? (vis.length <= 3 ? vis.length : 2) : 0;
    vis.forEach((v, i) => {
      let x, y, w;
      if (n === 4) { x = area[0] + aw * (i % 2 ? 0.72 : 0.28); y = i < 2 ? 0.42 : 0.74; w = Math.min(0.16, aw * 0.26); }
      else { x = area[0] + aw * (i + 0.5) / row; y = phrase ? 0.55 : 0.5; w = Math.min(n === 1 ? 0.3 : n === 2 ? 0.22 : 0.17, aw / row * 0.75); }
      if (v.kind === 'pic') { const maxW = n === 1 ? aw * 0.86 : aw / n * 0.9, maxH = (phrase ? 0.64 : 0.8) * DH; specs.push({ type: 'asset', ref: v.ref, kind: 'image', pic: true, abs: true, x, y: phrase ? 0.58 : 0.52, w: Math.min(maxW, maxH / picRatio(v.ref) / DW), t: v.t }); return; }
      if (v.kind === 'num') specs.push({ type: 'text', text: { s: `*${v.num.text}*`, font: 'Bangers', size: Math.round((n === 1 ? 230 : 170) * Math.min(1, 6 / Math.max(3, v.num.text.length))), weight: 400 }, x, y, w: Math.max(w * 1.3, DW < 1900 ? 0.34 : 0.24), t: v.t });
      else if (v.h.asset) specs.push({ type: 'asset', ref: v.h.asset.id, kind: v.h.asset.kind, x, y, w: w * 1.15, t: v.t });
      else { specs.push({ type: 'prop', ref: v.h.id, x, y, w, t: v.t }); used.set(v.h.id, (used.get(v.h.id) || 0) + 1); }
    });
    if (phrase) {
      const len = plain(phrase).length, full = o.text === 'full';
      const size = Math.round((full ? clamp(Math.round(1500 / Math.sqrt(len + 20)), 44, 72) : clamp(Math.round(130 - len * 1.6), 60, 110)) * (DW < 1900 ? 0.8 : 1));
      if (!n && person) specs.push({ type: 'prop', ref: 'bubble', x: cx, y: 0.4, w: aw * 0.72, t: 0.05, bubble: true });
      specs.push({ type: 'text', text: { s: phrase, font, size, weight: hasDeva(phrase) ? 400 : 700 }, x: cx, y: !n && person ? 0.38 : !n ? 0.45 : 0.15, w: !n && person ? aw * 0.58 : aw * 0.92, t: words.length ? words[0].t : 0 });
    }
    return specs;
  }
  const picRatio = ref => { const im = ASSETS.img(ref); return im && im.width ? im.height / im.width : 0.5625; };
  // Shorts / Reels / 4:5: words on top, pictures in the middle, the person below (positions are final, abs)
  function layoutTall(P, o, specs, phrase, font, person, vis, role, feel, k, used) {
    const n = vis.length, top = phrase ? 0.22 : 0.12, mid = person ? 0.47 : 0.52;
    if (phrase) {
      const len = plain(phrase).length, full = o.text === 'full', bubble = !n && person;
      const size = full ? clamp(Math.round(1100 / Math.sqrt(len + 20)), 40, 64) : clamp(Math.round(110 - len * 1.3), 56, 96);
      if (bubble) specs.push({ type: 'prop', ref: 'bubble', x: 0.5, y: 0.42, w: 0.86, t: 0.05, bubble: true, abs: true });
      specs.push({ type: 'text', text: { s: phrase, font, size, weight: hasDeva(phrase) ? 400 : 700 }, x: 0.5, y: bubble ? 0.4 : top, w: bubble ? 0.64 : 0.88, t: 0, abs: true });
    }
    vis.forEach((v, i) => {
      let x, y = mid, w;
      if (n === 4) { x = i % 2 ? 0.72 : 0.28; y = i < 2 ? mid - 0.1 : mid + 0.1; w = 0.34; }
      else { x = (i + 0.5) / n; w = n === 1 ? 0.56 : n === 2 ? 0.4 : 0.29; }
      if (v.kind === 'pic') { const [DW, DH] = ENGINE.dims(P), maxH = (person ? 0.36 : 0.5) * DH / (n === 1 ? 1 : 1.15); specs.push({ type: 'asset', ref: v.ref, kind: 'image', pic: true, abs: true, x, y: n === 1 ? mid : y, w: Math.min(n === 1 ? 0.9 : 0.46, maxH / picRatio(v.ref) / DW), t: v.t }); return; }
      if (v.kind === 'num') specs.push({ type: 'text', text: { s: `*${v.num.text}*`, font: 'Bangers', size: Math.round((n === 1 ? 200 : 140) * Math.min(1, 6 / Math.max(3, v.num.text.length))), weight: 400 }, x, y, w: Math.max(w, 0.4), t: v.t, abs: true });
      else if (v.h.asset) specs.push({ type: 'asset', ref: v.h.asset.id, kind: v.h.asset.kind, x, y, w: w * 1.1, t: v.t, abs: true });
      else { specs.push({ type: 'prop', ref: v.h.id, x, y, w, t: v.t, abs: true }); used.set(v.h.id, (used.get(v.h.id) || 0) + 1); }
    });
    if (person) {
      const side = !n ? 0.5 : k % 2 ? 0.72 : 0.28;
      specs.push({ type: 'char', preset: role != null ? role : +o.person || 0, pose: feel ? feel.pose : ['present', 'wave', 'point', 'hips'][k % 4], face: feel ? feel.face : 'smile', x: !n && phrase ? 0.5 : side, y: 0.76, w: 0.42, t: 0, abs: true });
    }
    return specs;
  }
  // timing inside a scene: each piece starts when its word is said; it must be drawn before the next one starts
  function timeItems(items, specs, len) {
    const order = items.map((it, i) => ({ it, s: specs[i] }));
    // the text and a speech bubble come first, the person straight after, the pictures on their words
    order.forEach(o => { o.want = o.s.type === 'char' ? 0.12 : o.s.bubble ? 0.05 : o.s.type === 'text' && !/^\*/.test(o.s.text.s) ? Math.min(o.s.t, 0.3) : Math.max(0.1, o.s.t - 0.25); });
    order.sort((a, b) => a.want - b.want);
    const isNum = s => s.type === 'text' && /^\*/.test(s.text.s);
    const minD = s => s.type === 'char' ? 1.3 : s.bubble ? 0.6 : s.pic ? 1.1 : isNum(s) ? 0.7 : s.type === 'text' ? clamp(0.4 + plain(s.text.s).length * 0.035, 0.8, 2.2) : 0.9;
    let prevEnd = 0;
    order.forEach(o => { o.at = Math.max(o.want, prevEnd); prevEnd = o.at + minD(o.s); });
    const span = Math.max(0.6, len - 0.3);
    // squeeze evenly when the scene is too short for all of them
    if (prevEnd > span && order.length) { const k = span / prevEnd; order.forEach(o => o.at *= k); }
    order.forEach((o, i) => {
      const next = i < order.length - 1 ? order[i + 1].at : span, room = Math.max(0.25, next - o.at - 0.05);
      const want = o.s.type === 'char' ? 2.2 : o.s.pic ? 2.4 : isNum(o.s) ? 1 : o.s.type === 'text' ? clamp(0.5 + plain(o.s.text.s).length * 0.06, 0.8, 3) : 1.6;
      o.it.at = +o.at.toFixed(2); o.it.enter.dur = +Math.min(want, room).toFixed(2);
      if (o.s.type === 'text' && /^\*/.test(o.s.text.s)) o.it.enter.type = room < 0.6 ? 'pop' : 'draw';
    });
    return order.map(o => o.it);
  }
  // "Full screen" AI pictures: each picture fills the frame (cropped to fit), fades in on its sentence,
  // and the camera pushes in slowly so the frame never freezes
  function fullScene(P, o, g, k, pics, sentText, ws, len, nScenes, trD) {
    const [DW, DH] = ENGINE.dims(P), sc = ENGINE.newScene('Scene ' + (k + 1));
    const tr = k < nScenes - 1 && len > 2.2 ? trD : 0; if (k < nScenes - 1 && !tr) sc.transition = { type: 'cut', dur: 0 };
    sc.lock = +Math.max(0.5, len - tr).toFixed(3);
    // the first picture is the scene's own board (so scene changes cross-fade picture to picture); later ones fade in on their words
    Object.assign(sc, { own: true, board: 'custom', customColor: '#000000', customImageId: pics[0].ref });
    sc.items = pics.slice(1).map(pc => {
      const r = picRatio(pc.ref), w = Math.ceil(Math.max(DW, DH / r) * 1.002);
      const it = ENGINE.newItem('image', { ref: pc.ref, x: DW / 2, y: DH / 2, w, imgMode: 'normal', smartErase: false });
      it.at = +Math.min(sc.lock - 0.4, Math.max(0.1, pc.t - 0.15)).toFixed(2); it.enter = { type: 'fade', dir: 'left', dur: 0.6 };
      return it;
    });
    // slow push-in, a different corner each scene
    const z = 1.09, dx = [0, 1, -1, 0.6, -0.6][k % 5] * DW * 0.03, dy = [0, -1, 1, 0.5, -0.5][(k + 2) % 5] * DH * 0.03;
    sc.camera = { mode: 'static', blocks: [{ start: 0, dur: +sc.lock.toFixed(2), x: DW / 2 + dx, y: DH / 2 + dy, z, unlock: false }] };
    sc.subtitle = plain(sentText); sc.words = ws.map(w => ({ w: w.w, t: +w.t.toFixed(2) }));
    sc.auto = { lines: g, full: true };
    return sc;
  }
  async function build(o, onMsg) {
    const P = o.into || ENGINE.newProject(o.name || 'My script video');
    P.settings.aspect = o.aspect; P.settings.board = o.board; if (o.board === 'glass') P.settings.colorMode = 'with';
    P.settings.hand = { ...P.settings.hand, kind: o.hand === 'none' ? 'none' : o.hand };
    P.settings.rub = o.rub === true;
    const trans = o.trans === 'erase' && !P.settings.rub ? 'fade' : o.trans;
    P.settings.transition = { type: trans, dur: trans === 'cut' ? 0 : 0.8 };
    P.settings.subtitles = { ...P.settings.subtitles, on: !!o.subs };
    P.settings.endMode = 'both'; P.settings.speed = 1; P.settings.duck = true;
    const texts = splitSentences(o.script);
    if (!texts.length) throw new Error('The script is empty');
    let voice = o.voiceId ? ASSETS.get(o.voiceId) || await ASSETS.load(o.voiceId) : null, D, starts, words;
    if (voice && voice.buffer) {
      onMsg('Finding the pauses in the voice…'); await yieldNow();
      const an = analyzeAudio(voice.buffer); D = voice.buffer.duration;
      let done = false;
      if (o.exact) {
        try { const heard = await listen(voice.buffer, an, o.script, onMsg); if (heard.length) { const r = wordTiming(texts, heard, an); starts = r.starts; words = r.words; done = true; onMsg(`Matched ${r.matched} of ${r.total} words`); } }
        catch (e) { console.warn(e); toast('Exact listening failed (' + (e.message || e) + '). Using the voice pauses instead.', 5000); }
      }
      if (!done) { const r = pauseTiming(texts, an); starts = r.starts; words = texts.map((s, i) => spreadWords(s, r.spans[i][0], r.spans[i][1])); }
    } else {
      // no voice-over: a calm reading speed (2.4 words a second) with a short breath between sentences
      let t = 0.3; starts = []; words = [];
      texts.forEach(s => { starts.push(Math.max(0, t - 0.3)); const d = Math.max(1.6, tokens(s).length / 2.4); words.push(spreadWords(s, t, t + d)); t += d + 0.5; });
      starts[0] = 0; D = t;
    }
    onMsg('Drawing the scenes…'); await yieldNow();
    const groups = groupScenes(starts, D, o.length), used = new Map(), trD = trans === 'cut' ? 0 : 0.8;
    // AI pictures cut from the grids: slot j belongs to sentence j × every
    const every = Math.max(1, +o.picEvery || 1), picOf = {}, full = o.picMode === 'full';
    if (o.pics) for (const j in o.pics) { const id = o.pics[j]; if (!id) continue; const a = ASSETS.get(id) || await ASSETS.load(id).catch(() => null); if (a && a.img) picOf[+j * every] = id; }
    const nPics = Object.keys(picOf).length; if (nPics) onMsg(`Placing ${nPics} of your pictures…`);
    const own = ASSETS.list('image').concat(ASSETS.list('svg')).filter(a => !a.error && !a.aipic).map(a => ({ id: a.id, kind: a.kind, key: bare(String(a.name || '').replace(/\.[a-z0-9]+$/i, '').replace(/[-_]+/g, ' ').split(/\s+/)[0]) })).filter(a => a.key && a.key.length > 1);
    P.scenes = groups.map((g, k) => {
      const t0 = starts[g[0]], t1 = k < groups.length - 1 ? starts[groups[k + 1][0]] : D, len = t1 - t0;
      const sentText = g.map(i => texts[i]).join(' '), ws = g.flatMap(i => words[i]).map(w => ({ w: w.w, t: Math.max(0, w.t - t0) }));
      const pics = g.filter(i => picOf[i]).map(i => ({ ref: picOf[i], t: Math.max(0, ((words[i][0] || {}).t ?? starts[i]) - t0) }));
      if (full && pics.length) return fullScene(P, o, g, k, pics, sentText, ws, len, groups.length, trD);
      const specs = layoutScene(P, o, sentText, ws, len, k, used, own, words[g[0]].length, pics);
      const tpl = { items: specs.filter(s => s.type !== 'asset') }, items0 = TEMPLATES.build(tpl, P);
      // uploaded pictures named like a word (money.png) are used for that word
      const items = []; let q = 0;
      for (const s of specs) {
        if (s.type === 'asset') { const [DW, DH] = ENGINE.dims(P), portrait = DH > DW && !s.abs; items.push(ENGINE.newItem(s.kind === 'svg' ? 'svg' : 'image', { ref: s.ref, x: s.x * DW, y: portrait ? 0.18 * DH + s.y * DH * 0.64 : s.y * DH, w: Math.round(s.w * DW * (portrait ? 1.55 : 1)) })); }
        else items.push(items0[q++]);
      }
      const sc = ENGINE.newScene('Scene ' + (k + 1));
      const tr = k < groups.length - 1 && len > 2.2 ? trD : 0; if (k < groups.length - 1 && !tr) sc.transition = { type: 'cut', dur: 0 };
      sc.lock = +Math.max(0.5, len - tr).toFixed(3);
      sc.items = timeItems(items, specs, sc.lock);
      sc.subtitle = plain(sentText); sc.words = ws.map(w => ({ w: w.w, t: +w.t.toFixed(2) }));
      sc.camera.mode = o.camera === 'follow' ? 'follow' : 'static';
      sc.auto = { lines: g };
      return sc;
    });
    // voice-over and music
    const tracks = P.audio.tracks;
    let vt = tracks.find(t => t.kind === 'voice'); if (!vt) tracks.unshift(vt = { id: 't' + uid(), name: 'Voice', kind: 'voice', vol: 1, mute: false, clips: [] });
    let mt = tracks.find(t => t.kind === 'music'); if (!mt) tracks.push(mt = { id: 't' + uid(), name: 'Music', kind: 'music', vol: 0.35, mute: false, clips: [] });
    if (voice && voice.buffer) { vt.clips = vt.clips.filter(c => c.ref !== voice.id && !c.auto); vt.clips.push({ id: 'c' + uid(), ref: voice.id, name: voice.name, start: 0, offset: 0, dur: null, fadeIn: 0, fadeOut: 0, vol: 1, loop: false, auto: true }); }
    mt.clips = mt.clips.filter(c => !c.gen);
    if (o.music) { mt.vol = 0.3; mt.clips.push({ id: 'c' + uid(), gen: o.music, name: MUSIC.TRACKS[o.music].n, start: 0, offset: 0, dur: null, fadeIn: 0.5, fadeOut: 2, vol: 1, loop: true }); }
    P.script = { text: o.script, voiceId: voice ? voice.id : null, opts: { ...o, into: undefined, script: undefined }, sentences: texts.length, made: Date.now() };
    return { P, sentences: texts.length, scenes: P.scenes.length, D };
  }
  // what a sentence is about — used to write picture prompts: things it names, who is in it, the mood, a number
  function hints(text) {
    const ws = String(text || '').split(/\s+/).filter(Boolean).map((w, i) => ({ w, t: i }));
    const things = pickProps(ws, new Map(), []).map(h => PROPS[h.id] && PROPS[h.id].name).filter(Boolean);
    let role = null; for (const w of ws) { const r = roleOf.get(bare(w.w)); if (r != null) { role = r; break; } }
    const feel = feelOf(text), num = findNumber(ws);
    return { things: [...new Set(things)].slice(0, 4), person: role != null && PEOPLE.PRESETS[role] ? PEOPLE.PRESETS[role][0] : null, people: role != null || ws.some(w => PERSON.has(bare(w.w))), mood: feel ? feel.face : null, number: num ? num.text : null };
  }
  return { splitSentences, build, analyzeAudio, pauseTiming, index, pickProps, keyPhrase, findNumber, hints };
})();
