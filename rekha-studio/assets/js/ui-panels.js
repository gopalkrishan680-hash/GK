/* Rekha Studio — panels: library (scenes, people, props, text, uploads, audio), layers, item, scene, video settings, character builder, custom draw path */
'use strict';
/* ---------------- thumbnails ---------------- */
const thumbCache = new Map();
function vecThumb(v, S = 96, ink = '#222') {
  const c = document.createElement('canvas'); c.width = c.height = S; const x = c.getContext('2d'); if (!v) return c;
  const [x0, y0, x1, y1] = v.box, k = (S - 8) / Math.max(x1 - x0, y1 - y0);
  x.translate(S / 2, S / 2); x.scale(k, k); x.translate(-(x0 + x1) / 2, -(y0 + y1) / 2);
  x.lineWidth = Math.max(0.6, 1.7 / k); x.strokeStyle = ink; x.lineCap = 'round'; x.lineJoin = 'round';
  for (const p of v.parts) { if (p.fill && p.path) { x.fillStyle = p.fill; x.fill(p.path); } for (const s of p.strokes) { x.beginPath(); for (let i = 0; i < s.pts.length; i += 2) i ? x.lineTo(s.pts[i], s.pts[i + 1]) : x.moveTo(s.pts[i], s.pts[i + 1]); x.stroke(); } }
  return c;
}
function thumbURL(key, make) { if (thumbCache.has(key)) return thumbCache.get(key); const u = make().toDataURL(); thumbCache.set(key, u); return u; }
const propThumb = id => thumbURL('prop:' + id, () => vecThumb(VEC.build('prop:' + id, PROPS[id].parts), 96));
const charThumb = ch => thumbURL('char:' + JSON.stringify(ch), () => vecThumb(VEC.build('char:' + JSON.stringify(ch), PEOPLE.make(ch), { step: 0.9, box: [-30, -12, 130, 206] }), 120));
function itemThumb(it) {
  if (it.type === 'prop') return PROPS[it.ref] ? propThumb(it.ref) : '';
  if (it.type === 'char') return charThumb(it.char);
  if (it.type === 'image' || it.type === 'svg') { const im = ASSETS.img(it.ref); return im ? im.src : ''; }
  return '';
}
const itemName = it => it.type === 'text' ? '“' + it.text.s.replace(/[*~]/g, '').slice(0, 40) + '”' : it.type === 'prop' ? (PROPS[it.ref] ? PROPS[it.ref].name : it.ref) : it.type === 'char' ? (it.name || 'Person') + ' · ' + it.char.pose : (ASSETS.get(it.ref) || {}).name || it.type;
const opts = (obj, cur) => Object.entries(obj).map(([k, v]) => `<option value="${k}" ${k === cur ? 'selected' : ''}>${esc(v)}</option>`).join('');
const optsA = (arr, cur) => arr.map(v => `<option value="${esc(v)}" ${v === cur ? 'selected' : ''}>${esc(v)}</option>`).join('');
const FONTS = ['Kalam', 'Caveat', 'Gochi Hand', 'Patrick Hand', 'Indie Flower', 'Shadows Into Light', 'Amatic SC', 'Architects Daughter', 'Permanent Marker', 'Rock Salt', 'Coming Soon', 'Bangers', 'Fredoka', 'Baloo 2', 'Poppins', 'Oswald', 'Teko', 'Lobster', 'Pacifico', 'Special Elite', 'Hind', 'Mukta', 'Khand', 'Rozha One', 'Yatra One', 'Sriracha'];
function allFonts() { return [...FONTS, ...ASSETS.list('font').map(f => f.name)]; }

/* ---------------- adding things ---------------- */
function addItem(it, wx, wy) {
  snap(true); const sc = curScene(), [DW, DH] = ENGINE.dims(S.P);
  it.x = Math.round(wx ?? DW / 2); it.y = Math.round(wy ?? DH / 2);
  if (wx == null) { const n = sc.items.length % 5; it.x += (n - 2) * 40; it.y += (n - 2) * 30; }
  if (it.type !== 'text') it.w = Math.round(Math.min(it.w, (it.type === 'char' ? DH * 0.26 : DW * 0.3)));
  else it.w = Math.round(Math.min(it.w, DW * 0.8));
  sc.items.push(it); S.sel = [it.id]; S.atHead = false; $('#atHead').checked = false;
  changed(); UI.setSide('item'); toast('Added. Drag it on the board, change it in Item.');
}
UI.addFromLib = (d, wx, wy) => {
  if (d.kind === 'prop') addItem(ENGINE.newItem('prop', { ref: d.ref, w: 300 }), wx, wy);
  if (d.kind === 'char') { const it = ENGINE.newItem('char', { w: 260 }); it.char = clone(d.char); it.name = d.name; addItem(it, wx, wy); }
  if (d.kind === 'text') { const it = ENGINE.newItem('text'); Object.assign(it.text, d.text); if (d.w) it.w = d.w; addItem(it, wx, wy); }
  if (d.kind === 'asset') { const a = ASSETS.get(d.id); if (!a) return; addItem(ENGINE.newItem(a.kind === 'svg' ? 'svg' : 'image', { ref: d.id, w: 600 }), wx, wy); }
};
function dragData(el, d) { el.draggable = true; el.addEventListener('dragstart', e => e.dataTransfer.setData('text/rekha', JSON.stringify(d))); el.onclick = () => UI.addFromLib(d); }
UI.deleteSel = () => { if (!S.sel.length) return; snap(true); const sc = curScene(); sc.items = sc.items.filter(i => !S.sel.includes(i.id)); S.sel = []; changed(); };
UI.paste = () => { if (!S.clip) return; snap(true); const items = JSON.parse(S.clip), map = {}; for (const it of items) { it.id = 'i' + uid(); it.x += 30; it.y += 30; if (it.group) it.group = map[it.group] || (map[it.group] = 'g' + uid()); curScene().items.push(it); } S.sel = items.map(i => i.id); S.clip = JSON.stringify(items); changed(); };
UI.group = on => { const items = selItems(); if (on && items.length < 2) return toast('Select two or more items (Shift+click) to group'); snap(true); const g = on ? 'g' + uid() : null; items.forEach(i => i.group = g); changed(); toast(on ? 'Grouped — they move together' : 'Ungrouped'); };

/* ---------------- library ---------------- */
UI.setLib = t => { S.lib = t; $$('#libTabs button').forEach(b => b.classList.toggle('on', b.dataset.t === t)); UI.lib(); };
$$('#libTabs button').forEach(b => b.onclick = () => UI.setLib(b.dataset.t));
let propCat = '', propQ = '', newPose = 'stand', newFace = 'smile';
UI.lib = () => {
  const B = $('#libBody'); if (!S.P) return; const t = S.lib;
  if (t === 'scenes') {
    B.innerHTML = `<p class="muted small">Tap a ready-made scene to add it after scene ${S.scene + 1}. Change the words in Item.</p><button class="btn" id="blankScene" style="width:100%;margin-bottom:8px">+ Blank scene</button><div class="tiles wide" id="scTiles"></div>`;
    $('#blankScene').onclick = () => addScene(ENGINE.newScene());
    const box = $('#scTiles'), [DW, DH] = ENGINE.dims(S.P);
    for (const tpl of TEMPLATES.SCENES) {
      const d = document.createElement('div'); d.className = 'tile wide';
      const sc = TEMPLATES.sceneFrom(tpl.id, S.P), c = document.createElement('canvas'); c.width = 192; c.height = Math.round(192 * DH / DW);
      ENGINE.renderSceneEnd(c.getContext('2d'), c.width, c.height, S.P, sc); d.appendChild(c); d.insertAdjacentHTML('beforeend', esc(tpl.n));
      d.onclick = () => addScene(TEMPLATES.sceneFrom(tpl.id, S.P)); box.appendChild(d);
    }
  }
  if (t === 'people') {
    B.innerHTML = `<button class="btn primary" id="buildChar" style="width:100%">✎ Build your own person</button>
      <div class="f2" style="margin-top:8px"><div class="f"><label>Pose</label><select id="lpPose">${optsA(Object.keys(PEOPLE.POSES), newPose)}</select></div><div class="f"><label>Face</label><select id="lpFace">${optsA(PEOPLE.FACES, newFace)}</select></div></div>
      <div class="tiles" id="pplTiles"></div>`;
    $('#buildChar').onclick = () => charBuilder(null);
    $('#lpPose').onchange = e => { newPose = e.target.value; UI.lib(); }; $('#lpFace').onchange = e => { newFace = e.target.value; UI.lib(); };
    const box = $('#pplTiles'), saved = S.P.people || [];
    for (const [n, o] of [...saved.map(s => [s.name, s.char]), ...PEOPLE.PRESETS]) {
      const ch = { ...o, pose: newPose, face: newFace }, d = document.createElement('div'); d.className = 'tile';
      d.innerHTML = `<img src="${charThumb(ch)}" alt="">${esc(n)}`; dragData(d, { kind: 'char', char: ch, name: n }); box.appendChild(d);
    }
  }
  if (t === 'props') {
    B.innerHTML = `<input type="text" class="lib-search" id="propQ" placeholder="Search ${Object.keys(PROPS).length} drawings… (e.g. money, idea, घर)" value="${esc(propQ)}">
      <select id="propCats" style="margin-bottom:8px"><option value="">All groups</option>${PROP_CATS.map(c => `<option ${propCat === c ? 'selected' : ''}>${c}</option>`).join('')}</select><div class="tiles" id="propTiles"></div>`;
    const fill = () => {
      const box = $('#propTiles'), q = propQ.trim().toLowerCase(); box.innerHTML = '';
      const list = Object.values(PROPS).filter(p => (!propCat || p.cat === propCat) && (!q || q.split(/\s+/).every(w => p.tags.includes(w))));
      for (const p of list) { const d = document.createElement('div'); d.className = 'tile'; d.title = p.name; d.innerHTML = `<img src="${propThumb(p.id)}" alt="">${esc(p.name)}`; dragData(d, { kind: 'prop', ref: p.id }); box.appendChild(d); }
      if (!list.length) box.innerHTML = '<p class="muted small">Nothing found. Try another word, or upload your own picture in Uploads.</p>';
    };
    $('#propQ').oninput = e => { propQ = e.target.value; fill(); };
    $('#propCats').onchange = e => { propCat = e.target.value; fill(); };
    fill();
  }
  if (t === 'text') {
    const styles = [['Big title', { font: 'Permanent Marker', size: 140, weight: 400 }, 0.8], ['Heading', { font: 'Kalam', size: 100, weight: 700 }, 0.7], ['Hand note', { font: 'Caveat', size: 84, weight: 700 }, 0.5], ['Body text', { font: 'Patrick Hand', size: 60, weight: 400, align: 'left' }, 0.5],
      ['Highlight', { font: 'Kalam', size: 92, weight: 700, s: 'Make it *pop*' }, 0.7], ['Comic', { font: 'Bangers', size: 110, weight: 400 }, 0.7], ['Clean', { font: 'Poppins', size: 84, weight: 600 }, 0.7], ['Typewriter', { font: 'Special Elite', size: 70, weight: 400 }, 0.6],
      ['हिंदी शीर्षक', { font: 'Rozha One', size: 120, weight: 400, s: 'आपका *शीर्षक*' }, 0.7], ['हिंदी लिखावट', { font: 'Kalam', size: 90, weight: 700, s: 'यहाँ लिखें' }, 0.6], ['Urdu / Arabic (right to left)', { font: 'Mukta', size: 90, weight: 700, s: 'سلام دنیا', rtl: true }, 0.6]];
    B.innerHTML = `<p class="muted small">Use *stars* for colour 1 and ~waves~ for colour 2 inside the text.</p><div class="list" id="txtStyles"></div><div class="cat">All fonts</div><div class="list" id="txtFonts"></div><button class="btn" id="upFont2" style="width:100%">Upload a font (.ttf / .otf / .woff)</button>`;
    for (const [n, o, w] of styles) { const d = document.createElement('div'); d.className = 'li'; d.style.cursor = 'pointer'; d.innerHTML = `<span style="font-family:'${o.font}';font-size:24px;font-weight:${o.weight}">${esc(n)}</span>`; dragData(d, { kind: 'text', text: { s: o.s || n.replace(/ \(.*/, ''), ...o }, w: Math.round(ENGINE.dims(S.P)[0] * w) }); $('#txtStyles').appendChild(d); }
    for (const f of allFonts()) { const d = document.createElement('div'); d.className = 'li'; d.style.cursor = 'pointer'; d.innerHTML = `<span style="font-family:'${f}';font-size:21px">${esc(f)} · आप</span>`; dragData(d, { kind: 'text', text: { s: 'Your text', font: f, size: 90, weight: 400 } }); $('#txtFonts').appendChild(d); }
    $('#upFont2').onclick = uploadFont;
  }
  if (t === 'uploads') {
    B.innerHTML = `<div class="row"><button class="btn primary grow" id="upImg">Upload picture</button><button class="btn grow" id="upSvg">Upload SVG</button></div><button class="btn" id="upGrid" style="width:100%;margin-top:6px">✂ Cut a grid picture (3×2, 3×3…) into separate pictures</button>
      <p class="muted small">JPG / PNG / WebP pictures draw in by Sweep, or by Smart trace for line art. SVGs draw stroke by stroke like the built-in drawings. Set the draw style in Item.</p>
      <div class="tiles" id="upTiles"></div><div class="sec"><h4>Fonts</h4><div id="upFonts" class="list"></div><button class="btn" id="upFont">Upload a font</button></div>`;
    $('#upImg').onclick = async () => { const fs = await pickFile('image/png,image/jpeg,image/webp,image/gif', true); for (const f of fs || []) { const a = await ASSETS.add('image', f, f.name); if (a.error) toast(a.error); else UI.addFromLib({ kind: 'asset', id: a.id }); } UI.lib(); };
    $('#upSvg').onclick = async () => { const fs = await pickFile('image/svg+xml,.svg', true); for (const f of fs || []) { const a = await ASSETS.add('svg', f, f.name); if (a.error || !a.parts || !a.parts.length) toast('This SVG has no drawable shapes'); else UI.addFromLib({ kind: 'asset', id: a.id }); } UI.lib(); };
    $('#upFont').onclick = uploadFont;
    $('#upGrid').onclick = async () => { if (await PICS.cutToUploads()) UI.lib(); };
    const box = $('#upTiles');
    for (const a of [...ASSETS.list('image'), ...ASSETS.list('svg')]) {
      const d = document.createElement('div'); d.className = 'tile'; d.innerHTML = `<img src="${a.img ? a.img.src : ''}" alt=""><span>${esc(a.name.slice(0, 18))}</span><button class="x" title="Delete">✕</button>`;
      dragData(d, { kind: 'asset', id: a.id });
      d.querySelector('.x').onclick = async e => { e.stopPropagation(); if (usedAsset(a.id)) return toast('This picture is used in a scene. Delete it there first.'); if (!confirm('Delete this upload?')) return; await ASSETS.remove(a.id); UI.lib(); };
      box.appendChild(d);
    }
    if (!box.children.length) box.innerHTML = '<p class="muted small">No uploads yet.</p>';
    for (const f of ASSETS.list('font')) $('#upFonts').insertAdjacentHTML('beforeend', `<div class="li"><span style="font-family:'${esc(f.name)}';font-size:20px">${esc(f.name)}</span></div>`);
  }
  if (t === 'audio') UI.audioLib(B);
};
function usedAsset(id) { for (const sc of S.P.scenes) for (const it of sc.items) if (it.ref === id) return true; return S.P.settings.customImageId === id || S.P.settings.watermark.imageId === id; }
async function uploadFont() {
  const f = await pickFile('.ttf,.otf,.woff,.woff2,font/*'); if (!f) return;
  const name = f.name.replace(/\.[^.]+$/, '').replace(/[^\w -]/g, ' ').trim() || 'My font';
  const a = await ASSETS.add('font', f, name); if (a.error) return toast('Could not read the font: ' + a.error);
  toast('Font added: ' + name); UI.lib(); UI.side();
}
function addScene(sc) { snap(true); S.P.scenes.splice(S.scene + 1, 0, sc); S.scene += 1; S.sel = []; S.atHead = false; sc.name = sc.name && sc.name !== 'Scene' ? sc.name : 'Scene ' + (S.scene + 1); changed(); UI.setSide('scene'); toast('Scene added'); }
UI.addScene = addScene;

/* ---------------- audio library ---------------- */
let prevSrc = null;
UI.audioLib = B => {
  const st = S.P.settings, tr = S.P.audio.tracks;
  B.innerHTML = `<div class="sec" style="border:0;margin:0;padding:0"><h4>Voice-over</h4>
      <div class="row"><button class="btn primary grow" id="recBtn">● Record voice</button><button class="btn grow" id="upAud">Upload sound / voice</button></div>
      <p class="muted small" id="recInfo">The recording is placed at the play-head on the Voice track.</p></div>
    <div class="sec"><h4>Music (made in the app, free to use)</h4><div class="list" id="musList"></div></div>
    <div class="sec"><h4>Your sounds</h4><div class="list" id="audList"></div></div>
    <div class="sec"><h4>Music under the voice</h4><label class="chk"><input type="checkbox" id="duckOn" ${st.duck !== false ? 'checked' : ''}> Make the music quieter while the voice speaks</label></div>
    <div class="sec"><h4>Drawing sounds</h4><label class="chk"><input type="checkbox" id="sfxOn" ${st.drawSound ? 'checked' : ''}> Marker / chalk / eraser sounds</label>
      <div class="f"><label>Sound effect volume</label><input type="range" id="sfxVol" min="0" max="1" step="0.05" value="${st.sfxVol}"></div></div>
    <div class="sec"><h4>Video length</h4><select id="endMode">${opts({ anim: 'End when the drawing ends', audio: 'End when the sound ends', both: 'Whichever is longer' }, st.endMode)}</select></div>`;
  const ml = $('#musList');
  for (const [id, m] of Object.entries(MUSIC.TRACKS)) {
    const d = document.createElement('div'); d.className = 'li'; d.innerHTML = `<button class="btn small" data-p>▶</button><span class="grow">${esc(m.n)} <span class="muted small">${m.bpm} bpm</span></span><button class="btn small" data-a>+ Add</button>`;
    d.querySelector('[data-p]').onclick = async e => { const b = e.target; if (prevSrc) { try { prevSrc.stop(); } catch (_) {} const was = prevSrc.id; prevSrc = null; $$('#musList [data-p]').forEach(x => x.textContent = '▶'); if (was === id) return; } b.textContent = '…'; const buf = await MUSIC.get(id, 16); const ctx = ASSETS.audioCtx(); await ctx.resume(); const s = ctx.createBufferSource(); s.buffer = buf; s.connect(ctx.destination); s.start(); s.id = id; prevSrc = s; b.textContent = '■'; s.onended = () => { if (prevSrc === s) { prevSrc = null; b.textContent = '▶'; } }; };
    d.querySelector('[data-a]').onclick = async () => {
      const pl = plan(); let t = tr.find(x => x.kind === 'music'); snap(true); if (!t) { t = { id: 't' + uid(), name: 'Music', kind: 'music', vol: 0.35, mute: false, clips: [] }; tr.push(t); }
      t.clips = t.clips.filter(c => !c.gen); t.clips.push({ id: 'c' + uid(), gen: id, name: m.n, start: 0, offset: 0, dur: null, fadeIn: 0.5, fadeOut: 2, vol: 1, loop: true });
      if (st.endMode === 'audio') st.endMode = 'both'; changed(); toast('Music added on the Music track. Getting it ready…', 6000);
      await MUSIC.get(id, Math.min(240, Math.max(30, pl.total + 3))); toast('Music ready: ' + m.n); UI.timeline();
    };
    ml.appendChild(d);
  }
  const al = $('#audList');
  for (const a of ASSETS.list('audio')) { const d = document.createElement('div'); d.className = 'li'; d.innerHTML = `<span class="grow">${esc(a.name)} <span class="muted small">${fmtT(a.dur || 0)}</span></span><button class="btn small" data-v>+ Voice</button><button class="btn small" data-m>+ Music</button>`; d.querySelector('[data-v]').onclick = () => placeAudio(a, 'voice'); d.querySelector('[data-m]').onclick = () => placeAudio(a, 'music'); al.appendChild(d); }
  if (!al.children.length) al.innerHTML = '<p class="muted small">Uploaded and recorded sounds show here.</p>';
  $('#upAud').onclick = async () => { const fs = await pickFile('audio/*,.mp3,.wav,.m4a,.ogg,.aac', true); for (const f of fs || []) { toast('Reading ' + f.name + '…'); const a = await ASSETS.add('audio', f, f.name); if (a.error) { toast('Could not read this sound: ' + a.error); continue; } placeAudio(a, /music|song|bgm/i.test(f.name) ? 'music' : 'voice'); } };
  $('#recBtn').onclick = async () => {
    if (AUDIO.recording()) { const blob = await AUDIO.recordStop(); clearInterval(UI.recTimer); $('#recBtn').textContent = '● Record voice'; if (!blob) return; const a = await ASSETS.add('audio', blob, 'Recording ' + new Date().toLocaleTimeString()); if (a.error) return toast('Recording failed: ' + a.error); placeAudio(a, 'voice', S.recAt); return; }
    try { stopPlay(); S.recAt = S.atHead ? S.t : 0; await AUDIO.recordStart(); $('#recBtn').textContent = '■ Stop'; UI.recTimer = setInterval(() => { const ri = $('#recInfo'); if (ri) ri.textContent = 'Recording… ' + fmtT(AUDIO.recSeconds()); }, 200); }
    catch (e) { toast('Microphone not allowed: ' + e.message); }
  };
  $('#sfxOn').onchange = e => { snap(true); st.drawSound = e.target.checked; changed('soft'); };
  $('#duckOn').onchange = e => { snap(true); st.duck = e.target.checked; changed('soft'); };
  $('#sfxVol').onchange = e => { snap(true); st.sfxVol = +e.target.value; changed('soft'); };
  $('#endMode').onchange = e => { snap(true); st.endMode = e.target.value; changed('soft'); };
};
function placeAudio(a, kind, at) {
  snap(true); const tr = S.P.audio.tracks; let t = tr.find(x => x.kind === kind); if (!t) { t = { id: 't' + uid(), name: kind === 'music' ? 'Music' : 'Voice', kind, vol: kind === 'music' ? 0.35 : 1, mute: false, clips: [] }; tr.push(t); }
  let start = at ?? (S.atHead ? S.t : 0); if (at == null && !S.atHead) start = t.clips.reduce((m, c) => Math.max(m, c.start + ENGINE.clipLen(c)), 0);
  t.clips.push({ id: 'c' + uid(), ref: a.id, name: a.name, start: Math.max(0, start), offset: 0, dur: null, fadeIn: 0, fadeOut: kind === 'music' ? 2 : 0, vol: 1, loop: kind === 'music' });
  if (S.P.settings.endMode === 'anim') S.P.settings.endMode = 'both';
  changed(); UI.lib(); toast(`Added on the ${t.name} track at ${fmtT(start)}`);
}

/* ---------------- side: tabs ---------------- */
UI.setSide = t => { S.side = t; $$('#sideTabs button').forEach(b => b.classList.toggle('on', b.dataset.t === t)); if (innerWidth <= 900) { $$('#mtabs button').forEach(b => b.classList.toggle('on', b.dataset.p === 'pSide' && b.dataset.t === t)); for (const id of ['pLib', 'pSide', 'pTime']) $('#' + id).classList.toggle('show', id === 'pSide'); } UI.side(); };
$$('#sideTabs button').forEach(b => b.onclick = () => UI.setSide(b.dataset.t));
UI.side = () => { if (!S.P) return; if (S.side === 'layers') UI.layers(); else if (S.side === 'item') UI.item(); else UI.scene(); };
UI.itemFields = () => { if (S.side === 'item' && !document.activeElement.closest('#sideBody')) UI.item(); else if (S.side === 'layers') UI.layers(); };
function bindNum(el, get, set, what = 'soft') { el.oninput = () => { snap(); set(+el.value); changed(what === 'soft' ? 'soft' : what); }; }

/* ---------------- layers ---------------- */
UI.layers = () => {
  const B = $('#sideBody'), sc = curScene(), ps = plan().scenes[S.scene];
  B.innerHTML = `<div class="row" style="margin-bottom:6px"><b class="grow">${esc(sc.name)}</b><span class="muted small">${fmtT(ps ? ps.dur : 0)}</span></div>
    <p class="muted small" style="margin:0 0 8px">Things draw in this order, top first. Use ▲▼ or drag to change it; − / + sets how long each takes.</p><div id="layerList"></div>
    <div class="row" style="margin-top:8px"><button class="btn small" id="lyGroup">Group</button><button class="btn small" id="lyUngroup">Ungroup</button><button class="btn small" id="lyDup">Duplicate</button><button class="btn small danger" id="lyDel">Delete</button></div>`;
  const L = $('#layerList');
  if (!sc.items.length) L.innerHTML = '<p class="muted small">This scene is empty. Add people, drawings or text from the left (Add on phone).</p>';
  sc.items.forEach((it, i) => {
    const d = document.createElement('div'); d.className = 'layer' + (S.sel.includes(it.id) ? ' on' : ''); d.draggable = true; d.dataset.i = i;
    const th = itemThumb(it), r = ps && ps.T.get(it.id);
    d.innerHTML = `${th ? `<img src="${th}" style="width:30px;height:30px;object-fit:contain">` : '<span style="width:30px;text-align:center;font-weight:700">T</span>'}
      <span class="nm" title="${esc(itemName(it))}">${it.together ? '⇉ ' : ''}${it.group ? '🔗 ' : ''}${esc(itemName(it))}<br><span class="muted small">${ENGINE.ENTERS[it.enter.type].split(' (')[0]}${r ? ' · at ' + r.start.toFixed(1) + ' s' : ''}</span></span>
      <span class="dur"><button data-a="-">−</button><span>${(+it.enter.dur).toFixed(1)}s</span><button data-a="+">+</button></span>
      <span class="dur ud"><button data-a="up" title="Draw earlier">▲</button><button data-a="dn" title="Draw later">▼</button></span>`;
    d.onclick = e => { const a = e.target.dataset.a; if (a) return; if (e.shiftKey || e.ctrlKey) { S.sel = S.sel.includes(it.id) ? S.sel.filter(x => x !== it.id) : [...S.sel, it.id]; } else S.sel = [it.id]; S.camEdit = null; drawStage(); UI.layers(); };
    d.ondblclick = () => { S.sel = [it.id]; UI.setSide('item'); };
    d.querySelectorAll('button').forEach(b => b.onclick = e => {
      e.stopPropagation(); snap(true); const a = b.dataset.a;
      if (a === '-') it.enter.dur = Math.max(0.2, Math.round((it.enter.dur - (it.enter.dur > 2 ? 0.5 : 0.2)) * 10) / 10);
      if (a === '+') it.enter.dur = Math.min(60, Math.round((it.enter.dur + (it.enter.dur >= 2 ? 0.5 : 0.2)) * 10) / 10);
      if (a === 'up' && i > 0) [sc.items[i - 1], sc.items[i]] = [sc.items[i], sc.items[i - 1]];
      if (a === 'dn' && i < sc.items.length - 1) [sc.items[i + 1], sc.items[i]] = [sc.items[i], sc.items[i + 1]];
      changed('layers');
    });
    d.addEventListener('dragstart', e => e.dataTransfer.setData('text/layer', String(i)));
    d.addEventListener('dragover', e => e.preventDefault());
    d.addEventListener('drop', e => { e.preventDefault(); const from = +e.dataTransfer.getData('text/layer'); if (isNaN(from) || from === i) return; snap(true); const [m] = sc.items.splice(from, 1); sc.items.splice(i, 0, m); changed('layers'); });
    L.appendChild(d);
  });
  $('#lyGroup').onclick = () => UI.group(true); $('#lyUngroup').onclick = () => UI.group(false);
  $('#lyDup').onclick = () => { const it = selItems(); if (!it.length) return toast('Select an item first'); S.clip = JSON.stringify(it); UI.paste(); };
  $('#lyDel').onclick = () => { if (!S.sel.length) return toast('Select an item first'); UI.deleteSel(); };
};

/* ---------------- item ---------------- */
const SW = ['#1f1f22', '#ffffff', '#e8504a', '#f5a03a', '#f7d046', '#5cb85c', '#2bb3a3', '#4a90d9', '#9b6bd6', '#f49ac1', '#8a5a36', '#38d9ff'];
function swatchRow(cur, cb, allowAuto) { const w = document.createElement('div'); w.className = 'swatches'; if (allowAuto) w.innerHTML = `<button title="Board ink" style="background:linear-gradient(135deg,#fff 50%,#222 50%)" class="${cur ? '' : 'on'}" data-c=""></button>`; w.innerHTML += SW.map(c => `<button style="background:${c}" data-c="${c}" class="${cur === c ? 'on' : ''}"></button>`).join('') + `<input type="color" value="${cur || '#1f1f22'}" title="Any colour">`; w.querySelectorAll('button').forEach(b => b.onclick = () => { w.querySelectorAll('button').forEach(x => x.classList.toggle('on', x === b)); cb(b.dataset.c || null); }); w.querySelector('input').oninput = e => cb(e.target.value); return w; }
UI.item = () => {
  const B = $('#sideBody'), items = selItems();
  if (!items.length) { B.innerHTML = '<p class="muted">Tap something on the board (or in Layers) to change it.</p><p class="muted small">Tips: Shift+click picks several · Ctrl+G groups · Delete removes · arrow keys nudge · double-click edits text.</p>'; return; }
  if (items.length > 1) {
    B.innerHTML = `<h4>${items.length} items</h4><div class="f"><label>Line up</label><div class="seg" id="algn"><button data-v="l">Left</button><button data-v="cx">Centre</button><button data-v="r">Right</button><button data-v="t">Top</button><button data-v="cy">Middle</button><button data-v="b">Bottom</button><button data-v="dx">Spread across</button></div></div>
      <div class="f"><label>Animation for all</label><select id="mEnter">${opts(ENGINE.ENTERS, items[0].enter.type)}</select></div>
      <div class="f"><label>Time to draw each (s)</label><input type="number" id="mDur" step="0.1" min="0.1" value="${items[0].enter.dur}"></div>
      <label class="chk"><input type="checkbox" id="mTog"> Draw them at the same time</label>
      <div class="row" style="margin-top:10px"><button class="btn" id="mGroup">Group</button><button class="btn danger" id="mDel">Delete</button></div>`;
    $$('#algn button').forEach(b => b.onclick = () => { snap(true); const look = ENGINE.sceneLook(S.P, curScene()), bx = items.map(i => ENGINE.itemBox(i, look)); const v = b.dataset.v;
      const L = Math.min(...bx.map(q => q[0])), R = Math.max(...bx.map(q => q[2])), T = Math.min(...bx.map(q => q[1])), Bo = Math.max(...bx.map(q => q[3]));
      items.forEach((it, k) => { const q = bx[k], w = q[2] - q[0], h = q[3] - q[1]; if (v === 'l') it.x = L + w / 2; if (v === 'r') it.x = R - w / 2; if (v === 'cx') it.x = (L + R) / 2; if (v === 't') it.y = T + h / 2; if (v === 'b') it.y = Bo - h / 2; if (v === 'cy') it.y = (T + Bo) / 2; });
      if (v === 'dx') { const s = [...items].sort((a, b) => a.x - b.x); const x0 = s[0].x, x1 = s[s.length - 1].x; s.forEach((it, k) => it.x = x0 + (x1 - x0) * k / (s.length - 1)); }
      items.forEach(i => { i.x = Math.round(i.x); i.y = Math.round(i.y); }); changed('soft'); });
    $('#mEnter').onchange = e => { snap(true); items.forEach(i => i.enter.type = e.target.value); changed('soft'); };
    $('#mDur').oninput = e => { snap(); items.forEach(i => i.enter.dur = Math.max(0.1, +e.target.value)); changed('soft'); };
    $('#mTog').onchange = e => { snap(true); items.slice(1).forEach(i => i.together = e.target.checked); changed('soft'); };
    $('#mGroup').onclick = () => UI.group(true); $('#mDel').onclick = UI.deleteSel; return;
  }
  const it = items[0], E = it.enter, X = it.exit, isImg = it.type === 'image', DW = ENGINE.dims(S.P)[0];
  let h = `<div class="row" style="margin-bottom:8px"><b class="grow">${esc(itemName(it))}</b><button class="btn small danger" id="itDel">Delete</button></div>`;
  if (it.type === 'text') {
    const T = it.text;
    h += `<div class="f"><label>Text (use *colour 1* and ~colour 2~, Enter for a new line)</label><textarea id="itText" rows="3" dir="${T.rtl ? 'rtl' : 'auto'}">${esc(T.s)}</textarea></div>
      <div class="f2"><div class="f"><label>Font</label><select id="itFont">${optsA(allFonts(), T.font)}</select></div><div class="f"><label>Size</label><input type="number" id="itSize" min="10" max="600" value="${T.size}"></div></div>
      <div class="f2"><div class="f"><label>Weight</label><select id="itWeight">${optsA(['300', '400', '500', '600', '700', '800'], String(T.weight))}</select></div><div class="f"><label>Line height</label><input type="number" id="itLH" step="0.05" min="0.7" max="3" value="${T.lineH || 1.2}"></div></div>
      <div class="f"><label>Align</label><div class="seg" id="itAlign">${['left', 'center', 'right'].map(a => `<button data-v="${a}" class="${T.align === a ? 'on' : ''}">${a}</button>`).join('')}<button data-v="rtl" class="${T.rtl ? 'on' : ''}" title="Right to left (Urdu, Arabic)">RTL</button></div></div>
      <div class="f"><label>Text colour</label><div id="itCol"></div></div><div class="f2"><div class="f"><label>*Colour 1*</label><input type="color" id="itAcc" value="${T.accent}"></div><div class="f"><label>~Colour 2~</label><input type="color" id="itAcc2" value="${T.accent2}"></div></div>
      <div class="f"><label>Box width (text wraps)</label><input type="range" id="itW" min="80" max="${DW}" value="${it.w}"></div>`;
  }
  if (it.type === 'char') {
    h += `<div class="f2"><div class="f"><label>Pose</label><select id="itPose">${optsA(Object.keys(PEOPLE.POSES), it.char.pose)}</select></div><div class="f"><label>Face</label><select id="itFace">${optsA(PEOPLE.FACES, it.char.face)}</select></div></div>
      <button class="btn" id="itBuild" style="width:100%;margin-bottom:8px">✎ Change look (hair, clothes, skin)</button>`;
  }
  if (it.type === 'prop' || it.type === 'svg' || it.type === 'char') h += `<div class="f"><label>Line colour</label><div id="itCol"></div></div><div class="f"><label>Line thickness</label><input type="range" id="itLS" min="0.3" max="3" step="0.1" value="${it.lineScale || 1}"></div>`;
  if (it.type !== 'text') h += `<div class="f"><label>Colour fill</label><select id="itCM"><option value="">Same as the video (${ENGINE.COLOR_MODES[S.P.settings.colorMode]})</option>${opts(ENGINE.COLOR_MODES, it.colorMode)}</select></div>`;
  if (isImg || it.type === 'svg') {
    h += `<div class="f"><label>How it is drawn</label><select id="itDraw">${opts(isImg ? { auto: 'Auto (picks for the picture)', sweep: 'Sweep (hand colours it in, row by row)', smart: 'Smart trace (follows the lines)', custom: 'My own path (draw it yourself)', none: 'No drawing — fade in' } : { auto: 'Stroke by stroke (SVG)', sweep: 'Sweep', none: 'No drawing — fade in' }, it.draw.mode)}</select></div>`;
    if (isImg) h += `<div class="f"><label>Picture look</label><select id="itImg">${opts({ auto: 'Auto (white background removed; chalk on dark boards)', normal: 'As it is', clear: 'Remove white background', ink: 'Ink: lines in board colour', invert: 'Invert (for dark boards)', chalk: 'Chalk' }, it.imgMode)}</select></div>
      <button class="btn" id="itPath" style="width:100%;margin-bottom:8px" ${it.draw.mode === 'custom' ? '' : 'hidden'}>✎ Draw my own path${it.draw.paths.length ? ' (' + it.draw.paths.length + ' strokes)' : ''}</button>`;
  }
  h += `<div class="sec"><h4>Place</h4><div class="f3"><div class="f"><label>X</label><input type="number" id="itX" value="${Math.round(it.x)}"></div><div class="f"><label>Y</label><input type="number" id="itY" value="${Math.round(it.y)}"></div><div class="f"><label>Width</label><input type="number" id="itWW" min="10" value="${Math.round(it.w)}"></div></div>
    <div class="f3"><div class="f"><label>Turn °</label><input type="number" id="itRot" value="${it.rot || 0}"></div><div class="f"><label>See-through</label><input type="range" id="itOp" min="0.05" max="1" step="0.05" value="${it.opacity ?? 1}"></div><div class="f"><label>Layer</label><div class="seg"><button id="itFront" title="Bring to front">Front</button><button id="itBack" title="Send to back">Back</button></div></div></div>
    <div class="row"><label class="chk"><input type="checkbox" id="itFX" ${it.flipX ? 'checked' : ''}> Mirror</label><label class="chk"><input type="checkbox" id="itFY" ${it.flipY ? 'checked' : ''}> Upside down</label><button class="btn small" id="itCenter">Centre on board</button></div></div>`;
  h += `<div class="sec"><h4>Coming in</h4><div class="f"><select id="itEnter">${opts(ENGINE.ENTERS, E.type)}</select></div>
    <div class="f" id="itDirF" ${['move', 'hand'].includes(E.type) ? '' : 'hidden'}><label>From</label><div class="seg" id="itDir">${['left', 'right', 'top', 'bottom'].map(d => `<button data-v="${d}" class="${E.dir === d ? 'on' : ''}">${d}</button>`).join('')}</div></div>
    <div class="f3"><div class="f"><label>Takes (s)</label><input type="number" id="itDur" step="0.1" min="0.1" value="${E.dur}"></div><div class="f"><label>Wait before (s)</label><input type="number" id="itDelay" step="0.1" min="0" value="${it.delay || 0}"></div><div class="f"><label>Pause after (s)</label><input type="number" id="itHold" step="0.1" min="0" value="${it.hold || 0}"></div></div>
    ${it.at != null && +curScene().lock > 0 ? `<div class="f" style="background:#fff6e0;border-radius:8px;padding:6px 8px"><label>🎙 Starts with its word in the voice-over at (s in this scene)</label><div class="row" style="flex-wrap:nowrap"><input type="number" id="itAt" step="0.05" min="0" value="${it.at}"><button class="btn small" id="itAtOff" title="Draw it in turn after the item before instead">Free it</button></div></div>` : ''}
    <label class="chk"><input type="checkbox" id="itTog" ${it.together ? 'checked' : ''}> Start together with the item before</label><br><label class="chk"><input type="checkbox" id="itSE" ${it.smartErase !== false ? 'checked' : ''}> Smart erase may wipe it when something is drawn on top</label></div>`;
  h += `<div class="sec"><h4>Going out</h4><div class="f"><select id="itExit">${opts(ENGINE.EXITS, X.type)}</select></div><div id="itExF" ${X.type === 'none' ? 'hidden' : ''}>
    <div class="f" ${X.type === 'move' ? '' : 'hidden'}><label>To</label><div class="seg" id="itXDir">${['left', 'right', 'top', 'bottom'].map(d => `<button data-v="${d}" class="${X.dir === d ? 'on' : ''}">${d}</button>`).join('')}</div></div>
    <div class="f3"><div class="f"><label>When</label><select id="itWhen">${opts({ end: 'Scene end', after: 'After it is drawn' }, X.when)}</select></div><div class="f"><label>Wait (s)</label><input type="number" id="itAfter" step="0.1" min="0" value="${X.after}" ${X.when === 'after' ? '' : 'disabled'}></div><div class="f"><label>Takes (s)</label><input type="number" id="itXDur" step="0.1" min="0.1" value="${X.dur}"></div></div></div></div>`;
  B.innerHTML = h;
  const ch = (f, what = 'soft') => { snap(); f(); changed(what); };
  $('#itDel').onclick = UI.deleteSel;
  if (it.type === 'text') {
    const T = it.text;
    $('#itText').oninput = e => ch(() => T.s = e.target.value);
    $('#itFont').onchange = e => ch(() => T.font = e.target.value); $('#itSize').oninput = e => ch(() => T.size = Math.max(10, +e.target.value));
    $('#itWeight').onchange = e => ch(() => T.weight = +e.target.value); $('#itLH').oninput = e => ch(() => T.lineH = +e.target.value);
    segBind($('#itAlign'), (v, b) => ch(() => { if (v === 'rtl') { T.rtl = b.classList.contains('on'); } else T.align = v; }), false);
    $$('#itAlign button').forEach(b => { if (b.dataset.v === 'rtl') b.onclick = () => { b.classList.toggle('on'); ch(() => T.rtl = b.classList.contains('on')); }; });
    $('#itCol').appendChild(swatchRow(T.color, c => ch(() => T.color = c), true));
    $('#itAcc').oninput = e => ch(() => T.accent = e.target.value); $('#itAcc2').oninput = e => ch(() => T.accent2 = e.target.value);
    $('#itW').oninput = e => ch(() => it.w = +e.target.value);
  }
  if (it.type === 'char') { $('#itPose').onchange = e => ch(() => it.char.pose = e.target.value); $('#itFace').onchange = e => ch(() => it.char.face = e.target.value); $('#itBuild').onclick = () => charBuilder(it); }
  if ($('#itCol') && it.type !== 'text') $('#itCol').appendChild(swatchRow(it.color, c => ch(() => it.color = c), true));
  if ($('#itLS')) $('#itLS').oninput = e => ch(() => it.lineScale = +e.target.value);
  if ($('#itCM')) $('#itCM').onchange = e => ch(() => it.colorMode = e.target.value || null);
  if ($('#itDraw')) $('#itDraw').onchange = e => { ch(() => it.draw.mode = e.target.value); UI.item(); if (it.draw.mode === 'custom' && !it.draw.paths.length) pathEditor(it); };
  if ($('#itImg')) $('#itImg').onchange = e => ch(() => it.imgMode = e.target.value);
  if ($('#itPath')) $('#itPath').onclick = () => pathEditor(it);
  $('#itX').oninput = e => ch(() => it.x = +e.target.value); $('#itY').oninput = e => ch(() => it.y = +e.target.value); $('#itWW').oninput = e => ch(() => it.w = Math.max(10, +e.target.value));
  $('#itRot').oninput = e => ch(() => it.rot = +e.target.value); $('#itOp').oninput = e => ch(() => it.opacity = +e.target.value);
  $('#itFront').onclick = () => ch(() => it.z = Math.max(0, ...curScene().items.map(i => i.z || 0)) + 1); $('#itBack').onclick = () => ch(() => it.z = Math.min(0, ...curScene().items.map(i => i.z || 0)) - 1);
  $('#itFX').onchange = e => ch(() => it.flipX = e.target.checked); $('#itFY').onchange = e => ch(() => it.flipY = e.target.checked);
  $('#itCenter').onclick = () => { const [DW, DH] = ENGINE.dims(S.P); ch(() => { it.x = DW / 2; it.y = DH / 2; }); UI.item(); };
  $('#itEnter').onchange = e => { ch(() => E.type = e.target.value); UI.item(); };
  segBind($('#itDir'), v => ch(() => E.dir = v));
  if ($('#itAt')) { $('#itAt').oninput = e => ch(() => it.at = Math.max(0, +e.target.value)); $('#itAtOff').onclick = () => { ch(() => delete it.at); UI.item(); }; }
  $('#itDur').oninput = e => ch(() => E.dur = Math.max(0.1, +e.target.value)); $('#itDelay').oninput = e => ch(() => it.delay = Math.max(0, +e.target.value)); $('#itHold').oninput = e => ch(() => it.hold = Math.max(0, +e.target.value));
  $('#itTog').onchange = e => ch(() => it.together = e.target.checked); $('#itSE').onchange = e => ch(() => it.smartErase = e.target.checked);
  $('#itExit').onchange = e => { ch(() => X.type = e.target.value); UI.item(); };
  segBind($('#itXDir'), v => ch(() => X.dir = v));
  $('#itWhen').onchange = e => { ch(() => X.when = e.target.value); UI.item(); };
  $('#itAfter').oninput = e => ch(() => X.after = Math.max(0, +e.target.value)); $('#itXDur').oninput = e => ch(() => X.dur = Math.max(0.1, +e.target.value));
};

/* ---------------- scene ---------------- */
UI.scene = () => {
  const B = $('#sideBody'), sc = curScene(), P = S.P, ps = plan().scenes[S.scene], tr = sc.transition, cam = sc.camera;
  const n = P.scenes.length;
  B.innerHTML = `<div class="f"><label>Scene ${S.scene + 1} of ${n} · ${fmtT(ps.dur)}</label><input type="text" id="scName" value="${esc(sc.name)}"></div>
    <div class="row" style="margin-bottom:8px"><button class="btn small" id="scLeft" ${S.scene ? '' : 'disabled'}>◀ Move</button><button class="btn small" id="scRight" ${S.scene < n - 1 ? '' : 'disabled'}>Move ▶</button><button class="btn small" id="scDup">Duplicate</button><button class="btn small danger" id="scDel" ${n > 1 ? '' : 'disabled'}>Delete</button></div>
    ${+sc.lock > 0 ? `<div class="f" style="background:#fff6e0;border-radius:8px;padding:6px 8px"><label>🎙 Tied to the voice-over: this scene lasts (s)</label><div class="row" style="flex-wrap:nowrap"><input type="number" id="scLock" min="0.3" step="0.05" value="${sc.lock}"><button class="btn small" id="scUnlock" title="Let the scene last as long as its drawings need">Untie</button></div><div class="muted small">Drawings speed up to fit, so the next scene starts on its sentence.</div></div>`
      : `<div class="f"><label>Hold at the end (seconds after the last drawing)</label><input type="number" id="scExtra" min="0" step="0.1" value="${sc.extra}"></div>`}
    <div class="sec"><h4>Board & hand</h4><label class="chk"><input type="checkbox" id="scOwn" ${sc.own ? 'checked' : ''}> This scene has its own board / hand</label>
      <div id="scOwnBox" ${sc.own ? '' : 'hidden'}><div class="boards" id="scBoards" style="margin-top:8px"></div>
      <div class="f2" id="scCustom" ${sc.board === 'custom' ? '' : 'hidden'} style="margin-top:8px"><div class="f"><label>Colour</label><input type="color" id="scCol" value="${sc.customColor || '#ffffff'}"></div><div class="f"><label>Picture</label><button class="btn small" id="scImg">${sc.customImageId ? 'Change' : 'Choose'}…</button></div></div>
      <div class="f" style="margin-top:8px"><label>Hand in this scene</label><select id="scHand"><option value="">Same as the video</option>${opts({ real: 'Real hand', cartoon: 'Cartoon hand', none: 'No hand' }, sc.hand && sc.hand.kind)}</select></div></div></div>
    <div class="sec"><h4>Change to the next scene</h4><select id="scTr"><option value="">Same as the video (${ENGINE.TRANS[P.settings.transition.type]})</option>${opts(ENGINE.TRANS, tr && tr.type)}</select>
      <div class="f" ${tr && tr.type !== 'cut' ? '' : 'hidden'} style="margin-top:6px"><label>Takes (s)</label><input type="number" id="scTrDur" min="0.2" step="0.1" value="${tr ? tr.dur : 1}"></div></div>
    <div class="sec"><h4>Camera</h4><div class="seg" id="scCamMode"><button data-v="static" class="${cam.mode !== 'follow' ? 'on' : ''}">Still</button><button data-v="follow" class="${cam.mode === 'follow' ? 'on' : ''}">Follow the hand (zooms on each item)</button></div>
      <div id="camBlocks" style="margin-top:8px"></div><button class="btn small" id="camAdd">+ Camera move</button><p class="muted small">A camera move zooms and pans to a frame you set on the board. Drag the blue box; drag a corner to zoom.</p></div>
    <div class="sec"><h4>Subtitle for this scene</h4><textarea id="scSub" rows="3" placeholder="Words shown at the bottom while the scene plays">${esc(sc.subtitle || '')}</textarea>
      <label class="chk"><input type="checkbox" id="scSubOn" ${P.settings.subtitles.on ? 'checked' : ''}> Show subtitles in the video</label></div>`;
  const ch = (f, what = 'soft') => { snap(); f(); changed(what); };
  $('#scName').oninput = e => ch(() => sc.name = e.target.value);
  const mv = d => { snap(true); const i = S.scene, j = i + d; [P.scenes[i], P.scenes[j]] = [P.scenes[j], P.scenes[i]]; S.scene = j; changed(); };
  $('#scLeft').onclick = () => mv(-1); $('#scRight').onclick = () => mv(1);
  $('#scDup').onclick = () => { const c = clone(sc); c.id = 's' + uid(); c.name = sc.name + ' copy'; c.items.forEach(i => i.id = 'i' + uid()); addScene(c); };
  $('#scDel').onclick = () => { if (!confirm(`Delete "${sc.name}"?`)) return; snap(true); P.scenes.splice(S.scene, 1); S.scene = Math.max(0, S.scene - 1); S.sel = []; changed(); };
  if ($('#scExtra')) $('#scExtra').oninput = e => ch(() => sc.extra = Math.max(0, +e.target.value));
  if ($('#scLock')) { $('#scLock').onchange = e => ch(() => sc.lock = Math.max(0.3, +e.target.value), 'all'); $('#scUnlock').onclick = () => { ch(() => { delete sc.lock; sc.items.forEach(i => delete i.at); }, 'all'); UI.scene(); }; }
  $('#scOwn').onchange = e => { ch(() => { sc.own = e.target.checked; if (sc.own && !sc.board) sc.board = P.settings.board; if (sc.own) sc.board = sc.board || P.settings.board; }); UI.scene(); };
  if (sc.own) boardPicker($('#scBoards'), sc.board, v => { ch(() => sc.board = v); $('#scCustom').hidden = v !== 'custom'; });
  $('#scCol').oninput = e => ch(() => { sc.customColor = e.target.value; BOARD.clear(); });
  $('#scImg').onclick = async () => { const f = await pickFile('image/*'); if (!f) return; const a = await ASSETS.add('image', f, f.name); ch(() => { sc.customImageId = a.id; BOARD.clear(); }); UI.scene(); };
  $('#scHand').onchange = e => ch(() => sc.hand = e.target.value ? { kind: e.target.value } : null);
  $('#scTr').onchange = e => { ch(() => sc.transition = e.target.value ? { type: e.target.value, dur: tr ? tr.dur : 1.2 } : null); UI.scene(); };
  if ($('#scTrDur')) $('#scTrDur').oninput = e => ch(() => sc.transition.dur = Math.max(0.2, +e.target.value));
  segBind($('#scCamMode'), v => ch(() => cam.mode = v));
  const CB = $('#camBlocks'), [DW, DH] = ENGINE.dims(P);
  cam.blocks.forEach((b, k) => {
    const d = document.createElement('div'); d.className = 'layer' + (S.camEdit === b.id ? ' on' : '');
    d.innerHTML = `<span class="nm">Move ${k + 1} · ${(+b.z).toFixed(2)}×</span><label class="small">at <input type="number" data-k="start" step="0.1" min="0" value="${b.start}" style="width:58px"></label><label class="small">takes <input type="number" data-k="dur" step="0.1" min="0.1" value="${b.dur}" style="width:54px"></label><button class="btn small" data-a="x">✕</button>`;
    d.onclick = e => { if (e.target.closest('input,button')) return; S.camEdit = S.camEdit === b.id ? null : b.id; S.sel = []; S.atHead = false; $('#atHead').checked = false; drawStage(); UI.scene(); };
    d.querySelectorAll('input').forEach(i => i.oninput = () => ch(() => b[i.dataset.k] = Math.max(0, +i.value)));
    d.querySelector('[data-a=x]').onclick = () => { ch(() => cam.blocks.splice(k, 1)); S.camEdit = null; UI.scene(); };
    CB.appendChild(d);
  });
  $('#camAdd').onclick = () => {
    const it = selItems()[0], look = ENGINE.sceneLook(P, sc), r = it && ps.T.get(it.id);
    let x = DW / 2, y = DH / 2, z = 1.6; if (it) { const bx = ENGINE.itemBox(it, look); x = (bx[0] + bx[2]) / 2; y = (bx[1] + bx[3]) / 2; z = clamp(Math.min(DW / ((bx[2] - bx[0]) * 1.5), DH / ((bx[3] - bx[1]) * 1.5)), 1, 4); }
    const b = { id: 'k' + uid(), start: r ? Math.max(0, +(r.start - 0.6).toFixed(1)) : +(ps.contentEnd * 0.5).toFixed(1), dur: 0.8, x, y, z, unlock: false };
    const hw = DW / 2 / b.z, hh = DH / 2 / b.z; b.x = clamp(b.x, hw, DW - hw); b.y = clamp(b.y, hh, DH - hh);
    ch(() => cam.blocks.push(b)); S.camEdit = b.id; S.sel = []; drawStage(); UI.scene(); toast('Drag the blue frame on the board. Add another move with zoom 1 to go back.');
  };
  $('#scSub').oninput = e => ch(() => sc.subtitle = e.target.value);
  $('#scSubOn').onchange = e => ch(() => P.settings.subtitles.on = e.target.checked);
};

/* ---------------- video settings ---------------- */
function handPreviews(el, h, cb) {
  el.innerHTML = '';
  const variants = [['real', 'Real hand'], ['cartoon', 'Cartoon'], ['none', 'No hand']];
  for (const [k, n] of variants) {
    const b = document.createElement('button'); b.className = h.kind === k ? 'on' : '';
    if (k === 'none') b.innerHTML = `<div style="height:70px;display:grid;place-items:center;font-size:28px">∅</div>${n}`;
    else { const svg = HANDS.svg({ ...h, kind: k, tool: h.tool === 'auto' ? 'marker' : h.tool }); b.innerHTML = `<img src="data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}" alt="">${n}`; }
    b.onclick = () => cb(k); el.appendChild(b);
  }
}
$('#openSettings').onclick = () => {
  const P = S.P, st = P.settings, h = st.hand;
  openModal(`<h2>Video settings</h2>
    <div class="f"><label>Shape</label><div class="seg" id="vsAsp">${['16:9', '9:16', '1:1', '4:5'].map(a => `<button data-v="${a}" class="${st.aspect === a ? 'on' : ''}">${a}</button>`).join('')}</div></div>
    <div class="f"><label>Board (every scene unless a scene has its own)</label><div class="boards" id="vsBoards"></div></div>
    <div class="f2" id="vsCustom" ${st.board === 'custom' ? '' : 'hidden'}><div class="f"><label>Custom colour</label><input type="color" id="vsCol" value="${st.customColor}"></div><div class="f"><label>Custom picture</label><div class="row"><button class="btn small" id="vsImg">${st.customImageId ? 'Change' : 'Choose'}…</button>${st.customImageId ? '<button class="btn small" id="vsImgX">Remove</button>' : ''}</div></div></div>
    <div class="f2"><div class="f"><label>Ink colour</label><div id="vsInk"></div></div><div class="f"><label>Line style</label><select id="vsStroke">${opts({ auto: 'Auto (from the board)', marker: 'Marker', chalk: 'Chalk', neon: 'Glowing glass marker', pencil: 'Pencil', pen: 'Pen' }, st.strokeStyle)}</select></div></div>
    <div class="sec"><h4>Hand</h4><div class="hands" id="vsHands"></div>
      <div class="f3" style="margin-top:8px"><div class="f"><label>Side</label><select id="vsSide">${opts({ right: 'Right hand', left: 'Left hand' }, h.side)}</select></div><div class="f"><label>Hand of a</label><select id="vsGen">${opts({ male: 'Man', female: 'Woman' }, h.gender)}</select></div><div class="f"><label>Holds</label><select id="vsTool">${opts(HANDS.TOOLS, h.tool)}</select></div></div>
      <div class="f"><label>Skin</label><div class="swatches" id="vsSkin">${HANDS.SKINS.map((c, i) => `<button style="background:${c}" data-c="${i}" class="${(h.skin | 0) === i ? 'on' : ''}"></button>`).join('')}</div></div>
      <div class="f3"><div class="f"><label>Sleeve</label><select id="vsSleeve">${opts({ long: 'Long sleeve', short: 'Short sleeve', none: 'Bare arm' }, h.sleeve)}</select></div><div class="f"><label>Sleeve colour</label><input type="color" id="vsSlC" value="${h.sleeveColor}"></div><div class="f"><label>Hand size</label><input type="range" id="vsHS" min="0.5" max="1.6" step="0.05" value="${h.size || 1}"></div></div>
      <label class="chk"><input type="checkbox" id="vsGlove" ${h.glove ? 'checked' : ''}> White glove (cartoon hand)</label></div>
    <div class="sec"><h4>Drawing</h4><div class="f2"><div class="f"><label>Colour fill</label><select id="vsCM">${opts(ENGINE.COLOR_MODES, st.colorMode)}</select></div><div class="f"><label>Smart erase</label><select id="vsErase">${opts(ENGINE.ERASE_MODES, st.eraseMode)}</select></div></div>
      <label class="chk" style="margin:2px 0 8px"><input type="checkbox" id="vsRub" ${st.rub === true ? 'checked' : ''}> 🧽 Eraser rubbing — the hand rubs old drawings off the board before the next ones (off: they fade away smoothly)</label>
      <div class="f2"><div class="f"><label>Change between scenes</label><select id="vsTr">${opts(ENGINE.TRANS, st.transition.type)}</select></div><div class="f"><label>Change takes (s)</label><input type="number" id="vsTrD" min="0.2" step="0.1" value="${st.transition.dur}"></div></div>
      <div class="f2"><div class="f"><label>Overall speed</label><select id="vsSpeed">${opts({ 0.5: 'Slow ×0.5', 0.75: '×0.75', 1: 'Normal', 1.25: '×1.25', 1.5: 'Fast ×1.5', 2: 'Very fast ×2' }, String(st.speed))}</select></div><div class="f"><label>Video length</label><select id="vsEnd">${opts({ anim: 'Ends with the drawing', audio: 'Ends with the sound', both: 'Whichever is longer' }, st.endMode)}</select></div></div></div>
    <div class="sec"><h4>Subtitles</h4><div class="row"><label class="chk"><input type="checkbox" id="vsSub" ${st.subtitles.on ? 'checked' : ''}> Show (text from each scene)</label><select id="vsSubSt" style="width:auto">${opts({ bar: 'Dark bar', outline: 'Outlined text' }, st.subtitles.style)}</select><label class="small">Size <input type="range" id="vsSubSz" min="0.6" max="1.8" step="0.1" value="${st.subtitles.size}"></label></div></div>
    <div class="sec"><h4>Watermark / logo</h4><div class="row"><label class="chk"><input type="checkbox" id="vsWm" ${st.watermark.on ? 'checked' : ''}> Show</label><input type="text" id="vsWmT" placeholder="Your name or channel" value="${esc(st.watermark.text)}" style="flex:1;width:auto"><button class="btn small" id="vsWmI">${st.watermark.imageId ? 'Change logo' : 'Logo picture'}…</button></div>
      <div class="f3" style="margin-top:6px"><div class="f"><label>Corner</label><select id="vsWmP">${opts({ tl: 'Top left', tr: 'Top right', bl: 'Bottom left', br: 'Bottom right', c: 'Centre' }, st.watermark.pos)}</select></div><div class="f"><label>See-through</label><input type="range" id="vsWmO" min="0.1" max="1" step="0.05" value="${st.watermark.opacity}"></div><div class="f"><label>Size</label><input type="range" id="vsWmS" min="0.4" max="2.5" step="0.1" value="${st.watermark.size}"></div></div></div>
    <div class="foot"><button class="btn primary" data-close>Done</button></div>`, true);
  const ch = f => { snap(); f(); changed('soft'); };
  segBind($('#vsAsp'), v => { ch(() => { const [w0, h0] = ENGINE.dims(P); st.aspect = v; const [w1, h1] = ENGINE.dims(P); for (const sc of P.scenes) { for (const it of sc.items) { it.x = Math.round(it.x / w0 * w1); it.y = Math.round(it.y / h0 * h1); if (w1 < w0) it.w = Math.round(it.w * w1 / w0); } for (const b of sc.camera.blocks) { b.x = b.x / w0 * w1; b.y = b.y / h0 * h1; } } }); resizeStage(); });
  boardPicker($('#vsBoards'), st.board, v => { ch(() => st.board = v); $('#vsCustom').hidden = v !== 'custom'; });
  $('#vsCol').oninput = e => ch(() => { st.customColor = e.target.value; BOARD.clear(); });
  $('#vsImg').onclick = async () => { const f = await pickFile('image/*'); if (!f) return; const a = await ASSETS.add('image', f, f.name); ch(() => { st.customImageId = a.id; BOARD.clear(); }); };
  if ($('#vsImgX')) $('#vsImgX').onclick = () => ch(() => { st.customImageId = null; BOARD.clear(); });
  $('#vsInk').appendChild(swatchRow(st.ink, c => ch(() => st.ink = c), true));
  $('#vsStroke').onchange = e => ch(() => st.strokeStyle = e.target.value);
  const hp = () => handPreviews($('#vsHands'), h, k => { ch(() => h.kind = k); hp(); }); hp();
  $('#vsSide').onchange = e => ch(() => h.side = e.target.value); $('#vsGen').onchange = e => { ch(() => h.gender = e.target.value); hp(); };
  $('#vsTool').onchange = e => { ch(() => h.tool = e.target.value); hp(); };
  $$('#vsSkin button').forEach(b => b.onclick = () => { $$('#vsSkin button').forEach(x => x.classList.toggle('on', x === b)); ch(() => h.skin = +b.dataset.c); hp(); });
  $('#vsSleeve').onchange = e => { ch(() => h.sleeve = e.target.value); hp(); }; $('#vsSlC').onchange = e => { ch(() => h.sleeveColor = e.target.value); hp(); };
  $('#vsHS').oninput = e => ch(() => h.size = +e.target.value); $('#vsGlove').onchange = e => { ch(() => h.glove = e.target.checked); hp(); };
  $('#vsCM').onchange = e => ch(() => st.colorMode = e.target.value); $('#vsRub').onchange = e => ch(() => st.rub = e.target.checked); $('#vsErase').onchange = e => ch(() => st.eraseMode = e.target.value);
  $('#vsTr').onchange = e => ch(() => st.transition.type = e.target.value); $('#vsTrD').oninput = e => ch(() => st.transition.dur = Math.max(0.2, +e.target.value));
  $('#vsSpeed').onchange = e => ch(() => st.speed = +e.target.value); $('#vsEnd').onchange = e => ch(() => st.endMode = e.target.value);
  $('#vsSub').onchange = e => ch(() => st.subtitles.on = e.target.checked); $('#vsSubSt').onchange = e => ch(() => st.subtitles.style = e.target.value); $('#vsSubSz').oninput = e => ch(() => st.subtitles.size = +e.target.value);
  $('#vsWm').onchange = e => ch(() => st.watermark.on = e.target.checked); $('#vsWmT').oninput = e => ch(() => { st.watermark.text = e.target.value; if (e.target.value) st.watermark.on = true; });
  $('#vsWmI').onclick = async () => { const f = await pickFile('image/*'); if (!f) return; const a = await ASSETS.add('image', f, f.name); ch(() => { st.watermark.imageId = a.id; st.watermark.on = true; }); };
  $('#vsWmP').onchange = e => ch(() => st.watermark.pos = e.target.value); $('#vsWmO').oninput = e => ch(() => st.watermark.opacity = +e.target.value); $('#vsWmS').oninput = e => ch(() => st.watermark.size = +e.target.value);
  UI.onModalClose = () => { UI.side(); UI.lib(); };
};
$('#openExport').onclick = () => EXPORT.open();

/* ---------------- character builder ---------------- */
function charBuilder(it) {
  const o = clone(it ? it.char : { ...PEOPLE.PRESETS[0][1], pose: newPose, face: newFace });
  const C = ['#1d1a17', '#3a2618', '#7a4b2a', '#c98b4a', '#f7d046', '#dddddd', '#e8504a', '#4a90d9', '#5cb85c', '#9b6bd6', '#f5a03a', '#2bb3a3', '#ffffff', '#30343f', '#f49ac1', '#8a6d3b'];
  const sel = (id, label, arr, cur) => `<div class="f"><label>${label}</label><select id="${id}">${arr.map(v => { const [val, n] = Array.isArray(v) ? v : [v, v]; return `<option value="${val}" ${val === cur ? 'selected' : ''}>${n}</option>`; }).join('')}</select></div>`;
  const colRow = (id, cur) => `<div class="swatches" id="${id}">${C.map(c => `<button style="background:${c}" data-c="${c}" class="${cur === c ? 'on' : ''}"></button>`).join('')}<input type="color" value="${cur || '#4a90d9'}"></div>`;
  openModal(`<h2>${it ? 'Change this person' : 'Build a person'}</h2><div class="builder"><canvas id="cbPrev" width="440" height="560"></canvas><div>
    <div class="f2">${sel('cbG', 'Body', [['m', 'Man'], ['f', 'Woman']], o.g)}${sel('cbKid', 'Age', [['adult', 'Grown-up'], ['child', 'Child']], o.kid ? 'child' : 'adult')}</div>
    <div class="f"><label>Skin</label><div class="swatches" id="cbSkin">${PEOPLE.SKIN.map((c, i) => `<button style="background:${c}" data-i="${i}" class="${(o.skin | 0) === i ? 'on' : ''}"></button>`).join('')}</div></div>
    <div class="f2">${sel('cbHair', 'Hair / head', PEOPLE.HAIRS, o.hair)}${sel('cbBeard', 'Beard', ['none', 'moustache', 'beard'], o.beard || 'none')}</div>
    <div class="f"><label>Hair colour</label>${colRow('cbHairC', o.hairC)}</div>
    <div class="f2">${sel('cbTop', 'Top', PEOPLE.TOPS, o.top)}${sel('cbBot', 'Bottom', PEOPLE.BOTTOMS, o.bottom)}</div>
    <div class="f"><label>Top colour</label>${colRow('cbTopC', o.topC)}</div><div class="f"><label>Bottom colour</label>${colRow('cbBotC', o.botC)}</div>
    <div class="f2">${sel('cbPose', 'Pose', Object.keys(PEOPLE.POSES), o.pose)}${sel('cbFace', 'Face', PEOPLE.FACES, o.face)}</div>
    <label class="chk"><input type="checkbox" id="cbGl" ${o.glasses ? 'checked' : ''}> Glasses</label>
    <div class="f" style="margin-top:8px"><label>Name (to keep in People)</label><input type="text" id="cbName" value="${esc(it && it.name || '')}" placeholder="e.g. Raju"></div>
  </div></div><div class="foot"><button class="btn" data-close>Cancel</button><button class="btn" id="cbSave">Keep in People</button><button class="btn primary" id="cbOk">${it ? 'Apply' : 'Add to scene'}</button></div>`, true);
  const draw = () => { const c = $('#cbPrev'), x = c.getContext('2d'); x.clearRect(0, 0, c.width, c.height); const v = VEC.build('cb:' + JSON.stringify(o), PEOPLE.make(o), { step: 0.9, box: [-30, -12, 130, 206] }); x.drawImage(vecThumb(v, 540), -50, 10); };
  const bindSel = (id, k, f = v => v) => $('#' + id).onchange = e => { o[k] = f(e.target.value); draw(); };
  bindSel('cbG', 'g'); bindSel('cbKid', 'kid', v => v === 'child' ? 1 : 0); bindSel('cbHair', 'hair'); bindSel('cbBeard', 'beard', v => v === 'none' ? undefined : v);
  bindSel('cbTop', 'top'); bindSel('cbBot', 'bottom'); bindSel('cbPose', 'pose'); bindSel('cbFace', 'face');
  $('#cbGl').onchange = e => { o.glasses = e.target.checked ? 1 : 0; draw(); };
  $$('#cbSkin button').forEach(b => b.onclick = () => { $$('#cbSkin button').forEach(x => x.classList.toggle('on', x === b)); o.skin = +b.dataset.i; draw(); });
  for (const [id, k] of [['cbHairC', 'hairC'], ['cbTopC', 'topC'], ['cbBotC', 'botC']]) { const w = $('#' + id); w.querySelectorAll('button').forEach(b => b.onclick = () => { w.querySelectorAll('button').forEach(x => x.classList.toggle('on', x === b)); o[k] = b.dataset.c; draw(); }); w.querySelector('input').oninput = e => { o[k] = e.target.value; draw(); }; }
  draw();
  $('#cbSave').onclick = () => { const name = $('#cbName').value.trim() || 'My person'; snap(true); (S.P.people = S.P.people || []).unshift({ name, char: clone(o) }); changed('soft'); toast('Kept in People: ' + name); UI.lib(); };
  $('#cbOk').onclick = () => { const name = $('#cbName').value.trim(); if (it) { snap(true); it.char = clone(o); if (name) it.name = name; closeModal(); changed(); } else { closeModal(); UI.addFromLib({ kind: 'char', char: clone(o), name: name || 'Person' }); } };
}

/* ---------------- custom draw path (for pictures) ---------------- */
function pathEditor(it) {
  const img = ASSETS.img(it.ref); if (!img) return toast('Picture not loaded yet');
  const paths = clone(it.draw.paths || []); let brush = it.draw.brush || 0.08;
  openModal(`<h2>Draw the path the hand will follow</h2><p class="muted small">Trace over the picture in the order it should appear. Each stroke you draw becomes one hand stroke. The brush width sets how much each stroke reveals.</p>
    <div class="pathed" id="peBox"><canvas id="peCv"></canvas></div>
    <div class="row" style="margin-top:8px"><label class="small">Brush <input type="range" id="peBrush" min="0.01" max="0.3" step="0.005" value="${brush}"></label><span class="muted small" id="peN"></span><div class="grow"></div><button class="btn small" id="peUndo">Undo stroke</button><button class="btn small" id="peClear">Clear</button><button class="btn small" id="pePlay">▶ Try it</button></div>
    <div class="foot"><button class="btn" data-close>Cancel</button><button class="btn primary" id="peOk">Use this path</button></div>`, true);
  const cv2 = $('#peCv'), x = cv2.getContext('2d'), W = 900, H = Math.round(900 * img.height / img.width); cv2.width = W; cv2.height = H;
  let anim = 0;
  const draw = (showAll = true) => { x.clearRect(0, 0, W, H); x.globalAlpha = 0.45; x.drawImage(img, 0, 0, W, H); x.globalAlpha = 1; x.lineCap = 'round'; x.lineJoin = 'round';
    paths.forEach((p, k) => { x.strokeStyle = `hsla(${k * 47 % 360},80%,50%,.45)`; x.lineWidth = brush * Math.max(W, H); x.beginPath(); for (let i = 0; i < p.length; i += 2) i ? x.lineTo(p[i] * W, p[i + 1] * H) : x.moveTo(p[i] * W, p[i + 1] * H); x.stroke(); x.fillStyle = '#e8643c'; x.font = '700 18px Poppins'; x.fillText(String(k + 1), p[0] * W + 4, p[1] * H - 4); });
    $('#peN').textContent = paths.length + ' strokes'; };
  draw();
  let cur = null; const pt = e => { const r = cv2.getBoundingClientRect(); return [clamp((e.clientX - r.left) / r.width, 0, 1), clamp((e.clientY - r.top) / r.height, 0, 1)]; };
  cv2.onpointerdown = e => { cancelAnimationFrame(anim); cv2.setPointerCapture(e.pointerId); const [a, b] = pt(e); cur = [+a.toFixed(4), +b.toFixed(4)]; paths.push(cur); draw(); };
  cv2.onpointermove = e => { if (!cur) return; const [a, b] = pt(e), n = cur.length; if (Math.hypot(a - cur[n - 2], b - cur[n - 1]) < 0.006) return; cur.push(+a.toFixed(4), +b.toFixed(4)); draw(); };
  cv2.onpointerup = () => { cur = null; };
  $('#peBrush').oninput = e => { brush = +e.target.value; draw(); };
  $('#peUndo').onclick = () => { paths.pop(); draw(); }; $('#peClear').onclick = () => { paths.length = 0; draw(); };
  $('#pePlay').onclick = () => { if (!paths.length) return; const t0 = performance.now(), D = 2500; const tmp = document.createElement('canvas'); tmp.width = W; tmp.height = H; const tx = tmp.getContext('2d');
    const step = () => { const p = Math.min(1, (performance.now() - t0) / D); let total = 0; const lens = paths.map(c => { let L = 0; for (let i = 2; i < c.length; i += 2) L += Math.hypot((c[i] - c[i - 2]) * W, (c[i + 1] - c[i - 1]) * H); total += L; return L; });
      let bud = p * total; tx.globalCompositeOperation = 'source-over'; tx.clearRect(0, 0, W, H); tx.lineCap = 'round'; tx.lineJoin = 'round'; tx.lineWidth = brush * Math.max(W, H); tx.strokeStyle = '#000';
      for (const c of paths) { if (bud <= 0) break; tx.beginPath(); tx.moveTo(c[0] * W, c[1] * H); for (let i = 2; i < c.length; i += 2) { const L = Math.hypot((c[i] - c[i - 2]) * W, (c[i + 1] - c[i - 1]) * H); if (L <= bud) { tx.lineTo(c[i] * W, c[i + 1] * H); bud -= L; } else { const k = bud / L; tx.lineTo((c[i - 2] + (c[i] - c[i - 2]) * k) * W, (c[i - 1] + (c[i + 1] - c[i - 1]) * k) * H); bud = 0; break; } } if (c.length === 2) tx.lineTo(c[0] * W + .1, c[1] * H); tx.stroke(); }
      tx.globalCompositeOperation = 'source-in'; tx.drawImage(img, 0, 0, W, H); x.clearRect(0, 0, W, H); x.globalAlpha = 0.15; x.drawImage(img, 0, 0, W, H); x.globalAlpha = 1; x.drawImage(tmp, 0, 0);
      if (p < 1) anim = requestAnimationFrame(step); else setTimeout(draw, 600); };
    step(); };
  $('#peOk').onclick = () => { snap(true); it.draw.paths = paths.filter(p => p.length >= 2); it.draw.brush = brush; it.draw.mode = 'custom'; closeModal(); changed(); };
}
