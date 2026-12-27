// film({ shots: [...] }): turns a plain storyboard into a cinematic 3D video with real, computed scale.
import * as THREE from 'three';
import { metres } from './units.js';
import { Stage, animate, WORLDS } from './stage.js';
import { makeScenes } from './scene.js';
import { mark } from './direct.js';
import { buildEpic, playEpic } from './epic.js';
import { CAST, namedAt } from './myth.js';

import { weight } from './align.js';
const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
const sm = (t, a, b) => { const k = clamp((t - a) / (b - a)); return k * k * (3 - 2 * k); };
const lerp = (a, b, k) => a + (b - a) * k;

const num = n => n >= 100 ? Math.round(n).toLocaleString('en-US') : String(+n.toPrecision(n >= 10 ? 3 : 2));
export function sizeLabel(m) {
  if (m === Infinity) return 'INFINITE';
  if (m >= 9.4607e14) { const l = m / 9.4607e15; return l >= 1e9 ? num(l / 1e9) + ' BILLION LIGHT YEARS' : l >= 1e6 ? num(l / 1e6) + ' MILLION LIGHT YEARS' : num(l) + ' LIGHT YEARS'; }
  if (m >= 1e12) return num(m / 1e12) + ' BILLION KM';
  if (m >= 1e9) return num(m / 1e9) + ' MILLION KM';
  if (m >= 1e3) return num(m / 1e3) + ' KM';
  if (m >= 1) return num(m) + ' METERS';
  if (m >= .01) return num(m * 100) + ' CM';
  return num(m * 1000) + ' MM';
}
const two = n => num(+n.toPrecision(2));
const times = k => k >= 1e12 ? two(k / 1e12) + ' TRILLION' : k >= 1e9 ? two(k / 1e9) + ' BILLION' : k >= 1e6 ? two(k / 1e6) + ' MILLION' : two(k);
export const speechSeconds = s => Math.max(1.2, String(s).split(/\s+/).filter(Boolean).length / 2.35 + .5);
export const WORLD_FOR = { human: 'sunset', prince: 'mountains', giant: 'city', vanara: 'orbit', vishnu: 'nebula', ganesha: 'temple', demonhead: 'nebula', boar: 'ocean', turtle: 'underwater', fish: 'space', serpent: 'storm', elephant: 'desert', whale: 'underwater', trex: 'desert', mountain: 'snow', goldmountain: 'clouds', tower: 'city', galaxy: 'space', pillar: 'nebula' };

// Fills every gap so that a short or slightly wrong storyboard still makes a complete film.
export function plan(spec, voice = {}) {
  if (!spec || !Array.isArray(spec.shots) || !spec.shots.length) throw new Error('film({ shots: [ ... ] }) needs at least one shot');
  // voiceover: the shots follow the times at which their words are spoken in the recording (start, stop)
  const timed = spec.voiceover && spec.shots.some(s => s.start >= 0), LEAD = .3;
  let at = 0, last = null; const seen = [];
  const shots = spec.shots.map((raw, i) => {
    const s = { ...raw, i }; s.type = s.type || (i === 0 && !s.size ? 'title' : 'giant');
    if (!['title', 'giant', 'fact', 'lineup', 'ending', 'scene', 'epic'].includes(s.type)) throw new Error(`Shot ${i + 1}: type "${s.type}" is not known. Use scene, epic, title, giant, fact, lineup or ending`);
    s.world = WORLDS.includes(s.world) ? s.world : WORLD_FOR[s.model] || (s.type === 'giant' ? 'space' : 'sunset');
    s.metres = metres(s.size);
    if (s.type === 'giant') {
      if (!s.model) throw new Error(`Shot ${i + 1}: choose a model`);
      if (s.size && s.metres === null) throw new Error(`Shot ${i + 1}: size "${s.size}" is not understood. Write it like 1.8 m, 90 yojanas or 1.2 million km`);
      s.prev = s.beside === false ? null : last;
      s.ratio = s.prev?.metres && isFinite(s.metres) ? s.metres / s.prev.metres : null;
      s.jump = s.ratio >= 1.5 && s.ratio < 1e15;
      if (s.metres) { last = s; seen.push(s); }
    }
    if (s.type === 'epic') { const p = spec.shots[i - 1]; s.frac = namedAt(s.say, s.item); s.same = !!p && p.type === 'epic' && p.world === s.world && [p.who, p.with].sort().join() === [s.who, s.with].sort().join(); }
    if (s.type === 'lineup') s.items = seen.filter(x => isFinite(x.metres)).slice(-7);
    const v = s.say ? voice[s.say] || speechSeconds(s.say) : 0, base = { title: 5, giant: s.jump ? 10 : 8.5, fact: 5, lineup: 3 + 1.6 * (s.items?.length || 1), ending: 6, scene: 4, epic: 4 }[s.type];
    s.voiceAt = s.jump ? 1.5 : .7;
    s.d = Math.max(Number(s.seconds) || base, v ? v + s.voiceAt + .9 : 0); s.v = v; s.at = at; at += s.d; return s;
  });
  if (timed) {
    at = 0; let from = 0;
    shots.forEach((s, i) => {
      const next = shots.slice(i + 1).find(x => x.start >= 0), spoken = s.start >= 0;
      s.at = i ? from : 0; s.v = spoken && s.say ? Math.max(.4, (s.stop || s.start + speechSeconds(s.say)) - s.start) : 0;
      s.voiceAt = spoken ? Math.max(0, s.start + LEAD - s.at) : 0;
      const gap = shots.slice(i + 1).findIndex(x => x.start >= 0) + 1;      // shots without a time share the room up to the next one
      from = next ? Math.max(s.at + .5, s.at + (next.start + LEAD - .12 - s.at) / gap) : s.at + (s.v ? s.voiceAt + s.v + (i < shots.length - 1 ? .7 : 1.6) : Number(s.seconds) || 4);
      s.d = from - s.at; s.jump = s.jump && s.d > 7; at = from;
    });
  }
  if (at > 900) throw new Error('The film is longer than 15 minutes. Remove some shots or shorten the narration');
  const cues = [];
  for (const s of shots) {
    if (s.say && !timed) cues.push({ kind: 'say', text: s.say, at: s.at + s.voiceAt });
    if (spec.effects === false) continue;
    if (s.type === 'scene') { const p = shots[s.i - 1]; if (s.place === 'black' && s.big) cues.push({ kind: 'boom', at: s.at + .3 }); else if (p && (p.type !== 'scene' || p.place !== s.place)) cues.push({ kind: 'whoosh', at: s.at - .35 }); if (s.big && s.place !== 'black') cues.push({ kind: 'shine', at: s.at + .5 }); continue; }
    if (s.type === 'epic') { const p = shots[s.i - 1]; if (p && (p.type !== 'epic' || p.world !== s.world)) cues.push({ kind: 'whoosh', at: s.at - .35 }); if (s.strip || s.reveal) cues.push({ kind: 'boom', at: s.at + s.d * (s.strip ? .42 : .5) - .05 }); else if (s.item) cues.push({ kind: 'shine', at: s.at + s.voiceAt + s.v * (s.frac ?? .4) - .2 }); continue; }
    if (s.jump) cues.push({ kind: 'boom', at: s.at + .05 }, { kind: 'whoosh', at: s.at + 1.25 });
    else if (s.i) cues.push({ kind: 'whoosh', at: s.at - .35 });
    if (s.type === 'giant') cues.push({ kind: 'shine', at: s.at + s.d * .5 });
    if (s.type === 'title' || s.type === 'ending') cues.push({ kind: 'boom', at: s.at + .5 });
  }
  return { shots, duration: at, cues, timed };
}

export function makeFilm({ ctx, W, H, S, helpers, files, models, voice }) {
  const tall = H > W * 1.1;
  return spec => {
    const { shots, duration, cues, timed } = plan(spec, voice);
    let stage; const built = new Map(), scenes = makeScenes({ ctx, W, H, S, helpers, files });
    const three = shots.some(s => s.type !== 'scene'), names = new Set(shots.filter(s => s.type !== 'scene' && s.model?.startsWith('file:')).map(s => s.model.slice(5)));

    // ---- text ----
    const gold = (y, h) => { const g = ctx.createLinearGradient(0, y - h / 2, 0, y + h / 2); g.addColorStop(0, '#fff0b8'); g.addColorStop(.45, '#f0b94a'); g.addColorStop(.55, '#c98420'); g.addColorStop(1, '#ffdc8a'); return g; };
    function type(str, x, y, o = {}) {
      str = String(str ?? ''); if (!str) return 0;
      const { size = 60, color, align = 'left', a = 1, family = 'Cinzel', weight = 700, spacing = .04, max = W * .88, scale = 1 } = o;
      if (a <= .003) return 0;
      let z = size; const set = () => { ctx.font = `${weight} ${z}px "${family}", "Martel", "Baloo 2", serif`; ctx.letterSpacing = spacing * z + 'px'; };
      ctx.save(); set(); let w = ctx.measureText(str).width; if (w > max) { z *= max / w; set(); w = max; }
      ctx.globalAlpha = clamp(a); ctx.textAlign = align; ctx.textBaseline = 'middle'; ctx.translate(x, y); ctx.scale(scale, scale);
      ctx.shadowColor = 'rgba(0,0,0,.75)'; ctx.shadowBlur = z * .28 * S; ctx.shadowOffsetY = z * .05 * S;
      ctx.fillStyle = color || gold(0, z); ctx.fillText(str, 0, 0); ctx.restore(); return w;
    }
    function wrap(str, size, family, weight, max) {
      ctx.save(); ctx.font = `${weight} ${size}px "${family}", "Martel", "Baloo 2", serif`; ctx.letterSpacing = size * .04 + 'px';
      const out = ['']; for (const w of String(str).split(/\s+/)) { const t = out.at(-1) ? out.at(-1) + ' ' + w : w; if (ctx.measureText(t).width > max && out.at(-1)) out.push(w); else out[out.length - 1] = t; } ctx.restore(); return out;
    }
    function bigTitle(str, sub, t, a = 1, y = H * (tall ? .24 : .25)) {
      const size = tall ? 74 : 88, L = wrap(String(str).toUpperCase(), size, 'Cinzel', 700, W * .84);
      L.forEach((l, i) => { const k = sm(t, .35 + i * .35, 1.5 + i * .35); type(l, W / 2, y + (i - (L.length - 1) / 2) * size * 1.15, { size, align: 'center', a: a * k, spacing: .04 + .1 * (1 - k), scale: 1 + t * .006 }); });
      const k = sm(t, 1.3, 2.3), yy = y + L.length * size * .575 + 42;
      wrap(sub || '', 36, 'Cormorant Garamond', 600, W * .8).forEach((l, i) => type(l, W / 2, yy + i * 42, { size: 36, align: 'center', a: a * k, color: '#fff3dc', family: 'Cormorant Garamond', weight: 600, spacing: .03 }));
    }
    function subtitles(s, t) {
      if (!s.say || spec.subtitles === false) return;
      const words = s.say.split(/\s+/), n = tall ? 4 : 7, rows = []; for (let i = 0; i < words.length; i += n) rows.push(words.slice(i, i + n).join(' '));
      const total = words.join('').length; let u = s.voiceAt;
      const lines = rows.map(r => { const d = s.v * r.replace(/\s/g, '').length / total, l = [u, u + d, r]; u += d; return l; });
      helpers.captions(t, lines, { size: tall ? 40 : 36, y: H * (tall ? .87 : .93) });
    }

    // the channel's own caption style: a few big words at a time, important ones in yellow, coloured name tag for a speaker
    const TAG = { rohan: 'ROHAN', maa: 'MAA', papa: 'PAPA', aman: 'AMAN', dadu: 'DADU', rakesh: 'RAKESH', khanna: 'MR. KHANNA', boss: 'BOSS' };
    function captions(s, t) {
      if (!s.say || spec.subtitles === false) return;
      if (s.place === 'black' && !s.who) return scenes.line(s, t);
      const words = s.say.split(/\s+/), n = tall ? 4 : 6, count = Math.ceil(words.length / n), rows = []; for (let i = 0; i < count; i++) rows.push(words.slice(Math.round(i * words.length / count), Math.round((i + 1) * words.length / count)).join(' '));
      const W8 = rows.map(weight), total = W8.reduce((a, b) => a + b, 0), shout = s.talk && s.mood === 'gussa'; let u = s.voiceAt;
      helpers.captions(t, rows.map((r, i) => { const a = u; u += s.v * W8[i] / total; return [a, i === count - 1 ? u + .35 : u, mark(r), s.talk ? s.name || (s.type === 'epic' ? CAST[s.who]?.name : TAG[s.who]) : undefined, shout, s.type === 'epic' ? CAST[s.who]?.tag : undefined]; }));
    }

    // ---- scenes ----
    const HGT = 10;
    function place(g, s) { g.scale.setScalar(HGT); if (s.model.startsWith('file:')) g.rotation.y = 0; return g; }
    function build(s) {
      const scene = new THREE.Scene(), size = isFinite(s.metres) && s.metres ? s.metres : 1e9, o = { scene, main: null };
      const w = stage.world(s.world, scene, { unit: s.type === 'giant' ? HGT / size : s.type === 'epic' ? .7 : 1, seed: s.i + 1 }); o.world = w;
      const floating = ['space', 'nebula', 'underwater'].includes(s.world) || (s.type === 'giant' && size > 3e6);
      if (s.type === 'epic') { o.epic = buildEpic(stage, s, scene); return o; }
      if (s.type === 'lineup') {
        let x = 0; o.items = s.items.map((it, i) => { const g = stage.model(it.model), h = 2.2 * 1.42 ** i, b = g.userData.box; g.scale.setScalar(h); const l = -b[0][0] * h, r = b[1][0] * h; x += i ? Math.max(l, 1) + 1.1 : 0; g.position.x = x; const c = x, half = Math.max(l, r); x += Math.max(r, 1); scene.add(g); return { g, h: h * b[1][1], x: c, half, it }; });
        return o;
      }
      if (s.model && s.type !== 'lineup') {
        const g = o.main = place(stage.model(s.model), s), b = g.userData.box;
        o.box = { h: (b[1][1]) * HGT, w: Math.max(-b[0][0], b[1][0]) * 2 * HGT, axis: g.userData.axis };
        const side = b[1][0] - b[0][0] > (b[1][1] - b[0][1]) * 1.25 && !['saturn', 'galaxy'].includes(s.model);
        o.yaw = g.userData.billboard ? 0 : side ? .32 : -.22;
        if (floating && s.type === 'giant' && s.model !== 'pillar') g.position.y = 0;
        if (s.type === 'title') { o.sky = true; g.scale.setScalar(tall ? 17 : 26); g.position.set(tall ? 0 : -9, tall ? 10 : 5.5, -64); }
        if (s.type === 'ending' && s.model !== 'pillar') { g.scale.setScalar(24); g.position.set(0, 1, -46); }
        if (s.type === 'ending' && s.model === 'pillar') g.position.set(0, -4, -30), g.scale.setScalar(20);
        scene.add(g);
      }
      if ((s.type === 'title' || s.type === 'ending') && stage.raw.human && s.model !== 'human') { const v = o.viewer = stage.model('human'); v.scale.setScalar(3.4); v.position.set(s.type === 'title' ? (tall ? 1.2 : 4.6) : 0, 0, 4); v.rotation.y = Math.PI + .3; scene.add(v); }
      // the previous subject stands beside the new one at its true relative size
      if (s.type === 'giant' && s.prev && s.ratio) {
        const k = HGT / s.ratio, pb = s.prev.model.startsWith('file:') ? [[-.5], [.5]] : stage.model(s.prev.model).userData.box, half = Math.max(-pb[0][0], pb[1][0]) * k, x = o.box.w / 2 + half + (k > 3 ? 1.2 : .9); o.right = k > 1.5 ? x + half : 0;
        if (k <= 16) { o.besideAt = new THREE.Vector3(tall && k < 3 ? Math.min(x, 3.4) : x, 0, k > 3 ? 0 : 2.6); if (k > .05) { const g = o.beside = stage.model(s.prev.model); g.scale.setScalar(k); g.position.copy(o.besideAt); scene.add(g); } else { const d = new THREE.Mesh(new THREE.SphereGeometry(.045, 12, 8), new THREE.MeshBasicMaterial({ color: new THREE.Color('#ffe6a0').multiplyScalar(4) })); d.position.copy(o.besideAt).setY(.06); scene.add(d); } o.besideTop = o.besideAt.clone().setY(Math.max(k > .05 ? o.beside.userData.box[1][1] * k : .12, .12)); }
      }
      if (s.type === 'giant' && s.metres) {
        const m = new THREE.MeshBasicMaterial({ color: new THREE.Color('#ffd27a').multiplyScalar(1.7) }), g = o.ruler = new THREE.Group(), long = o.box.axis === 'length' || o.box.axis === 'diameter', L = !isFinite(s.metres) ? 60 : long ? HGT : o.box.h;
        const bar = new THREE.Mesh(new THREE.CylinderGeometry(.035, .035, 1, 8), m), c1 = new THREE.Mesh(new THREE.BoxGeometry(.7, .06, .06), m), c2 = c1.clone(); g.add(bar, c1, c2);
        for (let i = 1; i < 10; i++) { const n = new THREE.Mesh(new THREE.BoxGeometry(i === 5 ? .42 : .22, .03, .03), m); n.userData.f = i / 10; g.add(n); }
        g.userData.set = k => { g.visible = k > .002; bar.scale.y = Math.max(.001, L * k); bar.position.y = L * k / 2; c2.position.y = L * k; for (const n of g.children.slice(3)) { n.position.y = L * n.userData.f; n.visible = n.userData.f < k; } };
        if (long) { g.rotation.z = -Math.PI / 2; g.position.set(-L / 2, floating && s.world !== 'underwater' ? -.55 : .14, o.box.axis === 'length' && (!floating || s.world === 'underwater') ? 2.6 : 0); } else g.position.set(-Math.max(o.box.w / 2 + .7, 1.6), 0, .8);
        o.long = long; scene.add(g);
      }
      return o;
    }
    function get(s) {
      if (built.has(s.i)) return built.get(s.i);
      for (const [k, o] of built) if (built.size >= 2) { Stage.free(o.scene); built.delete(k); }
      const o = build(s); built.set(s.i, o); return o;
    }

    const cam = new THREE.PerspectiveCamera(34, W / H, .05, 1200), from = new THREE.Vector3(), look = new THREE.Vector3(), v = new THREE.Vector3();
    const T = Math.tan(17 * Math.PI / 180);
    // distance at which a w x h box fills the given share of the frame
    const fit = (w, h, fw, fh) => Math.max(h / 2 / T / fh, w / 2 / (T * W / H) / fw);
    const project = p => { v.copy(p).project(cam); return [(v.x + 1) / 2 * W, (1 - v.y) / 2 * H, v.z < 1]; };

    function giantCamera(s, o, t, p) {
      const { h, w } = o.box, midY = h * .5, wide = w > h * 1.25, cx = o.right ? (o.right - w / 2 - 1) / 2 : 0, face = { demonhead: .32, giant: .77, vanara: .76, vishnu: .74, ganesha: .68, prince: .84 }[s.model] || .84, flat = o.main.userData.billboard;
      const dW = o.dist ??= fit((o.right ? o.right + w / 2 + 1 : w * 1.12) + 1.6, h * 1.08 + 1, tall ? .92 : o.right ? .58 : wide ? .72 : .6, tall ? .52 : .8), start = s.jump ? .13 : 0, a = sm(p, start + .3, start + .52), end = sm(p, .8, 1);
      const drift = (p - .5) * (flat ? .16 : .42) + (s.i % 2 ? -.08 : .08);
      // three ways to open a shot: rise from the feet, pass the face, sweep along the body
      const style = wide ? 2 : s.i % 2 ? 1 : 0, q = p / (start + .4), r = dW * (wide ? .5 : .36);
      if (style === 0) { from.set(-r * .55, lerp(h * .06, h * .42, q) + .3, r); look.set(0, lerp(h * .1, h * face, q), 0); }
      else if (style === 1) { from.set(lerp(r * .55, -r * .25, q), h * face, r * .82); look.set(0, h * (face - .03), 0); }
      else { const x = lerp(-w * .3, w * .34, q); from.set(x + r * .25, h * .62, r); look.set(x, h * .5, 0); }
      const A = drift + .0, ww = dW * (1.0 + .05 * end - .06 * a);
      v.set(cx + Math.sin(A) * ww, midY * (tall ? 1 : .82) + .5, Math.cos(A) * ww); from.lerp(v, a); v.set(cx, midY, 0); look.lerp(v, a);
      return a;
    }

    function drawShot(s, t, last) {
      const o = get(s), p = t / s.d; let dark = 1 - sm(t, 0, s.i ? .45 : 1.1), blur = 0, bloom = .42, shiftX = 0, shiftY = 0;
      if (!last || spec.fadeOut !== false) dark = Math.max(dark, sm(t, s.d - (last ? 1.4 : .35), s.d));
      cam.fov = 34; const a = s.type === 'giant' ? giantCamera(s, o, t, p) : 0;
      let cutNow = null;
      if (s.type === 'epic') {
        const c = cutNow = playEpic(o.epic, s, t, s.at + t, cam, tall), hard = shots[s.i - 1]?.type === 'epic' && shots[s.i - 1].world === s.world, next = shots[s.i + 1]?.type === 'epic' && shots[s.i + 1].world === s.world;
        from.copy(c.from); look.copy(c.look); cam.fov = c.fov; dark = Math.max(s.i && hard ? 0 : 1 - sm(t, 0, .4), last ? spec.fadeOut === false ? 0 : sm(t, s.d - 1.4, s.d) : next ? 0 : sm(t, s.d - .3, s.d)); if (!last && !next) blur = sm(t, s.d - .3, s.d) * 1.6; bloom = .36;
      }
      if (s.type === 'title') { from.set(lerp(-1.6, 1.4, p), 2.3, lerp(19, 15.5, p)); look.set(tall ? 0 : 1, tall ? 6 : 5.2, -10); }
      if (s.type === 'ending') { from.set(0, 2.1 + p * 1.2, lerp(12.5, 18, sm(p, 0, 1))); look.set(0, tall ? 5.5 : 5, -10); }
      if (s.type === 'fact') { const h = o.box?.h || 8, d = fit((o.box?.w || 8) * 1.1, h, .75, .75) * .8; from.set(Math.sin(p * .5 - .25) * d, h * .55 + .4, Math.cos(p * .5 - .25) * d); look.set(0, h * .55, 0); }
      if (s.type === 'lineup') { const n = o.items.length, u = clamp(p * 1.18 - .04) * (n - 1), i = Math.min(n - 1, Math.floor(u)), j = Math.min(n - 1, i + 1), k = sm(u - i, .25, .85), A = o.items[i] || o.items[0], B = o.items[j] || A; const g = f => lerp(f(A), f(B), k), hh = g(q => q.h), d = fit(g(q => q.half) * 2.5, hh * 1.25, tall ? .8 : .6, .66); from.set(g(q => q.x) - d * .18, hh * .55 + .3, d); look.set(g(q => q.x), hh * .52, 0); }
      if (s.type === 'giant' && s.jump) { const k = 1 - sm(t, .9, 1.7); dark = Math.max(dark, k * .72); blur = k * 1.6; }
      if (!last && !cutNow) blur = Math.max(blur, sm(t, s.d - .4, s.d) * 2.2);
      // handheld breathing keeps every second alive
      from.x += Math.sin(t * .9) * .03; from.y += Math.sin(t * 1.3) * .025; from.y = Math.max(from.y, ['space', 'nebula', 'orbit'].includes(s.world) ? -99 : .25);
      cam.position.copy(from); cam.up.set(0, 1, 0); cam.lookAt(look); cam.updateProjectionMatrix();
      if (s.type === 'giant' && !tall) shiftX = -W * (o.right ? .15 : .075) * a; if (s.type === 'giant' && tall) shiftY = -H * .06 * a;
      cam.setViewOffset(W, H, shiftX, shiftY, W, H); cam.updateMatrixWorld();
      if (o.main) { const g = o.main; g.rotation.y = (o.yaw || 0) + (g.userData.billboard ? 0 : Math.sin(t * .35) * .12); if (s.type === 'title' || s.type === 'ending') g.rotation.y = (o.yaw || 0) + Math.sin(t * .3) * .15; animate(g, t); if (['space', 'nebula', 'underwater'].includes(s.world) && s.model !== 'pillar') g.position.y += (Math.sin(t * .8) * .16) - (g.userData.bob || 0), g.userData.bob = Math.sin(t * .8) * .16; }
      if (o.beside) animate(o.beside, t);
      o.items?.forEach(q => animate(q.g, t));
      const ra = s.type === 'giant' ? sm(p, (s.jump ? .13 : 0) + .46, (s.jump ? .13 : 0) + .62) : 0; o.ruler?.userData.set(ra);
      o.world.tick(t + s.at); if (s.model === 'pillar') bloom = .3;
      stage.render(o.scene, cam, { t: s.at + t, dark, blur, bloom });
      return { o, a, ra, p };
    }

    function overlay(s, t, { o, ra, p }) {
      const out = 1 - sm(t, s.d - .55, s.d - .1), M = W * (tall ? .06 : .055), quiet = { family: 'Cormorant Garamond', weight: 600, color: '#fff3dc', spacing: .02 };
      if (s.type === 'title') bigTitle(s.title || s.name || spec.title || '', s.subtitle, t, out);
      if (s.type === 'ending') bigTitle(s.title || s.name || '', s.subtitle, t, out);
      if (s.type === 'fact') { const k = sm(t, .3, 1); type(s.title || s.name, W / 2, H * .42, { size: tall ? 96 : 120, align: 'center', a: k * out, scale: .92 + .08 * k + t * .006 }); wrap(s.subtitle || '', 40, quiet.family, 600, W * .76).forEach((l, i) => type(l, W / 2, H * .42 + 96 + i * 46, { ...quiet, size: 40, align: 'center', a: sm(t, .9, 1.7) * out })); }
      if (s.type === 'giant') {
        // room for text left of the upright ruler, once the camera has settled
        const room = o.ruler && !o.long && !tall && o.dist ? Math.max(W * .2, W * (.5 + (o.right ? .15 : .075)) + (o.ruler.position.x - .5 - (o.right ? (o.right - o.box.w / 2 - 1) / 2 : 0)) * H / (2 * T * o.dist) - M - 22) : W * (tall ? .88 : .7);
        if (s.jump) { const k = sm(t, .1, .55) * (1 - sm(t, 1.25, 1.75)); type(times(s.ratio) + '×', W / 2, H * .44, { size: 150, align: 'center', a: k, scale: 1 + t * .07 }); type('larger', W / 2, H * .44 + 100, { ...quiet, size: 52, align: 'center', a: k }); }
        const n0 = s.jump ? 1.9 : .8, na = sm(t, n0, n0 + .7) * out, y = H * (tall ? .73 : .73);
        if (s.name) { const w = type(s.name.toUpperCase(), M - (1 - sm(t, n0, n0 + .8)) * 26, y, { size: 58, a: na, max: Math.min(W * .7, room) }); ctx.save(); ctx.globalAlpha = na * .8; ctx.fillStyle = '#ffe2a0'; ctx.fillRect(M, y + 35, w * sm(t, n0 + .2, n0 + 1.1), 2); ctx.restore(); type(s.about, M, y + 60, { ...quiet, size: 31, a: sm(t, n0 + .4, n0 + 1.1) * out, max: Math.min(W * (tall ? .88 : .55), room) }); }
        if (s.metres && ra > 0) {
          const label = s.sizeText || sizeLabel(s.metres), given = typeof s.size === 'string' && /yojana|feet|foot|ft|mile/i.test(s.size) && s.metres !== Infinity ? s.size.toUpperCase() : '';
          const m = /^([\d.,]+)(.*)$/.exec(label), k = sm(ra, 0, 1); let str = label;
          if (m && k < 1) { const n = parseFloat(m[1].replace(/,/g, '')) * k; str = (m[1].includes('.') ? n.toFixed(m[1].split('.')[1].length) : Math.round(n).toLocaleString('en-US')) + m[2]; }
          const yy = H * (tall ? .11 : .13); if (given) type(given, M, yy, { size: 32, a: k * out }); type(str, M, yy + (given ? 62 : 18), { size: tall ? 66 : 76, max: room, a: Math.min(1, ra * 4) * out, color: '#fffaf0' });
          if (s.compare) wrap(s.compare, 32, quiet.family, 600, Math.min(W * (tall ? .88 : .5), room)).forEach((l, i) => type(l, M, yy + (given ? 122 : 78) + i * 36, { ...quiet, size: 32, a: sm(p, .7, .78) * out, max: room }));
        }
        if (o.besideTop && s.prev) {
          const k = sm(ra, .3, 1) * out, [x, y2, ok] = project(o.besideTop);
          if (k > 0 && ok && x > 0 && x < W) { const ly = Math.max(H * .3, y2 - (tall ? 110 : 90)), txt = (s.prev.name || '').toUpperCase(), lx = Math.min(Math.max(x, 110), W - 120); ctx.save(); ctx.globalAlpha = k; ctx.strokeStyle = '#ffe2a0'; ctx.lineWidth = 1.6; ctx.beginPath(); ctx.moveTo(x, y2 - 6); ctx.lineTo(lerp(x, lx, k), lerp(y2, ly + 40, k)); ctx.stroke(); ctx.restore(); type(txt, lx, ly, { size: 25, align: 'center', a: k, max: 230 }); type(sizeLabel(s.prev.metres).toLowerCase(), lx, ly + 25, { ...quiet, size: 23, align: 'center', a: k, max: 230 }); }
        }
        if (s.source) type(s.source, W - M * .6, H - 26, { ...quiet, size: 20, align: 'right', a: .75 * sm(p, .5, .6) * out, max: W * .5 });
      }
      if (s.type === 'lineup') { if (s.title) type(s.title.toUpperCase(), W / 2, H * .1, { size: 46, align: 'center', a: sm(t, .3, 1) * out }); for (const q of o.items) { const [x, y] = project(v.clone().set(q.x, q.h, 0)), [xb] = project(new THREE.Vector3(q.x + q.half, q.h, 0)), k = clamp((xb - x) / 60) * out; if (x > -100 && x < W + 100) { const yy = Math.max(H * .2, y - 62); type(q.it.name?.toUpperCase(), x, yy, { size: 32, align: 'center', a: k, max: 300 }); type(sizeLabel(q.it.metres), x, yy + 32, { ...quiet, size: 26, align: 'center', a: k, max: 300 }); } } }
      if (s.type === 'epic' && s.big) { const k = sm(t, .3, .8) * out; type(s.big, W / 2, H * .16, { size: tall ? 92 : 104, align: 'center', a: k, scale: .9 + .1 * k + t * .006 }); }
      if (timed || s.type === 'epic') captions(s, t); else subtitles(s, t);
    }

    return {
      duration, audio: cues, music: spec.music ?? 'epic',
      async setup() { await scenes.load(shots); if (!three) return; stage = new Stage(Math.round(W * S), Math.round(H * S), files, models); await stage.load(names); },
      frame(t) {
        const s = shots.findLast(x => t >= x.at) || shots[0], u = Math.min(t - s.at, s.d - .001), last = s === shots.at(-1);
        if (s.type === 'scene') { scenes.draw(s, u, shots); captions(s, u); return last && spec.fadeOut !== false ? scenes.fade(sm(u, s.d - 1, s.d)) : undefined; }
        const r = drawShot(s, u, last);
        ctx.drawImage(stage.canvas, 0, 0, W, H); overlay(s, u, r);
      },
      shots: shots.map(s => ({ at: s.at, d: s.d })),
    };
  };
}
