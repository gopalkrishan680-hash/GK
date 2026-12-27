// All sound is made on the phone: background music, effects, narration, and the final mix.
const RATE = 48000, hz = n => 440 * 2 ** ((n - 69) / 12);
const noise = (c, s, decay) => { const b = c.createBuffer(2, Math.ceil(RATE * s), RATE); for (let ch = 0; ch < 2; ch++) { const d = b.getChannelData(ch); for (let i = 0; i < d.length; i++) d[i] = (Math.random() * 2 - 1) * (decay ? (1 - i / d.length) ** decay : 1); } return b; };

function rig(c, wet = .4) {
  const out = c.createDynamicsCompressor(), rev = c.createConvolver(), send = c.createGain(); out.threshold.value = -16; out.ratio.value = 3;
  rev.buffer = noise(c, 3.6, 3); send.gain.value = wet; send.connect(rev).connect(out); out.connect(c.destination);
  return { out, to(n) { n.connect(out); n.connect(send); } };
}
function tone(c, bus, f, at, len, { type = 'sawtooth', vol = .1, attack = .02, release = .5, cut = 1200, pan = 0, detune = 0, vib = 0 } = {}) {
  const o = c.createOscillator(), g = c.createGain(), l = c.createBiquadFilter(), p = c.createStereoPanner(); o.type = type; o.frequency.value = f; o.detune.value = detune; l.frequency.value = cut; p.pan.value = pan;
  if (vib) { const v = c.createOscillator(), vg = c.createGain(); v.frequency.value = 5.2; vg.gain.value = vib; v.connect(vg).connect(o.detune); v.start(at); v.stop(at + len + release); }
  g.gain.setValueAtTime(0, at); g.gain.linearRampToValueAtTime(vol, at + attack); g.gain.setValueAtTime(vol, at + Math.max(attack, len)); g.gain.exponentialRampToValueAtTime(.0001, at + Math.max(attack, len) + release);
  o.connect(l).connect(g).connect(p); bus.to(p); o.start(at); o.stop(at + Math.max(attack, len) + release + .05);
}
function drum(c, bus, at, vol = .8, f = 62) {
  const o = c.createOscillator(), g = c.createGain(); o.frequency.setValueAtTime(f * 2.4, at); o.frequency.exponentialRampToValueAtTime(f, at + .09); g.gain.setValueAtTime(vol, at); g.gain.exponentialRampToValueAtTime(.0001, at + .9); o.connect(g); bus.to(g); o.start(at); o.stop(at + 1);
  const n = c.createBufferSource(), ng = c.createGain(), l = c.createBiquadFilter(); n.buffer = noise(c, .12, 3); l.frequency.value = 900; ng.gain.value = vol * .5; n.connect(l).connect(ng); bus.to(ng); n.start(at);
}
const pad = (c, bus, notes, at, len, vol, cut) => notes.forEach((n, i) => [-7, 6].forEach((d, k) => tone(c, bus, hz(n), at, len - .6, { vol, attack: 1.6, release: 2, cut, detune: d, pan: (k ? .5 : -.5) * (i % 2 ? 1 : -1) })));

// 48 seconds of music each, looped under the film
const MOODS = {
  epic(c, b) { const ch = [[38, 50, 57, 62, 65], [34, 46, 53, 62, 65], [36, 48, 55, 60, 64], [33, 45, 57, 61, 64]], tune = [74, 77, 76, 74, 72, 74, 69, 0, 74, 77, 81, 79, 77, 76, 73, 0];
    for (let i = 0; i < 8; i++) { const t = i * 6; pad(c, b, ch[i % 4], t, 6.4, .028, 900 + i * 90); tone(c, b, hz(ch[i % 4][0] - 12), t, 5.5, { type: 'triangle', vol: .2, attack: .3, release: 1 }); for (const [x, v] of [[0, .8], [2.25, .35], [3, .6], [4.5, .5], [5.25, .3]]) drum(c, b, t + x, v * (i < 2 ? .5 : 1), i % 2 ? 56 : 62);
      if (i >= 2) for (let k = 0; k < 4; k++) { const n = tune[((i - 2) * 4 + k) % 16]; if (n) tone(c, b, hz(n), t + k * 1.5, 1.2, { vol: .045, attack: .12, release: .9, cut: 2100, vib: 14, pan: .15 }); }
      for (let k = 0; k < 12; k++) tone(c, b, hz(ch[i % 4][1 + k % 3] + 12), t + k * .5, .06, { type: 'triangle', vol: .035, release: .3, cut: 1800, pan: k % 2 ? .4 : -.4 }); } },
  calm(c, b) { const ch = [[48, 55, 60, 64], [45, 52, 57, 60], [41, 53, 57, 60], [43, 50, 55, 59]], sc = [72, 74, 76, 79, 81, 84];
    for (let i = 0; i < 8; i++) { const t = i * 6; pad(c, b, ch[i % 4], t, 6.4, .02, 700); for (let k = 0; k < 6; k++) if ((i * 7 + k * 5) % 3) tone(c, b, hz(sc[(i * 3 + k * 2) % 6]), t + k, .05, { type: 'sine', vol: .1, attack: .005, release: 1.7, pan: Math.sin(k + i) * .5 }); tone(c, b, hz(ch[i % 4][0] - 12), t, 5, { type: 'sine', vol: .2, attack: .4, release: 1 }); } },
  space(c, b) { const ch = [[36, 48, 55, 62, 67], [32, 44, 51, 60, 63], [34, 46, 53, 58, 65], [29, 41, 48, 56, 60]];
    for (let i = 0; i < 6; i++) { const t = i * 8; pad(c, b, ch[i % 4], t, 8.6, .026, 650); tone(c, b, hz(ch[i % 4][0] - 12), t, 7, { type: 'sine', vol: .26, attack: 1, release: 1.5 }); for (let k = 0; k < 16; k++) tone(c, b, hz(ch[i % 4][1 + (k * 3) % 4] + 24), t + k * .5, .03, { type: 'sine', vol: .035 * (1 + Math.sin(k)), attack: .004, release: .9, pan: Math.sin(k * 1.7) * .8 }); } },
  tension(c, b) { for (let i = 0; i < 12; i++) { const t = i * 4, r = [38, 38, 39, 38, 36, 37][i % 6]; tone(c, b, hz(r - 12), t, 3.8, { vol: .13, attack: .2, release: .5, cut: 260 }); pad(c, b, [r + 24, r + 25, r + 31], t, 4.4, .013, 1500); for (let k = 0; k < 16; k++) tone(c, b, hz(r + (k % 4 === 3 ? 13 : 12)), t + k * .25, .04, { vol: .06, attack: .004, release: .12, cut: 700, pan: k % 2 ? .25 : -.25 }); drum(c, b, t, .7, 48); drum(c, b, t + .5, .35, 48); if (i % 3 === 2) drum(c, b, t + 3, .5, 52); } },
};
const FX = {
  boom(c, b) { drum(c, b, 0, 1.1, 36); tone(c, b, 34, 0, .4, { type: 'sine', vol: .75, attack: .005, release: 2.6 }); tone(c, b, 55, 0, .2, { vol: .2, attack: .005, release: 1.6, cut: 240 }); },
  whoosh(c, b) { const n = c.createBufferSource(), f = c.createBiquadFilter(), g = c.createGain(); n.buffer = noise(c, 1.3); f.type = 'bandpass'; f.Q.value = .8; f.frequency.setValueAtTime(220, 0); f.frequency.exponentialRampToValueAtTime(2600, .5); f.frequency.exponentialRampToValueAtTime(300, 1.2); g.gain.setValueAtTime(.0001, 0); g.gain.exponentialRampToValueAtTime(.55, .45); g.gain.exponentialRampToValueAtTime(.0001, 1.25); n.connect(f).connect(g); b.to(g); n.start(0); },
  shine(c, b) { [86, 90, 93, 98, 102].forEach((n, i) => tone(c, b, hz(n), i * .07, .02, { type: 'sine', vol: .07, attack: .004, release: 1.5, pan: i / 2.5 - .8 })); },
  click(c, b) { tone(c, b, 1500, 0, .01, { type: 'square', vol: .12, attack: .001, release: .05 }); },
};
export const MUSIC = Object.keys(MOODS);
const cache = {};
const render = (key, seconds, wet, f) => cache[key] ??= (async () => { const c = new OfflineAudioContext(2, RATE * seconds, RATE); f(c, rig(c, wet)); return c.startRendering(); })();

export const decode = async buf => { const c = new OfflineAudioContext(2, 1, RATE); try { return await c.decodeAudioData(buf.slice(0)); } catch { throw new Error('This sound file could not be read'); } };

// Quiet phone recordings are lifted and loud ones lowered, measured where someone speaks
function evenOut(b) { const d = b.getChannelData(0), n = 4800, r = []; for (let i = 0; i + n < d.length; i += n) { let s = 0; for (let k = i; k < i + n; k += 4) s += d[k] * d[k]; r.push(Math.sqrt(s / n * 4)); } r.sort((x, y) => x - y); const loud = r[Math.floor(r.length * .8)] || 0; return loud > 1e-4 ? Math.min(6, Math.max(.4, .16 / loud)) : 1; }

// voices: Map(text -> AudioBuffer). musicFile, narration: AudioBuffer or null.
export async function mix({ duration, cues, music, musicVolume = .6, voices, musicFile, narration }) {
  const out = new OfflineAudioContext(2, Math.ceil(duration * RATE), RATE), master = out.createDynamicsCompressor(), end = out.createGain(); master.threshold.value = -9; master.ratio.value = 8; master.connect(end).connect(out.destination);
  end.gain.setValueAtTime(1, Math.max(0, duration - 1.2)); end.gain.linearRampToValueAtTime(0, duration);
  let any = false; const spoken = [];
  const play = (buf, at, vol, to = master) => { const s = out.createBufferSource(), g = out.createGain(); s.buffer = buf; g.gain.value = vol; s.connect(g).connect(to); s.start(Math.max(0, at)); any = true; };
  for (const q of cues) {
    if (q.at >= duration) continue;
    if (q.kind === 'say') { const v = voices?.get(q.text); if (v) { play(v, q.at, 1.25); spoken.push([q.at, q.at + v.duration]); } }
    else { if (!FX[q.kind]) throw new Error(`Sound "${q.kind}" does not exist. Use one of: ${Object.keys(FX).join(', ')}`); play(await render('fx' + q.kind, 4, .5, FX[q.kind]), q.at, .55); }
  }
  if (narration) { play(narration, .3, evenOut(narration)); spoken.push([.3, .3 + narration.duration]); }
  const song = musicFile || (MOODS[music] ? await render('m' + music, 51, .55, MOODS[music]) : null);
  if (song && musicVolume > 0) {
    const duck = out.createGain(), full = musicVolume, low = full * .38; duck.connect(master); duck.gain.setValueAtTime(full, 0);
    // merge speech that is close together, so the music does not pump up and down
    const runs = []; for (const [a, b] of spoken.sort((x, y) => x[0] - y[0])) { const l = runs.at(-1); if (l && a - l[1] < 1.4) l[1] = Math.max(l[1], b); else runs.push([a, b]); }
    let free = 0; for (const [a, b] of runs) { const s = Math.max(free, a - .35, 0); duck.gain.setValueAtTime(full, s); duck.gain.linearRampToValueAtTime(low, s + .3); duck.gain.setValueAtTime(low, Math.max(b, s + .31)); duck.gain.linearRampToValueAtTime(full, free = Math.max(b, s + .31) + .8); }
    const fade = musicFile ? 2 : 3, step = Math.max(fade + .5, (musicFile ? song.duration : 51) - fade);
    for (let t = 0; t < duration; t += step) { const s = out.createBufferSource(), g = out.createGain(); s.buffer = song; g.gain.setValueAtTime(t ? 0 : .0001, t); g.gain.linearRampToValueAtTime(1, t + (t ? fade : .8)); g.gain.setValueAtTime(1, t + step); g.gain.linearRampToValueAtTime(0, t + step + fade); s.connect(g).connect(duck); s.start(t); any = true; }
  }
  return any ? out.startRendering() : null;
}
