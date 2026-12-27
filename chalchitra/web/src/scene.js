// Flat scenes in the channel's look (CHARACTERS.md): black figures with a glowing edge in front of a blurred place.
const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
const sm = (t, a, b) => { const k = clamp((t - a) / (b - a)); return k * k * (3 - 2 * k); };
const lerp = (a, b, k) => a + (b - a) * k, TAU = Math.PI * 2;

// Places are painted once per shot on a 1600 x 900 sheet and blurred. [sky top, sky bottom, floor, lamp colour]
const LIGHT = { room: ['#2a2233', '#4a3528', '#2a1c16', '255,190,110'], kitchen: ['#2b2a26', '#5a4326', '#2a2018', '255,205,120'], balcony: ['#101a3a', '#3a3560', '#1a1a2a', '255,200,140'], street: ['#0f1530', '#42335a', '#15141f', '255,180,90'], road: ['#1c2348', '#b0583c', '#17151c', '255,190,120'], office: ['#1c2836', '#38505e', '#1a2028', '170,215,255'], school: ['#2c3a34', '#6a6240', '#2a241a', '255,230,160'], hospital: ['#1f3a40', '#5f8a8c', '#28464a', '200,255,250'], park: ['#20405a', '#c08a50', '#1c2c1a', '255,220,140'], shop: ['#38203a', '#7a4030', '#24161c', '255,170,200'], stage: ['#1a0c20', '#5a1a34', '#1c0c14', '255,200,120'], village: ['#2c3050', '#d08040', '#2c2014', '255,200,120'], station: ['#18222e', '#3c4850', '#16191e', '220,230,255'], phone: ['#120f24', '#2c1f52', '#0c0a18', '160,150,255'], dark: ['#04060f', '#10182e', '#05060c', '120,150,255'] };
const rnd = n => { const x = Math.sin(n * 127.1 + 11.7) * 43758.5453; return x - Math.floor(x); };
const PAINT = {
  room(b, l) { b(120, 170, 330, 300, '#0c1430'); b(276, 170, 14, 300, '#5a4636'); b(120, 312, 330, 12, '#5a4636'); b(90, 140, 60, 420, '#6b3a34'); b(420, 140, 60, 420, '#6b3a34'); b(980, 440, 480, 190, '#5a3c50', 30); b(960, 520, 520, 130, '#6d4a60', 30); b(1080, 180, 240, 160, '#3a2a20'); b(1096, 196, 208, 128, '#7a6248'); b(680, 300, 16, 340, '#1c1512'); b(630, 230, 116, 90, '#ffd890', 16); l(688, 280, 330); },
  kitchen(b, l) { b(0, 470, 1600, 180, '#4a3626'); b(0, 456, 1600, 20, '#8a7050'); b(100, 150, 420, 160, '#5c4028'); b(1080, 150, 420, 160, '#5c4028'); b(1240, 200, 230, 450, '#6c7478', 14); b(660, 390, 120, 70, '#8a8a88', 20); b(820, 400, 60, 60, '#a03c2c', 8); b(300, 400, 40, 60, '#4c7a4a', 8); for (let i = 0; i < 5; i++) b(560 + i * 84, 200, 34, 44, '#b08a50', 6); l(800, 120, 420); },
  balcony(b, l) { for (let i = 0; i < 16; i++) { const h = 120 + rnd(i) * 260; b(i * 105, 560 - h, 92, h, '#161a30'); for (let k = 0; k < 9; k++) if (rnd(i * 9 + k) > .55) b(i * 105 + 12 + k % 3 * 26, 575 - h + Math.floor(k / 3) * 40, 12, 16, '#ffcc80'); } b(0, 520, 1600, 16, '#5a5268'); for (let i = 0; i < 27; i++) b(i * 62, 530, 9, 130, '#4a4458'); l(1240, 130, 230); },
  street(b, l) { for (let i = 0; i < 10; i++) { const h = 260 + rnd(i + 4) * 300; b(i * 170 - 20, 640 - h, 156, h, i % 2 ? '#1c1a30' : '#252038'); for (let k = 0; k < 15; k++) if (rnd(i * 15 + k) > .5) b(i * 170 + 4 + k % 3 * 44, 660 - h + Math.floor(k / 3) * 56, 24, 30, rnd(k + i) > .5 ? '#ffc870' : '#7088c0'); } for (const x of [330, 860, 1390]) { b(x, 250, 10, 400, '#101018'); l(x + 4, 250, 210); } },
  road(b, l) { b(0, 520, 1600, 130, '#2c2434'); for (let i = 0; i < 9; i++) b(i * 200 - 40, 470 - rnd(i) * 90, 260, 220, '#33263c', 110); l(1150, 430, 420); for (const x of [200, 760, 1320]) b(x, 230, 9, 420, '#15121a'); b(0, 640, 1600, 12, '#8a7060'); },
  office(b, l) { for (let i = 0; i < 5; i++) { b(i * 330 + 20, 90, 290, 330, '#5c86a0'); for (let k = 0; k < 6; k++) b(i * 330 + 30 + k * 46, 420 - 60 - rnd(i * 6 + k) * 180, 38, 60 + rnd(i * 6 + k) * 180, '#40627a'); } for (let i = 0; i < 3; i++) { b(80 + i * 540, 520, 420, 22, '#8a7860'); b(100 + i * 540, 540, 16, 110, '#3a3430'); b(470 + i * 540, 540, 16, 110, '#3a3430'); b(210 + i * 540, 410, 150, 96, '#0e1820', 8); b(218 + i * 540, 418, 134, 78, '#8cc8e8'); } l(800, 40, 420); },
  school(b, l) { b(340, 120, 920, 330, '#6a4a2a'); b(360, 140, 880, 290, '#1f4a38'); for (let i = 0; i < 5; i++) b(420, 180 + i * 48, 260 + rnd(i) * 400, 8, '#b8d0c0'); for (let i = 0; i < 4; i++) { b(60 + i * 400, 560, 300, 20, '#a87840'); b(80 + i * 400, 580, 14, 80, '#5a3c20'); b(330 + i * 400, 580, 14, 80, '#5a3c20'); } b(60, 130, 200, 260, '#d8d090'); l(160, 240, 320); },
  hospital(b, l) { b(0, 430, 1600, 14, '#a0d0d0'); b(860, 470, 560, 70, '#d8ecec', 14); b(850, 400, 24, 220, '#7aa0a2'); b(1420, 440, 20, 190, '#7aa0a2'); b(900, 440, 150, 50, '#ffffff', 20); b(700, 200, 8, 440, '#a0b8ba'); b(676, 210, 56, 90, '#d0f0f0', 14); b(240, 150, 260, 200, '#10262a', 10); b(330, 190, 80, 24, '#e05050'); b(358, 162, 24, 80, '#e05050'); l(800, 60, 460); },
  park(b, l) { l(1200, 330, 460); for (let i = 0; i < 9; i++) { const x = i * 190 + rnd(i) * 60, h = 190 + rnd(i + 3) * 120; b(x + 50, 600 - h, 22, h + 40, '#3a2418'); b(x - 40, 500 - h, 200, 190, i % 2 ? '#2c4a2c' : '#3a5a30', 95); } b(620, 560, 340, 18, '#7a4c2a'); b(620, 510, 340, 14, '#7a4c2a'); b(650, 578, 12, 70, '#2a1c14'); b(920, 578, 12, 70, '#2a1c14'); },
  shop(b, l) { for (let r = 0; r < 3; r++) { b(60, 210 + r * 130, 1480, 12, '#a07050'); for (let i = 0; i < 24; i++) b(80 + i * 61, 210 + r * 130 - 40 - rnd(r * 24 + i) * 44, 40, 40 + rnd(r * 24 + i) * 44, ['#c05848', '#d0a040', '#4a80a0', '#6a9a58', '#a060a0'][Math.floor(rnd(r * 31 + i) * 5)], 5); } for (let i = 0; i < 6; i++) l(130 + i * 270, 70, 130); b(980, 560, 520, 100, '#5a3428'); },
  stage(b, l) { for (let i = 0; i < 16; i++) b(i * 100, 0, 88, 620, i % 2 ? '#5a1428' : '#741c34'); b(0, 600, 1600, 50, '#3a2018'); for (const x of [320, 800, 1280]) l(x, 40, 260); for (let i = 0; i < 30; i++) b(i * 54, 120 + Math.sin(i * .6) * 40, 14, 14, '#ffd070', 7); },
  village(b, l) { l(1100, 380, 460); b(0, 560, 1600, 90, '#6a5024'); for (const [x, w] of [[120, 300], [560, 240], [1240, 280]]) { b(x, 440, w, 200, '#7a5030'); for (let k = 0; k < 8; k++) b(x - 40 + k * 10, 440 - k * 14, w + 80 - k * 20, 16, '#8a6a34'); b(x + w / 2 - 28, 520, 56, 120, '#24140c'); } b(960, 260, 26, 390, '#3a2414'); b(860, 150, 230, 210, '#34482a', 100); },
  station(b, l) { b(0, 150, 1600, 26, '#4c5860'); for (const x of [200, 700, 1200]) { b(x, 176, 26, 470, '#38444c'); l(x + 250, 190, 190); } b(0, 330, 1600, 230, '#345a78', 14); for (let i = 0; i < 9; i++) b(40 + i * 180, 370, 120, 90, '#ffe0a0', 8); b(0, 500, 1600, 16, '#d8b040'); },
  phone(b, l) { for (let i = 0; i < 26; i++) b(rnd(i) * 1600, rnd(i + 40) * 640, 60 + rnd(i + 9) * 90, 60 + rnd(i + 9) * 90, ['#4a3c98', '#7a3c88', '#2c5a98'][i % 3], 20); l(800, 330, 520); },
  dark(b, l) { b(220, 120, 260, 330, '#141f3c'); b(344, 120, 10, 330, '#070a14'); b(220, 280, 260, 10, '#070a14'); l(350, 230, 330); b(900, 520, 600, 130, '#0c1224', 20); },
};

// Objects are drawn in a box from -50 to 50 as glowing outlines
const L = (g, ...p) => { g.beginPath(); p.forEach(([x, y], i) => i ? g.lineTo(x, y) : g.moveTo(x, y)); }, line = (g, ...p) => { L(g, ...p); g.stroke(); }, shape = (g, ...p) => { L(g, ...p); g.closePath(); g.fill(); g.stroke(); };
const box = (g, x, y, w, h, r = 5) => { g.beginPath(); g.roundRect(x, y, w, h, r); g.fill(); g.stroke(); }, ring = (g, x, y, r) => { g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill(); g.stroke(); }, write = (g, s, x, y, size) => { g.save(); g.fillStyle = g.strokeStyle; g.font = `800 ${size}px "Baloo 2"`; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText(s, x, y); g.restore(); };
const heart = g => { g.beginPath(); g.moveTo(0, 40); g.bezierCurveTo(-70, -10, -40, -58, 0, -22); g.bezierCurveTo(40, -58, 70, -10, 0, 40); g.closePath(); g.fill(); g.stroke(); };
const PROP = {
  money(g, t) { for (const i of [2, 1, 0]) box(g, -46 + i * 4, -20 - i * 10 + Math.sin(t * 2 + i) * 2, 86, 46); ring(g, -3, 3, 14); write(g, '₹', -3, 5, 22); },
  phone(g, t) { box(g, -26, -48, 52, 96, 10); for (let i = 0; i < 4; i++) { const y = ((i * 22 - t * 26) % 88 + 88) % 88 - 42; if (y < 26 && y > -40) line(g, [-16, y], [10 - i % 2 * 12, y]); } line(g, [-6, 40], [6, 40]); },
  book(g, t) { shape(g, [0, -30], [-46, -38], [-46, 32], [0, 40], [46, 32], [46, -38]); line(g, [0, -30], [0, 40]); for (let i = 0; i < 4; i++) { line(g, [-36, -22 + i * 13], [-10, -18 + i * 13]); line(g, [10, -18 + i * 13], [36, -22 + i * 13]); } },
  paper(g) { box(g, -34, -46, 68, 92, 4); for (let i = 0; i < 4; i++) line(g, [-22, -28 + i * 15], [22 - i % 2 * 14, -28 + i * 15]); ring(g, 14, 30, 9); },
  heart(g, t) { const k = 1 + Math.max(0, Math.sin(t * 5)) * .1; g.scale(k, k); heart(g); }, broken(g, t) { heart(g); line(g, [0, -24], [-10, -8], [8, 6], [-6, 20], [0, 40]); },
  house(g) { shape(g, [-34, -4], [-34, 42], [34, 42], [34, -4]); shape(g, [-48, -2], [0, -44], [48, -2]); box(g, -10, 14, 20, 28, 2); },
  car(g, t) { shape(g, [-48, 16], [-48, -4], [-28, -8], [-14, -28], [18, -28], [32, -8], [48, -2], [48, 16]); ring(g, -26, 18, 11); ring(g, 26, 18, 11); line(g, [-60 - t * 40 % 20, 0], [-54 - t * 40 % 20, 0]); },
  scooter(g, t) { ring(g, -30, 28, 13); ring(g, 32, 28, 13); line(g, [-30, 28], [-26, 0], [6, 0], [12, 22], [26, 22], [18, -34], [8, -36]); line(g, [-38, -4], [-8, -4]); },
  clock(g, t) { ring(g, 0, 0, 44); line(g, [0, 0], [Math.sin(t * 2.4) * 32, -Math.cos(t * 2.4) * 32]); line(g, [0, 0], [Math.sin(t * .4) * 20, -Math.cos(t * .4) * 20]); for (let i = 0; i < 12; i++) line(g, [Math.sin(i * TAU / 12) * 36, Math.cos(i * TAU / 12) * 36], [Math.sin(i * TAU / 12) * 40, Math.cos(i * TAU / 12) * 40]); },
  up(g, t) { line(g, [-46, 44], [46, 44]); [22, 38, 56, 80].forEach((h, i) => { const k = sm(t, .2 + i * .2, .7 + i * .2); box(g, -42 + i * 23, 42 - h * k, 15, h * k, 2); }); }, down(g, t) { line(g, [-46, 44], [46, 44]); [80, 56, 38, 18].forEach((h, i) => { const k = sm(t, .2 + i * .2, .7 + i * .2); box(g, -42 + i * 23, 42 - h * k, 15, h * k, 2); }); },
  trophy(g) { g.beginPath(); g.moveTo(-28, -44); g.lineTo(28, -44); g.quadraticCurveTo(28, 6, 0, 10); g.quadraticCurveTo(-28, 6, -28, -44); g.fill(); g.stroke(); g.beginPath(); g.arc(-32, -28, 13, .5, 5); g.stroke(); g.beginPath(); g.arc(32, -28, 13, -1.9, 2.6); g.stroke(); line(g, [0, 10], [0, 30]); box(g, -22, 30, 44, 13, 3); },
  brain(g, t) { for (const s of [-1, 1]) { g.beginPath(); g.moveTo(0, -38); g.bezierCurveTo(s * 30, -52, s * 52, -22, s * 42, 0); g.bezierCurveTo(s * 52, 24, s * 24, 46, 0, 36); g.fill(); g.stroke(); g.beginPath(); g.arc(s * 20, -14, 10, 0, 4); g.stroke(); g.beginPath(); g.arc(s * 22, 14, 9, 2, 6); g.stroke(); } line(g, [0, -38], [0, 36]); }, idea(g, t) { ring(g, 0, -10, 27); box(g, -12, 20, 24, 20, 4); for (let i = 0; i < 7; i++) { const a = Math.PI + i * Math.PI / 6, r = 40 + Math.sin(t * 6) * 3; line(g, [Math.cos(a) * 36, -10 + Math.sin(a) * 36], [Math.cos(a) * r * 1.2, -10 + Math.sin(a) * r * 1.2]); } },
  food(g, t) { g.beginPath(); g.arc(0, 4, 40, 0, Math.PI); g.closePath(); g.fill(); g.stroke(); line(g, [-22, 46], [22, 46]); for (const i of [-1, 0, 1]) { g.beginPath(); for (let k = 0; k < 9; k++) g.lineTo(i * 16 + Math.sin(k * .9 + t * 3 + i) * 4, -8 - k * 5); g.stroke(); } }, gift(g) { box(g, -38, -10, 76, 52, 4); box(g, -44, -26, 88, 18, 4); line(g, [0, -26], [0, 42]); g.beginPath(); g.ellipse(-14, -36, 14, 8, .5, 0, TAU); g.stroke(); g.beginPath(); g.ellipse(14, -36, 14, 8, -.5, 0, TAU); g.stroke(); },
  key(g) { ring(g, -26, 0, 19); line(g, [-7, 0], [46, 0], [46, 15]); line(g, [30, 0], [30, 12]); }, lock(g) { g.beginPath(); g.arc(0, -10, 21, Math.PI, 0); g.stroke(); line(g, [-21, -10], [-21, 0]); line(g, [21, -10], [21, 0]); box(g, -32, 0, 64, 44, 7); ring(g, 0, 20, 5); },
  camera(g, t) { box(g, -46, -24, 92, 62, 9); box(g, -16, -38, 32, 14, 4); ring(g, 0, 7, 21); ring(g, 0, 7, 11); if (t % 1 < .5) ring(g, 34, -12, 3); }, fire(g, t) { const f = Math.sin(t * 11) * 5; g.beginPath(); g.moveTo(0, 44); g.bezierCurveTo(-52, 38, -34, -8, -16 + f, -20); g.bezierCurveTo(-14, -6, -6, -4, -4, -8); g.bezierCurveTo(-10, -30, 6 + f, -44, 8, -48); g.bezierCurveTo(12, -20, 40, -10, 34, 18); g.bezierCurveTo(30, 40, 12, 44, 0, 44); g.fill(); g.stroke(); },
  star(g) { shape(g, ...Array.from({ length: 10 }, (_, i) => { const r = i % 2 ? 20 : 47, a = i * Math.PI / 5; return [Math.sin(a) * r, -Math.cos(a) * r]; })); }, question(g) { write(g, '?', 0, 8, 120); }, warning(g) { shape(g, [0, -44], [48, 40], [-48, 40]); write(g, '!', 0, 14, 60); },
  bag(g) { box(g, -34, -24, 68, 66, 14); g.beginPath(); g.arc(0, -26, 15, Math.PI, 0); g.stroke(); box(g, -20, 8, 40, 24, 6); }, laptop(g, t) { box(g, -38, -36, 76, 54, 5); shape(g, [-50, 34], [-40, 20], [40, 20], [50, 34]); for (let i = 0; i < 3; i++) line(g, [-28, -24 + i * 12], [-28 + 16 + (t * 40 + i * 13) % 36, -24 + i * 12]); },
  globe(g, t) { ring(g, 0, 0, 44); for (let i = 0; i < 4; i++) { const x = Math.cos(t * .8 + i * Math.PI / 4) * 44; g.beginPath(); g.ellipse(0, 0, Math.abs(x), 44, 0, x > 0 ? -Math.PI / 2 : Math.PI / 2, x > 0 ? Math.PI / 2 : Math.PI * 1.5); g.stroke(); } line(g, [-44, 0], [44, 0]); line(g, [-38, -22], [38, -22]); line(g, [-38, 22], [38, 22]); }, plane(g) { g.rotate(-.35); shape(g, [48, 0], [20, -8], [-4, -44], [-14, -44], [-4, -8], [-32, -6], [-44, -20], [-50, -20], [-44, 0], [-50, 20], [-44, 20], [-32, 6], [-4, 8], [-14, 44], [-4, 44], [20, 8]); },
  medicine(g) { g.rotate(.7); box(g, -46, -17, 92, 34, 17); line(g, [0, -17], [0, 17]); }, ring(g) { ring(g, 0, 14, 28); shape(g, [-12, -16], [-19, -30], [-10, -42], [10, -42], [19, -30], [12, -16]); }, target(g, t) { ring(g, 0, 0, 44); ring(g, 0, 0, 27); ring(g, 0, 0, 10); const k = 1 - sm(t, .3, .7); line(g, [2 + k * 90, -2 - k * 90], [36 + k * 90, -36 - k * 90]); },
  chat(g, t) { shape(g, [-46, -36], [46, -36], [46, 18], [-8, 18], [-26, 40], [-26, 18], [-46, 18]); for (const i of [-1, 0, 1]) ring(g, i * 20, -9 + Math.sin(t * 6 + i) * 4, 4); },
};
const GLOW = { gussa: '245,60,45', jalan: '245,60,45', darr: '120,140,255', khushi: '250,205,130', udaasi: '150,170,215' };
const METER = { gussa: ['गुस्सा', 'ANGER'], jalan: ['जलन', 'JEALOUSY'], darr: ['डर', 'FEAR'], khushi: ['खुशी', 'JOY'], udaasi: ['उदासी', 'SADNESS'] };

export function makeScenes({ ctx, W, H, S, helpers, files }) {
  const { character, lightGlow, text, progress } = helpers, tall = H > W * 1.1, U = Math.min(W, H) / 720, sheets = new Map(), pictures = new Map();
  let hindi = false;

  function sheet(place) {
    if (sheets.has(place)) return sheets.get(place);
    const scale = .5, raw = new OffscreenCanvas(1600 * scale, 900 * scale), g = raw.getContext('2d'), c = LIGHT[place]; g.scale(scale, scale);
    const sky = g.createLinearGradient(0, 0, 0, 640); sky.addColorStop(0, c[0]); sky.addColorStop(1, c[1]); g.fillStyle = sky; g.fillRect(0, 0, 1600, 900);
    const lamps = []; PAINT[place]((x, y, w, h, color, r = 0) => { g.fillStyle = color; g.beginPath(); g.roundRect(x, y, w, h, r); g.fill(); }, (x, y, r) => lamps.push([x, y, r]));
    const floor = g.createLinearGradient(0, 640, 0, 900); floor.addColorStop(0, c[2]); floor.addColorStop(1, '#050508'); g.fillStyle = floor; g.fillRect(0, 645, 1600, 255);
    g.globalCompositeOperation = 'screen';
    for (const [x, y, r] of lamps) { const l = g.createRadialGradient(x, y, 0, x, y, r); l.addColorStop(0, `rgba(${c[3]},.8)`); l.addColorStop(.25, `rgba(${c[3]},.3)`); l.addColorStop(1, `rgba(${c[3]},0)`); g.fillStyle = l; g.fillRect(x - r, y - r, r * 2, r * 2); }
    const out = new OffscreenCanvas(raw.width, raw.height), o = out.getContext('2d'); o.filter = 'blur(4px)'; o.drawImage(raw, -8, -6, raw.width + 16, raw.height + 12);
    out.lamps = lamps; if (sheets.size > 5) sheets.delete(sheets.keys().next().value); sheets.set(place, out); return out;
  }
  const cover = (img, zoom, dx, dy) => { const k = Math.max(W / img.width, H / img.height) * zoom, w = img.width * k, h = img.height * k; ctx.drawImage(img, (W - w) / 2 + dx * (w - W) / 2, (H - h) / 2 + dy * (h - H) / 2, w, h); };
  const shade = (a, b) => { const g = ctx.createLinearGradient(0, 0, 0, H); g.addColorStop(0, `rgba(0,0,0,${a})`); g.addColorStop(.35, 'rgba(0,0,0,0)'); g.addColorStop(.6, 'rgba(0,0,0,0)'); g.addColorStop(1, `rgba(0,0,0,${b})`); ctx.fillStyle = g; ctx.fillRect(0, 0, W, H); };

  function motes(s, t, color, n = 26) {      // slow light dust keeps every moment alive
    ctx.save(); ctx.globalCompositeOperation = 'screen';
    for (let i = 0; i < n; i++) { const a = i * 7 + s.i * 31, r = (3 + rnd(a) * 15) * U, x = ((rnd(a + 1) * 1.2 + t * (.012 + rnd(a + 2) * .03) * (i % 2 ? 1 : -1)) % 1.2 + 1.2) % 1.2 - .1, y = ((rnd(a + 3) * 1.2 - t * (.02 + rnd(a + 4) * .04)) % 1.2 + 1.2) % 1.2 - .1; ctx.fillStyle = `rgba(${color},${.07 + .13 * (.5 + .5 * Math.sin(t * 1.7 + a))})`; ctx.beginPath(); ctx.arc(x * W, y * H, r, 0, TAU); ctx.fill(); }
    ctx.restore();
  }
  function weather(s, t) {
    if (s.mood === 'udaasi' && ['street', 'road', 'balcony', 'dark', 'park', 'village'].includes(s.place)) { ctx.save(); ctx.strokeStyle = 'rgba(170,195,255,.28)'; ctx.lineWidth = 2 * U; ctx.beginPath(); for (let i = 0; i < 90; i++) { const x = rnd(i) * W * 1.1, y = ((rnd(i + 200) + t * (1.3 + rnd(i + 90) * .5)) % 1.1) * H; ctx.moveTo(x, y); ctx.lineTo(x - 5 * U, y + 26 * U); } ctx.stroke(); ctx.restore(); }
    if (s.place === 'road' || s.place === 'street') for (let i = 0; i < 3; i++) { const x = ((rnd(i + s.i) + t * (.16 + i * .06)) % 1.4 - .2) * W, y = H * (.7 + i * .012); lightGlow(x, y, 60 * U, i % 2 ? 'rgba(255,90,60,1)' : 'rgba(255,235,190,1)', .8); }
  }
  function screen(s, t) {                    // a phone with a feed that keeps scrolling
    const h = H * (tall ? .5 : .74), w = h * .5, x = tall ? W / 2 : W * (s.i % 2 ? .28 : .72), y = H * (tall ? .4 : .44);
    ctx.save(); ctx.translate(x, y); ctx.rotate(Math.sin(t * .9) * .03 + (s.i % 2 ? -.05 : .05)); lightGlow(0, 0, h * .75, 'rgba(150,130,255,1)', .5);
    ctx.fillStyle = '#0a0a10'; ctx.strokeStyle = '#8d86c8'; ctx.lineWidth = 3 * U; ctx.beginPath(); ctx.roundRect(-w / 2, -h / 2, w, h, w * .12); ctx.fill(); ctx.stroke(); ctx.beginPath(); ctx.roundRect(-w * .44, -h * .47, w * .88, h * .94, w * .09); ctx.clip(); ctx.fillStyle = '#161528'; ctx.fillRect(-w, -h, w * 2, h * 2);
    const card = h * .42, off = (t * .22 + sm(t % 1.6, 1, 1.5) + Math.floor(t / 1.6)) * card;
    for (let i = -1; i < 4; i++) { const n = Math.floor(off / card) + i, top = -h * .47 + n * card - off; ctx.fillStyle = `hsl(${(n * 67 + s.i * 40) % 360 + 360} 45% 42%)`; ctx.beginPath(); ctx.roundRect(-w * .4, top + 8 * U, w * .8, card * .62, 8 * U); ctx.fill(); ctx.fillStyle = 'rgba(255,255,255,.75)'; ctx.beginPath(); ctx.moveTo(-10 * U, top + card * .24); ctx.lineTo(14 * U, top + card * .34); ctx.lineTo(-10 * U, top + card * .44); ctx.fill(); ctx.fillStyle = '#ff4a6a'; ctx.beginPath(); ctx.arc(-w * .34, top + card * .78, 8 * U * (1 + .2 * Math.sin(t * 6 + n)), 0, TAU); ctx.fill(); ctx.fillStyle = 'rgba(255,255,255,.35)'; ctx.fillRect(-w * .26, top + card * .75, w * (.3 + rnd(n) * .3), 7 * U); }
    ctx.restore(); return tall ? null : x < W / 2 ? 1 : -1;
  }
  function prop(name, x, y, size, t, glow) {
    const k = progress(t, .35, .4, 'back'); if (k <= 0) return;
    ctx.save(); ctx.translate(x, y + Math.sin(t * 1.8) * 7 * U); ctx.rotate(Math.sin(t * 1.3) * .05); lightGlow(0, 0, size * 1.25, `rgba(${glow},1)`, .42 * clamp(k)); ctx.scale(size / 100 * k, size / 100 * k);
    ctx.lineCap = ctx.lineJoin = 'round'; ctx.fillStyle = 'rgba(8,8,12,.88)'; ctx.strokeStyle = `rgb(${glow})`; ctx.lineWidth = 4.5; ctx.shadowColor = `rgba(${glow},.9)`; ctx.shadowBlur = 14 * S; PROP[name](ctx, t); ctx.restore();
  }
  function meter(s, t, shots, side) {
    const prev = shots[s.i - 1], before = prev?.mood === s.mood ? .82 : .18, k = lerp(before, .86, sm(t, .3, 1.5)) + Math.sin(t * 5) * .015, h = H * (tall ? .2 : .36), w = 18 * U, x = side > 0 ? W - 62 * U : 62 * U, y = H * (tall ? .3 : .26), c = GLOW[s.mood];
    ctx.save(); ctx.fillStyle = 'rgba(0,0,0,.6)'; ctx.strokeStyle = 'rgba(255,255,255,.75)'; ctx.lineWidth = 2.5 * U; ctx.beginPath(); ctx.roundRect(x - w / 2, y, w, h, w / 2); ctx.fill(); ctx.stroke(); lightGlow(x, y + h, 60 * U, `rgb(${c})`, .7);
    ctx.fillStyle = `rgb(${c})`; ctx.beginPath(); ctx.roundRect(x - w / 2 + 4 * U, y + h * (1 - k), w - 8 * U, h * k, w / 2); ctx.fill(); ctx.beginPath(); ctx.arc(x, y + h + 6 * U, 19 * U, 0, TAU); ctx.fill(); ctx.stroke(); ctx.restore();
    text(METER[s.mood][hindi ? 0 : 1], x, y - 26 * U, { size: (hindi ? 32 : 20) * U, outline: 4 * U, maxWidth: 110 * U });
  }

  function draw(s, t) {
    const shots = arguments[2], p = t / s.d;
    if (s.picture && pictures.get(s.picture)) { const img = pictures.get(s.picture), d = s.i % 2 ? 1 : -1; cover(img, 1.08 + p * .12 + t * .008, d * lerp(-.7, .7, p), lerp(.3, -.3, p) * d); shade(.25, .7); motes(s, t, '255,240,210', 16); return big(s, t); }
    if (!PAINT[s.place]) { const c = GLOW[s.mood] || '255,190,110'; ctx.fillStyle = '#060608'; ctx.fillRect(0, 0, W, H); lightGlow(W / 2, H * .46, W * .42, `rgb(${c})`, .16 + .05 * Math.sin(t * 1.5)); motes(s, t, c, 34); return big(s, t); }
    const img = sheet(s.place), glow = GLOW[s.mood] || LIGHT[s.place][3], prev = shots[s.i - 1], same = prev?.place === s.place ? s.i % 3 : 0, zoom = [1.12, 1.42, 1.26][same] + p * .09 + t * .006, side = s.i % 2 ? 1 : -1;
    cover(img, zoom, side * (.15 + same * .3) + Math.sin(t * .35) * .12 + (s.walk ? -side * t * .12 : 0), .55 - same * .2);
    if (s.mood) { ctx.fillStyle = `rgba(${glow},.1)`; ctx.fillRect(0, 0, W, H); }
    shade(.35, .75); weather(s, t);
    const pull = s.place === 'phone' ? screen(s, t) : null;
    // framing changes from shot to shot: medium, close, wide
    const crowd = s.who === 'crowd', both = s.with && !crowd; let size = (tall ? [2.25, 2.75, 1.95] : [2.0, 2.6, 1.7])[(s.i * 2 + same) % 3] * U * (1 + p * .05), raw = [2.25, 2.75, 1.95][(s.i * 2 + same) % 3];
    const TALL = { papa: 1.1, khanna: 1.2, rakesh: 1.12, boss: 1.08, dadu: 1.05, aman: 1.1 }, feet = H * (tall ? .84 : .93) + ((tall ? raw : size / U) > 2.4 ? 150 * U : 0) * (tall ? .7 : 1);
    // heads stay inside the picture, and two people side by side do not cover each other
    size = Math.min(size, (feet - H * .05) / (305 * Math.max(TALL[s.who] || 1, both ? TALL[s.with] || 1 : 1)), (tall ? both ? 1.85 : crowd ? 1.7 : 9 : both ? 1.85 : crowd ? 1.55 : 9) * U * (1 + p * .05));
    const at = pull ?? side, two = both, x = crowd ? W / 2 : tall ? W * (two ? .3 : .5) : W * (.5 - at * (two ? .19 : s.prop || s.big ? .17 : .05)), stroll = s.walk ? (p - .5) * W * .3 : Math.sin(t * .5) * 5 * U, mood = s.mood;
    const person = (name, px, o, k = 1) => { ctx.save(); ctx.translate(px, feet); ctx.rotate(Math.sin(t * 1.1 + px) * .008); ctx.translate(-px, -feet); character(name, px, feet, { t: t + px * .01, scale: size * k, mood, plain: !mood, ...o }); ctx.restore(); };
    if (crowd) for (const [dx, k, i] of [[-.36, .72, 0], [.36, .74, 1], [-.2, .85, 2], [.21, .84, 3], [0, .95, 4]]) person('extra', W * (.5 + dx * (tall ? 1.1 : .9)) + Math.sin(t * .8 + i) * 6 * U, { face: dx > 0 ? -1 : 1, t: t + i * .7, talk: i % 2 === 0 && t % 2 < 1.4 }, k);
    else {
      const dir = s.walk ? (tall ? 1 : at) : two || s.prop ? (tall ? 1 : at) : side;
      const talking = s.talk && t > s.voiceAt && t < s.voiceAt + s.v;
      if (two) person(s.with, tall ? W * .73 : W * (.5 + at * .19), { face: tall ? -1 : -at, mood: s.talk ? undefined : mood }, .94);
      person(s.who || 'rohan', x + stroll * (s.walk ? dir : 1), { face: dir, walk: !!s.walk, talk: talking });
    }
    motes(s, t, glow);
    if (s.prop && PROP[s.prop] && !((two || crowd) && s.big) && !(s.place === 'phone' && s.prop === 'phone')) { const z = (tall ? 190 : 185) * U; if (tall) prop(s.prop, W * (two ? .5 : s.i % 2 ? .76 : .24), H * .2, z, t, glow); else prop(s.prop, two || crowd ? W / 2 : W * (.5 + at * .24), H * (crowd ? .13 : two ? .24 : s.big ? .5 : .4), z * (crowd ? .7 : two ? .8 : 1.15), t, glow); }
    if (s.mood) meter(s, t, shots, tall ? 1 : -at);
    big(s, t, tall || two || crowd ? 0 : at, two || crowd);
    ctx.fillStyle = `rgba(0,0,0,${1 - sm(t, 0, .22)})`; if (t < .22) ctx.fillRect(0, 0, W, H);
  }
  function big(s, t, side = 0, top) {
    if (!s.big) return; const black = !PAINT[s.place] && !s.picture, k = progress(t, black ? .2 : .45, black ? .7 : .4, 'back');
    text(s.big, black ? W / 2 : W * (.5 + side * .24), black ? H * .46 : H * (side ? .2 : top ? .13 : tall ? .2 : .36), { size: (black ? tall ? 150 : 170 : tall ? 104 : 118) * U, weight: 800, color: black ? '#fff' : '#ffd91a', outline: black ? 0 : 9 * U, alpha: clamp(k), scale: lerp(.75, 1, k) * (1 + t * .008), maxWidth: W * (side ? .42 : .88) });
  }
  return {
    draw,
    // one sentence on black, in the narration font
    line(s, t) {
      ctx.save(); const size = (tall ? 46 : 54) * U; ctx.font = `700 ${size}px "Martel", "Baloo 2"`; const rows = ['']; for (const w of s.say.split(/\s+/)) { const next = (rows.at(-1) + ' ' + w).trim(); if (ctx.measureText(next).width > W * .8) rows.push(w); else rows[rows.length - 1] = next; } ctx.restore();
      rows.forEach((r, i) => text(r, W / 2, H * (s.big ? .68 : .46) + (i - (rows.length - 1) / 2) * size * 1.6, { size, weight: 700, family: 'Martel', alpha: sm(t, s.voiceAt * .6 + i * s.v / rows.length * .8, s.voiceAt * .6 + i * s.v / rows.length * .8 + .6) * (1 - sm(t, s.d - .3, s.d)), scale: 1 + t * .006 }));
    },
    fade(k) { if (k > 0) { ctx.fillStyle = `rgba(0,0,0,${k})`; ctx.fillRect(0, 0, W, H); } },
    async load(shots) {
      hindi = shots.some(s => /[\u0900-\u097f]/.test(s.say || '')); const known = Object.keys(LIGHT).concat('black');
      for (const s of shots) if (s.type === 'scene') {
        s.place ||= 'room'; if (!known.includes(s.place)) throw new Error(`Shot ${s.i + 1}: place "${s.place}" does not exist. Use one of: ${known.join(', ')}`); if (s.mood && !METER[s.mood]) throw new Error(`Shot ${s.i + 1}: mood "${s.mood}" does not exist. Use one of: ${Object.keys(METER).join(', ')}`); if (s.prop && !PROP[s.prop]) throw new Error(`Shot ${s.i + 1}: object "${s.prop}" does not exist`);
        if (s.picture && !pictures.has(s.picture)) { const b = files[s.picture.replace(/^file:/, '')]; if (!b) throw new Error(`Shot ${s.i + 1}: the picture "${s.picture.replace(/^file:/, '')}" is missing`); pictures.set(s.picture, await createImageBitmap(new Blob([b]))); }
      }
    },
  };
}
