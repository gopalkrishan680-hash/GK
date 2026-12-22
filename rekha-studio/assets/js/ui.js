/* Rekha Studio — editor core: projects, saving, undo, stage (select / move / resize / rotate / camera frame), playback, keys */
'use strict';
const S = { P: null, scene: 0, sel: [], t: 0, playing: false, atHead: false, pl: null, undo: [], redo: [], lastSnap: 0, camEdit: null, clip: null, clipSel: null, side: 'layers', lib: 'scenes', folder: '' };
const UI = {};

/* ---------------- projects ---------------- */
let saveTimer = 0, thumbTimer = 0;
function plan() { if (!S.pl) S.pl = ENGINE.plan(S.P); return S.pl; }
function curScene() { return S.P.scenes[clamp(S.scene, 0, S.P.scenes.length - 1)]; }
function selItems() { const sc = curScene(); return sc.items.filter(i => S.sel.includes(i.id)); }
function snap(force) { const now = performance.now(); if (!force && now - S.lastSnap < 700) return; S.lastSnap = now; S.undo.push(JSON.stringify(S.P)); if (S.undo.length > 80) S.undo.shift(); S.redo = []; }
function changed(what = 'all') {
  S.pl = null; ENGINE.clearCaches && what === 'text' && 0;
  $('#saveState').textContent = 'Saving…'; clearTimeout(saveTimer); saveTimer = setTimeout(saveProject, 700);
  drawStage(); if (UI.timeline) UI.timeline(); if (what === 'all' && UI.side) UI.side(); if (what === 'layers' && UI.layers) UI.layers();
}
async function saveProject() {
  if (!S.P) return; S.P.updated = Date.now();
  await DB.put('projects', S.P); $('#saveState').textContent = 'Saved';
  clearTimeout(thumbTimer); thumbTimer = setTimeout(saveThumb, 2500);
}
async function saveThumb() { if (!S.P) return; try { const c = document.createElement('canvas'), [DW, DH] = ENGINE.dims(S.P); c.width = 320; c.height = Math.round(320 * DH / DW); ENGINE.renderSceneEnd(c.getContext('2d'), c.width, c.height, S.P, S.P.scenes[0]); await DB.put('kv', c.toDataURL('image/jpeg', 0.7), 'thumb:' + S.P.id); } catch (_) {} }
function undo() { if (!S.undo.length) return toast('Nothing to undo'); S.redo.push(JSON.stringify(S.P)); S.P = JSON.parse(S.undo.pop()); S.sel = []; S.scene = Math.min(S.scene, S.P.scenes.length - 1); changed(); }
function redo() { if (!S.redo.length) return; S.undo.push(JSON.stringify(S.P)); S.P = JSON.parse(S.redo.pop()); S.sel = []; changed(); }

/* ---------------- home ---------------- */
async function showHome() {
  stopPlay(); S.P = null; $('#editor').hidden = true; $('#home').hidden = false;
  const list = (await DB.all('projects')).sort((a, b) => b.updated - a.updated);
  const folders = [...new Set(list.map(p => p.folder).filter(Boolean))].sort();
  $('#folders').innerHTML = ['', ...folders].map(f => `<button class="chip ${S.folder === f ? 'on' : ''}" data-f="${esc(f)}">${f ? '📁 ' + esc(f) : 'All videos'}</button>`).join('');
  $$('#folders .chip').forEach(b => b.onclick = () => { S.folder = b.dataset.f; showHome(); });
  const shown = list.filter(p => !S.folder || p.folder === S.folder);
  $('#noProjects').hidden = !!list.length;
  const box = $('#projects'); box.innerHTML = '';
  for (const p of shown) {
    const th = await DB.get('kv', 'thumb:' + p.id);
    const d = document.createElement('div'); d.className = 'card';
    d.innerHTML = `${th ? `<img src="${th}" alt="">` : `<div class="noth">✎</div>`}<div class="meta"><b title="${esc(p.name)}">${esc(p.name)}</b><span class="muted small">${p.scenes.length} sc · ${p.settings.aspect}</span></div>
      <select class="menu" title="More"><option value="">⋯</option><option value="open">Open</option><option value="rename">Rename</option><option value="dup">Duplicate</option><option value="folder">Move to folder</option><option value="file">Save project file</option><option value="del">Delete</option></select>`;
    d.onclick = e => { if (e.target.closest('select')) return; openProject(p.id); };
    d.querySelector('select').onchange = async e => {
      const v = e.target.value; e.target.value = '';
      if (v === 'open') openProject(p.id);
      if (v === 'rename') { const n = prompt('New name', p.name); if (n) { p.name = n; await DB.put('projects', p); showHome(); } }
      if (v === 'dup') { const c = clone(p); c.id = 'p' + uid(); c.name = p.name + ' (copy)'; c.updated = Date.now(); await DB.put('projects', c); const th2 = await DB.get('kv', 'thumb:' + p.id); if (th2) await DB.put('kv', th2, 'thumb:' + c.id); showHome(); }
      if (v === 'folder') { const n = prompt('Folder name (empty = no folder)', p.folder || ''); if (n !== null) { p.folder = n.trim(); await DB.put('projects', p); showHome(); } }
      if (v === 'file') exportProjectFile(p);
      if (v === 'del') { if (confirm(`Delete "${p.name}"? This cannot be undone.`)) { await DB.del('projects', p.id); await DB.del('kv', 'thumb:' + p.id); showHome(); } }
    };
    box.appendChild(d);
  }
  try { await Promise.race([Promise.all(['Kalam', 'Permanent Marker', 'Bangers', 'Caveat', 'Pacifico', 'Yatra One'].flatMap(f => [document.fonts.load(`400 60px "${f}"`, 'Aa'), document.fonts.load(`700 60px "${f}"`, 'आप')])), new Promise(r => setTimeout(r, 2500))]); ENGINE.clearCaches(); } catch (_) {}
  const st = $('#starters'); st.innerHTML = '';
  for (const v of TEMPLATES.VIDEOS) {
    const d = document.createElement('div'); d.className = 'card';
    const c = document.createElement('canvas'); c.width = 320; c.height = 180;
    const P = TEMPLATES.videoFrom(v.id); ENGINE.renderSceneEnd(c.getContext('2d'), 320, 180, P, P.scenes[0]);
    d.appendChild(c); d.insertAdjacentHTML('beforeend', `<div class="meta"><b>${esc(v.n)}</b><span class="muted small">${v.scenes.length} scenes</span></div>`);
    d.onclick = () => newVideoDialog(v.id); st.appendChild(d);
  }
}
function newVideoDialog(starter = '') {
  const d = openModal(`<h2>New video</h2>
    <div class="f"><label>Name</label><input type="text" id="nvName" value="${starter ? esc(TEMPLATES.VIDEOS.find(v => v.id === starter).n) : 'My video'}"></div>
    <div class="f"><label>Shape</label><div class="seg" id="nvAsp">${['16:9', '9:16', '1:1', '4:5'].map((a, i) => `<button data-v="${a}" class="${i ? '' : 'on'}">${a}${a === '16:9' ? ' YouTube' : a === '9:16' ? ' Shorts / Reels' : a === '1:1' ? ' Square' : ' Instagram'}</button>`).join('')}</div></div>
    <div class="f"><label>Start from</label><select id="nvStart"><option value="">Blank video</option>${TEMPLATES.VIDEOS.map(v => `<option value="${v.id}" ${v.id === starter ? 'selected' : ''}>${esc(v.n)}</option>`).join('')}</select></div>
    <div class="f" id="nvBoardF"><label>Board</label><div class="boards" id="nvBoards"></div></div>
    <div class="foot"><button class="btn" data-close>Cancel</button><button class="btn primary" id="nvGo">Create</button></div>`);
  let asp = '16:9', board = 'white';
  segBind($('#nvAsp'), v => asp = v);
  boardPicker($('#nvBoards'), board, v => board = v);
  $('#nvGo').onclick = async () => {
    const st = $('#nvStart').value; const P = st ? TEMPLATES.videoFrom(st, asp) : ENGINE.newProject();
    P.name = $('#nvName').value.trim() || 'My video'; P.settings.aspect = asp; if (!st || board !== 'white') P.settings.board = board;
    if (st) { P.scenes.forEach(sc => { const ids = TEMPLATES.VIDEOS.find(v => v.id === st); }); /* rebuild layout for the chosen shape */ const v = TEMPLATES.VIDEOS.find(x => x.id === st); P.scenes = v.scenes.map(([sid, texts], i) => { const sc = TEMPLATES.sceneFrom(sid, P, texts); sc.name = 'Scene ' + (i + 1); if (v.id === 'glass') sc.camera.mode = 'follow'; return sc; }); }
    await DB.put('projects', P); closeModal(); openProject(P.id);
  };
}
async function openProject(id) {
  const P = await DB.get('projects', id); if (!P) return toast('Video not found');
  migrate(P);
  S.P = P; S.scene = 0; S.sel = []; S.t = 0; S.undo = []; S.redo = []; S.pl = null; S.camEdit = null;
  $('#home').hidden = true; $('#editor').hidden = false; $('#projName').value = P.name;
  // load the assets this video uses
  const ids = new Set(); for (const sc of P.scenes) for (const it of sc.items) if (it.ref && (it.type === 'image' || it.type === 'svg')) ids.add(it.ref);
  for (const tr of P.audio.tracks) for (const c of tr.clips) if (c.ref) ids.add(c.ref);
  if (P.settings.customImageId) ids.add(P.settings.customImageId); if (P.settings.watermark.imageId) ids.add(P.settings.watermark.imageId);
  P.scenes.forEach(s => s.customImageId && ids.add(s.customImageId));
  await Promise.all([...ids].map(i => ASSETS.load(i)));
  ASSETS.loadAll();
  resizeStage(); UI.lib && UI.lib(); UI.side && UI.side(); UI.timeline && UI.timeline(); drawStage();
  if (innerWidth <= 900) showMobile('pSide', 'layers');
}
function migrate(P) { const d = ENGINE.defaultSettings(); P.settings = { ...d, ...P.settings, hand: { ...d.hand, ...(P.settings.hand || {}) }, subtitles: { ...d.subtitles, ...(P.settings.subtitles || {}) }, watermark: { ...d.watermark, ...(P.settings.watermark || {}) }, transition: { ...d.transition, ...(P.settings.transition || {}) } }; if (!P.audio) P.audio = { tracks: [] }; for (const sc of P.scenes) { if (!sc.camera) sc.camera = { mode: 'static', blocks: [] }; } }
async function exportProjectFile(p) {
  toast('Packing the project…');
  const ids = new Set(); for (const sc of p.scenes) for (const it of sc.items) if (it.ref && (it.type === 'image' || it.type === 'svg')) ids.add(it.ref); for (const tr of p.audio.tracks) for (const c of tr.clips) if (c.ref) ids.add(c.ref);
  [p.settings.customImageId, p.settings.watermark && p.settings.watermark.imageId, ...p.scenes.map(s => s.customImageId)].forEach(i => i && ids.add(i));
  const assets = []; for (const id of ids) { const r = await DB.get('assets', id); if (r) assets.push({ id: r.id, kind: r.kind, name: r.name, type: r.type, data: await blobToDataURL(r.blob) }); }
  const blob = new Blob([JSON.stringify({ rekha: 1, project: p, assets })], { type: 'application/json' });
  download(blob, (p.name || 'video').replace(/[^\w\u0900-\u097f -]+/g, '_') + '.rekha.json');
}
async function importProjectFile() {
  const f = await pickFile('.json,application/json'); if (!f) return;
  try {
    const j = JSON.parse(await f.text()); if (!j.project) throw new Error('Not a Rekha Studio project file');
    for (const a of j.assets || []) { const blob = await dataURLToBlob(a.data); await DB.put('assets', { id: a.id, kind: a.kind, name: a.name, type: a.type, blob, added: Date.now() }); }
    const P = j.project; P.id = 'p' + uid(); P.updated = Date.now(); await DB.put('projects', P); toast('Project imported'); openProject(P.id);
  } catch (e) { toast('Could not open: ' + e.message); }
}

/* ---------------- modal helpers ---------------- */
function openModal(html, wide) { $('#dlg').innerHTML = html; $('#dlg').style.maxWidth = wide ? '980px' : ''; $('#modal').hidden = false; $$('#dlg [data-close]').forEach(b => b.onclick = closeModal); return $('#dlg'); }
function closeModal() { $('#modal').hidden = true; $('#dlg').innerHTML = ''; if (UI.onModalClose) { const f = UI.onModalClose; UI.onModalClose = null; f(); } }
$('#modal').addEventListener('pointerdown', e => { if (e.target.id === 'modal') closeModal(); });
function segBind(el, cb, multi) { el.querySelectorAll('button').forEach(b => b.onclick = () => { if (!multi) el.querySelectorAll('button').forEach(x => x.classList.remove('on')); b.classList.toggle('on', multi ? !b.classList.contains('on') : true); cb(b.dataset.v, b); }); }
function boardPicker(el, cur, cb) {
  el.innerHTML = '';
  for (const id of Object.keys(BOARDS)) {
    const b = document.createElement('button'); b.className = id === cur ? 'on' : ''; const c = document.createElement('canvas'); c.width = 160; c.height = 90;
    const x = c.getContext('2d'); x.drawImage(BOARD.bgLayer(id, 160, 90, { customColor: '#ffe8c2' }), 0, 0); const lk = BOARD.look({ board: id, customColor: '#ffe8c2' });
    x.font = '700 22px Kalam'; x.fillStyle = lk.ink; x.textAlign = 'center'; if (lk.style === 'neon') { x.shadowColor = '#fff'; x.shadowBlur = 8; } x.fillText('Abc', 80, 54);
    b.appendChild(c); b.insertAdjacentHTML('beforeend', `<div style="padding:3px">${esc(BOARDS[id].n)}</div>`);
    b.onclick = () => { el.querySelectorAll('button').forEach(z => z.classList.remove('on')); b.classList.add('on'); cb(id); };
    el.appendChild(b);
  }
}

/* ---------------- stage ---------------- */
const cv = $('#cv'), cx = cv.getContext('2d');
let stageK = 1, cssW = 0, cssH = 0;
function resizeStage() {
  if (!S.P) return; const st = $('#stage'), [DW, DH] = ENGINE.dims(S.P);
  const aw = st.clientWidth - 24, ah = st.clientHeight - 24; if (aw < 20 || ah < 20) return;
  const k = Math.min(aw / DW, ah / DH); cssW = Math.floor(DW * k); cssH = Math.floor(DH * k); stageK = k;
  const dpr = Math.min(2, devicePixelRatio || 1); cv.width = Math.round(cssW * dpr); cv.height = Math.round(cssH * dpr); cv.style.width = cssW + 'px'; cv.style.height = cssH + 'px';
  drawStage();
}
new ResizeObserver(() => resizeStage()).observe($('#stage'));
let drawQueued = false;
function drawStage() { if (drawQueued) return; drawQueued = true; requestAnimationFrame(() => { drawQueued = false; drawStageNow(); }); }
function drawStageNow() {
  if (!S.P || !cv.width) return;
  const pl = plan();
  if (S.playing || S.atHead) ENGINE.render(cx, cv.width, cv.height, pl, S.t);
  else ENGINE.renderSceneEnd(cx, cv.width, cv.height, S.P, curScene());
  overlay(); updateTime();
}
function updateTime() { const pl = plan(); $('#time').textContent = `${fmtT(S.t)} / ${fmtT(pl.total)}`; $('#scrub').value = Math.round(S.t / pl.total * 1000); if (UI.playhead) UI.playhead(); }
// world (design px) ↔ css px on the stage
const w2c = (x, y) => [x * stageK, y * stageK];
function overlay() {
  const ov = $('#overlay'), r = cv.getBoundingClientRect(), pr = $('#stage').getBoundingClientRect();
  ov.style.left = (r.left - pr.left) + 'px'; ov.style.top = (r.top - pr.top) + 'px'; ov.style.width = r.width + 'px'; ov.style.height = r.height + 'px';
  let h = '';
  if (!S.playing && !S.atHead) {
    const sc = curScene(), look = ENGINE.sceneLook(S.P, sc), multi = S.sel.length > 1;
    for (const it of sc.items) {
      if (!S.sel.includes(it.id)) continue;
      const [w, hh] = ENGINE.itemSize(it, look), [x, y] = w2c(it.x, it.y), W = w * stageK, H = hh * stageK;
      h += `<div class="sel-box ${multi ? 'multi' : ''}" style="left:${x - W / 2}px;top:${y - H / 2}px;width:${W}px;height:${H}px;transform:rotate(${it.rot || 0}deg)">` +
        (multi ? '' : ['nw', 'ne', 'sw', 'se'].map(c => `<div class="handle" data-h="${c}" style="left:${c[1] === 'w' ? 0 : W}px;top:${c[0] === 'n' ? 0 : H}px"></div>`).join('') + `<div class="handle rot" data-h="rot" style="left:${W / 2}px;top:-26px" title="Rotate"></div>`) + '</div>';
    }
    if (S.camEdit) {
      const b = curScene().camera.blocks.find(q => q.id === S.camEdit);
      if (b) { const [DW, DH] = ENGINE.dims(S.P), w = DW / b.z * stageK, hh = DH / b.z * stageK, [x, y] = w2c(b.x, b.y); h += `<div class="cam-box" id="camBox" style="left:${x - w / 2}px;top:${y - hh / 2}px;width:${w}px;height:${hh}px"><span>Camera ${(+b.z).toFixed(2)}×</span>${['nw', 'ne', 'sw', 'se'].map(c => `<div class="handle" data-c="${c}" style="left:${c[1] === 'w' ? 0 : w}px;top:${c[0] === 'n' ? 0 : hh}px"></div>`).join('')}</div>`; }
    }
  }
  ov.innerHTML = h;
  for (const hd of ov.querySelectorAll('.handle[data-h]')) hd.addEventListener('pointerdown', handleDown);
  const cb = $('#camBox'); if (cb) cb.addEventListener('pointerdown', camDown);
}
function toWorld(e) { const r = cv.getBoundingClientRect(); return [(e.clientX - r.left) / stageK, (e.clientY - r.top) / stageK]; }
function hitItem(wx, wy) {
  const sc = curScene(), look = ENGINE.sceneLook(S.P, sc);
  const order = [...sc.items].sort((a, b) => (b.z || 0) - (a.z || 0) || sc.items.indexOf(b) - sc.items.indexOf(a));
  for (const it of order) {
    const [w, h] = ENGINE.itemSize(it, look), a = -(it.rot || 0) * Math.PI / 180, dx = wx - it.x, dy = wy - it.y;
    const lx = dx * Math.cos(a) - dy * Math.sin(a), ly = dx * Math.sin(a) + dy * Math.cos(a);
    if (Math.abs(lx) <= w / 2 + 6 && Math.abs(ly) <= h / 2 + 6) return it;
  }
  return null;
}
function groupOf(it) { const sc = curScene(); return it.group ? sc.items.filter(i => i.group === it.group).map(i => i.id) : [it.id]; }
function select(ids, add) { S.sel = add ? [...new Set([...S.sel, ...ids])] : ids; S.camEdit = null; UI.side && UI.side(); drawStage(); }
let drag = null;
cv.addEventListener('pointerdown', e => {
  if (!S.P) return;
  if (S.playing) stopPlay();
  if (S.atHead) { S.atHead = false; $('#atHead').checked = false; }
  const [wx, wy] = toWorld(e), it = hitItem(wx, wy);
  if (!it) { if (S.sel.length) select([]); return; }
  const ids = groupOf(it);
  if (e.shiftKey || e.ctrlKey || e.metaKey) { if (S.sel.includes(it.id)) S.sel = S.sel.filter(i => !ids.includes(i)); else S.sel = [...new Set([...S.sel, ...ids])]; UI.side && UI.side(); drawStage(); return; }
  if (!S.sel.includes(it.id)) select(ids);
  drag = { mode: 'move', x0: wx, y0: wy, start: selItems().map(i => [i, i.x, i.y]), moved: false };
  cv.setPointerCapture(e.pointerId);
  if (innerWidth > 900 && S.side !== 'item' && S.sel.length === 1) { /* keep the user's tab */ }
});
cv.addEventListener('pointermove', e => {
  if (!drag) return; const [wx, wy] = toWorld(e);
  if (drag.mode === 'move') { const dx = wx - drag.x0, dy = wy - drag.y0; if (!drag.moved && Math.hypot(dx, dy) * stageK < 3) return; if (!drag.moved) { snap(true); drag.moved = true; } for (const [i, x, y] of drag.start) { i.x = Math.round(x + dx); i.y = Math.round(y + dy); } S.pl = null; drawStage(); }
});
cv.addEventListener('pointerup', () => { if (drag && drag.moved) changed('soft'), UI.itemFields && UI.itemFields(); drag = null; });
cv.addEventListener('dblclick', e => { const [wx, wy] = toWorld(e), it = hitItem(wx, wy); if (it) { select(groupOf(it)); UI.setSide('item'); setTimeout(() => { const t = $('#itText'); if (t) { t.focus(); t.select(); } }, 50); } });
function handleDown(e) {
  e.stopPropagation(); e.preventDefault(); const it = selItems()[0]; if (!it) return; snap(true);
  const h = e.target.dataset.h, [wx, wy] = toWorld(e), d0 = Math.hypot(wx - it.x, wy - it.y), w0 = it.w, a0 = Math.atan2(wy - it.y, wx - it.x), r0 = it.rot || 0, fs0 = it.text && it.text.size;
  const move = ev => {
    const [x, y] = toWorld(ev);
    if (h === 'rot') { let r = r0 + (Math.atan2(y - it.y, x - it.x) - a0) * 180 / Math.PI; if (!ev.shiftKey) { const s = Math.round(r / 15) * 15; if (Math.abs(s - r) < 4) r = s; } it.rot = Math.round(((r + 540) % 360) - 180); }
    else { const k = Math.max(0.05, Math.hypot(x - it.x, y - it.y) / Math.max(1, d0)); if (it.type === 'text' && !ev.altKey) { it.text.size = Math.max(10, Math.round(fs0 * k)); it.w = Math.max(60, Math.round(w0 * k)); } else it.w = Math.max(12, Math.round(w0 * k)); }
    S.pl = null; drawStage();
  };
  const up = () => { removeEventListener('pointermove', move); removeEventListener('pointerup', up); changed('soft'); UI.itemFields && UI.itemFields(); };
  addEventListener('pointermove', move); addEventListener('pointerup', up);
}
function camDown(e) {
  e.stopPropagation(); e.preventDefault(); const b = curScene().camera.blocks.find(q => q.id === S.camEdit); if (!b) return; snap(true);
  const [DW, DH] = ENGINE.dims(S.P), c = e.target.dataset.c, [wx, wy] = toWorld(e), x0 = b.x, y0 = b.y, z0 = b.z;
  const move = ev => {
    const [x, y] = toWorld(ev);
    if (!c) { b.x = Math.round(x0 + x - wx); b.y = Math.round(y0 + y - wy); }
    else { const hw = Math.max(Math.abs(x - b.x), Math.abs(y - b.y) * DW / DH); b.z = clamp(DW / 2 / Math.max(20, hw), 1, 6); }
    const hw = DW / 2 / b.z, hh = DH / 2 / b.z; b.x = clamp(b.x, hw, DW - hw); b.y = clamp(b.y, hh, DH - hh);
    S.pl = null; drawStage();
  };
  const up = () => { removeEventListener('pointermove', move); removeEventListener('pointerup', up); changed('soft'); UI.side && UI.side(); };
  addEventListener('pointermove', move); addEventListener('pointerup', up);
}
// drop library tiles on the stage
cv.addEventListener('dragover', e => e.preventDefault());
cv.addEventListener('drop', e => { e.preventDefault(); const data = e.dataTransfer.getData('text/rekha'); if (!data) return; const [wx, wy] = toWorld(e); UI.addFromLib && UI.addFromLib(JSON.parse(data), wx, wy); });

/* ---------------- playback ---------------- */
let raf = 0, playT0 = 0, playFrom = 0;
async function startPlay(from) {
  const pl = plan(); if (from != null) S.t = from; if (S.t >= pl.total - 0.05) S.t = 0;
  S.playing = true; $('#play').textContent = '❚❚'; S.camEdit = null;
  playFrom = S.t; playT0 = performance.now();
  AUDIO.play(S.P, pl, S.t).catch(e => console.warn(e));
  const tick = () => {
    if (!S.playing) return;
    const at = AUDIO.now(); S.t = at != null && at >= playFrom - 0.2 ? Math.max(playFrom, at) : playFrom + (performance.now() - playT0) / 1000;
    if (S.t >= pl.total) { S.t = pl.total; stopPlay(); drawStage(); return; }
    const si = pl.scenes.findIndex(s => S.t < s.trans.t1); if (si >= 0 && si !== S.scene) { S.scene = si; UI.timeline && UI.timeline(); }
    drawStageNow(); raf = requestAnimationFrame(tick);
  };
  raf = requestAnimationFrame(tick);
}
function stopPlay() { if (!S.playing) return; S.playing = false; cancelAnimationFrame(raf); AUDIO.stop(); $('#play').textContent = '▶'; S.atHead = true; $('#atHead').checked = true; drawStage(); }
$('#play').onclick = () => S.playing ? stopPlay() : startPlay();
$('#previewAll').onclick = () => { S.scene = 0; startPlay(0); };
$('#scrub').oninput = e => { stopPlay(); const pl = plan(); S.t = e.target.value / 1000 * pl.total; S.atHead = true; $('#atHead').checked = true; const si = pl.scenes.findIndex(s => S.t < s.trans.t1); if (si >= 0) S.scene = si; drawStage(); UI.timeline && UI.timeline(); };
$('#atHead').onchange = e => { S.atHead = e.target.checked; drawStage(); };
function seek(t) { stopPlay(); const pl = plan(); S.t = clamp(t, 0, pl.total); S.atHead = true; $('#atHead').checked = true; const si = pl.scenes.findIndex(s => S.t < s.trans.t1); if (si >= 0 && si !== S.scene) { S.scene = si; S.sel = []; UI.side && UI.side(); } drawStage(); UI.timeline && UI.timeline(); }

/* ---------------- keys ---------------- */
addEventListener('keydown', e => {
  if (!S.P || !$('#modal').hidden) { if (e.key === 'Escape') closeModal(); return; }
  const tag = (e.target.tagName || '').toLowerCase(), typing = tag === 'input' && !['range', 'checkbox', 'color', 'radio'].includes(e.target.type) || tag === 'textarea' || tag === 'select';
  const mod = e.ctrlKey || e.metaKey;
  if (mod && e.key.toLowerCase() === 'z' && !typing) { e.preventDefault(); e.shiftKey ? redo() : undo(); return; }
  if (mod && e.key.toLowerCase() === 'y' && !typing) { e.preventDefault(); redo(); return; }
  if (typing) return;
  if (e.key === ' ') { e.preventDefault(); S.playing ? stopPlay() : startPlay(); return; }
  const items = selItems(); if (!items.length) return;
  if (e.key === 'Delete' || e.key === 'Backspace') { e.preventDefault(); UI.deleteSel(); return; }
  if (e.key.startsWith('Arrow')) { e.preventDefault(); snap(); const d = e.shiftKey ? 10 : 1; for (const i of items) { if (e.key === 'ArrowLeft') i.x -= d; if (e.key === 'ArrowRight') i.x += d; if (e.key === 'ArrowUp') i.y -= d; if (e.key === 'ArrowDown') i.y += d; } changed('soft'); UI.itemFields && UI.itemFields(); return; }
  if (mod && e.key.toLowerCase() === 'c') { S.clip = JSON.stringify(items); toast('Copied ' + items.length); return; }
  if (mod && e.key.toLowerCase() === 'v') { UI.paste(); return; }
  if (mod && e.key.toLowerCase() === 'd') { e.preventDefault(); S.clip = JSON.stringify(items); UI.paste(); return; }
  if (mod && e.key.toLowerCase() === 'g') { e.preventDefault(); UI.group(!e.shiftKey); return; }
});

/* ---------------- top bar ---------------- */
$('#backHome').onclick = async () => { clearTimeout(saveTimer); await saveProject(); await saveThumb(); showHome(); };
$('#projName').oninput = e => { S.P.name = e.target.value; changed('soft'); };
$('#undo').onclick = undo; $('#redo').onclick = redo;
$('#newVideo').onclick = () => newVideoDialog();
$('#importProj').onclick = importProjectFile;
window.onHandReady = () => drawStage();
window.onFontReady = () => drawStage();
window.onAssetReady = () => { BOARD.clear(); drawStage(); };
document.fonts.addEventListener && document.fonts.addEventListener('loadingdone', () => { ENGINE.clearCaches(); drawStage(); });
// mobile panel switching
function showMobile(panel, tab) {
  for (const id of ['pLib', 'pSide', 'pTime']) $('#' + id).classList.toggle('show', id === panel);
  $$('#mtabs button').forEach(b => b.classList.toggle('on', b.dataset.p === panel && (!b.dataset.t || b.dataset.t === tab)));
  if (panel === 'pLib' && tab) UI.setLib(tab); if (panel === 'pSide' && tab) UI.setSide(tab); if (panel === 'pTime') UI.timeline();
}
$$('#mtabs button').forEach(b => b.onclick = () => showMobile(b.dataset.p, b.dataset.t));
addEventListener('beforeunload', () => { if (S.P) { DB.put('projects', S.P); } });
// files shared into the Android app (pictures, SVG, sound, project file)
const shared = {};
window.receiveSharedChunk = (id, b64) => { (shared[id] = shared[id] || []).push(Uint8Array.from(atob(b64), c => c.charCodeAt(0))); };
window.receiveSharedEnd = async (id, name, mime) => {
  const blob = new Blob(shared[id] || [], { type: mime }); delete shared[id];
  try {
    if (/json/.test(mime) || /\.json$/i.test(name)) { const j = JSON.parse(await blob.text()); if (!j.project) throw new Error('not a project'); for (const a of j.assets || []) await DB.put('assets', { id: a.id, kind: a.kind, name: a.name, type: a.type, blob: await dataURLToBlob(a.data), added: Date.now() }); const P = j.project; P.id = 'p' + uid(); P.updated = Date.now(); await DB.put('projects', P); return openProject(P.id); }
    const kind = /svg/.test(mime) || /\.svg$/i.test(name) ? 'svg' : mime.startsWith('image/') ? 'image' : mime.startsWith('audio/') ? 'audio' : null;
    if (!kind) return toast('Rekha Studio cannot use this file: ' + name);
    if (kind === 'image' && UI.picsReceive) { UI.picsReceive(blob, name); return; }   // a grid for the AI pictures
    const a = await ASSETS.add(kind, blob, name); if (a.error) return toast('Could not read ' + name + ': ' + a.error);
    if (kind === 'audio' && UI.scriptVoice) { UI.scriptVoice(a); return; }
    if (kind === 'audio' && (!S.P || $('#editor').hidden)) { await UI.scriptDialog(false); if (UI.scriptVoice) UI.scriptVoice(a); toast('Voice added. Paste your script and press Make the video.'); return; }
    if (!S.P) { toast(name + ' saved in Uploads. Open a video to use it.'); return; }
    if (kind === 'audio') { UI.setLib('audio'); toast('Sound saved. Add it from Audio → Your sounds.'); } else UI.addFromLib({ kind: 'asset', id: a.id });
  } catch (e) { toast('Could not open ' + name + ': ' + e.message); }
};
if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {});
