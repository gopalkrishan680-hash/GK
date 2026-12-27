// Ready-made building blocks that scene code can call directly.
export function makeHelpers({ ctx, W, H, S, THREE, getScene }) {
  const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
  const lerp = (a, b, k) => a + (b - a) * k;
  const ease = {
    linear: k => k, in: k => k * k * k, out: k => 1 - (1 - k) ** 3,
    inOut: k => k < .5 ? 4 * k ** 3 : 1 - (-2 * k + 2) ** 3 / 2,
    back: k => 1 + 2.7 * (k - 1) ** 3 + 1.7 * (k - 1) ** 2,
    bounce: k => {
      const n = 7.5625, d = 2.75;
      if (k < 1 / d) return n * k * k;
      if (k < 2 / d) return n * (k -= 1.5 / d) * k + .75;
      if (k < 2.5 / d) return n * (k -= 2.25 / d) * k + .9375;
      return n * (k -= 2.625 / d) * k + .984375;
    },
  };
  // 0 -> 1 while t goes from start to start+length
  const progress = (t, start, length, e = 'out') => ease[e](clamp((t - start) / length));
  const random = n => { const x = Math.sin(n * 127.1 + 311.7) * 43758.5453; return x - Math.floor(x); };
  const font = (size, weight = 800, family = 'Baloo 2') => `${weight} ${size}px "${family}", sans-serif`;

  function background(top = '#101428', bottom = top) {
    const g = ctx.createLinearGradient(0, 0, 0, H);
    g.addColorStop(0, top); g.addColorStop(1, bottom);
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
  }
  const glow = (color, blur) => { ctx.shadowColor = color; ctx.shadowBlur = blur * S; };
  function circle(x, y, r, color = '#fff') { ctx.beginPath(); ctx.arc(x, y, Math.max(0, r), 0, 7); ctx.fillStyle = color; ctx.fill(); }
  function rect(x, y, w, h, color = '#fff', radius = 0) { ctx.beginPath(); ctx.roundRect(x, y, w, h, radius); ctx.fillStyle = color; ctx.fill(); }
  function line(x1, y1, x2, y2, color = '#fff', width = 4) {
    ctx.beginPath(); ctx.moveTo(x1, y1); ctx.lineTo(x2, y2);
    ctx.strokeStyle = color; ctx.lineWidth = width; ctx.lineCap = 'round'; ctx.stroke();
  }
  function lightGlow(x, y, r, color, alpha = .6) {
    const g = ctx.createRadialGradient(x, y, 0, x, y, r);
    g.addColorStop(0, color); g.addColorStop(1, 'transparent');
    ctx.save(); ctx.globalAlpha *= alpha; ctx.fillStyle = g; ctx.fillRect(x - r, y - r, r * 2, r * 2); ctx.restore();
  }
  // Text centred on (x, y); shrinks by itself if wider than maxWidth
  function text(str, x, y, o = {}) {
    const { color = '#fff', weight = 800, family = 'Baloo 2', align = 'center', outline = 0, outlineColor = '#000', alpha = 1, scale = 1, rotate = 0, maxWidth = W * .92 } = o;
    let size = o.size ?? 64;
    ctx.save();
    ctx.font = font(size, weight, family);
    const w = ctx.measureText(str).width;
    if (w > maxWidth) { size *= maxWidth / w; ctx.font = font(size, weight, family); }
    ctx.globalAlpha *= clamp(alpha); ctx.translate(x, y); ctx.rotate(rotate); ctx.scale(scale, scale);
    ctx.textAlign = align; ctx.textBaseline = 'middle'; ctx.lineJoin = 'round';
    if (outline) { ctx.strokeStyle = outlineColor; ctx.lineWidth = outline * 2; ctx.strokeText(str, 0, 0); }
    ctx.fillStyle = color; ctx.fillText(str, 0, 0);
    ctx.restore();
  }

  const TAGS = { PAPA: '#e8792b', ROHAN: '#3d7bf0', MAA: '#d9a441', 'MR. KHANNA': '#d23b34', DADU: '#8a5a3c', AMAN: '#3f9d6b' };
  // lines: [start, end, 'Text with *highlight*', 'SPEAKER', shout?]
  function captions(t, lines, o = {}) {
    const row = lines.find(l => t >= l[0] && t < l[1]);
    if (!row) return;
    const [start, , str, who, shout, tag] = row;
    const size = (o.size ?? (W < H ? 46 : 54)) * (shout ? 1.14 : 1), y = o.y ?? H * (W < H ? .8 : .84);
    ctx.save();
    ctx.font = font(size); ctx.textBaseline = 'middle'; ctx.textAlign = 'left'; ctx.lineJoin = 'round';
    const space = size * .26, rows = [[]]; let hot = false, width = 0;
    for (const raw of String(str).split(/\s+/).filter(Boolean)) {
      if (raw.startsWith('*')) hot = true;
      const word = raw.replace(/\*/g, ''), w = ctx.measureText(word).width;
      if (width + w > W * .88 && rows.at(-1).length) { rows.push([]); width = 0; }
      rows.at(-1).push({ word, w, hot }); width += w + space;
      if (/.\*[^\p{L}\p{M}\p{N}*]*$/u.test(raw)) hot = false;
    }
    const k = progress(t, start, .22, 'back'), sway = shout ? Math.sin(t * 38) * .012 : 0;
    ctx.translate(W / 2, y); ctx.rotate(sway); ctx.scale(lerp(.7, 1, k), lerp(.7, 1, k)); ctx.globalAlpha = clamp((t - start) / .1);
    if (shout) lightGlow(0, 0, W * .4, 'rgba(230,40,30,1)', .45);
    const lh = size * 1.18, top = -(rows.length - 1) * lh / 2;
    rows.forEach((r, i) => {
      let x = -(r.reduce((a, b) => a + b.w, 0) + space * (r.length - 1)) / 2;
      for (const p of r) {
        ctx.strokeStyle = '#000'; ctx.lineWidth = size * .22; ctx.strokeText(p.word, x, top + i * lh);
        ctx.fillStyle = p.hot ? (shout ? '#ff4a3d' : '#ffd91a') : '#fff'; ctx.fillText(p.word, x, top + i * lh);
        x += p.w + space;
      }
    });
    if (who) {
      ctx.font = font(size * .46); const w = ctx.measureText(who).width + size * .6, ty = top - size * 1.12;
      rect(-w / 2, ty - size * .33, w, size * .66, tag || TAGS[who.toUpperCase()] || '#555b6e', size * .16);
      ctx.fillStyle = '#fff'; ctx.textAlign = 'center'; ctx.fillText(who, 0, ty + size * .03);
    }
    ctx.restore();
  }

  // The channel's cast, as described in CHARACTERS.md
  const CAST = {
    rohan: { glow: 'rgb(205,195,180)' },
    maa: { glow: 'rgb(245,205,140)', bun: 1, pallu: 1 },
    papa: { glow: 'rgb(210,200,185)', size: 1.08, glasses: 1, flat: 1 },
    aman: { glow: 'rgb(222,205,170)', spikes: 1 },
    dadu: { glow: 'rgb(240,80,50)', size: 1.05, tufts: 1, stick: 1, bend: .1 },
    rakesh: { glow: 'rgb(240,190,90)', size: 1.12, belly: 1, chain: 1, shades: 1 },
    khanna: { glow: 'rgb(220,140,100)', size: 1.2, tie: 1, angry: 1 },
    boss: { glow: 'rgb(210,200,185)', size: 1.06, glasses: 1, flat: 1, tie: 1 },
    extra: { glow: 'rgb(150,150,165)' },          // people without a name
  };
  const MOOD = { gussa: 'rgb(245,60,45)', jalan: 'rgb(245,60,45)', darr: 'rgb(120,140,255)', khushi: 'rgb(250,205,130)', udaasi: 'rgb(150,170,215)' };
  // (x, y) = feet. o: { t, scale, mood, walk, talk, face: 1 | -1, glow }
  function character(name, x, y, o = {}) {
    const c = CAST[String(name).toLowerCase()];
    if (!c) throw new Error(`Character "${name}" does not exist. Use one of: ${Object.keys(CAST).join(', ')}`);
    const { t = 0, mood, walk = false, talk = false, face = 1 } = o;
    const rim = o.glow || MOOD[mood] || c.glow, sc = (o.scale ?? 1) * (c.size || 1), ink = '#08080b';
    const phase = t * 7, sw = walk ? Math.sin(phase) : 0, breathe = Math.sin(t * 2.2) * 2;
    ctx.save();
    ctx.translate(x, y); ctx.scale(sc * face, sc); ctx.lineCap = ctx.lineJoin = 'round';
    lightGlow(0, -170, 230, rim, .3);
    ctx.translate(0, walk ? -Math.abs(Math.cos(phase)) * 7 : 0);
    const hipY = -112, shY = -205 + breathe, headY = -262 + breathe;
    const limb = (pts, w) => { ctx.lineWidth = w; ctx.beginPath(); pts.forEach((p, i) => i ? ctx.lineTo(...p) : ctx.moveTo(...p)); ctx.stroke(); };
    const wave = talk ? Math.sin(t * 5) * 16 : 0;
    const shapes = grow => {
      limb([[-15, hipY], [-17 + sw * 14, -58], [-18 + sw * 36, -8 - Math.max(0, -Math.cos(phase)) * (walk ? 14 : 0)]], 28 + grow);
      limb([[15, hipY], [17 - sw * 14, -58], [18 - sw * 36, -8 - Math.max(0, Math.cos(phase)) * (walk ? 14 : 0)]], 28 + grow);
      ctx.save(); ctx.translate(0, hipY); ctx.rotate((c.bend || 0) + (walk ? .05 : 0)); ctx.translate(0, -hipY);
      limb([[-36, shY + 14], [-54 - sw * 12, -155], [-50 - sw * 32, -112]], 20 + grow);
      limb([[36, shY + 14], [56 + sw * 12, -158], talk ? [78, -190 + wave] : [50 + sw * 32, -112]], 20 + grow);
      ctx.lineWidth = 30 + grow; ctx.beginPath(); ctx.moveTo(-28, shY + 8); ctx.lineTo(28, shY + 8); ctx.lineTo(20, hipY); ctx.lineTo(-20, hipY); ctx.closePath(); ctx.stroke(); ctx.fill();
      const g = grow / 2, blob = (bx, by, r) => { ctx.beginPath(); ctx.arc(bx, by, r + g, 0, 7); ctx.fill(); };
      if (c.belly) blob(8, -140, 44);
      if (c.pallu) { ctx.lineWidth = 12 + grow; ctx.beginPath(); ctx.moveTo(34, shY); ctx.quadraticCurveTo(-10, -170, -44, -84 + Math.sin(t * 2) * 5); ctx.stroke(); }
      blob(0, headY, 46);
      if (c.bun) blob(-46, headY - 14, 20);
      if (c.tufts) for (const s of [-1, 1]) { blob(s * 46, headY - 2, 13); blob(s * 42, headY + 13, 10); }
      if (c.flat) { ctx.lineWidth = 14 + grow; ctx.beginPath(); ctx.moveTo(-33, headY - 36); ctx.lineTo(33, headY - 36); ctx.stroke(); }
      if (c.spikes) for (let i = -2; i <= 2; i++) {
        const a = i * .36; ctx.lineWidth = grow || 1; ctx.beginPath();
        ctx.moveTo(Math.sin(a - .2) * 42, headY - Math.cos(a - .2) * 42); ctx.lineTo(Math.sin(a) * 74, headY - Math.cos(a) * 74);
        ctx.lineTo(Math.sin(a + .2) * 42, headY - Math.cos(a + .2) * 42); ctx.closePath(); ctx.fill(); if (grow) ctx.stroke();
      }
      ctx.restore();
    };
    if (c.stick) line(74 + sw * 20, -118, 82, 0, rim, 7);
    ctx.save(); glow(rim, 16); ctx.fillStyle = ctx.strokeStyle = rim; shapes(7); ctx.restore();
    ctx.fillStyle = ctx.strokeStyle = ink; shapes(0);
    // face and accessories
    ctx.translate(0, hipY); ctx.rotate((c.bend || 0) + (walk ? .05 : 0)); ctx.translate(0, -hipY);
    const blink = (t + String(name).length) % 3.4 < .13 ? .12 : 1, cross = c.angry || mood === 'gussa' || mood === 'jalan';
    for (const s of [-1, 1]) {
      const ex = 8 + s * 15;
      if (c.shades) { ctx.lineWidth = 2; ctx.fillStyle = '#1b1b22'; ctx.strokeStyle = rim; ctx.beginPath(); ctx.ellipse(ex, headY - 32, 13, 9, 0, 0, 7); ctx.fill(); ctx.stroke(); }
      ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.ellipse(ex, headY - 2, 7, (mood === 'darr' ? 13 : 10) * blink, 0, 0, 7); ctx.fill();
      const inner = cross ? 7 : mood === 'darr' || mood === 'udaasi' ? -6 : 0;
      line(ex - 9, headY - 19 + (s > 0 ? inner : 0), ex + 9, headY - 19 + (s < 0 ? inner : 0), '#fff', 3.5);
      if (c.glasses) { ctx.strokeStyle = rim; ctx.lineWidth = 3; ctx.beginPath(); ctx.arc(ex, headY - 2, 14, 0, 7); ctx.stroke(); }
    }
    ctx.strokeStyle = ctx.fillStyle = '#fff'; ctx.lineWidth = 3.5; ctx.beginPath();
    if (talk) { ctx.ellipse(8, headY + 22, 8, 2 + Math.abs(Math.sin(t * 11)) * 7, 0, 0, 7); ctx.fill(); }
    else if (cross || mood === 'darr' || mood === 'udaasi') { ctx.arc(8, headY + 30, 10, Math.PI * 1.2, Math.PI * 1.8); ctx.stroke(); }
    else if (o.plain) { ctx.moveTo(1, headY + 23); ctx.lineTo(15, headY + 23); ctx.stroke(); }
    else { ctx.arc(8, headY + 14, 10, Math.PI * .2, Math.PI * .8); ctx.stroke(); }
    if (c.chain) { ctx.strokeStyle = '#ffc83d'; ctx.lineWidth = 5; ctx.beginPath(); ctx.arc(2, shY - 2, 24, .3, 2.85); ctx.stroke(); }
    if (c.tie) { ctx.fillStyle = '#d7332c'; ctx.beginPath(); ctx.moveTo(-6, shY); ctx.lineTo(8, shY); ctx.lineTo(12, -142); ctx.lineTo(1, -128); ctx.lineTo(-10, -142); ctx.fill(); }
    ctx.restore();
  }

  // ---- 3D ----
  const mat = (color, o = {}) => new THREE.MeshStandardMaterial({ color, roughness: o.rough ?? .5, metalness: o.metal ?? 0, emissive: o.shine ? color : 0, emissiveIntensity: o.shine || 0 });
  function put(geo, o) {
    const m = new THREE.Mesh(geo, mat(o.color ?? '#ffffff', o));
    m.position.set(...(o.at || [0, 0, 0])); m.castShadow = o.shadow ?? !o.shine; m.receiveShadow = true;
    (o.in || getScene()).add(m); return m;
  }
  const cube = (o = {}) => { const s = o.size ?? 1; return put(new THREE.BoxGeometry(...(Array.isArray(s) ? s : [s, s, s])), o); };
  const ball = (o = {}) => put(new THREE.SphereGeometry(o.radius ?? 1, 48, 32), o);
  const rod = (o = {}) => put(new THREE.CylinderGeometry(o.top ?? o.radius ?? .5, o.radius ?? .5, o.height ?? 2, 40), o);
  const ring = (o = {}) => put(new THREE.TorusGeometry(o.radius ?? 1, o.thick ?? .1, 20, 90), o);
  const group = (at = [0, 0, 0], parent) => { const g = new THREE.Group(); g.position.set(...at); (parent || getScene()).add(g); return g; };
  const ground = (color = '#3a4152', size = 200) => { const m = put(new THREE.PlaneGeometry(size, size), { color, rough: .95, shadow: false }); m.rotation.x = -Math.PI / 2; return m; };
  function lights({ sun = '#fff2dd', sky = '#8fb4ff', power = 1, from = [8, 14, 9], area = 16 } = {}) {
    const s = new THREE.DirectionalLight(sun, 3 * power); s.position.set(...from); s.castShadow = true;
    s.shadow.mapSize.set(2048, 2048); s.shadow.bias = -.0005; s.shadow.normalBias = .03;
    Object.assign(s.shadow.camera, { left: -area, right: area, top: area, bottom: -area, far: 80 });
    getScene().add(s, s.target, new THREE.HemisphereLight(sky, '#40382f', 1.3 * power)); return s;
  }
  const sky = (color, fogNear, fogFar) => { getScene().background = new THREE.Color(color); if (fogFar) getScene().fog = new THREE.Fog(color, fogNear, fogFar); };
  // A flat board with text on it, always sharp
  function label3D(str, o = {}) {
    const c = new OffscreenCanvas(1024, 256), g = c.getContext('2d');
    g.font = font(170); const w = g.measureText(str).width; if (w > 980) g.font = font(170 * 980 / w);
    g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillStyle = o.color || '#fff'; g.fillText(str, 512, 138);
    const tex = new THREE.CanvasTexture(c); tex.colorSpace = THREE.SRGBColorSpace; tex.anisotropy = 4;
    const m = new THREE.Mesh(new THREE.PlaneGeometry(o.width ?? 4, (o.width ?? 4) / 4), new THREE.MeshBasicMaterial({ map: tex, transparent: true, side: THREE.DoubleSide, toneMapped: false }));
    m.position.set(...(o.at || [0, 0, 0])); (o.in || getScene()).add(m); return m;
  }

  return { clamp, lerp, ease, progress, random, background, glow, circle, rect, line, lightGlow, text, captions, character, cube, ball, rod, ring, group, ground, lights, sky, label3D };
}
