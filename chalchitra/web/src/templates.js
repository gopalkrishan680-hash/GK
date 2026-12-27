// Starter scenes. W and H are the frame size (short side is always 720).
export const templates = [
{ id: 'title', name: 'Title intro', kind: '2D', format: '16:9', code: `// Video ka title intro
const title = input('Title', 'मेरी कहानी');
const sub = input('Chhoti line', 'एक नई शुरुआत');
const rang = input('Rang', '#ff7a3d');

video({
  duration: 5,
  frame(t) {
    background('#141021', '#3a1636');
    // peeche ghoomti kirnein
    ctx.save();
    ctx.translate(W / 2, H / 2);
    ctx.rotate(t * 0.12);
    for (let i = 0; i < 16; i++) {
      ctx.rotate(Math.PI / 8);
      ctx.fillStyle = 'rgba(255,255,255,0.045)';
      ctx.beginPath();
      ctx.moveTo(0, 0); ctx.lineTo(W * 1.2, -90); ctx.lineTo(W * 1.2, 90);
      ctx.fill();
    }
    ctx.restore();
    lightGlow(W / 2, H / 2, 420, rang, 0.5);

    const aana = progress(t, 0.2, 0.8, 'back');
    text(title, W / 2, H / 2 - 30, { size: 150, scale: aana * (1 + t * 0.012), alpha: aana, outline: 6 });

    const patti = progress(t, 0.9, 0.6) * 340;
    rect(W / 2 - patti / 2, H / 2 + 62, patti, 9, rang, 5);
    const neeche = progress(t, 1.2, 0.7);
    text(sub, W / 2, H / 2 + 118 + (1 - neeche) * 40, { size: 50, weight: 500, alpha: neeche });
  }
});
` },
{ id: 'gend', name: 'Uchhalti gend', kind: '2D', format: '16:9', code: `// Uchhalti gend
const rang = input('Gend ka rang', '#ff4336');
const unchai = input('Kitna uchhle', 380);

video({
  duration: 6,
  frame(t) {
    background('#8fd3f4', '#e9f7d8');
    circle(W * 0.84, H * 0.2, 58 + Math.sin(t * 2) * 3, '#ffe27a');
    for (let i = 0; i < 4; i++) {
      const x = (i * 420 + t * 28) % (W + 300) - 150, y = 90 + random(i) * 130;
      circle(x, y, 34, '#ffffffcc'); circle(x + 40, y - 14, 44, '#ffffffcc'); circle(x + 86, y, 32, '#ffffffcc');
    }
    const zameen = H - 130;
    rect(0, zameen, W, 130, '#5fb35a');

    const k = t % 1;                          // ek uchhaal = 1 second
    const oopar = 4 * k * (1 - k);            // 0 neeche, 1 sabse upar
    const x = W * 0.18 + (W * 0.64) * (0.5 - 0.5 * Math.cos(t * Math.PI / 3));
    const y = zameen + 8 - 62 - oopar * unchai;
    const dab = oopar < 0.12 ? 1 - (0.12 - oopar) * 2.4 : 1;   // zameen par dabna

    ctx.fillStyle = 'rgba(0,0,0,' + (0.32 - oopar * 0.22) + ')';
    ctx.beginPath(); ctx.ellipse(x, zameen + 12, 66 - oopar * 26, 13, 0, 0, 7); ctx.fill();

    ctx.save();
    ctx.translate(x, y + 62 * (1 - dab)); ctx.scale(2 - dab, dab); ctx.rotate(x / 62);
    circle(0, 0, 62, rang);
    ctx.strokeStyle = '#fff'; ctx.lineWidth = 9;
    ctx.beginPath(); ctx.arc(0, 0, 57, -0.6, 0.9); ctx.stroke();
    line(-50, 0, 50, 0, '#ffffff', 9);
    ctx.restore();
  }
});
` },
{ id: 'kahani', name: 'Rohan aur Papa', kind: '2D', format: '16:9', code: `// Silhouette kahani: character(naam, x, pair ki y, { t, scale, mood, walk, talk, face })
// Naam: rohan, maa, papa, aman, dadu, rakesh, khanna   Mood: gussa, jalan, darr, khushi
const lines = [
  // [shuru, khatam, 'dialogue *khaas shabd*', 'KAUN', chillana?]
  [2.2, 4.4, input('Papa 1', 'इतनी *देर* कहाँ थे?'), 'PAPA'],
  [4.6, 6.8, input('Rohan', 'Papa, bus छूट गई थी...'), 'ROHAN'],
  [7.0, 9.0, input('Papa 2 (chillakar)', '*झूठ मत बोलो!*'), 'PAPA', true],
  [9.3, 11.8, input('Maa', 'खाना खा लो, फिर *बात* करेंगे।'), 'MAA'],
];
const kaun = (naam, t) => lines.some(l => l[3] === naam && t >= l[0] && t < l[1]);

video({
  duration: 12.5,
  frame(t) {
    background('#1a1726', '#3b2a2c');
    const zoom = 1 + t * 0.006;                 // dheere dheere camera aage
    ctx.translate(W / 2, H / 2); ctx.scale(zoom, zoom); ctx.translate(-W / 2, -H / 2);

    // kamra
    ctx.save(); ctx.filter = 'blur(4px)';
    rect(W * 0.08, H * 0.12, W * 0.2, H * 0.32, '#5a6fa8', 6);
    line(W * 0.18, H * 0.12, W * 0.18, H * 0.44, '#1a1726', 7);
    rect(W * 0.72, H * 0.16, W * 0.17, H * 0.2, '#4b3838', 6);
    ctx.restore();
    lightGlow(W * 0.5, H * 0.1, 460, '#ffb765', 0.4 + Math.sin(t * 6) * 0.02);
    rect(-60, H * 0.75, W + 120, H, '#17131a');

    const chal = clamp(t / 2);                  // Rohan pehle 2 second chal kar aata hai
    const gussa = t > 6.9 && t < 9.2;
    character('maa', W * 0.86, H * 0.77, { t, face: -1, talk: kaun('MAA', t), scale: 0.92 });
    character('papa', W * 0.64, H * 0.77, { t, face: -1, talk: kaun('PAPA', t), mood: t < 9.2 ? 'gussa' : '' });
    character('rohan', lerp(-80, W * 0.3, chal), H * 0.77, {
      t, walk: chal < 1, talk: kaun('ROHAN', t), mood: gussa ? 'darr' : t > 9.3 ? 'khushi' : ''
    });
    captions(t, lines, { y: H * 0.915 });
  }
});
` },
{ id: 'chart', name: 'Bar chart', kind: '2D', format: '16:9', code: `// Badhte hue bars. Data yahan badlein:
const title = input('Title', 'India mein sabse zyada bolne wali bhashayein');
const data = [
  ['हिन्दी', 528, '#ff9f45'],
  ['বাংলা (Bangla)', 97, '#4fc3a1'],
  ['Marathi', 83, '#5b8def'],
  ['Telugu', 81, '#e86a92'],
  ['Tamil', 69, '#b58cff'],
];
const unit = input('Unit', 'million');
const source = input('Source', 'Census 2011');

video({
  duration: 8,
  frame(t) {
    background('#0f1720', '#16263a');
    // peeche chalti roshni, taaki video kabhi ruka hua na lage
    for (let i = 0; i < 3; i++)
      lightGlow(W * (0.5 + 0.55 * Math.sin(t * 0.8 + i * 2.1)), H * (0.5 + 0.4 * Math.cos(t * 0.65 + i * 2.1)), 420, ['#2f6fb0', '#7a4fc0', '#1f8f86'][i], 0.55);
    text(title, W / 2, 84, { size: 50, alpha: progress(t, 0, 0.6) });
    const sabse = Math.max(...data.map(d => d[1]));
    const bada = W > H, x0 = bada ? 300 : 40, chaudai = W - x0 - (bada ? 230 : 200);
    const gap = (H - 230) / data.length;

    data.forEach(([naam, value, rang], i) => {
      const k = progress(t, 0.5 + i * 0.3, 1.6, 'inOut');
      const y = 160 + i * gap, w = Math.max(14, chaudai * value / sabse * k);
      const h = Math.min(gap * 0.6, 66), by = bada ? y : y + 34;
      text(naam, bada ? x0 - 22 : x0, bada ? y + h / 2 + 3 : y + 6, { size: 34, weight: 500, align: bada ? 'right' : 'left', alpha: progress(t, 0.3 + i * 0.3, 0.4), maxWidth: bada ? 260 : 500 });
      rect(x0, by, w, h, rang, 12);
      // bar par chalti chamak
      ctx.save(); ctx.beginPath(); ctx.roundRect(x0, by, w, h, 12); ctx.clip();
      const cx = x0 + ((t * 0.32 + i * 0.13) % 1) * (chaudai + 240) - 120;
      ctx.fillStyle = 'rgba(255,255,255,0.28)'; ctx.transform(1, 0, -0.4, 1, 0, 0);
      ctx.fillRect(cx + by * 0.4, by, 60, h); ctx.restore();
      text(Math.round(value * k) + ' ' + unit, x0 + w + 16, by + h / 2 + 3, { size: 32, align: 'left', maxWidth: 200 });
    });
    text('Source: ' + source, W - 40, H - 34, { size: 22, weight: 500, align: 'right', color: '#8fa3b8' });
  }
});
` },
{ id: 'countdown', name: 'Countdown', kind: '2D', format: '9:16', code: `// 5-4-3-2-1 countdown
const shuru = input('Kitne se shuru', 5);
const aakhir = input('Aakhri shabd', 'चलो!');
const rangein = ['#ff5a5f', '#ffb400', '#00a699', '#7b61ff', '#0091ff'];

video({
  duration: shuru + 2,
  frame(t) {
    const n = Math.floor(t), bacha = shuru - n, k = t - n;
    background(rangein[n % rangein.length], '#15131f');
    const cx = W / 2, cy = H / 2;
    for (let i = 0; i < 3; i++) {
      const r = ((t * 0.7 + i / 3) % 1);
      ctx.strokeStyle = 'rgba(255,255,255,' + (1 - r) * 0.35 + ')'; ctx.lineWidth = 8;
      ctx.beginPath(); ctx.arc(cx, cy, 170 + r * 420, 0, 7); ctx.stroke();
    }
    if (bacha > 0) {
      circle(cx, cy, 215, 'rgba(0,0,0,0.4)');
      ctx.strokeStyle = '#fff'; ctx.lineWidth = 22; ctx.lineCap = 'round';
      ctx.beginPath(); ctx.arc(cx, cy, 215, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * (1 - k)); ctx.stroke();
      text(String(bacha), cx, cy + 16, { size: 300, scale: 1.5 - 0.5 * progress(k, 0, 0.35, 'back') });
    } else {
      const s = progress(t, shuru, 0.5, 'back');
      for (let i = 0; i < 70; i++) {
        const a = random(i) * 6.28, d = progress(t, shuru, 2) * (160 + random(i + 99) * 560);
        rect(cx + Math.cos(a) * d, cy + Math.sin(a) * d + (t - shuru) ** 2 * 90, 16, 24, rangein[i % 5], 3);
      }
      text(aakhir, cx, cy, { size: 210, scale: s * (1 + 0.04 * Math.sin(t * 9)), outline: 10 });
    }
  }
});
` },
{ id: 'quote', name: 'Raat aur quote', kind: '2D', format: '9:16', code: `// Taaron bhari raat mein quote, line by line
const quote = [
  input('Line 1', 'रास्ते लंबे हैं,'),
  input('Line 2', 'पर कदम रुके नहीं।'),
  input('Line 3', 'मंज़िल मिलेगी ज़रूर।'),
];
const naam = input('Naam', '— रोहन');

video({
  duration: 9,
  frame(t) {
    background('#0a1030', '#3b2a5e');
    for (let i = 0; i < 130; i++) {
      const chamak = 0.35 + 0.65 * Math.abs(Math.sin(t * (0.6 + random(i) * 1.8) + i));
      ctx.globalAlpha = chamak;
      circle((random(i + 5) * W + t * 5) % W, random(i + 50) * H * 0.75, 1 + random(i + 9) * 2.4, '#fff');
    }
    ctx.globalAlpha = 1;
    for (let i = 0; i < 6; i++) {                // tootte taare
      const k = (t - 0.8 - i * 1.4) / 0.8;
      if (k > 0 && k < 1) {
        const x = W * (0.1 + random(i + 70) * 0.5) + k * 380, y = H * (0.05 + random(i + 80) * 0.2) + k * 170;
        ctx.globalAlpha = Math.sin(k * Math.PI); line(x - 110, y - 49, x, y, '#fff', 3); ctx.globalAlpha = 1;
      }
    }
    for (let i = 0; i < 5; i++) {                // tairte baadal
      const x = (random(i + 20) * (W + 600) + t * (70 + i * 14)) % (W + 600) - 300;
      lightGlow(x, H * (0.2 + i * 0.13), 280, '#8f7fd0', 0.3);
    }
    lightGlow(W * 0.76, H * 0.16, 240, '#fff3c4', 0.5);
    circle(W * 0.76, H * 0.16, 62, '#fff6da');

    // pahad: alag alag speed se khisakte hain
    [['#2a2150', 0.76, 20], ['#1c1638', 0.84, 45], ['#0d0a1f', 0.92, 90]].forEach(([rang, h, tez], n) => {
      ctx.fillStyle = rang; ctx.beginPath(); ctx.moveTo(0, H);
      for (let x = 0; x <= W; x += 12) {
        const u = (x + t * tez) / 150 + n * 9;
        ctx.lineTo(x, H * h - Math.sin(u) * 34 - Math.sin(u * 2.3) * 16);
      }
      ctx.lineTo(W, H); ctx.fill();
    });

    quote.forEach((l, i) => {
      const k = progress(t, 0.6 + i * 1.5, 1.1);
      text(l, W / 2, H * 0.4 + i * 92 + (1 - k) * 34, { size: 60, family: 'Martel', weight: 700, alpha: k });
    });
    text(naam, W / 2, H * 0.4 + 300, { size: 36, weight: 500, color: '#ffd58a', alpha: progress(t, 5.4, 1) });
  }
});
` },
{ id: 'graha', name: 'Solar system', kind: '3D', format: '16:9', code: `// Solar system
const title = input('Title', 'हमारा सौर मंडल');
// naam, size, suraj se doori, speed, rang
const graha = [
  ['Budh', 0.28, 3.2, 1.6, '#b9a48c'],
  ['Shukra', 0.45, 4.6, 1.2, '#e8b45f'],
  ['Prithvi', 0.5, 6.2, 0.9, '#3f8cff'],
  ['Mangal', 0.36, 7.8, 0.72, '#e0562f'],
  ['Shani', 0.9, 10.6, 0.45, '#e6cf96'],
];
const bodies = [];

video({
  three: true,
  duration: 10,
  setup() {
    sky('#04050d');
    scene.add(new THREE.AmbientLight('#8090c0', 0.5));
    scene.add(new THREE.PointLight('#ffe2b0', 160, 0, 1.5));
    ball({ radius: 1.7, color: '#ffb02e', shine: 1.6 });
    for (const [naam, r, door, speed, color] of graha) {
      const g = group();
      const b = ball({ radius: r, color, at: [door, 0, 0], in: g });
      if (naam === 'Shani') { const c = ring({ radius: 1.5, thick: 0.14, color: '#c9ad72', in: b }); c.scale.z = 0.15; c.rotation.x = 1.25; }
      const path = ring({ radius: door, thick: 0.012, color: '#6a78a8', shine: 0.7 }); path.rotation.x = Math.PI / 2;
      label3D(naam, { width: 2.2, at: [door, r + 0.55, 0], in: g });
      bodies.push({ g, b, speed });
    }
    const p = [];
    for (let i = 0; i < 1500; i++) {
      const v = new THREE.Vector3(random(i) - 0.5, random(i + 2000) - 0.5, random(i + 4000) - 0.5).normalize().multiplyScalar(90);
      p.push(v.x, v.y, v.z);
    }
    const stars = new THREE.BufferGeometry(); stars.setAttribute('position', new THREE.Float32BufferAttribute(p, 3));
    scene.add(new THREE.Points(stars, new THREE.PointsMaterial({ color: '#fff', size: 0.35 })));
  },
  frame(t) {
    bodies.forEach(({ g, b, speed }, i) => {
      g.rotation.y = t * speed + i * 1.7; b.rotation.y = t * 2;
      g.children[1].rotation.y = -g.rotation.y + t * 0.1;      // naam camera ki taraf
    });
    camera.position.set(Math.sin(t * 0.1) * 17, 10 - t * 0.3, Math.cos(t * 0.1) * 17);
    camera.lookAt(0, 0, 0);
  },
  overlay(t) {
    text(title, W / 2, 80, { size: 64, alpha: progress(t, 0.3, 1), outline: 4 });
  }
});
` },
{ id: 'sheher', name: 'Sheher ki udaan', kind: '3D', format: '16:9', code: `// Raat ke sheher ke upar udaan
const title = input('Title', 'मुंबई, रात 2 बजे');
const speed = input('Udaan ki speed', 7);
const gaadi = [];

video({
  three: true,
  duration: 9,
  setup() {
    sky('#3b3566', 20, 95);
    lights({ sun: '#c3c8ff', sky: '#9aa2ff', power: 0.9, from: [6, 14, 12] });
    ground('#2a2a3c');
    const khidki = new THREE.MeshBasicMaterial({ color: '#ffd27a' });
    const kaanch = new THREE.InstancedMesh(new THREE.PlaneGeometry(0.3, 0.4), khidki, 6000);
    const m = new THREE.Matrix4(); let n = 0, s = 1;
    for (let gz = 0; gz < 24; gz++) for (const gx of [-4, -3, -2, -1, 1, 2, 3, 4]) {
      s++;
      const h = 2.5 + random(s) * 9, x = gx * 3.8, z = -gz * 5;
      cube({ size: [2.6, h, 3], at: [x, h / 2, z], color: ['#4a5286', '#6a4f86', '#3f6a8c'][s % 3], shadow: false });
      for (let y = 0.8; y < h - 0.5; y += 0.8) for (let i = -1; i <= 1; i++)
        if (random(s * 31 + y * 7 + i) > 0.45 && n < 6000) { m.setPosition(x + i * 0.75, y, z + 1.52); kaanch.setMatrixAt(n++, m); }
    }
    kaanch.count = n; scene.add(kaanch);
    for (let i = 0; i < 26; i++) {
      const aati = i % 2;
      gaadi.push({ aati, z: random(i) * 110, mesh: cube({ size: [0.55, 0.35, 1.3], color: aati ? '#fff3c9' : '#ff3b30', shine: 2, at: [aati ? -0.9 : 0.9, 0.3, 0] }) });
    }
  },
  frame(t) {
    const z = 14 - t * speed;
    for (const g of gaadi) g.mesh.position.z = 10 - ((g.z + t * (g.aati ? -11 : 16)) % 110 + 110) % 110;
    camera.position.set(Math.sin(t * 0.5) * 1.6, 6.5 + Math.sin(t * 0.4) * 1.8, z);
    camera.lookAt(Math.sin(t * 0.5 + 0.6) * 2, 3.6, z - 14);
    camera.rotation.z += Math.sin(t * 0.5) * 0.05;
  },
  overlay(t) {
    const k = progress(t, 0.5, 0.9);
    text(title, W / 2, H * 0.16 - (1 - k) * 30, { size: 74, alpha: k, outline: 6 });
  }
});
` },
{ id: 'robot', name: 'Chalta robot', kind: '3D', format: '16:9', code: `// Cubes se bana robot jo chalta hai
const rang = input('Robot ka rang', '#ff8a3d');
const naam = input('Naam', 'चिट्टू');
let robot, sar, haath = [], pair = [], dhoop;

function ang(x, y, size, color) {               // hilne wala ang (upar se judaa hua)
  const g = group([x, y, 0], robot);
  cube({ size, color, at: [0, -size[1] / 2, 0], in: g });
  return g;
}

video({
  three: true,
  duration: 8,
  setup() {
    sky('#ffd9b0', 25, 70);
    dhoop = lights({ sun: '#fff0d8' });
    ground('#7fbf6a');
    cube({ size: [4.4, 0.06, 200], at: [0, 0.01, 0], color: '#6b6f7c', shadow: false });
    for (let i = 0; i < 40; i++) {
      const x = (i % 2 ? 1 : -1) * (4.5 + random(i) * 7), z = -20 + i * 1.7, h = 1.5 + random(i + 7) * 1.3;
      rod({ radius: 0.16, height: h, at: [x, h / 2, z], color: '#7a5233' });
      ball({ radius: 0.9 + random(i + 3) * 0.6, at: [x, h + 0.7, z], color: '#3f8f4f', rough: 0.9 });
    }
    robot = group();
    cube({ size: [1.5, 1.6, 0.9], at: [0, 2.3, 0], color: rang, in: robot });
    ball({ radius: 0.2, at: [0, 2.45, 0.42], color: '#5ff0ff', shine: 1.5, in: robot });
    sar = group([0, 3.2, 0], robot);
    cube({ size: [1.2, 0.95, 0.95], at: [0, 0.5, 0], color: '#f2f2f5', in: sar });
    for (const x of [-0.27, 0.27]) ball({ radius: 0.14, at: [x, 0.55, 0.46], color: '#1b2233', in: sar });
    rod({ radius: 0.04, height: 0.4, at: [0, 1.15, 0], color: '#555555', in: sar });
    ball({ radius: 0.11, at: [0, 1.38, 0], color: '#ff3b3b', shine: 1.5, in: sar });
    haath = [ang(-0.98, 3, [0.36, 1.4, 0.4], '#d7d9e0'), ang(0.98, 3, [0.36, 1.4, 0.4], '#d7d9e0')];
    pair = [ang(-0.4, 1.5, [0.5, 1.5, 0.6], '#4a4f63'), ang(0.4, 1.5, [0.5, 1.5, 0.6], '#4a4f63')];
  },
  frame(t) {
    const kadam = Math.sin(t * 6);
    robot.position.set(0, Math.abs(Math.cos(t * 6)) * 0.1, -8 + t * 2.4);
    pair[0].rotation.x = kadam * 0.6;  pair[1].rotation.x = -kadam * 0.6;
    haath[0].rotation.x = -kadam * 0.7; haath[1].rotation.x = kadam * 0.7;
    if (t > 5) { haath[1].rotation.x = 0; haath[1].rotation.z = 2.5 + Math.sin(t * 12) * 0.3; }   // tata!
    sar.rotation.y = Math.sin(t * 1.5) * 0.35;
    const z = robot.position.z;
    dhoop.position.set(8, 14, z + 9); dhoop.target.position.set(0, 0, z);
    camera.position.set(6 * Math.cos(0.6 + t * 0.12), 3.4, z + 8.5);
    camera.lookAt(0, 2.2, z);
  },
  overlay(t) {
    text('मेरा नाम ' + naam + ' है!', W / 2, 90, { size: 66, alpha: progress(t, 5, 0.5), outline: 7 });
  }
});
` },
{ id: 'product', name: 'Product showcase', kind: '3D', format: '1:1', code: `// Ghoomta hua phone, product ad jaisa
const naam = input('Product ka naam', 'Nova X');
const line1 = input('Khaas baat', 'पतला. तेज़. शानदार.');
const daam = input('Daam', '₹24,999');
const rang = input('Phone ka rang', '#5a4bff');
let phone, chakkar;

video({
  three: true,
  duration: 8,
  setup() {
    sky('#12101f');
    lights({ sun: '#ffffff', sky: '#a89bff', power: 1.1, area: 8 });
    ground('#1d1a30');
    rod({ radius: 2.3, height: 0.4, at: [0, 0.2, 0], color: '#2b2747', metal: 0.4, rough: 0.35 });
    chakkar = ring({ radius: 2.3, thick: 0.05, at: [0, 0.42, 0], color: rang, shine: 2 });
    chakkar.rotation.x = Math.PI / 2;
    phone = group([0, 2.7, 0]);
    const s = new THREE.Shape(), w = 0.95, h = 1.95, r = 0.28;
    s.moveTo(-w + r, -h); s.lineTo(w - r, -h); s.absarc(w - r, -h + r, r, -Math.PI / 2, 0);
    s.lineTo(w, h - r); s.absarc(w - r, h - r, r, 0, Math.PI / 2);
    s.lineTo(-w + r, h); s.absarc(-w + r, h - r, r, Math.PI / 2, Math.PI);
    s.lineTo(-w, -h + r); s.absarc(-w + r, -h + r, r, Math.PI, Math.PI * 1.5);
    const body = new THREE.Mesh(
      new THREE.ExtrudeGeometry(s, { depth: 0.14, bevelSize: 0.04, bevelThickness: 0.04, bevelSegments: 4, curveSegments: 24 }),
      new THREE.MeshStandardMaterial({ color: rang, metalness: 0.45, roughness: 0.3 }));
    body.castShadow = true; phone.add(body);
    const screen = new THREE.Mesh(new THREE.ShapeGeometry(s, 24), new THREE.MeshStandardMaterial({ color: '#0b0b16', emissive: '#2b1f7a', roughness: 0.15 }));
    screen.scale.set(0.94, 0.965, 1); screen.position.z = 0.185; phone.add(screen);
    label3D(naam, { width: 1.6, at: [0, 0.3, 0.2], in: phone });
    for (const y of [1.45, 0.95]) {
      const c = rod({ radius: 0.24, height: 0.08, at: [-0.5, y, -0.07], color: '#15151f', metal: 0.6, rough: 0.2, in: phone });
      c.rotation.x = Math.PI / 2;
    }
  },
  frame(t) {
    phone.rotation.y = -0.5 + t * Math.PI * 2 / 8 + (1 - progress(t, 0, 1.4)) * -5;
    phone.position.y = 2.75 + Math.sin(t * 1.8) * 0.12;
    phone.rotation.z = 0.08;
    camera.position.set(0, 3.4, 9.4 - t * 0.14);
    camera.lookAt(0, 2.45, 0);
  },
  overlay(t) {
    text(line1, W / 2, 74, { size: 54, alpha: progress(t, 1, 0.6) });
    const k = progress(t, 3, 0.6, 'back');
    if (t > 3) {
      ctx.save(); ctx.translate(W / 2, H - 84); ctx.scale(k, k);
      rect(-150, -42, 300, 84, '#ffd91a', 42);
      text(daam, 0, 4, { size: 52, color: '#15131f' });
      ctx.restore();
    }
  }
});
` },
];
