/* Rekha Studio — character builder. A doodle person is made from a skeleton (2-bone IK for arms and legs),
   then turned into outline paths + fill colours, so it draws stroke by stroke like every other picture.
   Box: about 100 wide × 200 tall, feet at y≈196. */
'use strict';
const PEOPLE = (() => {
  const SKIN = ['#f6d7bd', '#eec09a', '#d9a274', '#b97f52', '#8d5a36', '#5e3b22'];
  const HAIRS = ['short', 'spiky', 'side', 'bald', 'curly', 'cap', 'long', 'bob', 'ponytail', 'bun', 'braid', 'dupatta', 'turban', 'hardhat'];
  const FACES = ['smile', 'big-smile', 'neutral', 'sad', 'surprised', 'angry', 'thinking', 'wink', 'laugh', 'worried'];
  const TOPS = ['tshirt', 'shirt-tie', 'kurta', 'suit', 'coat', 'hoodie', 'dress', 'saree', 'vest'];
  const BOTTOMS = ['pants', 'shorts', 'skirt', 'dhoti'];
  const POSES = {
    stand: { n: 'Standing', h: [[34, 108, 1], [66, 108, -1]] },
    wave: { n: 'Waving', h: [[34, 108, 1], [86, 22, 1]] },
    point: { n: 'Pointing right', h: [[34, 108, 1], [104, 60, 1]], g: [0, 'point'] },
    'point-left': { n: 'Pointing left', h: [[-4, 60, -1], [66, 108, -1]], g: ['point', 0] },
    'point-up': { n: 'Pointing up', h: [[34, 108, 1], [76, 4, 1]], g: [0, 'point'] },
    present: { n: 'Presenting', h: [[34, 108, 1], [100, 82, 1]] },
    think: { n: 'Thinking', h: [[40, 92, -1], [56, 52, -1]] },
    celebrate: { n: 'Celebrating', h: [[14, 6, -1], [86, 6, 1]] },
    shrug: { n: 'Shrugging', h: [[12, 74, -1], [88, 74, 1]] },
    hips: { n: 'Hands on hips', h: [[40, 110, -1], [60, 110, 1]], elbowOut: true },
    'thumbs-up': { n: 'Thumbs up', h: [[34, 108, 1], [80, 62, -1]], g: [0, 'thumb'] },
    phone: { n: 'On the phone', h: [[34, 108, 1], [64, 34, -1]], prop: 'phone' },
    laptop: { n: 'With laptop', h: [[40, 100, 1], [60, 100, -1]], prop: 'laptop' },
    confused: { n: 'Confused', h: [[34, 108, 1], [68, 12, 1]] },
    sad: { n: 'Sad', h: [[38, 112, 1], [62, 112, -1]], slump: true },
    facepalm: { n: 'Facepalm', h: [[34, 108, 1], [52, 26, -1]] },
    cross: { n: 'Arms crossed', h: [[62, 82, -1], [38, 80, 1]] },
    sign: { n: 'Holding a sign', h: [[22, 30, -1], [78, 30, 1]], prop: 'sign' },
    run: { n: 'Running', h: [[22, 74, 1], [78, 100, -1]], legs: [[20, 182, -1], [76, 168, 1]] },
    walk: { n: 'Walking', h: [[30, 104, 1], [70, 108, -1]], legs: [[36, 196, 1], [66, 194, -1]] },
    jump: { n: 'Jumping', h: [[10, 20, -1], [90, 20, 1]], legs: [[28, 172, -1], [72, 172, 1]], lift: 14 },
    sit: { n: 'Sitting', h: [[36, 112, 1], [64, 112, -1]], legs: [[36, 168, 1], [64, 168, -1]], prop: 'chair', sit: true },
  };
  const PRESETS = [
    ['Office man', { g: 'm', hair: 'side', top: 'shirt-tie', bottom: 'pants', topC: '#4a90d9', botC: '#2f3b4c', hairC: '#2b2118' }],
    ['Office woman', { g: 'f', hair: 'bob', top: 'suit', bottom: 'skirt', topC: '#9b6bd6', botC: '#3b3550', hairC: '#3a2618' }],
    ['Student boy', { g: 'm', hair: 'spiky', top: 'tshirt', bottom: 'pants', topC: '#f5a03a', botC: '#3d5a80', hairC: '#1d1a17' }],
    ['Student girl', { g: 'f', hair: 'ponytail', top: 'tshirt', bottom: 'pants', topC: '#e8504a', botC: '#3d5a80', hairC: '#24170f' }],
    ['Teacher', { g: 'f', hair: 'bun', top: 'saree', bottom: 'skirt', topC: '#2bb3a3', botC: '#2bb3a3', hairC: '#1d1a17', glasses: 1 }],
    ['Professor', { g: 'm', hair: 'bald', top: 'suit', bottom: 'pants', topC: '#6b5b4b', botC: '#4a3f35', hairC: '#9a9a9a', glasses: 1, beard: 'beard' }],
    ['Doctor', { g: 'm', hair: 'short', top: 'coat', bottom: 'pants', topC: '#ffffff', botC: '#4a6fa5', hairC: '#2b2118', glasses: 1 }],
    ['Lady doctor', { g: 'f', hair: 'long', top: 'coat', bottom: 'pants', topC: '#ffffff', botC: '#4a6fa5', hairC: '#24170f' }],
    ['Farmer', { g: 'm', hair: 'turban', top: 'kurta', bottom: 'dhoti', topC: '#f7f3e8', botC: '#f7f3e8', hairC: '#f5a03a', skin: 3, beard: 'moustache' }],
    ['Village woman', { g: 'f', hair: 'dupatta', top: 'kurta', bottom: 'skirt', topC: '#e8504a', botC: '#f5a03a', hairC: '#f7d046', skin: 3 }],
    ['Grandpa', { g: 'm', hair: 'bald', top: 'kurta', bottom: 'pants', topC: '#f7f3e8', botC: '#bdb6a6', hairC: '#dddddd', glasses: 1, beard: 'moustache', skin: 2 }],
    ['Grandma', { g: 'f', hair: 'bun', top: 'saree', bottom: 'skirt', topC: '#c0d6e8', botC: '#c0d6e8', hairC: '#dddddd', glasses: 1, skin: 2 }],
    ['Worker', { g: 'm', hair: 'hardhat', top: 'vest', bottom: 'pants', topC: '#f5a03a', botC: '#3d5a80', hairC: '#f7d046', skin: 3 }],
    ['Chef', { g: 'm', hair: 'cap', top: 'coat', bottom: 'pants', topC: '#ffffff', botC: '#2f3b4c', hairC: '#ffffff' }],
    ['Young man', { g: 'm', hair: 'curly', top: 'hoodie', bottom: 'pants', topC: '#5cb85c', botC: '#30343f', hairC: '#1d1a17', skin: 2 }],
    ['Young woman', { g: 'f', hair: 'long', top: 'dress', bottom: 'skirt', topC: '#f49ac1', botC: '#f49ac1', hairC: '#3a2618' }],
    ['Boss', { g: 'm', hair: 'side', top: 'suit', bottom: 'pants', topC: '#2f3b4c', botC: '#2f3b4c', hairC: '#3a3a3a', beard: 'beard', skin: 1 }],
    ['Sports kid', { g: 'm', hair: 'cap', top: 'tshirt', bottom: 'shorts', topC: '#e8504a', botC: '#2f4b7c', hairC: '#4a90d9', kid: 1 }],
    ['School girl', { g: 'f', hair: 'braid', top: 'dress', bottom: 'skirt', topC: '#4a90d9', botC: '#4a90d9', hairC: '#1d1a17', kid: 1 }],
    ['Shopkeeper', { g: 'm', hair: 'short', top: 'kurta', bottom: 'pants', topC: '#f7d046', botC: '#6b5b4b', hairC: '#1d1a17', beard: 'moustache', skin: 2 }],
    ['Police', { g: 'm', hair: 'cap', top: 'shirt-tie', bottom: 'pants', topC: '#c9a66b', botC: '#8a6d3b', hairC: '#8a6d3b', beard: 'moustache', skin: 2 }],
    ['Engineer', { g: 'f', hair: 'hardhat', top: 'vest', bottom: 'pants', topC: '#f5a03a', botC: '#30343f', hairC: '#f7d046' }],
    ['Customer', { g: 'f', hair: 'bob', top: 'tshirt', bottom: 'pants', topC: '#2bb3a3', botC: '#30343f', hairC: '#7a4b2a', skin: 1 }],
    ['Coder', { g: 'm', hair: 'spiky', top: 'hoodie', bottom: 'pants', topC: '#30343f', botC: '#4a4f5a', hairC: '#1d1a17', glasses: 1 }],
  ];
  const f1 = n => +n.toFixed(1);
  // 2-bone IK: from root to target with two lengths; bend = +1/-1 picks the elbow side
  function ik(root, tgt, l1, l2, bend) {
    let dx = tgt[0] - root[0], dy = tgt[1] - root[1], d = Math.hypot(dx, dy) || 1e-3;
    const max = l1 + l2 - 0.5; if (d > max) { dx *= max / d; dy *= max / d; d = max; }
    const a = Math.acos(clamp((l1 * l1 + d * d - l2 * l2) / (2 * l1 * d), -1, 1)), base = Math.atan2(dy, dx), ang = base + a * bend;
    const elbow = [root[0] + Math.cos(ang) * l1, root[1] + Math.sin(ang) * l1];
    return [root, elbow, [root[0] + dx, root[1] + dy]];
  }
  // outline of a thick polyline with round caps → closed path string
  function limb(pts, w) {
    const r = w / 2, n = pts.length, L = [], Rr = [];
    for (let i = 0; i < n; i++) {
      const p = pts[i], a = pts[Math.max(0, i - 1)], b = pts[Math.min(n - 1, i + 1)];
      let tx = b[0] - a[0], ty = b[1] - a[1]; const tl = Math.hypot(tx, ty) || 1; tx /= tl; ty /= tl;
      let nx = -ty, ny = tx, k = 1;
      if (i > 0 && i < n - 1) { // miter
        const t1x = p[0] - a[0], t1y = p[1] - a[1], l1 = Math.hypot(t1x, t1y) || 1, n1x = -t1y / l1, n1y = t1x / l1; const dot = nx * n1x + ny * n1y; k = 1 / Math.max(0.55, dot);
      }
      L.push([p[0] + nx * r * k, p[1] + ny * r * k]); Rr.push([p[0] - nx * r * k, p[1] - ny * r * k]);
    }
    let d = `M${f1(L[0][0])} ${f1(L[0][1])}`;
    for (let i = 1; i < n; i++) d += `L${f1(L[i][0])} ${f1(L[i][1])}`;
    d += `A${f1(r)} ${f1(r)} 0 0 1 ${f1(Rr[n - 1][0])} ${f1(Rr[n - 1][1])}`;
    for (let i = n - 2; i >= 0; i--) d += `L${f1(Rr[i][0])} ${f1(Rr[i][1])}`;
    d += `A${f1(r)} ${f1(r)} 0 0 1 ${f1(L[0][0])} ${f1(L[0][1])}z`;
    return d;
  }
  const circ = (x, y, r) => `M${f1(x - r)} ${f1(y)}a${f1(r)} ${f1(r)} 0 1 0 ${f1(2 * r)} 0a${f1(r)} ${f1(r)} 0 1 0 ${f1(-2 * r)} 0`;
  const ell = (x, y, rx, ry) => `M${f1(x - rx)} ${f1(y)}a${f1(rx)} ${f1(ry)} 0 1 0 ${f1(2 * rx)} 0a${f1(rx)} ${f1(ry)} 0 1 0 ${f1(-2 * rx)} 0`;
  function hand(p, from, kind, skin) {
    const out = [], ang = Math.atan2(p[1] - from[1], p[0] - from[0]);
    out.push([circ(p[0], p[1], 5.2), skin]);
    if (kind === 'point') { const ex = p[0] + Math.cos(ang) * 11, ey = p[1] + Math.sin(ang) * 11; out.push([limb([[p[0] + Math.cos(ang) * 3, p[1] + Math.sin(ang) * 3], [ex, ey]], 3.6), skin]); }
    if (kind === 'thumb') out.push([limb([[p[0], p[1] - 3], [p[0], p[1] - 11]], 3.8), skin]);
    return out;
  }
  function make(o = {}) {
    const g = o.g || 'm', skin = SKIN[o.skin ?? 0] || SKIN[0], pose = POSES[o.pose] || POSES.stand, kid = !!o.kid;
    const topC = o.topC || '#4a90d9', botC = o.botC || '#30343f', hairC = o.hairC || '#2b2118', shoeC = o.shoeC || '#3a3a3a';
    const parts = [], push = (d, f) => parts.push([d, f || 0]);
    const lift = pose.lift || 0, sit = !!pose.sit, slump = pose.slump ? 4 : 0;
    const S = kid ? 0.82 : 1;           // kids: smaller body, same head
    const headY = (kid ? 52 : 30) - lift + slump, headR = kid ? 17 : 16;
    const shY = headY + headR + 10, hipY = shY + 56 * S, armL1 = 29 * S, armL2 = 27 * S, legL1 = (sit ? 26 : 38) * S, legL2 = (sit ? 30 : 38) * S;
    const shL = [38, shY], shR = [62, shY], hipL = [43, hipY], hipR = [57, hipY];
    const feetBase = sit ? hipY + 52 * S : 196 - lift;
    // ---- props behind ----
    if (pose.prop === 'chair') { push(`M24 ${f1(hipY + 4)}h52v6h-52zM28 ${f1(hipY + 10)}v${f1(52 * S)}M72 ${f1(hipY + 10)}v${f1(52 * S)}M26 ${f1(hipY + 4)}v-52`, '#a0703f'); }
    // ---- legs ----
    const legT = pose.legs ? pose.legs.map(l => [l[0], sit ? feetBase : l[1] - (196 - feetBase) * 0, l[2]]) : [[42, feetBase, 1], [58, feetBase, -1]];
    if (pose.legs && !sit) { legT[0][1] = pose.legs[0][1] - lift; legT[1][1] = pose.legs[1][1] - lift; }
    const legs = [ik(hipL, legT[0], legL1, legL2, legT[0][2] * -1), ik(hipR, legT[1], legL1, legL2, legT[1][2] * -1)];
    const legC = (o.bottom === 'shorts' || o.bottom === 'skirt') ? skin : botC;
    for (const lg of legs) { push(limb(lg, 11 * S), legC); const f = lg[2]; push(ell(f[0] + (f[0] < 50 ? -4 : 4), f[1] + 1, 8, 4.5), shoeC); }
    if (o.bottom === 'shorts') for (const lg of legs) push(limb([lg[0], [lerp(lg[0][0], lg[1][0], .55), lerp(lg[0][1], lg[1][1], .55)]], 13 * S), botC);
    if (o.bottom === 'dhoti') push(`M38 ${f1(hipY - 4)}h24l6 ${f1(46 * S)}h-14l-4-${f1(30 * S)}-4 ${f1(30 * S)}h-14z`, botC);
    // ---- body ----
    const long = ['kurta', 'coat', 'dress', 'saree'].includes(o.top), skirtLen = o.bottom === 'skirt' || o.top === 'dress' ? 30 * S : 0;
    const bottomY = hipY + (long ? 22 * S : 4);
    if (skirtLen) push(`M38 ${f1(hipY - 6)}h24l${f1(10 * S)} ${f1(skirtLen + 6)}h-${f1(24 + 20 * S)}z`, o.top === 'dress' ? topC : botC);
    const tw = 30, bw = long ? 36 : 28;
    push(`M${50 - tw / 2} ${f1(shY - 2)}q${tw / 2} -6 ${tw} 0l${f1((bw - tw) / 2)} ${f1(bottomY - shY + 2)}h-${bw}z`, topC);
    // outfit details
    if (o.top === 'shirt-tie') { push(`M47 ${f1(shY)}l3 6 3-6M50 ${f1(shY + 6)}l-3 14 3 5 3-5z`, '#e8504a'); }
    if (o.top === 'suit' || o.top === 'coat') { push(`M44 ${f1(shY - 1)}l6 ${f1(22 * S)} 6-${f1(22 * S)}M50 ${f1(shY + 22 * S)}V${f1(bottomY)}`, 0); if (o.top === 'suit') push(`M47 ${f1(shY + 2)}l3 4 3-4-1 ${f1(12 * S)}-2 3-2-3z`, '#e8504a'); }
    if (o.top === 'kurta') push(`M50 ${f1(shY)}v${f1(18 * S)}M48 ${f1(shY + 6)}h4M48 ${f1(shY + 12)}h4`, 0);
    if (o.top === 'hoodie') push(`M42 ${f1(shY - 2)}c0 8 16 8 16 0M46 ${f1(shY + 4)}v8M54 ${f1(shY + 4)}v8M40 ${f1(hipY - 14)}h20v10h-20z`, 0);
    if (o.top === 'vest') push(`M42 ${f1(shY + 4)}v${f1(hipY - shY - 6)}M58 ${f1(shY + 4)}v${f1(hipY - shY - 6)}M36 ${f1(shY + 30 * S)}h28`, '#f7d046');
    if (o.top === 'saree') push(`M60 ${f1(shY - 2)}l-26 ${f1(48 * S)}h8l24-${f1(40 * S)}z`, rgbShift(topC));
    if (o.top === 'tshirt' || o.top === 'dress') push(`M44 ${f1(shY - 1)}q6 7 12 0`, 0);
    // ---- arms ----
    const hs = pose.h, armC = (o.top === 'vest' || o.top === 'dress' || o.top === 'saree') ? skin : topC;
    const arms = [ik(shL, [hs[0][0], hs[0][1] - lift + slump], armL1, armL2, hs[0][2] * (pose.elbowOut ? -1 : 1)), ik(shR, [hs[1][0], hs[1][1] - lift + slump], armL1, armL2, hs[1][2] * (pose.elbowOut ? 1 : 1))];
    const crossed = o.pose === 'cross';
    const armOrder = crossed ? [1, 0] : [0, 1];
    for (const i of armOrder) {
      const a = arms[i]; push(limb(a, 10), armC);
      if (armC !== skin && o.top !== 'tshirt') { /* long sleeves to the wrist */ } else if (o.top === 'tshirt') push(limb([a[0], [lerp(a[0][0], a[1][0], .7), lerp(a[0][1], a[1][1], .7)]], 12), topC);
      for (const h of hand(a[2], a[1], (pose.g || [])[i], skin)) push(h[0], h[1]);
    }
    if (pose.prop === 'phone') { const p = arms[1][2]; push(`M${f1(p[0] - 3)} ${f1(p[1] - 12)}h7v18h-7z`, '#30343f'); }
    if (pose.prop === 'laptop') { const y = hipY - 22 * S; push(`M28 ${f1(y)}h44l-6 -26h-32zM24 ${f1(y)}h52v5h-52z`, '#b9bec4'); push(circ(50, y - 13, 3), 0); }
    if (pose.prop === 'sign') { const y = arms[0][2][1]; push(`M10 ${f1(y - 34)}h80v32h-80z`, '#ffffff'); }
    // ---- neck + head ----
    push(`M45 ${f1(headY + headR - 3)}h10v${f1(shY - headY - headR + 4)}h-10z`, skin);
    const hx = 50 + (o.pose === 'think' ? 1 : 0), hy = headY;
    // hair behind head
    if (o.hair === 'long') push(`M${hx - 18} ${f1(hy - 4)}c-2 22 0 36 -4 44h44c-4-8-2-22-4-44z`, hairC);
    if (o.hair === 'braid') push(`M${hx + 14} ${f1(hy + 2)}c8 10 4 20 8 32-4 6-10 4-10-2 0-10 2-18-4-26z`, hairC);
    if (o.hair === 'dupatta') push(`M${hx - 22} ${f1(hy + 2)}c0-30 44-30 44 0l4 40h-52z`, hairC);
    // ears behind the head
    push(ell(hx - headR, hy + 2, 3.4, 4.8), skin); push(ell(hx + headR, hy + 2, 3.4, 4.8), skin);
    push(circ(hx, hy, headR), skin);
    // face
    const ex = 6, ey = hy - 1, face = o.face || 'smile';
    if (face === 'wink') { push(`M${hx - ex - 2.5} ${f1(ey)}h5`, 0); push(circ(hx + ex, ey, 1.8), '#222'); }
    else if (face === 'laugh' || face === 'big-smile') { push(`M${hx - ex - 3} ${f1(ey + 1)}q3 -4 6 0M${hx + ex - 3} ${f1(ey + 1)}q3 -4 6 0`, 0); }
    else if (face === 'thinking') { push(circ(hx - ex + 1, ey - 1.5, 1.8), '#222'); push(circ(hx + ex + 1, ey - 1.5, 1.8), '#222'); }
    else { const er = face === 'surprised' ? 2.6 : 1.9; push(circ(hx - ex, ey, er), '#222'); push(circ(hx + ex, ey, er), '#222'); }
    if (face === 'angry') push(`M${hx - ex - 4} ${f1(ey - 7)}l7 3M${hx + ex + 4} ${f1(ey - 7)}l-7 3`, 0);
    if (face === 'worried' || face === 'sad') push(`M${hx - ex - 4} ${f1(ey - 4)}l6 -3M${hx + ex + 4} ${f1(ey - 4)}l-6 -3`, 0);
    const my = hy + 8;
    const mouths = { smile: `M${hx - 6} ${my}q6 6 12 0`, 'big-smile': `M${hx - 7} ${my - 1}h14q-1 9 -7 9t-7 -9z`, laugh: `M${hx - 8} ${my - 2}h16q-1 11 -8 11t-8 -11z`, neutral: `M${hx - 5} ${my + 1}h10`, sad: `M${hx - 6} ${my + 4}q6 -6 12 0`, surprised: ell(hx, my + 2, 3.2, 4), angry: `M${hx - 6} ${my + 3}q6 -4 12 0`, thinking: `M${hx - 2} ${my + 2}q5 -2 8 -4`, wink: `M${hx - 6} ${my}q6 6 12 0`, worried: `M${hx - 6} ${my + 2}q3 -3 6 0t6 0` };
    push(mouths[face] || mouths.smile, (face === 'big-smile' || face === 'laugh') ? '#ffffff' : 0);
    if (g === 'f' && o.lips !== 0 && face !== 'surprised') { /* light cheeks */ push(circ(hx - 10, hy + 5, 2.4), '#f4a5a5'); push(circ(hx + 10, hy + 5, 2.4), '#f4a5a5'); }
    if (o.beard === 'moustache') push(`M${hx - 7} ${f1(my - 2)}q3.5 -4 7 -1q3.5 -3 7 1q-7 3 -14 0z`, hairC);
    if (o.beard === 'beard') push(`M${hx - headR + 2} ${f1(hy + 2)}q2 16 ${headR - 2} 16q${headR - 2} 0 ${headR - 2} -16q-4 8 -${headR - 2} 8t-${headR - 2} -8z`, hairC);
    if (o.glasses) push(`${circ(hx - ex, ey, 4.6)}${circ(hx + ex, ey, 4.6)}M${hx - 1.4} ${f1(ey)}h2.8`, 0);
    // hair on top
    const hr = headR;
    const hairs = {
      short: `M${hx - hr} ${f1(hy - 2)}c0-22 ${2 * hr} -22 ${2 * hr} 0c-6-8-14-10-20-8-6 2-10 4-${2 * hr - 20} 8z`,
      spiky: `M${hx - hr} ${f1(hy - 2)}l2-12 5 5 3-11 5 8 4-11 4 10 5-8 2 10 4-2 -2 11c-10-6-22-6-32 0z`,
      side: `M${hx - hr} ${f1(hy)}c-2-24 ${2 * hr + 2} -26 ${2 * hr} -2c-6-8-24-12-${2 * hr - 6} -6z`,
      bald: `M${hx - hr + 1} ${f1(hy + 2)}c-2-6 0-8 2-10M${hx + hr - 1} ${f1(hy + 2)}c2-6 0-8-2-10`,
      curly: `M${hx - hr} ${f1(hy)}c-6-4-2-14 4-12 0-8 10-10 14-6 4-6 14-4 14 4 6-2 10 8 4 12-4 4-8-2-12 0-6-4-14-4-18 0-4-2-6 4-6 2z`,
      cap: `M${hx - hr} ${f1(hy - 4)}c0-18 ${2 * hr} -18 ${2 * hr} 0zM${hx - hr} ${f1(hy - 4)}h${2 * hr + 10}v3h-${2 * hr + 10}z`,
      long: `M${hx - hr} ${f1(hy + 4)}c-2-28 ${2 * hr + 2} -28 ${2 * hr} 0c-4-10-12-14-${hr} -12s-${hr - 4} 4-${hr} 12z`,
      bob: `M${hx - hr - 2} ${f1(hy + 10)}c-4-34 ${2 * hr + 8} -34 ${2 * hr + 4} 0h-6c0-10-6-16-${hr - 2} -16s-${hr - 4} 6-${hr - 4} 16z`,
      ponytail: `M${hx - hr} ${f1(hy)}c0-24 ${2 * hr} -24 ${2 * hr} 0c-8-10-${2 * hr - 8} -10-${2 * hr} 0zM${hx + hr - 2} ${f1(hy - 10)}c12 2 14 18 8 26-2-10-4-16-10-20z`,
      bun: `M${hx - hr} ${f1(hy)}c0-24 ${2 * hr} -24 ${2 * hr} 0c-8-10-${2 * hr - 8} -10-${2 * hr} 0z${circ(hx, hy - hr - 4, 7)}`,
      braid: `M${hx - hr} ${f1(hy)}c0-24 ${2 * hr} -24 ${2 * hr} 0c-8-10-${2 * hr - 8} -10-${2 * hr} 0z`,
      dupatta: `M${hx - hr - 2} ${f1(hy + 6)}c-2-30 ${2 * hr + 6} -30 ${2 * hr + 4} 0c-4-12-12-16-${hr + 2} -16s-${hr - 2} 6-${hr + 2} 16z`,
      turban: `M${hx - hr - 1} ${f1(hy - 2)}c-2-22 ${2 * hr + 4} -22 ${2 * hr + 2} 0c-8-4-${2 * hr - 6} -4-${2 * hr + 2} 0zM${hx - hr + 2} ${f1(hy - 10)}c8-6 ${2 * hr - 10} -8 ${2 * hr - 4} 2`,
      hardhat: `M${hx - hr - 3} ${f1(hy - 4)}c0-22 ${2 * hr + 6} -22 ${2 * hr + 6} 0zM${hx - hr - 6} ${f1(hy - 4)}h${2 * hr + 12}v4h-${2 * hr + 12}zM${hx} ${f1(hy - 22)}v-3`,
    };
    const hd = hairs[o.hair || (g === 'f' ? 'long' : 'short')]; if (hd) push(hd, o.hair === 'bald' ? 0 : hairC);
    return parts;
  }
  function rgbShift(h) { const [r, g, b] = hexToRgb(h); const k = 0.78; return '#' + [r, g, b].map(v => Math.round(v * k).toString(16).padStart(2, '0')).join(''); }
  return { make, SKIN, HAIRS, FACES, TOPS, BOTTOMS, POSES, PRESETS };
})();
