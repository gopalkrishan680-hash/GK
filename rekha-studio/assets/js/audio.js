/* Rekha Studio — sound. Built-in music is composed by code (no copyright), sound effects are synthesised,
   the user's voice can be recorded, and everything is mixed the same way for preview and export. */
'use strict';
const MUSIC = (() => {
  const SR = 44100;
  const TRACKS = {
    upbeat: { n: 'Upbeat corporate', bpm: 112, key: 60, prog: [[0, 4, 7], [7, 11, 14], [9, 12, 16], [5, 9, 12]], inst: 'pluck', drums: 'pop' },
    calm: { n: 'Calm piano', bpm: 72, key: 57, prog: [[0, 3, 7], [8, 12, 15], [3, 7, 10], [10, 14, 17]], inst: 'piano', drums: null },
    playful: { n: 'Playful kids', bpm: 126, key: 65, prog: [[0, 4, 7], [5, 9, 12], [7, 11, 14], [0, 4, 7]], inst: 'marimba', drums: 'shaker' },
    inspire: { n: 'Inspiring', bpm: 90, key: 62, prog: [[0, 4, 7], [9, 12, 16], [5, 9, 12], [7, 11, 14]], inst: 'piano', drums: 'soft', pad: true },
    tech: { n: 'Tech pulse', bpm: 120, key: 57, prog: [[0, 3, 7], [5, 8, 12], [3, 7, 10], [7, 10, 14]], inst: 'saw', drums: 'pop', pad: true },
    lofi: { n: 'Lo-fi chill', bpm: 80, key: 62, prog: [[0, 4, 7, 11], [9, 12, 16, 19], [2, 5, 9, 12], [7, 11, 14, 17]], inst: 'keys', drums: 'lofi' },
    suspense: { n: 'Mystery', bpm: 70, key: 50, prog: [[0, 3, 7], [1, 5, 8], [0, 3, 7], [-1, 3, 6]], inst: 'pulse', drums: null, pad: true },
    desi: { n: 'Desi groove', bpm: 100, key: 62, prog: [[0, 4, 7], [1, 5, 8], [0, 4, 7], [-1, 4, 7]], inst: 'santoor', drums: 'tabla', scale: [0, 1, 4, 5, 7, 8, 11, 12] },
  };
  const mtof = m => 440 * Math.pow(2, (m - 69) / 12);
  const cache = new Map();
  function env(ctx, g, t, a, d, peak, sus = 0, rel = 0.05, end) { g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(peak, t + a); g.gain.exponentialRampToValueAtTime(Math.max(1e-4, sus || 1e-4), t + a + d); if (end) { g.gain.setValueAtTime(Math.max(1e-4, sus || 1e-4), end); g.gain.exponentialRampToValueAtTime(1e-4, end + rel); } }
  function note(ctx, out, inst, f, t, len, vel) {
    const g = ctx.createGain(); g.connect(out);
    const o = ctx.createOscillator();
    if (inst === 'pluck') { o.type = 'triangle'; env(ctx, g, t, 0.005, 0.35, 0.22 * vel); }
    else if (inst === 'piano') { o.type = 'sine'; const o2 = ctx.createOscillator(); o2.type = 'triangle'; o2.frequency.value = f * 2.001; const g2 = ctx.createGain(); g2.gain.value = 0.18; o2.connect(g2).connect(g); o2.start(t); o2.stop(t + len + 1.2); env(ctx, g, t, 0.006, len + 0.9, 0.26 * vel); }
    else if (inst === 'marimba') { o.type = 'sine'; const o2 = ctx.createOscillator(); o2.type = 'sine'; o2.frequency.value = f * 4; const g2 = ctx.createGain(); g2.gain.setValueAtTime(0.12, t); g2.gain.exponentialRampToValueAtTime(1e-4, t + 0.08); o2.connect(g2).connect(g); o2.start(t); o2.stop(t + 0.1); env(ctx, g, t, 0.003, 0.28, 0.3 * vel); }
    else if (inst === 'saw') { o.type = 'sawtooth'; const fl = ctx.createBiquadFilter(); fl.type = 'lowpass'; fl.frequency.setValueAtTime(2600, t); fl.frequency.exponentialRampToValueAtTime(500, t + 0.25); o.connect(fl).connect(g); env(ctx, g, t, 0.004, 0.25, 0.11 * vel); o.frequency.value = f; o.start(t); o.stop(t + 0.5); return; }
    else if (inst === 'keys') { o.type = 'sine'; const lfo = ctx.createOscillator(), lg = ctx.createGain(); lfo.frequency.value = 5; lg.gain.value = f * 0.004; lfo.connect(lg).connect(o.frequency); lfo.start(t); lfo.stop(t + len + 0.6); env(ctx, g, t, 0.02, len, 0.2 * vel, 0.06, 0.4, t + len); }
    else if (inst === 'pulse') { o.type = 'square'; const fl = ctx.createBiquadFilter(); fl.type = 'lowpass'; fl.frequency.value = 700; o.connect(fl).connect(g); env(ctx, g, t, 0.01, 0.4, 0.07 * vel); o.frequency.value = f; o.start(t); o.stop(t + 0.6); return; }
    else if (inst === 'santoor') { o.type = 'triangle'; const o2 = ctx.createOscillator(); o2.type = 'sine'; o2.frequency.value = f * 1.004; const g2 = ctx.createGain(); g2.gain.value = 0.6; o2.connect(g2).connect(g); o2.start(t); o2.stop(t + 1.2); env(ctx, g, t, 0.002, 0.9, 0.2 * vel); }
    o.frequency.value = f; o.connect(g); o.start(t); o.stop(t + len + 1.3);
  }
  function pad(ctx, out, freqs, t, len) { for (const f of freqs) { const o = ctx.createOscillator(); o.type = 'sawtooth'; o.frequency.value = f; o.detune.value = (Math.random() - .5) * 14; const fl = ctx.createBiquadFilter(); fl.type = 'lowpass'; fl.frequency.value = 900; const g = ctx.createGain(); g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(0.028, t + len * 0.35); g.gain.linearRampToValueAtTime(0, t + len + 0.2); o.connect(fl).connect(g).connect(out); o.start(t); o.stop(t + len + 0.3); } }
  let noiseBuf = null;
  function noise(ctx) { if (noiseBuf && noiseBuf.sampleRate === ctx.sampleRate) return noiseBuf; const b = ctx.createBuffer(1, ctx.sampleRate, ctx.sampleRate), d = b.getChannelData(0), r = rng(5); for (let i = 0; i < d.length; i++) d[i] = r() * 2 - 1; noiseBuf = b; return b; }
  function hit(ctx, out, kind, t, vel = 1) {
    if (kind === 'kick') { const o = ctx.createOscillator(), g = ctx.createGain(); o.frequency.setValueAtTime(130, t); o.frequency.exponentialRampToValueAtTime(42, t + 0.14); g.gain.setValueAtTime(0.55 * vel, t); g.gain.exponentialRampToValueAtTime(1e-4, t + 0.3); o.connect(g).connect(out); o.start(t); o.stop(t + 0.32); return; }
    if (kind === 'tabla') { const o = ctx.createOscillator(), g = ctx.createGain(); o.type = 'sine'; o.frequency.setValueAtTime(vel > 0.8 ? 320 : 180, t); o.frequency.exponentialRampToValueAtTime(vel > 0.8 ? 260 : 90, t + 0.18); g.gain.setValueAtTime(0.32 * vel, t); g.gain.exponentialRampToValueAtTime(1e-4, t + 0.25); o.connect(g).connect(out); o.start(t); o.stop(t + 0.27); return; }
    const s = ctx.createBufferSource(); s.buffer = noise(ctx); const f = ctx.createBiquadFilter(), g = ctx.createGain();
    if (kind === 'hat') { f.type = 'highpass'; f.frequency.value = 7000; g.gain.setValueAtTime(0.07 * vel, t); g.gain.exponentialRampToValueAtTime(1e-4, t + 0.05); }
    else if (kind === 'clap') { f.type = 'bandpass'; f.frequency.value = 1500; g.gain.setValueAtTime(0.22 * vel, t); g.gain.exponentialRampToValueAtTime(1e-4, t + 0.16); }
    else if (kind === 'shaker') { f.type = 'highpass'; f.frequency.value = 5000; g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(0.05 * vel, t + 0.02); g.gain.exponentialRampToValueAtTime(1e-4, t + 0.09); }
    else { f.type = 'lowpass'; f.frequency.value = 1800; g.gain.setValueAtTime(0.16 * vel, t); g.gain.exponentialRampToValueAtTime(1e-4, t + 0.12); }
    s.connect(f).connect(g).connect(out); s.start(t, Math.random() * 0.5); s.stop(t + 0.3);
  }
  async function render(id, seconds) {
    const T = TRACKS[id] || TRACKS.upbeat, beat = 60 / T.bpm, bar = beat * 4, len = Math.max(bar * 8, Math.min(seconds || 64, 240));
    const ctx = new OfflineAudioContext(2, Math.ceil(SR * (len + 1.5)), SR), master = ctx.createGain(); master.gain.value = 0.9;
    const comp = ctx.createDynamicsCompressor(); comp.threshold.value = -14; comp.ratio.value = 4; master.connect(comp).connect(ctx.destination);
    const rev = ctx.createConvolver(); const ir = ctx.createBuffer(2, SR * 1.6, SR); for (let c = 0; c < 2; c++) { const d = ir.getChannelData(c); for (let i = 0; i < d.length; i++) d[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / d.length, 3); } rev.buffer = ir; const wet = ctx.createGain(); wet.gain.value = 0.22; rev.connect(wet).connect(master);
    const bus = ctx.createGain(); bus.connect(master); bus.connect(rev);
    const r = rng(hashStr(id)); const bars = Math.ceil(len / bar);
    for (let b = 0; b < bars; b++) {
      const t0 = b * bar, ch = T.prog[b % T.prog.length], root = T.key + ch[0] - 12, sect = Math.floor(b / 4) % 4, vel = sect === 0 ? 0.75 : sect === 2 ? 1 : 0.9;
      // bass
      const bf = mtof(root - 12 + (ch[0] > 6 ? -12 : 0));
      for (let k = 0; k < (T.inst === 'piano' || T.inst === 'keys' ? 2 : 4); k++) { const o = ctx.createOscillator(), g = ctx.createGain(); o.type = T.inst === 'tech' || T.inst === 'saw' ? 'sawtooth' : 'triangle'; o.frequency.value = bf; const bt = t0 + k * bar / (T.inst === 'piano' || T.inst === 'keys' ? 2 : 4); const fl = ctx.createBiquadFilter(); fl.type = 'lowpass'; fl.frequency.value = 420; g.gain.setValueAtTime(0, bt); g.gain.linearRampToValueAtTime(0.2 * vel, bt + 0.01); g.gain.exponentialRampToValueAtTime(1e-4, bt + beat * 0.9); o.connect(fl).connect(g).connect(master); o.start(bt); o.stop(bt + beat); }
      // chords / arps
      const notes = ch.map(n => T.key + n);
      if (T.inst === 'piano' || T.inst === 'keys') { notes.forEach((n, i) => note(ctx, bus, T.inst, mtof(n), t0 + i * 0.02, bar * 0.9, vel * 0.8)); if (T.inst === 'piano') for (let k = 0; k < 8; k++) if (r() > 0.35) note(ctx, bus, 'piano', mtof(notes[(k + b) % notes.length] + 12), t0 + k * beat / 2, beat, vel * 0.55); }
      else if (T.inst === 'santoor') { const sc = T.scale; for (let k = 0; k < 8; k++) { const deg = sc[(Math.floor(r() * 5) + k) % sc.length]; note(ctx, bus, 'santoor', mtof(T.key + deg + (k % 4 === 0 ? 0 : 12) + (ch[0] < 0 ? -1 : 0)), t0 + k * beat / 2, beat / 2, vel * (k % 2 ? 0.6 : 0.9)); } }
      else { const steps = T.inst === 'pulse' ? 8 : 8; for (let k = 0; k < steps; k++) { const n = notes[[0, 1, 2, 1, 0, 2, 1, 2][k] % notes.length] + (k >= 4 && sect % 2 ? 12 : 0); if (T.inst === 'marimba' && k % 2 === 1 && r() < 0.4) continue; note(ctx, bus, T.inst, mtof(n), t0 + k * bar / steps, bar / steps, vel); } }
      if (T.pad) pad(ctx, bus, notes.map(mtof), t0, bar);
      // drums
      if (T.drums && !(b === 0 && T.drums !== 'tabla')) for (let k = 0; k < 16; k++) {
        const t = t0 + k * beat / 4;
        if (T.drums === 'pop') { if (k % 4 === 0) hit(ctx, master, 'kick', t, vel); if (k === 4 || k === 12) hit(ctx, master, 'clap', t, vel); if (k % 2 === 0) hit(ctx, master, 'hat', t, vel * (k % 4 ? 0.7 : 1)); }
        else if (T.drums === 'shaker') { if (k % 8 === 0) hit(ctx, master, 'kick', t, vel * 0.8); hit(ctx, master, 'shaker', t, k % 2 ? 0.6 : 1); }
        else if (T.drums === 'soft') { if (k === 0 || k === 10) hit(ctx, master, 'kick', t, vel * 0.7); if (k === 8) hit(ctx, master, 'snare', t, 0.6); }
        else if (T.drums === 'lofi') { if (k === 0 || k === 7 || k === 10) hit(ctx, master, 'kick', t, 0.8); if (k === 4 || k === 12) hit(ctx, master, 'snare', t, 0.8); if (k % 2 === 0) hit(ctx, master, 'hat', t + (k % 4 ? 0.02 : 0), 0.5); }
        else if (T.drums === 'tabla') { if ([0, 3, 6, 8, 11, 14].includes(k)) hit(ctx, master, 'tabla', t, [0, 8].includes(k) ? 0.7 : 1); }
      }
    }
    // fade out the end so loops are clean
    const buf = await ctx.startRendering();
    const fadeN = SR * 1.2; for (let c = 0; c < buf.numberOfChannels; c++) { const d = buf.getChannelData(c); for (let i = 0; i < fadeN; i++) { const k = i / fadeN; d[d.length - 1 - i] *= k; } for (let i = 0; i < 400; i++) d[i] *= i / 400; }
    return buf;
  }
  const pending = new Map();
  async function get(id, seconds) {
    const want = Math.min(seconds || 64, 240), c = cache.get(id); if (c && c.duration + 0.5 >= want) return c;
    const p = pending.get(id); if (p && p.want >= want) return p.prom;
    const prom = render(id, want).then(b => { const old = cache.get(id); if (!old || old.duration < b.duration) cache.set(id, b); if (pending.get(id) && pending.get(id).prom === prom) pending.delete(id); return cache.get(id); });
    pending.set(id, { want, prom }); return prom;
  }
  return { TRACKS, get, cached: id => cache.get(id) || null };
})();

const SFX = (() => {
  const SR = 44100, cache = new Map();
  function make(kind) {
    if (cache.has(kind)) return cache.get(kind);
    const len = { draw: 2, write: 2, erase: 2, pop: 0.25, whoosh: 0.6 }[kind] || 1, n = Math.floor(SR * len), d = new Float32Array(n), r = rng(hashStr(kind));
    let lp = 0, bp1 = 0, bp2 = 0;
    for (let i = 0; i < n; i++) {
      const t = i / SR, w = r() * 2 - 1;
      if (kind === 'draw' || kind === 'write') {
        // marker squeak: band-passed noise, chopped by the hand's strokes
        const rate = kind === 'write' ? 11 : 6.5, am = Math.pow(Math.max(0, Math.sin(t * Math.PI * rate + Math.sin(t * 3.1) * 2)), 0.6);
        bp1 += (w - bp1) * (kind === 'write' ? 0.55 : 0.35); bp2 += (bp1 - bp2) * 0.25; d[i] = (bp1 - bp2) * am * 0.55;
      } else if (kind === 'erase') { lp += (w - lp) * 0.08; const am = 0.6 + 0.4 * Math.sin(t * Math.PI * 4); d[i] = lp * am * 0.9; }
      else if (kind === 'pop') { d[i] = Math.sin(2 * Math.PI * (600 - 400 * t / len) * t) * Math.exp(-t * 28) * 0.6; }
      else if (kind === 'whoosh') { lp += (w - lp) * (0.02 + 0.2 * Math.sin(Math.PI * t / len)); d[i] = lp * Math.sin(Math.PI * t / len) * 1.4; }
    }
    cache.set(kind, d); return d;
  }
  function buffer(ctx, kind) { const d = make(kind), b = ctx.createBuffer(1, d.length, SR); b.copyToChannel(d, 0); return b; }
  return { buffer };
})();

const AUDIO = (() => {
  async function clipBuffer(c, needSec) {
    if (c.gen) return MUSIC.get(c.gen, needSec);
    const a = ASSETS.get(c.ref) || await ASSETS.load(c.ref); return a && a.buffer || null;
  }
  // where the voice-over is speaking (song time), so music can step back under it
  const actCache = new WeakMap();
  function activity(buf) {
    if (actCache.has(buf)) return actCache.get(buf);
    const d = buf.getChannelData(0), fr = Math.round(buf.sampleRate * 0.05), n = Math.floor(d.length / fr), rms = new Float32Array(n);
    for (let f = 0; f < n; f++) { let s = 0; for (let j = 0; j < fr; j += 4) { const v = d[f * fr + j]; s += v * v; } rms[f] = Math.sqrt(s / (fr / 4)); }
    const srt = Float32Array.from(rms).sort(), lo = srt[Math.floor(n * 0.1)] || 0, hi = srt[Math.floor(n * 0.9)] || 0, thr = lo + 0.15 * (hi - lo);
    const spans = []; let a = -1, last = -1;
    for (let f = 0; f < n; f++) { if (rms[f] > thr) { if (a < 0) a = f; last = f; } else if (a >= 0 && f - last > 8) { spans.push([a * 0.05, (last + 1) * 0.05]); a = -1; } }
    if (a >= 0) spans.push([a * 0.05, (last + 1) * 0.05]);
    actCache.set(buf, spans); return spans;
  }
  function speechSpans(P) {
    const out = [];
    for (const tr of P.audio.tracks) {
      if (tr.mute || tr.kind !== 'voice') continue;
      for (const c of tr.clips) {
        const a = ASSETS.get(c.ref); if (!a || !a.buffer) continue; const off = c.offset || 0, len = c.dur != null ? c.dur : a.buffer.duration - off;
        for (const [x, y] of activity(a.buffer)) { const s0 = c.start + x - off, s1 = c.start + y - off; if (s1 <= c.start || s0 >= c.start + len) continue; out.push([Math.max(c.start, s0), Math.min(c.start + len, s1)]); }
      }
    }
    out.sort((p, q) => p[0] - q[0]); const m = [];
    for (const sp of out) { const l = m[m.length - 1]; if (l && sp[0] - l[1] < 0.7) l[1] = Math.max(l[1], sp[1]); else m.push(sp.slice()); }
    return m;
  }
  // schedule every clip + sound effect into ctx starting at song time `from`
  async function schedule(ctx, dest, P, pl, from, startAt, opts = {}) {
    const nodes = [], duckSpans = P.settings.duck !== false ? speechSpans(P) : [];
    for (const tr of P.audio.tracks) {
      if (tr.mute) continue;
      for (const c of tr.clips) {
        const L = c.dur != null ? c.dur : null;
        const buf = await clipBuffer(c, L || pl.total); if (!buf) continue;
        const len = L != null ? L : Math.max(0, buf.duration - (c.offset || 0));
        const s0 = c.start, s1 = c.start + len; if (s1 <= from) continue;
        const src = ctx.createBufferSource(); src.buffer = buf; if (c.loop) { src.loop = true; src.loopStart = 0; src.loopEnd = buf.duration; }
        const g = ctx.createGain(), vol = (tr.vol ?? 1) * (c.vol ?? 1), when = startAt + Math.max(0, s0 - from), skip = Math.max(0, from - s0);
        const fi = +c.fadeIn || 0, fo = +c.fadeOut || 0;
        g.gain.setValueAtTime(fi > 0 && skip < fi ? vol * skip / fi : vol, when);
        if (fi > 0 && skip < fi) g.gain.linearRampToValueAtTime(vol, when + (fi - skip));
        if (fo > 0) { const fs = startAt + (s1 - fo - from); if (fs > when) { g.gain.setValueAtTime(vol, fs); g.gain.linearRampToValueAtTime(0.0001, startAt + (s1 - from)); } }
        let out = g;
        if (tr.kind === 'music' && duckSpans.length) {
          const dk = ctx.createGain(), low = 0.38, at = t => startAt + (t - from); dk.gain.setValueAtTime(duckSpans.some(([x, y]) => x <= from && y > from) ? low : 1, startAt);
          for (const [x, y] of duckSpans) { if (y <= from) continue; const a0 = Math.max(from, x - 0.15); if (x > from) { dk.gain.setValueAtTime(1, at(a0)); dk.gain.linearRampToValueAtTime(low, at(Math.max(a0 + 0.01, x))); } dk.gain.setValueAtTime(low, at(Math.max(from, y))); dk.gain.linearRampToValueAtTime(1, at(Math.max(from, y) + 0.4)); }
          g.connect(dk); out = dk;
        }
        src.connect(g); out.connect(dest);
        const off = (c.offset || 0) + skip; src.start(when, c.loop ? off % buf.duration : off); src.stop(startAt + (s1 - from));
        nodes.push(src);
      }
    }
    if (P.settings.drawSound && !opts.noSfx) {
      const vol = P.settings.sfxVol ?? 0.5;
      for (const cue of ENGINE.soundCues(pl)) {
        const e = cue.t + cue.dur; if (e <= from) continue;
        const src = ctx.createBufferSource(); src.buffer = SFX.buffer(ctx, cue.kind); src.loop = ['draw', 'write', 'erase'].includes(cue.kind);
        const g = ctx.createGain(), base = { draw: 0.32, write: 0.26, erase: 0.4, pop: 0.5, whoosh: 0.45 }[cue.kind] * vol, when = startAt + Math.max(0, cue.t - from);
        g.gain.setValueAtTime(0, when); g.gain.linearRampToValueAtTime(base, when + 0.03); const end = startAt + (e - from); if (src.loop) { g.gain.setValueAtTime(base, Math.max(when + 0.03, end - 0.06)); g.gain.linearRampToValueAtTime(0, end); }
        src.connect(g).connect(dest); src.start(when, Math.max(0, from - cue.t) % 1.5); src.stop(src.loop ? end : when + 1);
        nodes.push(src);
      }
    }
    return nodes;
  }
  // live preview
  let live = null;
  async function play(P, pl, from) {
    stop(); const ctx = ASSETS.audioCtx(); if (ctx.state === 'suspended') await ctx.resume();
    const out = ctx.createGain(); out.connect(ctx.destination); const startAt = ctx.currentTime + 0.12;
    live = { ctx, out, startAt, from, nodes: [] };
    const me = live; const nodes = await schedule(ctx, out, P, pl, from, startAt);
    if (live !== me) { nodes.forEach(n => { try { n.stop(); } catch (_) {} }); return null; }
    live.nodes = nodes; return live;
  }
  function now() { if (!live) return null; return live.from + (live.ctx.currentTime - live.startAt); }
  function stop() { if (!live) return; for (const n of live.nodes) { try { n.stop(); } catch (_) {} } try { live.out.disconnect(); } catch (_) {} live = null; }
  // offline mix for export
  async function mix(P, pl, sr = 48000) {
    const D = pl.total, ctx = new OfflineAudioContext(2, Math.ceil(D * sr) + 1, sr);
    const comp = ctx.createDynamicsCompressor(); comp.threshold.value = -10; comp.knee.value = 8; comp.ratio.value = 6; comp.attack.value = 0.004; comp.release.value = 0.2; comp.connect(ctx.destination);
    await schedule(ctx, comp, P, pl, 0, 0);
    const out = await ctx.startRendering();
    let pk = 0; for (let c = 0; c < 2; c++) { const d = out.getChannelData(c); for (let i = 0; i < d.length; i += 3) pk = Math.max(pk, Math.abs(d[i])); }
    if (pk > 0.89) { const k = 0.89 / pk; for (let c = 0; c < 2; c++) { const d = out.getChannelData(c); for (let i = 0; i < d.length; i++) d[i] *= k; } }
    return out;
  }
  // microphone
  let rec = null;
  async function recordStart() {
    if (APP) try { RekhaAndroid.askMic(); } catch (_) {}
    const stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } });
    const mime = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg'].find(m => window.MediaRecorder && MediaRecorder.isTypeSupported(m)) || '';
    const mr = new MediaRecorder(stream, mime ? { mimeType: mime } : undefined), chunks = [];
    mr.ondataavailable = e => e.data.size && chunks.push(e.data);
    rec = { mr, stream, chunks, t0: performance.now(), mime }; mr.start(250); return rec;
  }
  function recordStop() {
    return new Promise(res => { if (!rec) return res(null); const r = rec; rec = null; r.mr.onstop = () => { r.stream.getTracks().forEach(t => t.stop()); res(new Blob(r.chunks, { type: r.mime || 'audio/webm' })); }; r.mr.stop(); });
  }
  return { play, stop, now, mix, recordStart, recordStop, recording: () => !!rec, recSeconds: () => rec ? (performance.now() - rec.t0) / 1000 : 0, isPlaying: () => !!live };
})();
