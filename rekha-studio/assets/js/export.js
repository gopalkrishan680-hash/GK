/* Rekha Studio — export. Every frame is drawn at its exact time and encoded with WebCodecs into an MP4.
   Where WebCodecs is missing it records in real time (MediaRecorder). Sizes 360p … 4K, social shapes, custom size, 24–60 fps. */
'use strict';
const EXPORT = (() => {
  const RES = [[360, '360p'], [480, '480p'], [720, '720p HD'], [1080, '1080p Full HD'], [1440, '1440p 2K'], [2160, '2160p 4K']];
  const QUAL = { low: ['Small file', 0.05], medium: ['Medium', 0.08], high: ['High', 0.12], max: ['Best', 0.2] };
  const PRESETS = [['', 'Same as the video'], ['1920x1080', 'YouTube 16:9'], ['1080x1920', 'Shorts / Reels / TikTok 9:16'], ['1080x1080', 'Instagram / Facebook square'], ['1080x1350', 'Instagram portrait 4:5'], ['1280x720', 'Facebook / LinkedIn 720p'], ['custom', 'Custom size…']];
  let job = null;
  const even = v => Math.max(2, Math.round(v / 2) * 2);
  function sizeFor(P, o) {
    if (o.preset === 'custom') return [even(+o.cw || 1280), even(+o.ch || 720)];
    if (o.preset) { const [w, h] = o.preset.split('x').map(Number); return [w, h]; }
    const [DW, DH] = ENGINE.dims(P), r = +o.res, k = r / Math.min(DW, DH); return [even(DW * k), even(DH * k)];
  }
  async function pickVideo(W, H, fps, bitrate) {
    const list = [['avc1.640028', 'avc'], ['avc1.640033', 'avc'], ['avc1.640034', 'avc'], ['avc1.4d0033', 'avc'], ['avc1.42003e', 'avc'], ['vp09.00.51.08', 'vp9'], ['av01.0.12M.08', 'av1']];
    for (const [codec, mux] of list) { const cfg = { codec, width: W, height: H, bitrate, framerate: fps }; if (mux === 'avc') cfg.avc = { format: 'avc' }; try { if ((await VideoEncoder.isConfigSupported(cfg)).supported) return { cfg, mux }; } catch (_) {} }
    return null;
  }
  async function pickAudio(sr) {
    for (const [codec, mux] of [['mp4a.40.2', 'aac'], ['opus', 'opus']]) { const cfg = { codec, sampleRate: sr, numberOfChannels: 2, bitrate: 192000 }; try { if ((await AudioEncoder.isConfigSupported(cfg)).supported) return { cfg, mux }; } catch (_) {} }
    return null;
  }
  async function fontsReady(P) {
    const fams = new Set(['Kalam', 'Mukta']); for (const sc of P.scenes) for (const it of sc.items) if (it.text) fams.add(it.text.font);
    try { await Promise.all([...fams].flatMap(f => [document.fonts.load(`400 40px "${f}"`, 'Aa'), document.fonts.load(`700 40px "${f}"`, 'Aa'), document.fonts.load(`700 40px "${f}"`, 'अआ')])); } catch (_) {}
    ENGINE.clearCaches(); await yieldNow();
    // every hand picture the video uses (each tool + the eraser) must be loaded before frame 1
    const hands = []; for (const sc of P.scenes) { const h = ENGINE.sceneLook(P, sc).hand; if (h.kind !== 'none') hands.push(h, { ...h, tool: 'eraser' }); }
    const t0 = performance.now(); while (hands.some(h => !HANDS.get(h)) && performance.now() - t0 < 4000) await new Promise(r => setTimeout(r, 50));
  }
  // draw frame t (design aspect fitted inside W×H when a custom size has another shape)
  function frame(ctx, W, H, pl, t, fit) {
    if (!fit) return ENGINE.render(ctx, W, H, pl, t);
    const c = fit.c; ENGINE.render(c.getContext('2d'), c.width, c.height, pl, t);
    ctx.fillStyle = fit.bg; ctx.fillRect(0, 0, W, H); ctx.drawImage(c, fit.x, fit.y, c.width, c.height);
  }
  function fitFor(P, W, H) {
    const [DW, DH] = ENGINE.dims(P); if (Math.abs(W / H - DW / DH) < 0.01) return null;
    const k = Math.min(W / DW, H / DH), c = document.createElement('canvas'); c.width = even(DW * k); c.height = even(DH * k);
    const lk = ENGINE.sceneLook(P, P.scenes[0]); return { c, x: Math.round((W - c.width) / 2), y: Math.round((H - c.height) / 2), bg: lk.bg };
  }
  function sliceBuffer(buf, t0, t1) {
    const sr = buf.sampleRate, a = Math.floor(t0 * sr), b = Math.min(buf.length, Math.ceil(t1 * sr)), n = Math.max(1, b - a);
    const out = new AudioBuffer({ length: n, numberOfChannels: 2, sampleRate: sr });
    for (let c = 0; c < 2; c++) out.copyToChannel(buf.getChannelData(Math.min(c, buf.numberOfChannels - 1)).subarray(a, a + n), c);
    return out;
  }
  async function offline(P, o, ui) {
    const pl = ENGINE.plan(P), [W, H] = sizeFor(P, o), fps = +o.fps, sr = 48000;
    const bitrate = Math.round(W * H * fps * QUAL[o.q][1]);
    const vc = await pickVideo(W, H, fps, bitrate), ac = await pickAudio(sr);
    if (!vc || !ac) return { fallback: true, why: 'This device has no MP4 encoder for ' + W + '×' + H };
    const [t0, t1] = o.range === 'scene' ? (() => { const ps = pl.scenes[S.scene]; return [ps.t0, ps.trans.t1]; })() : [0, pl.total];
    const D = Math.max(0.1, t1 - t0), fit = fitFor(P, W, H), startT = performance.now();
    ui.info('Mixing the sound…');
    let mixed = await AUDIO.mix(P, pl, sr); if (t0 > 0 || t1 < pl.total) mixed = sliceBuffer(mixed, t0, t1);
    const muxer = new Mp4Muxer.Muxer({ target: new Mp4Muxer.ArrayBufferTarget(), video: { codec: vc.mux, width: W, height: H, frameRate: fps }, audio: { codec: ac.mux, numberOfChannels: 2, sampleRate: sr }, fastStart: 'in-memory', firstTimestampBehavior: 'offset' });
    let err = null;
    const aenc = new AudioEncoder({ output: (c, m) => muxer.addAudioChunk(c, m), error: e => err = e }); aenc.configure(ac.cfg);
    const A0 = mixed.getChannelData(0), A1 = mixed.getChannelData(1), N = mixed.length, CH = 4096;
    for (let i = 0; i < N; i += CH) {
      const len = Math.min(CH, N - i), b = new Float32Array(len * 2); b.set(A0.subarray(i, i + len), 0); b.set(A1.subarray(i, i + len), len);
      const ad = new AudioData({ format: 'f32-planar', sampleRate: sr, numberOfFrames: len, numberOfChannels: 2, timestamp: Math.round(i / sr * 1e6), data: b });
      aenc.encode(ad); ad.close(); if (aenc.encodeQueueSize > 32) await yieldNow();
    }
    await aenc.flush(); aenc.close(); if (err) throw err;
    const venc = new VideoEncoder({ output: (c, m) => muxer.addVideoChunk(c, m), error: e => err = e }); venc.configure({ ...vc.cfg, latencyMode: 'quality' });
    const c = document.createElement('canvas'); c.width = W; c.height = H; const ctx = c.getContext('2d');
    const total = Math.max(1, Math.round(D * fps)), fd = 1e6 / fps;
    for (let k = 0; k < total; k++) {
      if (job.cancel) break; if (err) throw err;
      frame(ctx, W, H, pl, t0 + k / fps, fit);
      const vf = new VideoFrame(c, { timestamp: Math.round(k * fd), duration: Math.round(fd) });
      venc.encode(vf, { keyFrame: k % (fps * 2) === 0 }); vf.close();
      while (venc.encodeQueueSize > 6) await yieldNow();
      if (k % 10 === 0) { ui.preview(c); const el = (performance.now() - startT) / 1000, eta = k > 30 ? el / k * (total - k) : 0; ui.prog(k / total, `Drawing ${fmtT(k / fps)} / ${fmtT(D)}${eta ? ` · about ${Math.ceil(eta)} s left` : ''}`); await yieldNow(); }
    }
    if (job.cancel) { try { venc.close(); } catch (_) {} return { cancelled: true }; }
    await venc.flush(); if (err) throw err; muxer.finalize(); try { venc.close(); } catch (_) {}
    return { blob: new Blob([muxer.target.buffer], { type: 'video/mp4' }), ext: 'mp4', W, H, secs: (performance.now() - startT) / 1000 };
  }
  function pickMime() { return ['video/mp4;codecs=avc1.640028,mp4a.40.2', 'video/mp4', 'video/webm;codecs=vp9,opus', 'video/webm;codecs=vp8,opus', 'video/webm'].find(m => window.MediaRecorder && MediaRecorder.isTypeSupported(m)) || ''; }
  async function live(P, o, ui) {
    if (!window.MediaRecorder || !HTMLCanvasElement.prototype.captureStream) throw new Error('This browser cannot make videos. Use Chrome or Edge.');
    const pl = ENGINE.plan(P), [W, H] = sizeFor(P, o), fps = +o.fps, mime = pickMime(), fit = fitFor(P, W, H);
    const [t0, t1] = o.range === 'scene' ? (() => { const ps = pl.scenes[S.scene]; return [ps.t0, ps.trans.t1]; })() : [0, pl.total];
    const c = document.createElement('canvas'); c.width = W; c.height = H; const ctx = c.getContext('2d');
    const actx = new (window.AudioContext || window.webkitAudioContext)(), dest = actx.createMediaStreamDestination();
    ui.info('Mixing the sound…'); let mixed = await AUDIO.mix(P, pl, 48000); mixed = sliceBuffer(mixed, t0, t1);
    const src = actx.createBufferSource(); src.buffer = mixed; src.connect(dest);
    const stream = c.captureStream(fps); dest.stream.getAudioTracks().forEach(t => stream.addTrack(t));
    const rec = new MediaRecorder(stream, { mimeType: mime || undefined, videoBitsPerSecond: Math.round(W * H * fps * QUAL[o.q][1]), audioBitsPerSecond: 192000 });
    const chunks = []; rec.ondataavailable = e => { if (e.data.size) chunks.push(e.data); };
    ui.info(`Recording in real time (${W}×${H}). Keep this screen open.`);
    const start = actx.currentTime + 0.15; let done = false;
    const ended = new Promise(res => { src.onended = res; job.onCancel = () => { try { src.stop(); } catch (_) {} res(); }; });
    rec.start(500); src.start(start);
    const tick = () => { if (done) return; const t = Math.max(0, actx.currentTime - start); frame(ctx, W, H, pl, t0 + t, fit); ui.preview(c); ui.prog(t / (t1 - t0), `Recording ${fmtT(t)} / ${fmtT(t1 - t0)}`); setTimeout(tick, 1000 / fps); };
    tick(); await ended; done = true; frame(ctx, W, H, pl, t1 - 0.001, fit);
    await new Promise(res => { rec.onstop = res; setTimeout(() => { try { rec.stop(); } catch (_) { res(); } }, 300); }); actx.close();
    if (job.cancel) return { cancelled: true };
    return { blob: new Blob(chunks, { type: mime || 'video/webm' }), ext: mime.includes('mp4') ? 'mp4' : 'webm', W, H };
  }
  const safe = P => (P.name || 'video').replace(/[\\/:*?"<>|]+/g, '_').trim() || 'video';
  function open() {
    if (!S.P) return; stopPlay();
    const P = S.P, ex = P.exportOpts = { res: 1080, preset: '', cw: 1280, ch: 720, fps: 30, q: 'high', range: 'all', ...(P.exportOpts || {}) };
    const pl = plan();
    openModal(`<h2>Export video</h2>
      <div class="f2"><div class="f"><label>Size</label><select id="exRes">${RES.map(([r, n]) => `<option value="${r}" ${+ex.res === r ? 'selected' : ''}>${n}</option>`).join('')}</select></div>
      <div class="f"><label>Made for</label><select id="exPreset">${PRESETS.map(([v, n]) => `<option value="${v}" ${ex.preset === v ? 'selected' : ''}>${n}</option>`).join('')}</select></div></div>
      <div class="f2" id="exCustom" ${ex.preset === 'custom' ? '' : 'hidden'}><div class="f"><label>Width</label><input type="number" id="exW" value="${ex.cw}" min="64" max="3840" step="2"></div><div class="f"><label>Height</label><input type="number" id="exH" value="${ex.ch}" min="64" max="3840" step="2"></div></div>
      <div class="f2"><div class="f"><label>Frames per second</label><div class="seg" id="exFps">${[24, 25, 30, 48, 60].map(f => `<button data-v="${f}" class="${+ex.fps === f ? 'on' : ''}">${f}</button>`).join('')}</div></div>
      <div class="f"><label>Quality</label><div class="seg" id="exQ">${Object.entries(QUAL).map(([k, [n]]) => `<button data-v="${k}" class="${ex.q === k ? 'on' : ''}">${n}</button>`).join('')}</div></div></div>
      <div class="f"><label>What to export</label><div class="seg" id="exRange"><button data-v="all" class="${ex.range !== 'scene' ? 'on' : ''}">Whole video (${fmtT(pl.total)})</button><button data-v="scene" class="${ex.range === 'scene' ? 'on' : ''}">Only scene ${S.scene + 1}</button></div></div>
      <p class="muted small" id="exSize"></p>
      <canvas id="exPrev" style="width:100%;max-height:260px;object-fit:contain;background:#eee;border-radius:8px;display:none"></canvas>
      <progress id="exProg" value="0" max="1" hidden></progress><p class="small" id="exInfo"></p>
      <div class="foot"><button class="btn" id="exFrame">Save this frame (PNG)</button><button class="btn" id="exProject">Save project file</button><div class="grow"></div><button class="btn" data-close id="exClose">Close</button><button class="btn danger" id="exCancel" hidden>Cancel</button><button class="btn primary" id="exGo">Export MP4</button></div>`);
    const upd = () => { const [W, H] = sizeFor(P, ex); $('#exSize').textContent = `Output: ${W} × ${H} px, ${ex.fps} fps. ${window.VideoEncoder ? 'Fast export (frame by frame).' : 'This browser records in real time.'}`; $('#exRes').disabled = !!ex.preset; };
    $('#exRes').onchange = e => { ex.res = +e.target.value; upd(); };
    $('#exPreset').onchange = e => { ex.preset = e.target.value; $('#exCustom').hidden = ex.preset !== 'custom'; upd(); };
    $('#exW').oninput = e => { ex.cw = +e.target.value; upd(); }; $('#exH').oninput = e => { ex.ch = +e.target.value; upd(); };
    segBind($('#exFps'), v => { ex.fps = +v; upd(); }); segBind($('#exQ'), v => { ex.q = v; upd(); }); segBind($('#exRange'), v => { ex.range = v; });
    upd();
    $('#exProject').onclick = () => exportProjectFile(P);
    $('#exFrame').onclick = async () => { const [W, H] = sizeFor(P, ex), c = document.createElement('canvas'); c.width = W; c.height = H; await fontsReady(P); frame(c.getContext('2d'), W, H, plan(), S.atHead ? S.t : (plan().scenes[S.scene].t0 + plan().scenes[S.scene].contentEnd + 0.01), fitFor(P, W, H)); c.toBlob(b => download(b, safe(P) + '.png'), 'image/png'); };
    $('#exGo').onclick = () => run(P, ex);
  }
  async function run(P, o) {
    if (job) return; saveProject();
    job = { cancel: false }; const pv = $('#exPrev'), px = pv.getContext('2d');
    const ui = { info: s => $('#exInfo') && ($('#exInfo').textContent = s), prog: (v, s) => { const p = $('#exProg'); if (p) p.value = v; if (s) ui.info(s); }, preview: c => { if (!$('#exPrev')) return; if (pv.width !== 480) { pv.width = 480; pv.height = Math.round(480 * c.height / c.width); } px.drawImage(c, 0, 0, pv.width, pv.height); } };
    $('#exGo').disabled = true; $('#exCancel').hidden = false; $('#exClose').hidden = true; $('#exProg').hidden = false; pv.style.display = 'block';
    $('#exCancel').onclick = () => { job.cancel = true; job.onCancel && job.onCancel(); };
    if (APP) try { RekhaAndroid.keepAwake(true); } catch (_) {}
    let wake = null; try { wake = await navigator.wakeLock?.request('screen'); } catch (_) {}
    let r = null;
    try {
      await fontsReady(P);
      if (window.VideoEncoder && window.AudioEncoder && window.Mp4Muxer) { try { r = await offline(P, o, ui); } catch (e) { console.warn(e); r = { fallback: true, why: e.message }; } }
      else r = { fallback: true };
      if (r.fallback && !job.cancel) { if (r.why) ui.info('Fast export failed (' + r.why + '). Recording in real time…'); r = await live(P, o, ui); }
    } catch (e) { r = { error: e.message || String(e) }; }
    try { wake && wake.release(); } catch (_) {}
    if (APP) try { RekhaAndroid.keepAwake(false); } catch (_) {}
    const done = () => { job = null; if (!$('#exGo')) return; $('#exGo').disabled = false; $('#exCancel').hidden = true; $('#exClose').hidden = false; };
    if (r.cancelled) { done(); return ui.info('Export cancelled.'); }
    if (r.error) { done(); return ui.info('Export failed: ' + r.error); }
    window.__lastExport = r.blob; const name = `${safe(P)}${o.range === 'scene' ? '-scene' + (S.scene + 1) : ''}.${r.ext}`;
    await download(r.blob, name); ui.prog(1);
    if ($('#exInfo')) $('#exInfo').innerHTML = `Video ready: <b>${esc(name)}</b> (${(r.blob.size / 1048576).toFixed(1)} MB, ${r.W}×${r.H})${r.secs ? ' in ' + Math.round(r.secs) + ' s' : ''}. ${APP ? 'Saved in Movies/Rekha Studio. <button class="btn small" id="exShare">Share</button>' : 'Check your Downloads.'}`;
    const sh = $('#exShare'); if (sh) sh.onclick = () => { try { RekhaAndroid.shareLast(); } catch (_) {} };
    done();
  }
  return { open, run, sizeFor, RES, QUAL, busy: () => !!job };
})();
