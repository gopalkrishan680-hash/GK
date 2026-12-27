// Draws shots of type "epic": people of the old stories who walk, talk, give and take, filmed with changing camera angles.
import * as THREE from 'three';
import { animate, points } from './stage.js';
import { Actor } from './actor.js';
import { CAST, GROUPS } from './myth.js';

const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v)), sm = (t, a, b) => { const k = clamp((t - a) / (b - a)); return k * k * (3 - 2 * k); }, lerp = (a, b, k) => a + (b - a) * k;
const M = 5.5, V = (x, y, z) => new THREE.Vector3(x, y, z).multiplyScalar(M);     // scene units in one metre
const HELD = { bow: ['l', .75], staff: ['r', 1.15], sword: ['r', .05], mace: ['r', .4], vajra: ['r', .22], shakti: ['r', .75], chakra: ['r', -.03], flute: ['both', .02] };

// a model without bones that only turns and breathes
class Statue extends THREE.Group {
  constructor(stage, c, size) { super(); const g = stage.model(c.model); this.metres = size * (c.tall || 1); g.scale.setScalar(this.metres * 1.85); this.add(g); this.g = g; this.head = 1.6 * this.metres; }
  act(n, t, T, o = {}) { this.g.rotation.y = Math.sin(T * .7) * .05 + (o.look || 0) * .3; this.g.rotation.x = (o.talk || 0) * Math.sin(T * 5) * .012; animate(this.g, T); }
  hold() {} drop() {}
}

export function buildEpic(stage, s, scene) {
  const o = { cast: [], extra: [] }, make = k => { const c = CAST[k] || CAST.man, a = c.still ? new Statue(stage, c, M) : new Actor(stage, c, M); a.key = k; scene.add(a); return a; };
  const thing = (n, k = 1) => { const g = stage.model(n), h = stage.sizeOf(n); const w = new THREE.Group(); g.scale.setScalar(h * M * k); w.add(g); return w; };
  o.thing = thing;
  const role = (key, side) => {
    const r = { key, side }; if (!key) return null; const c = CAST[key];
    const a = r.main = make(key); r.all = [a];
    if (key === 'karna' && s.bare) { scene.remove(a); r.main = new Actor(stage, { ...c, model: 'karnabare' }, M); r.main.key = key; scene.add(r.main); r.all = [r.main]; }
    if (key === 'karna' && s.strip) { r.next = new Actor(stage, { ...c, model: 'karnabare' }, M); r.next.visible = false; scene.add(r.next); r.all.push(r.next); }
    if (s.masked === key && s.guise) { const m = make(s.guise); if (s.reveal) { r.next = r.main; r.next.visible = false; r.main = m; r.all = [m, r.next]; } else { scene.remove(r.main); r.main = m; r.all = [m]; } }
    for (const x of r.all) { const it = CAST[x.key]?.item, busy = ['give', 'ask', 'pray', 'cut', 'bless', 'refuse'].includes(key === s.who ? s.act : reply(s)); if (it && HELD[it] && !(busy && HELD[it][0] === 'r' && it !== 'staff')) { const [h, grip] = HELD[it]; const hand = busy && h === 'r' ? 'l' : h; x.hold(thing(it, it === 'vajra' ? 1.5 : 1), hand, { grip: it === 'vajra' ? .33 : grip }); x.kit = [it, hand]; } }
    return r;
  };
  // the same two people always stand on the same sides
  const swap = s.with && ((CAST[s.who]?.god && !CAST[s.with]?.god) || (!(!CAST[s.who]?.god && CAST[s.with]?.god) && s.who > s.with));
  o.a = role(s.who, s.with ? swap ? 1 : -1 : 0); o.b = role(s.with, swap ? -1 : 1);
  const G = GROUPS[s.group]; G?.of.forEach((k, i) => { if (k === s.who || k === s.with) return; const a = make(k), n = G.of.length, x = (i - (n - 1) / 2), alone = !s.who; a.position.copy(V(x * (alone ? 1.0 : 1.25) + (x > 0 ? .3 : -.3) * (alone ? 0 : 1.6), 0, alone ? -Math.abs(x) * .25 : -2.2 - (i % 2) * .7)); a.rotation.y = -x * .08; o.extra.push(a); const it = CAST[k].item; if (it && HELD[it]) a.hold(thing(it), HELD[it][0], { grip: HELD[it][1] }); });
  if (s.group === 'cows') for (const [x, z, r] of [[-3.1, -2.6, .3], [-1.2, -3.6, -.2], [1.4, -3.2, 2.8], [3.2, -2.4, 3.3], [.2, -5.2, .2]]) { const c = thing('cow'); c.position.copy(V(x, 0, z)); c.rotation.y = r; c.traverse(m => m.isMesh && (m.castShadow = true)); scene.add(c); o.extra.push(Object.assign(c, { cow: r })); }
  if (s.item && s.item !== 'cow') {
    // the close look at a thing: it turns slowly in warm light, away from the people
    const long = ['shakti', 'sword', 'mace', 'staff'].includes(s.item), g = o.show = new THREE.Group(), it = stage.model(s.item), b = it.userData.box, h = stage.sizeOf(s.item), span = Math.max((b[1][0] - b[0][0]) * .75, b[1][1] - b[0][1]) , k = 1.05 * M / span * (long ? 2 : 1); it.scale.setScalar(k); it.position.y = -k * (long ? s.item === 'mace' ? .7 : .74 : (b[1][1] + b[0][1]) / 2); const spin = new THREE.Group(); spin.add(it); g.add(spin); g.spin = spin; if (['shakti', 'staff', 'sword', 'bow', 'mace'].includes(s.item)) spin.rotation.z = -.42;
    if (s.item2) { const j = stage.model(s.item2), c = j.userData.box, q = .55 * M / (c[1][1] - c[0][1]); j.scale.setScalar(q); j.position.set(.62 * M, -q * .5, .1 * M); spin.scale.setScalar(.92); spin.position.x = -.34 * M; g.add(j); g.second = j; }
    const dust = points(130, i => [Math.sin(i * 12.9) * 4.2, Math.sin(i * 78.2) * 3.4, Math.sin(i * 37.7) * 2.4], { size: .09, color: '#ffd890', bright: 2.2 }), aura = points(1, () => [0, 0, -2.4], { size: 11, color: s.item === 'shakti' || s.item === 'vajra' ? '#4a7ae0' : '#d8842a', bright: .55 }); g.add(dust, aura); g.dust = dust; g.position.copy(V(0, 1.9, 0)); g.visible = false; scene.add(g);
    if (s.act === 'give' || s.strip) if (h < 2.2) { o.gift = thing(s.item, s.item === 'kundal' ? 1.8 : 1); o.gift.children[0].position.y = -M * (h > 1.2 ? .8 : h * .5); scene.add(o.gift); }
  }
  if (s.vision) { const m = o.vision = make(s.vision); m.visible = false; const it = CAST[s.vision].item; if (it && HELD[it]) m.hold(thing(it), HELD[it][0], { grip: HELD[it][1] }); }
  if (s.strip && !o.gift) { o.gift = thing('kavach'); o.gift.children[0].position.y = -.3 * M; scene.add(o.gift); }
  const fill = o.fill = new THREE.DirectionalLight('#fff0dc', 1.15); scene.add(fill, fill.target); const flash = o.flash = points(1, () => [0, 0, 0], { size: 26, color: '#ffe0a0', bright: 2 }); flash.visible = false; scene.add(flash); return o;
}
const reply = s => s.act === 'give' || s.act === 'cut' ? 'ask' : s.act === 'ask' ? s.offer ? 'refuse' : 'stand' : s.act === 'refuse' ? 'ask' : s.act === 'point' || s.act === 'bless' ? 'pray' : s.act === 'shock' ? 'stand' : 'stand';

// when each camera angle begins. A thing is shown while its name is spoken.
export function cuts(s) {
  const L = s.d, out = [], two = !!(s.who && s.with), solo = !s.who, n = Math.max(1, Math.round(L / 2.3));
  const order = solo ? s.group ? ['wide', 'pan'] : ['show'] : s.group && !two ? ['wide', 'close', 'low'] : two ? s.talk ? ['two', 'close', 'react', 'over'] : s.reveal ? ['close', 'react', 'two'] : ['two', 'close', 'react', 'over'] : ['close', 'low', 'wide'];
  const deed = ['give', 'ask', 'walk', 'refuse', 'bless'].includes(s.act), shift = deed ? 0 : s.talk && s.same ? 1 : !two && !solo ? s.i % 3 : s.same ? 1 + s.i % 2 : 0; for (let i = 0; i < n; i++) out.push({ at: i * L / n, view: order[(i + shift) % order.length] });
  // the armour comes off: first the cut, then the giving, then the armour itself
  if (s.strip) return [{ at: 0, view: two ? 'two' : 'low' }, { at: L * .2, view: 'close' }, { at: L * .42, view: two ? 'two' : 'low' }, ...(L > 2.6 ? [{ at: L * .74, view: 'show' }] : [])];
  const seen = s.item && s.item !== 'cow' ? 'show' : s.vision ? 'vision' : '';
  if (seen && !solo && L > 1.5) { const w = s.say || '', f = clamp(s.frac ?? .4), len = Math.min(1.9, L * .5), c = clamp(s.voiceAt + s.v * f - .25, 0, L - len), list = out.filter(x => x.at < c - .7 || x.at > c + len + .5); if (c < .8) { list.length = 0; list.push(...out.filter(x => x.at > len + .5)); } const next = out[(out.findLastIndex(x => x.at <= c + len) + 1) % out.length].view; list.push({ at: c < .8 ? 0 : c, view: seen }); const end = c < .8 ? len + .3 : c + len; if (!list.some(x => x.at > c && x.at < end + .8) && end < L - .6) list.push({ at: end, view: deed && two ? 'two' : next === 'show' ? 'two' : next }); return list.sort((a, b) => a.at - b.at); }
  return out;
}

export function playEpic(o, s, t, T, cam, tall) {
  const list = o.cuts ??= cuts(s), c = list.findLast(x => t >= x.at) || list[0], u = t - c.at, end = list[list.indexOf(c) + 1]?.at ?? s.d, p = clamp(u / (end - c.at)), A = o.a, B = o.b, view = c.view, speaking = s.talk && t > s.voiceAt - .05 && t < s.voiceAt + s.v ? 1 : 0;
  const near = ['give', 'ask', 'cut', 'refuse'].includes(s.act) || s.strip ? tall ? .5 : .62 : tall ? .52 : .8, change = s.d * (s.strip ? .42 : .5), changed = t > change;
  const put = (r, x, yaw, act, other) => {
    if (!r) return; const a = r.next && changed ? r.next : r.main; for (const m of r.all) m.visible = m === a; r.now = a; let walk = 0, X = x, face = yaw, then, at;
    if (act === 'walk') { const D = Math.min(2.6, s.d * .75), k = clamp(t / D); X = x + (r.side || -1) * (1 - k) * 1.05 * D; walk = 1 - sm(t, D - .3, D); if (walk) face = lerp(yaw, -(r.side || -1) * 1.25, walk); act = 'stand'; if (!r.side) { X = lerp(-.9, .5, clamp(t / s.d)); walk = 1; face = 1.05; } }
    if (act === 'cut') { then = 'give'; at = change + .15; if (t > change) { act = 'cut'; } }
    a.position.copy(V(X, 0, r.z || 0)); a.rotation.y = face;
    a.act(act, act === 'give' && s.strip ? Math.max(0, t - change) : t, T, { talk: r === A ? speaking : 0, mood: r === A || ['darr', 'udaasi'].includes(s.mood) && !s.talk ? s.mood : undefined, walk, look: r.side ? -r.side * .16 : 0, phase: r === A ? 0 : 2.1, then, at });
  };
  const act2 = reply(s), turn = r => -r.side * .92;
  const lone = view === 'close' ? .12 : -.18; put(A, A?.side ? A.side * near : 0, A?.side ? turn(A) : lone, s.strip && s.act !== 'cut' ? 'cut' : s.act === 'refuse' ? 'refuse' : s.act); if (B) put(B, B.side * near, turn(B), s.strip ? 'ask' : act2);
  o.extra.forEach((e, i) => { if (e.cow !== undefined) { e.rotation.y = e.cow + Math.sin(T * .3 + i) * .08; e.rotation.z = Math.sin(T * .9 + i * 2) * .008; } else { const w = !s.who || s.act === 'walk'; if (w && !s.who) e.position.z = V(0, 0, 0).z + t * .1 * M - .4 * M; e.act(e.items?.length ? 'staff' : 'stand', t, T, { phase: i * 1.3, walk: w ? .8 : 0 }); } });
  // the thing goes from hand to hand
  if (o.gift) { const g = o.gift, from = A?.now, to = B?.now, hands = a => { const v = new THREE.Vector3(); if (!a?.b) return v.copy(a ? a.position : V(0, 1.1, 0)).setY(1.1 * M); a.updateMatrixWorld(true); const w = new THREE.Vector3(); for (const i of [4, 6]) { w.set(...[0, 1, 2].map(q => (a.j[i][q] - a.j[i - 1][q]) * 1.2)).multiplyScalar(a.k).applyMatrix4(a.b[i].matrixWorld); v.add(w); } return v.multiplyScalar(.5); };
    const giving = s.act === 'give' || s.strip, k = giving && to ? sm(t, s.strip ? change + .5 : 1.1, s.strip ? change + 1.2 : 2.1) : 0, src = hands(from); g.visible = s.strip ? changed : giving; if (to) src.lerp(hands(to), k); src.y += .03 * M; g.position.copy(src); g.rotation.y = (A?.side || 0) * -.4 + Math.sin(T * .8) * .15; if (['shakti'].includes(s.item) && !s.strip) g.rotation.z = .42 * (A?.side || 1); }
  const fl = (A?.next || B?.next) ? Math.max(0, 1 - Math.abs(t - change) / .4) : 0, who = A?.next ? A : B; o.flash.visible = fl > 0; if (fl) { o.flash.position.copy(who.now.position).setY(1.15 * M); o.flash.material.opacity = fl * fl * .32; if (who.now.live) for (const m of who.all) if (m.live) m.live.uFlash.value = fl * fl * .12; }
  if (o.show) { const v = view === 'show'; o.show.visible = v; if (v) { for (const r of [A, B]) r?.all.forEach(m => m.visible = false); o.extra.forEach(e => e.visible = false); if (o.gift) o.gift.visible = false; o.show.spin.rotation.y = lerp(-.55, .45, p); if (tall && o.show.second) { o.show.scale.setScalar(.8); o.show.spin.position.set(0, .3 * M, 0); o.show.second.position.set(0, -.75 * M, .1 * M); } else if (tall && s.item === 'granth') o.show.scale.setScalar(.72); o.show.dust.rotation.y = T * .15; if (o.show.second) o.show.second.rotation.y = Math.sin(T * .9) * .5; if (s.item === 'granth') { o.show.spin.rotation.x = .35; o.show.spin.rotation.y = -.45 + p * .5; } } else o.extra.forEach(e => e.visible = true); }

  if (o.vision) { const v = view === 'vision'; o.vision.visible = v; if (v) { for (const r of [A, B]) r?.all.forEach(m => m.visible = false); o.vision.position.set(0, 0, 0); o.vision.rotation.y = -.25; o.vision.act('staff', t, T); } }
  // ---- camera ----
  const from = new THREE.Vector3(), look = new THREE.Vector3(), H = r => (r?.now?.head || 1.8 * M) / M, F = tall ? 1.55 : 1, e = p * p * (3 - 2 * p); let fov = 30;
  const a = view === 'vision' ? { side: 0, now: o.vision } : A || { side: 0, now: { position: V(0, 0, 0) } }, ax = a.now.position.x / M, bx = B ? B.now.position.x / M : 0, hy = H(a);
  if (view === 'show') { from.copy(V(lerp(-.25, .25, p), 1.95, lerp(3.3, 2.75, e) * (tall ? 1.35 : 1))); look.copy(V(0, 1.86, 0)); }
  else if (view === 'wide' || view === 'pan') { const w = o.extra.length && !s.who ? 1.15 : s.group ? 1.2 : 1; if (view === 'wide') { from.copy(V(lerp(-1.1, .5, e), 1.25, lerp(6.6, 5.5, e) * w * F)); look.copy(V(ax * .5, 1.12, 0)); } else { from.copy(V(lerp(-1.5, 1.5, p), 1.55, 3.4 * F)); look.copy(V(lerp(-.9, .9, p), 1.35, -.3)); } }
  else if (view === 'two') { const mid = (ax + bx) / 2, gap = Math.abs(ax - bx); from.copy(V(mid + lerp(-.5, .35, e), 1.42, (lerp(3.9, 3.35, e) + Math.max(0, gap - 1.6) * .9) * F * (tall ? 1.12 : 1))); look.copy(V(mid * .8, Math.max(hy, H(B)) * .5 + .36, 0)); }
  else if (view === 'low' || view === 'vision') { from.copy(V(ax + lerp(.9, .5, e), .7, lerp(3.3, 2.95, e) * F)); look.copy(V(ax, 1.36, 0)); }
  else { const r = view === 'close' || !B ? a : view === 'react' ? B : a, x = r.now.position.x / M, y = H(r), side = r.side || (s.i % 2 ? .6 : -.6), dist = (view === 'over' ? 2.5 : lerp(1.72, 1.5, e)) * (tall ? 1.3 : 1);
    if (view === 'over' && B) { const back = -r.side; from.copy(V(x + back * 2.15, y - .02, 1.28 * F)); look.copy(V(x + back * .15, y - .22, 0)); fov = 34; } else { const g = r.side ? -r.side * .78 : -.3 * Math.sign(side) + .25 * (p - .5); from.copy(V(x + Math.sin(g) * dist + (p - .5) * .1, y - .12, Math.cos(g) * dist)); look.copy(V(x + (r.side ? -r.side * .12 : 0), y - .235, 0)); } }
  from.x += Math.sin(T * .9) * .035; from.y += Math.sin(T * 1.3) * .03;
  o.fill.position.copy(from).add(V(.8, 1.2, 0)); o.fill.target.position.copy(look); o.fill.target.updateMatrixWorld();
  return { from, look, fov, first: u, cut: c.at > 0 };
}
