/* Rekha Studio — code-drawn hands. Real or cartoon, left or right, sleeve or bare arm, male or female, 6 skin tones,
   and the tool in the hand (marker, chalk, pen, pencil, brush, glass marker, eraser). Each variant is an SVG turned into an image.
   The pen tip sits at TIP in the image; the arm runs off to the bottom-right. */
'use strict';
const HANDS = (() => {
  const VB = [1300, 1050], TIP = [130, 130], ANG = 37;
  const SKINS = ['#f3d3b8', '#e9b892', '#d39a6a', '#b07a4f', '#87573a', '#5c3a25'];
  const shade = (h, k) => { const [r, g, b] = hexToRgb(h); const f = v => clamp(Math.round(v * k), 0, 255).toString(16).padStart(2, '0'); return '#' + f(r) + f(g) + f(b); };
  function tool(kind, ink) {
    const inkC = ink || '#1f1f22';
    switch (kind) {
      case 'chalk': return `<path d="M0 0 L14 -9 L96 -10 L100 10 L14 9 Z" fill="#f4f1e6" stroke="#c9c4b4" stroke-width="2"/><path d="M0 0 L14 -9 L14 9 Z" fill="#ffffff" opacity=".9"/>`;
      case 'pen': return `<path d="M0 0 L26 -6 L26 6 Z" fill="#c8ccd2"/><rect x="24" y="-9" width="240" height="18" rx="8" fill="#2c3440"/><rect x="200" y="-11" width="12" height="22" rx="3" fill="#c8ccd2"/>`;
      case 'pencil': return `<path d="M0 0 L16 -5 L16 5 Z" fill="#333"/><path d="M14 -6 L44 -14 L44 14 L14 6 Z" fill="#e8c8a0"/><rect x="44" y="-14" width="210" height="28" fill="#f2c12e"/><path d="M44 -5 H254 M44 5 H254" stroke="#d9a71e" stroke-width="3"/><rect x="254" y="-14" width="22" height="28" fill="#c9cdd2"/><rect x="276" y="-14" width="26" height="28" rx="6" fill="#f08aa0"/>`;
      case 'brush': return `<path d="M0 0 C10 -10 30 -14 52 -12 L52 12 C30 14 10 10 0 0 Z" fill="${inkC}"/><rect x="50" y="-12" width="34" height="24" fill="#c9cdd2"/><path d="M84 -10 L300 -6 L300 6 L84 10 Z" fill="#a0703f"/>`;
      case 'neon': return `<circle cx="4" cy="0" r="10" fill="${inkC}" opacity=".35"/><path d="M0 0 L22 -9 L22 9 Z" fill="${inkC}"/><rect x="20" y="-15" width="230" height="30" rx="10" fill="#eef1f5"/><rect x="190" y="-17" width="62" height="34" rx="10" fill="${inkC}"/>`;
      case 'eraser': return `<g transform="rotate(-${ANG})"><rect x="-110" y="-34" width="200" height="70" rx="12" fill="#3b4048" stroke="#22262b" stroke-width="3"/><rect x="-110" y="16" width="200" height="22" rx="7" fill="#e4ddcc" stroke="#b8b09c" stroke-width="2"/></g>`;
      default: return `<path d="M0 0 L22 -9 L22 9 Z" fill="${inkC}"/><rect x="20" y="-15" width="230" height="30" rx="10" fill="#f3f4f6" stroke="#c3c7cd" stroke-width="2"/><rect x="186" y="-17" width="66" height="34" rx="10" fill="${inkC}"/><rect x="60" y="-6" width="80" height="12" rx="6" fill="#d8dce1"/>`;
    }
  }
  function svg(o) {
    const real = o.kind !== 'cartoon', fem = o.gender === 'female', glove = o.kind === 'cartoon' && o.glove;
    const skin = glove ? '#ffffff' : (SKINS[o.skin | 0] || SKINS[1]), sk2 = shade(skin, 0.86), sk3 = shade(skin, 0.72), line = real ? shade(skin, 0.6) : '#1b1b1b', lw = real ? 3 : 9;
    const er = o.tool === 'eraser', w = fem ? 0.88 : 1;   // slimmer hand for female
    const sleeveC = o.sleeveColor || '#3f6fb5', sleeve = o.sleeve !== 'none';
    const grad = real ? `<defs><linearGradient id="sk" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${shade(skin, 1.06)}"/><stop offset=".55" stop-color="${skin}"/><stop offset="1" stop-color="${sk2}"/></linearGradient><linearGradient id="sl" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${shade(sleeveC, 1.15)}"/><stop offset="1" stop-color="${shade(sleeveC, 0.78)}"/></linearGradient></defs>` : '';
    const F = real ? 'url(#sk)' : skin, SL = real ? 'url(#sl)' : sleeveC;
    const st = `stroke="${line}" stroke-width="${lw}" stroke-linejoin="round" stroke-linecap="round"`;
    const nail = fem && !glove ? (o.nails || '#d8344a') : (real ? shade(skin, 1.12) : '#ffffff');
    // forearm + sleeve (drawn first, under the hand)
    let arm = `<path d="M330 ${-44 * w} L1500 ${-120 * w} L1500 ${150 * w} L345 ${66 * w} Z" fill="${F}" ${st}/>`;
    if (sleeve) arm += `<path d="M${o.sleeve === 'short' ? 640 : 430} ${-62 * w} L1500 ${-128 * w} L1500 ${158 * w} L${o.sleeve === 'short' ? 655 : 445} ${78 * w} Z" fill="${SL}" ${real ? `stroke="${shade(sleeveC, .6)}" stroke-width="3"` : st}/>` + (o.sleeve === 'short' ? '' : `<path d="M430 ${-62 * w} L470 ${-65 * w} L486 ${82 * w} L445 ${78 * w} Z" fill="${shade(sleeveC, .85)}" ${real ? '' : st}/>`);
    else if (!fem && real && o.watch !== false) arm += `<path d="M372 ${-50 * w} L420 ${-53 * w} L432 ${72 * w} L384 ${70 * w} Z" fill="#2d3138"/><rect x="380" y="${-18 * w}" width="44" height="40" rx="8" fill="#c9ced6" stroke="#2d3138" stroke-width="4"/>`;
    else if (fem && real) arm += `<path d="M376 ${-50 * w} C392 ${-52 * w} 400 ${-52 * w} 408 ${-52 * w} L420 ${72 * w} L392 ${70 * w} Z" fill="#e2b33a" opacity=".95"/>`;
    // the hand itself, in the pen's frame (tip at 0,0, pen along +x)
    let hand = '';
    if (er) {
      hand = `<path d="M40 ${44 * w} C70 ${40 * w} 110 ${52 * w} 150 ${74 * w} L134 ${100 * w} C100 ${86 * w} 64 ${76 * w} 44 ${70 * w} C30 ${66 * w} 28 ${48 * w} 40 ${44 * w} Z" fill="${F}" ${st}/>` +
        `<path d="M-24 ${-46 * w} C40 ${-92 * w} 230 ${-74 * w} 350 ${-42 * w} L362 ${64 * w} C260 ${104 * w} 90 ${84 * w} 6 ${44 * w} C-40 ${24 * w} -56 ${-24 * w} -24 ${-46 * w} Z" fill="${F}" ${st}/>` +
        `<path d="M8 ${-56 * w} q-26 34 -8 76 M40 ${-66 * w} q-22 38 -4 82 M74 ${-70 * w} q-16 38 2 84" fill="none" stroke="${real ? sk3 : '#1b1b1b'}" stroke-width="${real ? 3 : 6}"/>` +
        (real ? `<path d="M190 ${-64 * w} q24 10 52 6 M250 ${-60 * w} q22 8 48 4" fill="none" stroke="${sk3}" stroke-width="3"/>` : '');
    } else {
      const index = real ? `<path d="M74 ${-6 * w} C80 ${-22 * w} 120 ${-30 * w} 160 ${-38 * w} C185 ${-43 * w} 205 ${-46 * w} 214 ${-40 * w} L200 ${-8 * w} C170 ${-6 * w} 120 ${4 * w} 88 ${8 * w} C78 ${9 * w} 70 ${4 * w} 74 ${-6 * w} Z" fill="${F}" ${st}/>`
        : `<path d="M66 ${-4 * w} C66 ${-30 * w} 130 ${-46 * w} 200 ${-52 * w} L206 ${-4 * w} C150 ${4 * w} 110 ${14 * w} 84 ${14 * w} C70 ${14 * w} 66 ${8 * w} 66 ${-4 * w} Z" fill="${F}" ${st}/>`;
      const indexNail = real ? `<path d="M78 ${-8 * w} C82 ${-16 * w} 96 ${-19 * w} 106 ${-18 * w} L104 ${-4 * w} C94 ${-2 * w} 84 ${-1 * w} 78 ${-8 * w} Z" fill="${nail}" stroke="${sk3}" stroke-width="2" opacity="${fem ? 1 : .8}"/>` : (fem && !glove ? `<ellipse cx="86" cy="${-6 * w}" rx="12" ry="9" fill="${nail}" stroke="#1b1b1b" stroke-width="4"/>` : '');
      const thumb = real ? `<path d="M96 ${14 * w} C104 ${8 * w} 124 ${10 * w} 150 ${20 * w} C172 ${28 * w} 196 ${40 * w} 204 ${52 * w} L172 ${70 * w} C150 ${56 * w} 118 ${42 * w} 100 ${34 * w} C88 ${30 * w} 86 ${20 * w} 96 ${14 * w} Z" fill="${F}" ${st}/>`
        : `<path d="M90 ${18 * w} C100 ${4 * w} 150 ${14 * w} 206 ${44 * w} L176 ${82 * w} C140 ${60 * w} 100 ${50 * w} 92 ${40 * w} C84 ${32 * w} 84 ${26 * w} 90 ${18 * w} Z" fill="${F}" ${st}/>`;
      const thumbNail = real ? `<path d="M98 ${17 * w} C106 ${14 * w} 116 ${16 * w} 122 ${20 * w} L116 ${32 * w} C108 ${30 * w} 100 ${28 * w} 98 ${17 * w} Z" fill="${nail}" stroke="${sk3}" stroke-width="2" opacity="${fem ? 1 : .8}"/>` : '';
      const curls = real ? `<path d="M168 ${40 * w} C180 ${30 * w} 214 ${36 * w} 232 ${52 * w} C246 ${64 * w} 262 ${74 * w} 270 ${88 * w} C250 ${100 * w} 220 ${100 * w} 196 ${88 * w} C176 ${78 * w} 160 ${60 * w} 168 ${40 * w} Z" fill="${sk2}" ${st}/><path d="M196 ${60 * w} q20 14 44 18 M214 ${46 * w} q16 10 30 26" fill="none" stroke="${sk3}" stroke-width="3"/>`
        : `<path d="M160 ${40 * w} C190 ${26 * w} 250 ${50 * w} 276 ${92 * w} C240 ${116 * w} 180 ${104 * w} 160 ${70 * w} Z" fill="${F}" ${st}/><path d="M194 ${66 * w} q30 18 60 20" fill="none" ${st}/>`;
      const back = real ? `<path d="M150 ${-22 * w} C176 ${-52 * w} 236 ${-66 * w} 292 ${-60 * w} C318 ${-57 * w} 338 ${-50 * w} 350 ${-42 * w} L362 ${64 * w} C332 ${84 * w} 288 ${100 * w} 246 ${94 * w} C214 ${88 * w} 182 ${70 * w} 168 ${46 * w} Z" fill="${F}" ${st}/>`
        : `<path d="M140 ${-26 * w} C180 ${-70 * w} 300 ${-78 * w} 352 ${-46 * w} L366 ${70 * w} C300 ${110 * w} 200 ${100 * w} 160 ${50 * w} Z" fill="${F}" ${st}/>`;
      const knuckles = real ? `<path d="M222 ${-56 * w} q12 9 4 22 M262 ${-60 * w} q12 9 4 22 M296 ${-56 * w} q10 9 3 20" fill="none" stroke="${sk3}" stroke-width="3" opacity=".8"/><path d="M178 ${-30 * w} C210 ${-20 * w} 232 ${-6 * w} 240 ${16 * w}" fill="none" stroke="${sk2}" stroke-width="6" opacity=".5"/>`
        : (glove ? `<path d="M230 ${-40 * w} q20 30 16 70 M270 ${-44 * w} q20 30 18 70 M310 ${-40 * w} q16 30 16 64" fill="none" stroke="#1b1b1b" stroke-width="6"/>` : '');
      hand = curls + thumb + thumbNail + index + indexNail + back + knuckles;
    }
    const body = `${arm}${tool(o.tool, o.ink)}${hand}`;
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${VB[0]} ${VB[1]}" width="${VB[0]}" height="${VB[1]}">${grad}<g transform="translate(${TIP[0]} ${TIP[1]}) rotate(${ANG})">${body}</g></svg>`;
  }
  const cache = new Map();
  function key(o) { return [o.kind, o.gender, o.skin, o.sleeve, o.sleeveColor, o.tool, o.ink, o.glove ? 1 : 0, o.nails || ''].join('|'); }
  function get(o) {
    if (!o || o.kind === 'none') return null;
    const k = key(o); let e = cache.get(k);
    if (!e) { const img = new Image(); e = { img, ready: false }; img.onload = () => { e.ready = true; if (window.onHandReady) window.onHandReady(); }; img.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svg(o)); cache.set(k, e); }
    return e.ready ? e.img : null;
  }
  // draw the hand with its pen tip at (x, y); size = frame height share; side = 'left' mirrors it
  function draw(ctx, o, x, y, scale, wob = 0) {
    const img = get(o); if (!img) return;
    const s = scale / 420;   // ≈ 420 image units from tip to wrist
    ctx.save(); ctx.translate(x, y); if (o.side === 'left') ctx.scale(-1, 1); ctx.rotate(wob); ctx.scale(s, s);
    ctx.shadowColor = 'rgba(0,0,0,0.22)'; ctx.shadowBlur = 24 * s * 10; ctx.shadowOffsetX = 10; ctx.shadowOffsetY = 14;
    ctx.drawImage(img, -TIP[0], -TIP[1]);
    ctx.restore();
  }
  const KINDS = { real: 'Real hand', cartoon: 'Cartoon hand', none: 'No hand' };
  const TOOLS = { auto: 'Match the board', marker: 'Marker', chalk: 'Chalk', pen: 'Pen', pencil: 'Pencil', brush: 'Brush', neon: 'Glass marker' };
  return { get, draw, svg, SKINS, KINDS, TOOLS };
})();
