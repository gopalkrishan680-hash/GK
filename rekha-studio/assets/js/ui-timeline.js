/* Rekha Studio — timeline: scene strip with pictures, transitions, audio tracks with clips (move, trim, fade, volume, loop), play-head */
'use strict';
const scThumbs = new Map();
function sceneThumb(sc) {
  const key = JSON.stringify([sc, S.P.settings.board, S.P.settings.aspect, S.P.settings.customColor, S.P.settings.colorMode, S.P.settings.ink, S.P.settings.strokeStyle]);
  const h = hashStr(key); if (scThumbs.has(sc.id) && scThumbs.get(sc.id)[0] === h) return scThumbs.get(sc.id)[1];
  const [DW, DH] = ENGINE.dims(S.P), c = document.createElement('canvas'); c.height = 90; c.width = Math.round(90 * DW / DH);
  ENGINE.renderSceneEnd(c.getContext('2d'), c.width, c.height, S.P, sc); const u = c.toDataURL('image/jpeg', 0.7); scThumbs.set(sc.id, [h, u]); return u;
}
let zoomPx = 40;
$('#tlZoom').oninput = e => { zoomPx = +e.target.value; UI.timeline(); };
let tlQueued = false;
UI.timeline = () => { if (tlQueued) return; tlQueued = true; requestAnimationFrame(() => { tlQueued = false; buildTimeline(); }); };
function buildTimeline() {
  if (!S.P) return; const pl = plan(), Z = zoomPx, tl = $('#tl'), W = Math.max(pl.total + 4, 20) * Z;
  let h = `<div class="tl-ruler" id="tlRuler" style="width:${W}px">`;
  const step = Z >= 80 ? 1 : Z >= 30 ? 2 : Z >= 15 ? 5 : 10;
  for (let s = 0; s * Z < W; s += step) h += `<i style="left:${s * Z}px">${fmtT(s).replace(/\.0$/, '')}</i>`;
  h += `<div class="tl-label" style="height:22px"><span class="muted small">time</span></div></div><div class="tl-row" style="width:${W}px"><div class="tl-label"><b>Scenes</b><span class="muted small">${pl.scenes.length} · ${fmtT(pl.total)}</span></div>`;
  pl.scenes.forEach((ps, i) => {
    const w = Math.max(24, (ps.t1 - ps.t0) * Z - 2);
    h += `<div class="sc-block ${i === S.scene ? 'on' : ''}" data-i="${i}" draggable="true" style="left:${ps.t0 * Z}px;width:${w}px" title="${esc(ps.sc.name)} · ${fmtT(ps.dur)}"><img src="${sceneThumb(ps.sc)}" alt=""><span class="sn"><b>${i + 1}. ${esc(ps.sc.name)}</b><span class="muted">${fmtT(ps.dur)}</span></span></div>`;
    if (ps.trans.dur > 0) h += `<div class="tr-block" style="left:${ps.trans.t0 * Z}px;width:${Math.max(4, ps.trans.dur * Z)}px" title="${ENGINE.TRANS[ps.trans.type]}"></div>`;
  });
  h += `</div>`;
  for (const tr of S.P.audio.tracks) {
    h += `<div class="tl-row audio" style="width:${W}px" data-tr="${tr.id}"><div class="tl-label"><div class="row"><b style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap;max-width:60px" title="${esc(tr.name)}">${esc(tr.name)}</b><button class="btn small" data-mute="${tr.id}" title="Mute" style="min-height:22px;padding:0 5px">${tr.mute ? '🔇' : '🔊'}</button></div><div class="row"><input type="range" min="0" max="1.5" step="0.05" value="${tr.vol}" data-vol="${tr.id}" title="Track volume"><button class="btn small" data-deltr="${tr.id}" title="Delete track" style="min-height:22px;padding:0 5px">✕</button></div></div>`;
    for (const c of tr.clips) {
      let len = ENGINE.clipLen(c); if (c.loop && c.dur == null) len = Math.max(0, pl.total - c.start);
      const on = S.clipSel === c.id;
      h += `<div class="clip ${tr.kind === 'music' ? 'music' : ''} ${on ? 'on' : ''}" data-c="${c.id}" data-tr="${tr.id}" style="left:${c.start * Z}px;width:${Math.max(10, len * Z)}px" title="${esc(c.name || '')} · ${fmtT(len)}">${c.fadeIn ? `<span class="fade" style="left:0;width:${c.fadeIn * Z}px"></span>` : ''}${c.fadeOut ? `<span class="fade" style="right:0;width:${c.fadeOut * Z}px;transform:scaleX(-1)"></span>` : ''}<span class="trim l" data-trim="l"></span>${c.loop ? '⟳ ' : ''}${esc(c.name || 'clip')}<span class="trim r" data-trim="r"></span></div>`;
    }
    h += `</div>`;
  }
  h += `<div class="playhead" id="playhead"></div>`;
  tl.innerHTML = h; tl.style.width = (W + 110) + 'px';
  UI.playhead();
  // events
  $('#tlRuler').onpointerdown = e => { const r = $('#tlRuler').getBoundingClientRect(); const go = ev => seek((ev.clientX - r.left) / Z); go(e); const mv = ev => go(ev), up = () => { removeEventListener('pointermove', mv); removeEventListener('pointerup', up); }; addEventListener('pointermove', mv); addEventListener('pointerup', up); };
  $$('#tl .sc-block').forEach(b => {
    const i = +b.dataset.i;
    b.onclick = () => { if (S.playing) stopPlay(); S.scene = i; S.sel = []; S.atHead = false; $('#atHead').checked = false; S.camEdit = null; S.t = pl.scenes[i].t0; UI.side(); UI.lib && S.lib === 'scenes' && 0; drawStage(); UI.timeline(); };
    b.ondblclick = () => UI.setSide('scene');
    b.addEventListener('dragstart', e => e.dataTransfer.setData('text/scene', String(i)));
    b.addEventListener('dragover', e => e.preventDefault());
    b.addEventListener('drop', e => { e.preventDefault(); const from = +e.dataTransfer.getData('text/scene'); if (isNaN(from) || from === i) return; snap(true); const [m] = S.P.scenes.splice(from, 1); S.P.scenes.splice(i, 0, m); S.scene = i; changed(); });
  });
  $$('#tl [data-mute]').forEach(b => b.onclick = () => { const tr = S.P.audio.tracks.find(t => t.id === b.dataset.mute); snap(true); tr.mute = !tr.mute; changed('soft'); });
  $$('#tl [data-vol]').forEach(r => r.onchange = () => { const tr = S.P.audio.tracks.find(t => t.id === r.dataset.vol); snap(true); tr.vol = +r.value; changed('soft'); });
  $$('#tl [data-deltr]').forEach(b => b.onclick = () => { const tr = S.P.audio.tracks.find(t => t.id === b.dataset.deltr); if (tr.clips.length && !confirm(`Delete the track "${tr.name}" and its ${tr.clips.length} sound(s)?`)) return; snap(true); S.P.audio.tracks = S.P.audio.tracks.filter(t => t !== tr); changed('soft'); });
  $$('#tl .clip').forEach(el => el.onpointerdown = e => clipDown(e, el));
}
UI.playhead = () => { const p = $('#playhead'); if (!p) return; p.style.left = (110 + S.t * zoomPx) + 'px'; if (innerWidth <= 900) p.style.left = (84 + S.t * zoomPx) + 'px'; if (S.playing) { const sc = $('#tlScroll'), x = S.t * zoomPx; if (x < sc.scrollLeft || x > sc.scrollLeft + sc.clientWidth - 140) sc.scrollLeft = Math.max(0, x - 60); } };
function findClip(id) { for (const tr of S.P.audio.tracks) { const c = tr.clips.find(q => q.id === id); if (c) return [tr, c]; } return [null, null]; }
function clipDown(e, el) {
  e.preventDefault(); const [tr, c] = findClip(el.dataset.c); if (!c) return; stopPlay();
  const Z = zoomPx, x0 = e.clientX, s0 = c.start, o0 = c.offset || 0, trim = e.target.dataset.trim, full = (ASSETS.get(c.ref) || {}).dur || (c.gen ? 1e9 : ENGINE.clipLen(c) + o0);
  const len0 = c.dur != null ? c.dur : (c.loop ? null : Math.max(0.1, full - o0));
  let moved = false; snap(true);
  const mv = ev => {
    const d = (ev.clientX - x0) / Z; if (Math.abs(ev.clientX - x0) > 3) moved = true; if (!moved) return;
    if (!trim) c.start = Math.max(0, +(s0 + d).toFixed(2));
    else if (trim === 'r') { const base = len0 ?? Math.max(0.1, plan().total - s0); c.dur = Math.max(0.1, +(base + d).toFixed(2)); if (!c.loop && c.dur > full - o0) c.dur = +(full - o0).toFixed(2); }
    else { const dd = clamp(d, -o0, (len0 ?? 1e9) - 0.1); c.start = Math.max(0, +(s0 + dd).toFixed(2)); c.offset = +(o0 + dd).toFixed(2); if (len0 != null) c.dur = +(len0 - dd).toFixed(2); }
    S.pl = null; UI.timeline(); drawStage();
  };
  const up = () => { removeEventListener('pointermove', mv); removeEventListener('pointerup', up); if (moved) changed('soft'); else { S.clipSel = c.id; UI.timeline(); clipDialog(tr, c); } };
  addEventListener('pointermove', mv); addEventListener('pointerup', up);
}
function clipDialog(tr, c) {
  const len = ENGINE.clipLen(c);
  openModal(`<h2>${esc(c.name || 'Sound')}</h2><p class="muted small">On the ${esc(tr.name)} track · starts at ${fmtT(c.start)} · ${c.loop && c.dur == null ? 'loops to the end' : 'lasts ' + fmtT(len)}</p>
    <div class="f3"><div class="f"><label>Starts at (s)</label><input type="number" id="clS" step="0.1" min="0" value="${c.start}"></div><div class="f"><label>Skip first (s)</label><input type="number" id="clO" step="0.1" min="0" value="${c.offset || 0}"></div><div class="f"><label>Length (s, empty = all)</label><input type="number" id="clD" step="0.1" min="0.1" value="${c.dur ?? ''}"></div></div>
    <div class="f3"><div class="f"><label>Volume</label><input type="range" id="clV" min="0" max="2" step="0.05" value="${c.vol ?? 1}"></div><div class="f"><label>Fade in (s)</label><input type="number" id="clFi" step="0.1" min="0" value="${c.fadeIn || 0}"></div><div class="f"><label>Fade out (s)</label><input type="number" id="clFo" step="0.1" min="0" value="${c.fadeOut || 0}"></div></div>
    <label class="chk"><input type="checkbox" id="clL" ${c.loop ? 'checked' : ''}> Loop (repeat until the video ends)</label>
    <div class="sec"><h4>Match the drawing to this sound</h4><p class="muted small">Makes scene ${S.scene + 1} last until this sound ends, by changing its hold time.</p><button class="btn" id="clFit">Fit scene ${S.scene + 1} to this sound</button>
      <button class="btn" id="clMove">Move to the start of scene ${S.scene + 1}</button></div>
    <div class="foot"><button class="btn danger" id="clDel">Delete sound</button><div class="grow"></div><button class="btn" id="clPlay">▶ Play from here</button><button class="btn primary" data-close>Done</button></div>`);
  const ch = f => { snap(); f(); changed('soft'); };
  $('#clS').oninput = e => ch(() => c.start = Math.max(0, +e.target.value)); $('#clO').oninput = e => ch(() => c.offset = Math.max(0, +e.target.value));
  $('#clD').oninput = e => ch(() => c.dur = e.target.value === '' ? null : Math.max(0.1, +e.target.value));
  $('#clV').oninput = e => ch(() => c.vol = +e.target.value); $('#clFi').oninput = e => ch(() => c.fadeIn = Math.max(0, +e.target.value)); $('#clFo').oninput = e => ch(() => c.fadeOut = Math.max(0, +e.target.value));
  $('#clL').onchange = e => ch(() => c.loop = e.target.checked);
  $('#clDel').onclick = () => { snap(true); tr.clips = tr.clips.filter(q => q !== c); S.clipSel = null; closeModal(); changed('soft'); };
  $('#clMove').onclick = () => { const ps = plan().scenes[S.scene]; ch(() => c.start = +ps.t0.toFixed(2)); $('#clS').value = c.start; };
  $('#clFit').onclick = () => {
    const pl = plan(), ps = pl.scenes[S.scene], end = c.start + ENGINE.clipLen(c); if (c.loop && c.dur == null) return toast('A looping sound has no end. Set its length first.');
    const sc = curScene(), need = end - ps.t0 - (ps.dur - (+sc.extra || 0)); if (need < 0) return toast(`The drawings take longer than the sound. Make them faster (Layers − buttons) or speed up in Video settings.`);
    ch(() => sc.extra = +need.toFixed(2)); toast(`Scene ${S.scene + 1} now holds ${need.toFixed(1)} s at the end`);
  };
  $('#clPlay').onclick = () => { closeModal(); startPlay(c.start); };
  UI.onModalClose = () => { S.clipSel = null; UI.timeline(); };
}
$('#addScene').onclick = () => UI.addScene(ENGINE.newScene());
$('#addTrack').onclick = () => { const n = prompt('Track name', 'Sound ' + (S.P.audio.tracks.length + 1)); if (!n) return; snap(true); S.P.audio.tracks.push({ id: 't' + uid(), name: n, kind: /music/i.test(n) ? 'music' : 'sfx', vol: 1, mute: false, clips: [] }); changed('soft'); toast('Add sounds from the Audio tab'); };
// start
showHome();
