// People who act: a sculpted figure with bones, poses found from where the hands should be, and a talking face.
import * as THREE from 'three';
import { sculptMaterial, soft } from './stage.js';

const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v)), sm = (t, a, b) => { const k = clamp((t - a) / (b - a)); return k * k * (3 - 2 * k); };
const UP = .2796, FORE = .2796 * .9;
// Hands: where the wrist is, [out from the body, height, forward], in metres. p = where the elbow points.
const DOWN = { w: [.31, .95, .05], p: [.6, 0, -1] };
export const ACTS = {
  stand: () => [DOWN, DOWN, {}],
  talk: (t, k) => [{ w: [.22 + .05 * Math.sin(t * 1.9), 1.17 + .06 * Math.sin(t * 2.7 + 1) * k, .33 + .03 * Math.sin(t * 1.3)], p: [.8, -1, -.2] }, { w: [.3, .97 + .02 * Math.sin(t * 1.1), .1], p: [.6, 0, -1] }, { lean: .02, turn: .05 * Math.sin(t * .8) }],
  tell: (t, k) => [{ w: [.25, 1.2 + .05 * Math.sin(t * 2.3) * k, .32], p: [.8, -1, -.2] }, { w: [.25, 1.15 + .05 * Math.sin(t * 2.3 + 1.4) * k, .32], p: [.8, -1, -.2] }, { lean: .03 }],
  give: t => { const k = sm(t, .2, 1.3); return [{ w: [.12, 1.02 + .15 * k, .24 + .2 * k], p: [.8, -1, 0] }, { w: [.12, 1.02 + .15 * k, .24 + .2 * k], p: [.8, -1, 0] }, { lean: .1 * k, nod: .12 }]; },
  ask: t => [{ w: [.1, 1.12 + .012 * Math.sin(t * 2), .4], p: [.8, -1, 0] }, { w: [.1, 1.12 + .012 * Math.sin(t * 2), .4], p: [.8, -1, 0] }, { lean: .12, nod: -.05 }],
  pray: () => [{ w: [.03, 1.24, .24], p: [1, -.5, 0] }, { w: [.03, 1.24, .24], p: [1, -.5, 0] }, { nod: .2, lean: .05 }],
  bless: t => { const k = sm(t, .1, 1); return [{ w: [.24, .97 + .42 * k, .12 + .2 * k], p: [1, -.8, -.2] }, DOWN, { nod: .08 }]; },
  refuse: t => { const k = Math.sin(t * 3.6) * sm(t, 0, .5) * (1 - sm(t, 2.6, 3.4)); return [{ w: [.17 + .07 * k, 1.27, .36], p: [1, -.8, 0] }, DOWN, { turn: -.06, shake: .24 * k }]; },
  point: t => [{ w: [.16, .97 + .47 * sm(t, .1, .8), .08 + .4 * sm(t, .1, .8)], p: [1, -.6, 0] }, DOWN, { turn: .1 }],
  proud: () => [{ w: [.235, 1.04, .09], p: [1, .1, -.5] }, { w: [.235, 1.04, .09], p: [1, .1, -.5] }, { nod: -.1 }],
  staff: () => [{ w: [.3, 1.13, .26], p: [.8, -.8, -.4] }, DOWN, {}],
  hold: () => [{ w: [.28, 1.1, .28], p: [.8, -.9, -.3] }, DOWN, {}],
  raise: t => [{ w: [.3, 1.1 + .62 * sm(t, .1, 1.1), .2 - .05 * sm(t, .1, 1.1)], p: [1, .1, -.2] }, DOWN, { nod: -.18 * sm(t, .3, 1.2) }],
  think: t => [{ w: [.07, 1.46, .2], p: [.7, -1, .1] }, { w: [-.02, 1.13, .2], p: [1, -.6, 0] }, { nod: .12, turn: .06 * Math.sin(t * .6) }],
  grieve: () => [{ w: [.07, 1.6, .17], p: [.9, -.7, .3] }, DOWN, { nod: .42, lean: .1 }],
  shock: () => [{ w: [.2, 1.36, .28], p: [1, -.8, 0] }, { w: [.22, 1.3, .3], p: [1, -.8, 0] }, { lean: -.09, nod: -.08 }],
  cut: t => [{ w: [.05 + .05 * Math.sin(t * 3.2), 1.27 - .05 * Math.sin(t * 1.6), .2], p: [1, -.4, 0] }, { w: [.12, 1.13, .19], p: [1, -.5, 0] }, { nod: .3, lean: .05 }],
  aim: t => [{ w: [.02, 1.45, .12 - .02 * Math.sin(t)], p: [1, .1, -.3] }, { w: [.26, 1.44, .5], p: [1, -.3, 0] }, { turn: .5, look: -.5 }],
  fight: t => [{ w: [.28, 1.3 + .2 * Math.sin(t * 2.4), .3], p: [1, -.3, -.4] }, { w: [.2, 1.18, .32], p: [1, -.6, 0] }, { lean: .12, turn: .25 * Math.sin(t * 2.4) }],
  flute: () => [{ w: [.16, 1.5, .17], p: [1, -.6, 0] }, { w: [-.03, 1.5, .2], p: [1, -.6, .2] }, { nod: .1, turn: -.1, tilt: .12 }],
};
const V = (a, b, c) => new THREE.Vector3(a, b, c), Q = () => new THREE.Quaternion(), Y = V(0, 1, 0), X = V(1, 0, 0), Z = V(0, 0, 1);

export class Actor extends THREE.Group {
  // size: scene units for one metre
  constructor(stage, { model, tint, glow = 0, glowColor = '#ffb040', halo, tall = 1 }, size) {
    super(); const { g, h } = stage.person(model, tint), k = h.scale;
    const live = this.live = { uSize: { value: k }, uFloor: { value: h.floor }, uMouth: { value: 0 }, uSmile: { value: 0 }, uBrow: { value: 0 }, uBlink: { value: 0 }, uGlow: { value: glow }, uFlash: { value: 0 }, uLook: { value: 0 }, uSoft: { value: model === 'woman' ? 1 : 0 }, uHair: { value: new THREE.Color(tint?.[3] || h.mats[3][0]) }, uLip: { value: new THREE.Color(tint?.[0] || h.mats[0][0]).lerp(new THREE.Color(model === 'woman' ? '#a01828' : '#8a3028'), .55) }, uSkin: { value: new THREE.Color(tint?.[0] || h.mats[0][0]) }, uGlowColor: { value: new THREE.Color(glowColor) } };
    this.metres = size * tall; this.head = 1.8 * this.metres; const m = this.mesh = new THREE.SkinnedMesh(g, sculptMaterial('still', 1, live)); m.castShadow = m.receiveShadow = true; m.frustumCulled = false;
    const at = h.rig.map(j => V(j[0], j[1] + h.floor, j[2]).multiplyScalar(k)), parent = [-1, 0, 1, 1, 3, 1, 5, 0, 0], b = this.b = at.map(() => new THREE.Bone()); this.rest = [];
    b.forEach((o, i) => { const p = parent[i]; o.position.copy(at[i]); if (p >= 0) { o.position.sub(at[p]); b[p].add(o); } this.rest[i] = o.position.clone(); }); m.add(b[0]); m.updateMatrixWorld(true); m.bind(new THREE.Skeleton(b)); this.k = k; m.scale.setScalar(this.metres / k); this.add(m); this.j = h.rig;
    this.q = b.map(Q); this.items = [];
    if (halo) { const s = this.halo = new THREE.Group(); s.position.set(0, 1.78 * this.metres, -.2 * this.metres);
      const disc = new THREE.Mesh(new THREE.PlaneGeometry(1, 1), new THREE.ShaderMaterial({ transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, side: THREE.DoubleSide, uniforms: { c: { value: new THREE.Color(glowColor) }, t: { value: 0 }, rays: { value: halo > 1 ? 1 : 0 } }, vertexShader: 'varying vec2 u;void main(){u=uv*2.-1.;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
        fragmentShader: 'varying vec2 u;uniform vec3 c;uniform float t,rays;void main(){float r=length(u),a=atan(u.y,u.x);float ring=smoothstep(.03,.0,abs(r-.36))*1.4+smoothstep(.38,.0,r)*.35;float ry=rays*pow(.5+.5*sin(a*24.+t*.5),3.)*smoothstep(1.,.36,r)*step(.36,r)*(.55+.25*sin(a*7.-t*1.3));float g=exp(-r*r*5.)*.5;gl_FragColor=vec4(c*(ring+ry*1.5+g)*smoothstep(1.,.8,r),1.);}' }));
      disc.scale.setScalar((halo > 1 ? 2.1 : 1.15) * this.metres); s.add(disc); this.add(s); }
  }
  // Puts a thing into a hand: 'r', 'l' or 'both'. grip = height of the hand on the thing in metres
  hold(o, hand = 'r', { grip = .5, turn = [0, 0, 0], shift = [0, 0, 0] } = {}) { const g = new THREE.Group(); o.position.y = -grip * this.metres; g.add(o); this.add(g); this.items.push({ g, hand, turn, shift }); return g; }
  drop() { for (const i of this.items) this.remove(i.g); this.items = []; }

  arm(i, s, { w, p }, turn) {
    const S = this.j[i], a = V(w[0] * s - S[0], w[1] - S[1], w[2] - S[2]), pole = V(p[0] * s, p[1], p[2]).normalize(), d = clamp(a.length(), .12, UP + FORE - .004); a.normalize();
    const c = clamp((UP * UP + d * d - FORE * FORE) / (2 * UP * d), -1, 1), out = pole.addScaledVector(a, -pole.dot(a)).normalize(), u = a.clone().multiplyScalar(c).addScaledVector(out, Math.sqrt(1 - c * c)), f = a.clone().multiplyScalar(d).addScaledVector(u, -UP).normalize();
    const E = this.j[i + 1], r = V(E[0] - S[0], E[1] - S[1], E[2] - S[2]).normalize(), qu = Q().setFromUnitVectors(r, u), qf = Q().setFromUnitVectors(r, f), tw = Q().setFromAxisAngle(f, turn * s);
    return [qu, qu.clone().invert().multiply(tw).multiply(qf)];
  }
  // t = time in the shot, T = running time. act2 is blended in from `at` on.
  act(name, t, T, { talk = 0, mood, walk = 0, look = 0, phase = 0, then, at = 1e9 } = {}) {
    const get = (n, u) => { const [R, L, o] = (ACTS[n] || ACTS.stand)(u, .4 + talk), palm = ['give', 'ask', 'tell'].includes(n) ? 1.2 : n === 'refuse' || n === 'bless' ? -.7 : 0; return { r: this.arm(3, -1, R, palm), l: this.arm(5, 1, L, palm), o }; };
    const a = get(name, t), k = then ? sm(t, at, at + .8) : 0; if (k > 0) { const b = get(then, t - at); for (const s of ['r', 'l']) a[s].forEach((q, i) => q.slerp(b[s][i], k)); const o = {}; for (const n of new Set([...Object.keys(a.o), ...Object.keys(b.o)])) o[n] = (a.o[n] || 0) * (1 - k) + (b.o[n] || 0) * k; a.o = o; }
    const { lean = 0, turn = 0, nod = 0, shake = 0, tilt = 0, look: eye = 0 } = a.o, b = this.b, e = (o, x, y, z) => o.quaternion.setFromEuler(new THREE.Euler(x, y, z)), w = T * 6.4 + phase, br = Math.sin(T * 1.7 + phase), sad = mood === 'udaasi' ? .14 : mood === 'darr' ? .03 : 0;
    b[0].position.copy(this.rest[0]).y += (walk ? Math.abs(Math.sin(w)) * .012 * walk : 0) * this.k; e(b[0], 0, walk * Math.sin(w) * .06, Math.sin(T * .7 + phase) * .012);
    e(b[1], lean + sad * .5 + br * .008 + walk * .05, turn - walk * Math.sin(w) * .12, -Math.sin(T * .7 + phase) * .014);
    e(b[2], nod + sad - lean * .5 + Math.sin(T * 1.1 + phase * 2) * .02 + talk * Math.sin(T * 5.1) * .035, clamp(look + shake + eye - turn * .5, -.9, .9) + Math.sin(T * .5 + phase) * .04, tilt + Math.sin(T * .8 + phase) * .02 + talk * Math.sin(T * 3.1) * .025);
    b[3].quaternion.copy(a.r[0]); b[4].quaternion.copy(a.r[1]); b[5].quaternion.copy(a.l[0]); b[6].quaternion.copy(a.l[1]);
    if (walk) { const s = Math.sin(w) * .32 * walk; for (const [i, d] of [[3, 1], [5, -1]]) if ((i === 3 ? name : 'stand') === 'stand') b[i].quaternion.premultiply(Q().setFromAxisAngle(X, s * d)); }
    e(b[7], walk * Math.sin(w) * .42, 0, 0); e(b[8], -walk * Math.sin(w) * .42, 0, 0);
    const u = this.live, c = (T + phase * 1.7) % 3.7; u.uBlink.value = c < .16 ? Math.sin(c / .16 * Math.PI) : mood === 'udaasi' ? .35 : mood === 'gussa' ? .22 : mood === 'darr' ? -.12 : .06; u.uLook.value = clamp(look * 3 + Math.sin(T * .37 + phase * 3) * .4, -1, 1); u.uMouth.value = talk * clamp(.45 + .55 * Math.sin(T * 13 + phase) * Math.sin(T * 7.3 + 1)) + (name === 'shock' ? .5 : 0);
    u.uSmile.value = mood === 'khushi' ? 1 : mood === 'udaasi' || mood === 'darr' ? -.8 : mood === 'gussa' ? -.6 : .15; u.uBrow.value = mood === 'gussa' || mood === 'jalan' ? -1 : mood === 'udaasi' || mood === 'darr' ? 1 : 0;
    if (this.halo) { this.halo.children[0].material.uniforms.t.value = T; }
    // things follow the hands but stay upright
    if (this.items.length) { this.updateMatrixWorld(true); const inv = this.matrixWorld.clone().invert(), hand = i => V(0, 0, 0).copy(V(...['x', 'y', 'z'].map((_, a) => (this.j[i][a] - this.j[i - 1][a]) * 1.13))).multiplyScalar(this.k).applyMatrix4(b[i].matrixWorld).applyMatrix4(inv);
      for (const { g, hand: h, turn: r, shift } of this.items) { if (h === 'both') g.position.copy(hand(4)).add(hand(6)).multiplyScalar(.5); else g.position.copy(hand(h === 'l' ? 6 : 4)); g.position.addScaledVector(V(...shift), this.metres); g.rotation.set(...r); } }
  }
}
export { soft };
