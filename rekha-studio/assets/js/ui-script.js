/* Rekha Studio — the "Script + voice → video" screen. */
'use strict';
UI.scriptDialog = async fromEditor => {
  const P0 = fromEditor ? S.P : null, saved = (await DB.get('kv', 'autoOpts').catch(() => null)) || {};
  const o = { script: '', voiceId: null, aspect: '16:9', board: 'white', hand: 'real', person: '0', text: 'keys', font: 'Kalam', length: 'mid', camera: 'static', trans: 'fade', rub: false, subs: false, music: '', exact: false, ...saved };
  if (P0) { Object.assign(o, P0.script && P0.script.opts || {}, { aspect: P0.settings.aspect, board: P0.settings.board }); o.script = P0.script ? P0.script.text : P0.scenes.map(s => s.subtitle).filter(Boolean).join('\n'); o.voiceId = P0.script ? P0.script.voiceId : null; o.pics = { ...(P0.script && P0.script.opts && P0.script.opts.pics || {}) }; o.picTexts = P0.script && P0.script.opts && P0.script.opts.picTexts || null; if (!o.voiceId) { const vc = P0.audio.tracks.filter(t => t.kind === 'voice').flatMap(t => t.clips)[0]; if (vc) o.voiceId = vc.ref; } }
  else { o.script = saved.draft || ''; o.voiceId = null; }
  const seg = (id, list, cur) => `<div class="seg" id="${id}">${list.map(([v, n]) => `<button data-v="${v}" class="${String(v) === String(cur) ? 'on' : ''}">${n}</button>`).join('')}</div>`;
  const d = openModal(`<h2>✨ Script + voice → video <span class="ver">v1.2.1</span></h2>
    <p class="muted small" style="margin:-6px 0 10px">Paste your script and add your voice-over. Every sentence gets drawings from its own words, drawn while you say them. Works for Hindi, Hinglish and English.</p>
    <div class="f"><label>1 · Your script</label><textarea id="avScript" rows="7" placeholder="Paste your script here. Each sentence becomes a moment in the video.&#10;&#10;Example: Paisa bachana mushkil lagta hai? Har mahine sirf 10% bachao. 5 saal mein ye bachat aapka sabse bada sahara banegi.">${esc(o.script)}</textarea><div class="muted small" id="avCount"></div></div>
    <div class="f"><label>2 · Your voice-over</label><div class="row"><button class="btn" id="avUp">⬆ Upload voice file</button><button class="btn" id="avRec">● Record now</button><select id="avOld" style="width:auto;max-width:220px"></select></div>
      <div class="row" style="margin-top:6px"><span id="avVoice" class="small"></span></div><audio id="avPlay" controls hidden style="width:100%;margin-top:6px;height:36px"></audio></div>
    <div class="f"><label>3 · Timing</label>${seg('avTime', [['quick', 'Quick — from the pauses in your voice'], ['exact', 'Exact — AI listens to every word']], o.exact ? 'exact' : 'quick')}
      <div class="muted small" style="margin-top:4px">Exact needs internet the first time (about 85 MB, kept after that) and takes about a minute for a 3-minute voice. Quick works offline at once.</div></div>
    <div class="f hl-box"><label>4 · 🧽 Eraser rubbing (the hand rubs old drawings off before drawing new ones)</label>${seg('avRub', [['off', 'OFF — old drawings fade away'], ['on', 'ON — hand rubs them off']], o.rub === true ? 'on' : 'off')}</div>
    <details class="f hl-box" id="avPicsBox" open><summary style="cursor:pointer;font-weight:700;margin-bottom:8px">5 · 🖼 AI picture prompts — 3×2 / 3×3 grid (paste the images back here) <span class="muted small" id="avPicN"></span></summary><div id="avPics"></div></details>
    <details class="f" id="avLook"><summary style="cursor:pointer;font-weight:600;margin-bottom:8px">6 · Look and style (shape, board, hand, words, music…)</summary>
      <div class="f"><label>Shape</label>${seg('avAsp', [['16:9', '16:9 YouTube'], ['9:16', '9:16 Shorts / Reels'], ['1:1', '1:1 Square'], ['4:5', '4:5 Instagram']], o.aspect)}</div>
      <div class="f"><label>Board</label><div class="boards" id="avBoards"></div></div>
      <div class="f"><label>Hand</label>${seg('avHand', [['real', 'Real hand'], ['cartoon', 'Cartoon hand'], ['none', 'No hand']], o.hand)}</div>
      <div class="f"><label>Main person (people named in the script, like a doctor or a farmer, are drawn as themselves)</label><select id="avPerson"><option value="none">No person — only drawings and words</option>${PEOPLE.PRESETS.map(([n], i) => `<option value="${i}" ${String(o.person) === String(i) ? 'selected' : ''}>${esc(n)}</option>`).join('')}</select></div>
      <div class="f"><label>Words on the board</label>${seg('avText', [['keys', 'Key words'], ['full', 'Whole sentence'], ['none', 'No words']], o.text)}</div>
      <div class="f"><label>Handwriting</label><select id="avFont">${allFonts().map(f => `<option ${f === o.font ? 'selected' : ''} style="font-family:'${f}'">${esc(f)}</option>`).join('')}</select></div>
      <div class="f"><label>New scene</label>${seg('avLen', [['each', 'Every sentence'], ['mid', 'About every 6 s'], ['long', 'About every 10 s']], o.length)}</div>
      <div class="f"><label>Change between scenes</label><select id="avTrans">${Object.entries(ENGINE.TRANS).map(([id, n]) => `<option value="${id}" ${id === o.trans ? 'selected' : ''}>${esc(n)}</option>`).join('')}</select></div>
      <div class="f"><label>Camera</label>${seg('avCam', [['static', 'Still'], ['follow', 'Follows the hand (zooms in)']], o.camera)}</div>
      <div class="f"><label>Music (made in the app, free to use — it gets quieter while you speak)</label><select id="avMusic"><option value="">No music</option>${Object.entries(MUSIC.TRACKS).map(([id, m]) => `<option value="${id}" ${id === o.music ? 'selected' : ''}>${esc(m.n)}</option>`).join('')}</select></div>
      <label class="chk"><input type="checkbox" id="avSubs" ${o.subs ? 'checked' : ''}> Subtitles at the bottom (the word being spoken lights up)</label>
    </details>
    <div class="small" id="avMsg" style="min-height:18px;color:var(--acc);font-weight:600"></div>
    <div class="foot"><button class="btn" data-close>Cancel</button><button class="btn primary" id="avGo">✨ ${P0 ? 'Remake this video' : 'Make the video'}</button></div>`);
  const ta = $('#avScript'), msg = t => { const m = $('#avMsg'); if (m) m.textContent = t; };
  const count = () => { const n = AUTO.splitSentences(ta.value).length, w = ta.value.split(/\s+/).filter(Boolean).length; $('#avCount').textContent = n ? `${n} sentences · ${w} words · about ${fmtT(w / 2.4)} when read aloud` : ''; };
  ta.oninput = () => { count(); clearTimeout(UI.draftT); UI.draftT = setTimeout(() => { if (!P0) DB.put('kv', { ...o, draft: ta.value }, 'autoOpts').catch(() => {}); }, 600); }; count();
  const showVoice = async () => {
    const a = o.voiceId ? ASSETS.get(o.voiceId) || await ASSETS.load(o.voiceId) : null, el = $('#avVoice'), pl = $('#avPlay'); if (!el) return;
    if (a && a.buffer) { el.innerHTML = `🎙 <b>${esc(a.name)}</b> · ${fmtT(a.dur)} <button class="btn small" id="avNoVoice">Remove</button>`; pl.hidden = false; pl.src = URL.createObjectURL(a.blob); $('#avNoVoice').onclick = () => { o.voiceId = null; showVoice(); }; }
    else { el.innerHTML = '<span class="muted">No voice yet — without one, the video uses a calm reading speed (you can add the voice later and remake).</span>'; pl.hidden = true; }
    const sel = $('#avOld'), list = ASSETS.list('audio').filter(x => !x.error);
    sel.innerHTML = `<option value="">…or pick an earlier sound</option>` + list.map(x => `<option value="${x.id}" ${x.id === o.voiceId ? 'selected' : ''}>${esc(x.name)} (${fmtT(x.dur || 0)})</option>`).join(''); sel.hidden = !list.length;
  };
  UI.scriptVoice = async a => { o.voiceId = a.id; await showVoice(); };
  showVoice();
  $('#avOld').onchange = e => { if (e.target.value) { o.voiceId = e.target.value; showVoice(); } };
  $('#avUp').onclick = async () => {
    const f = await pickFile('audio/*,.mp3,.wav,.m4a,.aac,.ogg,.opus,.webm,video/mp4'); if (!f) return;
    msg('Reading the voice…'); const a = await ASSETS.add('audio', f, f.name); msg('');
    if (a.error || !a.buffer) return toast('Could not read this sound: ' + (a.error || 'unknown format'));
    o.voiceId = a.id; showVoice();
  };
  $('#avRec').onclick = async () => {
    const b = $('#avRec');
    if (AUDIO.recording()) { const blob = await AUDIO.recordStop(); clearInterval(UI.avRecT); b.textContent = '● Record now'; if (!blob) return; const a = await ASSETS.add('audio', blob, 'Voice ' + new Date().toLocaleTimeString()); if (a.error) return toast('Recording failed: ' + a.error); o.voiceId = a.id; msg(''); showVoice(); return; }
    try { await AUDIO.recordStart(); b.textContent = '■ Stop recording'; UI.avRecT = setInterval(() => msg('Recording… ' + fmtT(AUDIO.recSeconds()) + ' — read your script, then press Stop'), 200); }
    catch (e) { toast('Microphone not allowed: ' + e.message); }
  };
  // a voice file dropped on the window
  d.ondragover = e => e.preventDefault();
  d.ondrop = async e => { e.preventDefault(); const f = [...e.dataTransfer.files].find(x => /^audio|video\/mp4/.test(x.type)); if (!f) return; const a = await ASSETS.add('audio', f, f.name); if (!a.error) { o.voiceId = a.id; showVoice(); } };
  segBind($('#avTime'), v => o.exact = v === 'exact'); segBind($('#avRub'), v => o.rub = v === 'on'); segBind($('#avAsp'), v => o.aspect = v); segBind($('#avHand'), v => o.hand = v); segBind($('#avText'), v => o.text = v);
  segBind($('#avLen'), v => o.length = v); segBind($('#avCam'), v => o.camera = v);
  boardPicker($('#avBoards'), o.board, v => o.board = v);
  const picKeys = ['pics', 'picTexts', 'picGrid', 'picEvery', 'picStyle', 'picMode', 'picNotes', 'picIndian', 'character'];
  const savePics = () => {
    const n = Object.values(o.pics || {}).filter(Boolean).length, el = $('#avPicN'); if (el) el.textContent = n ? `· ${n} added` : '';
    if (P0) { if (P0.script) { P0.script.opts = P0.script.opts || {}; for (const k of picKeys) P0.script.opts[k] = o[k]; DB.put('projects', P0).catch(() => {}); } }
    else DB.put('kv', { ...o, script: '', voiceId: null, draft: ta.value }, 'autoOpts').catch(() => {});
  };
  const picUI = PICS.panel($('#avPics'), o, () => ta.value, savePics); savePics();
  $('#avAsp').addEventListener('click', () => setTimeout(picUI.refresh, 0));
  UI.onModalClose = () => { UI.scriptVoice = null; UI.picsReceive = null; if (AUDIO.recording()) AUDIO.recordStop(); clearInterval(UI.avRecT); };
  $('#avGo').onclick = async () => {
    if (!ta.value.trim()) return toast('Paste your script first');
    if (AUDIO.recording()) return toast('Stop the recording first');
    Object.assign(o, { script: ta.value, person: $('#avPerson').value, font: $('#avFont').value, trans: $('#avTrans').value, music: $('#avMusic').value, subs: $('#avSubs').checked });
    if (P0 && !confirm('Remake this video from the script? Its scenes are replaced (Undo brings them back).')) return;
    const btn = $('#avGo'); btn.disabled = true; btn.textContent = 'Working…';
    try {
      if (P0) snap(true);
      const r = await AUTO.build({ ...o, into: P0 || null, name: (ta.value.trim().split(/[\n.!?।]/)[0] || 'Script video').slice(0, 40) }, msg);
      const { voiceId, script, pics, picTexts, ...keep } = o; DB.put('kv', { ...keep, draft: '' }, 'autoOpts').catch(() => {});
      if (o.music) { msg('Making the music…'); await MUSIC.get(o.music, Math.min(240, Math.max(30, r.D + 3))).catch(() => {}); }
      await DB.put('projects', r.P); UI.onModalClose = null; UI.scriptVoice = null; UI.picsReceive = null; closeModal();
      if (P0) { S.P = r.P; S.scene = 0; S.sel = []; S.t = 0; changed(); resizeStage(); } else await openProject(r.P.id);
      saveThumb();
      const np = Object.values(o.pics || {}).filter(Boolean).length; toast(`Made ${r.scenes} scenes from ${r.sentences} sentences${np ? ` with ${np} of your pictures` : ''}${o.voiceId ? ', in time with your voice' : ''}. Press ▶ to watch.`, 5000);
    } catch (e) { console.error(e); toast('Could not make the video: ' + (e.message || e), 6000); btn.disabled = false; btn.textContent = '✨ Try again'; msg(''); }
  };
};
$('#scriptVideo').onclick = () => UI.scriptDialog(false);
$('#openScript').onclick = () => { stopPlay(); UI.scriptDialog(true); };
