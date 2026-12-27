// Sculpts the built-in 3D models from smooth-blended shapes (signed distance fields) and stores them as compact meshes.
// node sculpt/bake.js [name...]  ->  static/models/<name>.bin   Only needed when models.js changes.
const fs = require('fs'), path = require('path');
const { Worker, isMainThread, workerData } = require('worker_threads');
const models = require('./models.js');

// One grid of surface nets. Heads are done on a second, finer grid so that faces stay crisp.
function net(prims, tris, hh) {
  // bounds from primitive boxes
  const lo = [1e9, 1e9, 1e9], hi = [-1e9, -1e9, -1e9];
  for (const p of prims) if (!p.cut) for (let a = 0; a < 3; a++) { lo[a] = Math.min(lo[a], p.lo[a]); hi[a] = Math.max(hi[a], p.hi[a]); }
  let area = 0; { const s = [0, 1, 2].map(a => hi[a] - lo[a]); area = s[0] * s[1] + s[1] * s[2] + s[0] * s[2]; }
  let h = hh || Math.sqrt(area / tris) * 1.5;
  for (let a = 0; a < 3; a++) { lo[a] -= 3 * h; hi[a] += 3 * h; }
  const n = [0, 1, 2].map(a => Math.ceil((hi[a] - lo[a]) / h) + 1);
  const field = new Float32Array(n[0] * n[1] * n[2]).fill(1e3);
  const id = (i, j, k) => i + n[0] * (j + n[1] * k);

  function dist(list, x, y, z) {
    let d = 1e3;
    for (const p of list) {
      if (p.cut) continue;
      const e = p.f(x, y, z), k = p.k;
      if (k > 0 && Math.abs(d - e) < k) { const q = (k - Math.abs(d - e)) / k; d = Math.min(d, e) - q * q * k / 4; } else d = Math.min(d, e);
    }
    for (const p of list) if (p.cut) d = Math.max(d, -p.f(x, y, z));
    return d;
  }
  // blocks: only shapes whose box is near a block are evaluated there
  const B = 8, lists = new Map();
  for (let kz = 0; kz < n[2]; kz += B) for (let ky = 0; ky < n[1]; ky += B) for (let kx = 0; kx < n[0]; kx += B) {
    const o = [kx, ky, kz], bl = o.map((v, a) => lo[a] + v * h), bh = bl.map(v => v + B * h);
    const near = prims.filter(p => [0, 1, 2].every(a => p.lo[a] - p.k - 2 * h <= bh[a] && p.hi[a] + p.k + 2 * h >= bl[a]));
    if (!near.some(p => !p.cut)) continue;
    lists.set(o.map(v => v / B).join(), near);
    for (let k = kz; k < Math.min(kz + B, n[2]); k++) for (let j = ky; j < Math.min(ky + B, n[1]); j++) for (let i = kx; i < Math.min(kx + B, n[0]); i++)
      field[id(i, j, k)] = dist(near, lo[0] + i * h, lo[1] + j * h, lo[2] + k * h);
  }
  // surface nets
  const vid = new Int32Array(field.length).fill(-1), pos = [], idx = [];
  const C = [[0,0,0],[1,0,0],[0,1,0],[1,1,0],[0,0,1],[1,0,1],[0,1,1],[1,1,1]], E = [[0,1],[2,3],[4,5],[6,7],[0,2],[1,3],[4,6],[5,7],[0,4],[1,5],[2,6],[3,7]];
  for (let k = 0; k < n[2] - 1; k++) for (let j = 0; j < n[1] - 1; j++) for (let i = 0; i < n[0] - 1; i++) {
    const v = C.map(c => field[id(i + c[0], j + c[1], k + c[2])]);
    let neg = 0; for (const x of v) if (x < 0) neg++;
    if (!neg || neg === 8) continue;
    let sx = 0, sy = 0, sz = 0, c = 0;
    for (const [a, b] of E) if ((v[a] < 0) !== (v[b] < 0)) {
      const t = v[a] / (v[a] - v[b]); c++;
      sx += C[a][0] + (C[b][0] - C[a][0]) * t; sy += C[a][1] + (C[b][1] - C[a][1]) * t; sz += C[a][2] + (C[b][2] - C[a][2]) * t;
    }
    vid[id(i, j, k)] = pos.length / 3;
    pos.push(lo[0] + (i + sx / c) * h, lo[1] + (j + sy / c) * h, lo[2] + (k + sz / c) * h);
  }
  const quad = (a, b, c, d, flip) => flip ? idx.push(a, c, b, a, d, c) : idx.push(a, b, c, a, c, d);
  for (let k = 1; k < n[2] - 1; k++) for (let j = 1; j < n[1] - 1; j++) for (let i = 1; i < n[0] - 1; i++) {
    const s = field[id(i, j, k)] < 0;
    if (s !== field[id(i + 1, j, k)] < 0) quad(vid[id(i, j - 1, k - 1)], vid[id(i, j, k - 1)], vid[id(i, j, k)], vid[id(i, j - 1, k)], !s);
    if (s !== field[id(i, j + 1, k)] < 0) quad(vid[id(i - 1, j, k - 1)], vid[id(i - 1, j, k)], vid[id(i, j, k)], vid[id(i, j, k - 1)], !s);
    if (s !== field[id(i, j, k + 1)] < 0) quad(vid[id(i - 1, j - 1, k)], vid[id(i, j - 1, k)], vid[id(i, j, k)], vid[id(i - 1, j, k)], !s);
  }
  // normals, material and crevice shading per vertex
  const nv = pos.length / 3, nor = new Int8Array(nv * 3), mat = new Uint8Array(nv), ao = new Uint8Array(nv), rig = prims.some(p => p.bone !== undefined), bone = new Uint8Array(rig ? nv * 4 : 0), hold = new Uint8Array(rig ? nv * 4 : 0);
  const near = (x, y, z) => lists.get([x - lo[0], y - lo[1], z - lo[2]].map(v => Math.floor(v / h / B)).join()) || prims;
  for (let v = 0; v < nv; v++) {
    const x = pos[v * 3], y = pos[v * 3 + 1], z = pos[v * 3 + 2], L = near(x, y, z), e = h * .6;
    let g = [dist(L, x + e, y, z) - dist(L, x - e, y, z), dist(L, x, y + e, z) - dist(L, x, y - e, z), dist(L, x, y, z + e) - dist(L, x, y, z - e)];
    const l = Math.hypot(...g) || 1; g = g.map(q => q / l);
    for (let a = 0; a < 3; a++) nor[v * 3 + a] = Math.round(g[a] * 127);
    let best = 1e9, top; for (const p of L) if (!p.cut) { const d = p.f(x, y, z) - (p.pri || 0); if (d < best) { best = d; mat[v] = p.mat; top = p; } }
    if (rig) {
      // every bone pulls by how near its shapes are; cloth below the waist follows the legs
      let q; if (top.cloth) { const s = Math.min(1, Math.max(0, (.98 - y) / .8)), k = top.cloth * s, u = Math.min(1, Math.max(0, x / .2 + .5)), e = u * u * (3 - 2 * u); q = [[0, 1 - k], [7, k * (1 - e)], [8, k * e]]; }
      else { const near = {}; for (const p of prims) if (!p.cut && !p.cloth) { const d = p.f(x, y, z); if (!(near[p.bone] <= d)) near[p.bone] = d; } const m = Math.min(...Object.values(near)); q = Object.entries(near).map(([b, d]) => [+b, Math.max(0, 1 - (d - m) / .075) ** 2]).sort((a, b) => b[1] - a[1]).slice(0, 4); }
      const W = q.reduce((a, b) => a + b[1], 0); q.forEach(([b, w], i) => { bone[v * 4 + i] = b; hold[v * 4 + i] = Math.round(w / W * 255); });
    }
    let occ = 0; for (const s of [3, 7, 14]) { const r = s * h; const P = near(x + g[0] * r, y + g[1] * r, z + g[2] * r); occ += Math.max(0, 1 - Math.max(0, dist(P, x + g[0] * r, y + g[1] * r, z + g[2] * r)) / r) / 3; }
    ao[v] = Math.round(255 * (1 - .8 * occ));
  }
  return { pos, idx, nor, mat, ao, bone, hold, nv };
}

function mesh(m) {
  const { mats } = m, parts = [net(m.prims, m.tris || 60000, m.h)]; if (m.fine) parts.push(net(m.fine, 0, m.fh || .0048));
  const nv = parts.reduce((a, p) => a + p.nv, 0), pos = parts.flatMap(p => p.pos), idx = []; let off = 0;
  for (const p of parts) { for (const i of p.idx) idx.push(i + off); off += p.nv; }
  const cat = (T, k) => { const a = new T(parts.reduce((n, p) => n + p[k].length, 0)); let o = 0; for (const p of parts) { a.set(p[k], o); o += p[k].length; } return a; }, nor = cat(Int8Array, 'nor'), mat = cat(Uint8Array, 'mat'), ao = cat(Uint8Array, 'ao'), bone = cat(Uint8Array, 'bone'), hold = cat(Uint8Array, 'hold');
  // unit size: the measured axis becomes 1, feet at y = 0, centred
  const bl = [1e9, 1e9, 1e9], bh = [-1e9, -1e9, -1e9];
  for (let i = 0; i < pos.length; i++) { bl[i % 3] = Math.min(bl[i % 3], pos[i]); bh[i % 3] = Math.max(bh[i % 3], pos[i]); }
  const axis = m.axis === 'length' ? 0 : 1, scale = 1 / (bh[axis] - bl[axis]);
  const shift = [-(bl[0] + bh[0]) / 2, -bl[1], -(bl[2] + bh[2]) / 2];
  if (axis === 1) { shift[0] = 0; shift[2] = 0; }
  const big = Math.max(...[0, 1, 2].map(a => Math.max(Math.abs(bl[a] + shift[a]), Math.abs(bh[a] + shift[a])))) * scale;
  const q = Int16Array.from(pos, (v, i) => Math.round((v + shift[i % 3]) * scale / big * 32767));
  const ix = nv > 65535 ? Uint32Array.from(idx) : Uint16Array.from(idx);
  const head = Buffer.from(JSON.stringify({ nv, ni: ix.length, wide: nv > 65535, big, axis: m.axis || 'height', mats, min: bl.map((v, a) => (v + shift[a]) * scale), max: bh.map((v, a) => (v + shift[a]) * scale), move: m.move || 'breathe', scale, floor: shift[1], ...(m.rig ? { rig: m.rig } : {}) }));
  const pad = b => Buffer.concat([b, Buffer.alloc((4 - b.length % 4) % 4, 32)]);
  const h2 = pad(head), len = Buffer.alloc(4); len.writeUInt32LE(h2.length);
  const raw = a => pad(Buffer.from(a.buffer, a.byteOffset, a.byteLength));
  return { data: Buffer.concat([len, h2, raw(q), raw(ix), raw(nor), raw(mat), raw(ao), ...(m.rig ? [raw(bone), raw(hold)] : [])]), nv, nt: ix.length / 3 };
}

if (isMainThread) {
  const names = process.argv.length > 2 ? process.argv.slice(2) : Object.keys(models), out = path.join(__dirname, '../static/models');
  fs.mkdirSync(out, { recursive: true });
  let i = 0; const next = () => { const name = names[i++]; if (name) new Worker(__filename, { workerData: { name, out } }).on('exit', next).on('error', e => { console.error(name, e); process.exitCode = 1; }); };
  for (let k = 0; k < 3; k++) next();
} else {
  const { name, out } = workerData, t = Date.now(), r = mesh(models[name]());
  fs.writeFileSync(path.join(out, name + '.bin'), r.data);
  console.log(name, r.nv, 'vertices', r.nt, 'triangles', (r.data.length / 1024 | 0) + ' KB', Date.now() - t + ' ms');
}
