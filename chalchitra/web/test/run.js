// Drives the real app in Chromium: every template is previewed and exported, and the MP4 checked with ffprobe.
// PART=templates, editor, film, films, epic, script or ai runs one part (they can run side by side); ONLY=title,gend picks templates.
// node test/run.js [--thumbs]   (--thumbs also refreshes static/thumbs)
const { chromium } = require('playwright'), fs = require('fs'), path = require('path'), http = require('http'), os = require('os');
const { execFileSync } = require('child_process');
const root = path.join(__dirname, '../../android/app/src/main/assets/www'), out = process.env.OUT || fs.mkdtempSync(path.join(os.tmpdir(), 'chalchitra-'));
const types = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.webp': 'image/webp', '.woff2': 'font/woff2', '.wav': 'audio/wav' };
const server = http.createServer((q, r) => fs.readFile(path.join(root, q.url === '/' ? 'index.html' : q.url), (e, d) => e ? r.writeHead(404).end() : r.writeHead(200, { 'content-type': types[path.extname(q.url)] || 'text/html' }).end(d)));
let failed = 0;
const ok = (c, name, extra = '') => { console.log(c ? 'ok  ' : 'FAIL', name, extra); if (!c) failed++; };
(async () => {
  await new Promise(r => server.listen(0, r));
  const part = process.env.PART, only = process.env.ONLY?.split(',');
  const b = await chromium.launch({ args: ['--enable-unsafe-swiftshader'] });
  const p = await b.newPage({ viewport: { width: 412, height: 915 } });
  const logs = []; p.on('pageerror', e => logs.push(e.message)); p.on('console', m => m.type() === 'error' && !/404/.test(m.text()) && logs.push(m.text()));
  const errText = () => p.locator('#error').evaluate(e => e.hidden ? '' : e.textContent);
  const setCode = async c => { await p.click('[data-tab=code]'); await p.click('.cm-content'); await p.keyboard.press('Control+a'); await p.evaluate(t => { const d = new DataTransfer(); d.setData('text/plain', t); document.querySelector('.cm-content').dispatchEvent(new ClipboardEvent('paste', { clipboardData: d, bubbles: true, cancelable: true })); }, c); };
  const xport = async () => { await p.click('#export'); await p.waitForFunction(() => /ready|not made/.test(document.getElementById('xtitle').textContent), null, { timeout: 900000 }); return p.textContent('#xtitle'); };
  const grab = async f => fs.writeFileSync(f, Buffer.from(await p.evaluate(() => { let s = ''; const u = window.lastVideo; for (let i = 0; i < u.length; i += 32768) s += String.fromCharCode(...u.subarray(i, i + 32768)); return btoa(s); }), 'base64'));
  const want = x => !part || part === x;
  const size = q => p.click(`#format button:has-text("${q}")`);
  await p.goto(`http://localhost:${server.address().port}/`);
  await p.screenshot({ path: `${out}/home.png` });
  if (want('templates')) {
  const ids = await p.locator('#templates button').evaluateAll(l => l.map(e => e.dataset.id));
  for (const id of ids.filter(i => !only || only.includes(i))) {
    await p.click(`[data-id=${id}]`);
    await p.waitForFunction(() => !document.getElementById('clock').textContent.endsWith('/ 0:00') || !document.getElementById('error').hidden, null, { timeout: 60000 });
    if (id === 'kahani') { await p.waitForTimeout(800); await p.screenshot({ path: `${out}/editor.png` }); }
    await p.click('[data-tab=format]'); await size('720p'); await size('24');
    const title = await xport(), f = `${out}/${id}.mp4`;
    if (!/ready/.test(title)) { ok(false, id, await p.textContent('#xtext')); }
    else {
      await grab(f);
      const s = JSON.parse(execFileSync('ffprobe', ['-v', 'error', '-count_frames', '-show_streams', '-of', 'json', f])).streams[0];
      const e = await p.evaluate(() => window.lastExport);
      ok(s.codec_name === 'h264' && Math.min(s.width, s.height) === 720 && +s.nb_read_frames === Math.round(s.duration * 24), id, `${s.width}x${s.height} ${s.duration}s ${s.nb_read_frames} frames`);
      ok(!e.stills.length, `${id} no-freeze`, JSON.stringify(e.stills));
      if (process.argv.includes('--thumbs')) execFileSync('ffmpeg', ['-v', 'error', '-y', '-ss', String(s.duration * .72), '-i', f, '-frames:v', '1', '-vf', 'scale=360:360:force_original_aspect_ratio=increase', '-quality', '80', path.join(__dirname, '../static/thumbs', id + '.webp')]);
    }
    await p.click('#xcancel'); await p.click('#back');
  }
  ok(await p.locator('#projects li').count() > 0, 'projects saved');

  }
  if (want('editor')) {
  // editing, errors, stuck code
  await p.click('[data-id=title]');
  await p.waitForSelector('#fields input');
  await p.fill('#fields input >> nth=0', 'नमस्ते दुनिया'); await p.waitForTimeout(1500);
  ok(await errText() === '', 'field edit');
  const live = `video({ duration: 1, frame(t) { circle(W/2, H/2, 50 + t*99, '#f00'); } });`;
  await setCode('video({ duration: 2,\n frame(t) {\n  galat(t);\n } });'); await p.waitForTimeout(2500);
  ok(/^Line 3: galat/.test(await errText()), 'runtime error line', await errText());
  await setCode('video({\n frame(t { }\n});'); await p.waitForTimeout(2500);
  ok(/^Line 2: /.test(await errText()), 'syntax error line', await errText());
  await setCode('while(true){}'); await p.waitForTimeout(27000);
  ok(/got stuck/.test(await errText()), 'infinite loop stopped', await errText());
  await setCode(live); await p.waitForTimeout(2500);
  ok(await errText() === '', 'recovers after errors', await errText());
  await setCode(`video({ duration: 5, frame() { background('#345'); } });`); await p.waitForTimeout(2500);
  await p.click('[data-tab=format]'); await size('1080p'); await size('30');
  await xport(); ok(await p.isVisible('#xwarn'), 'freeze warning', await p.textContent('#xwarn'));
  await grab(`${out}/full.mp4`);
  ok(/1920x1080/.test(execFileSync('ffprobe', ['-v', 'error', '-show_entries', 'stream=width,height', '-of', 'csv=p=0:s=x', `${out}/full.mp4`]) + ''), '1080p size');
  await p.click('#xcancel');
  await p.click('#export'); await p.waitForTimeout(300); await p.click('#xcancel'); await p.waitForTimeout(1200);
  ok(!(await p.locator('#exporting').evaluate(d => d.open)) && await errText() === '', 'cancel export');
  await p.reload(); ok(await p.locator('#projects li').count() > 0, 'projects survive reload');
  }
  // A stand-in for the Android side: voice, AI and file saving
  const phone = async (answers = []) => {
    const q = await b.newPage({ viewport: { width: 412, height: 915 } }), file = []; q.on('pageerror', e => logs.push(e.message)); q.on('dialog', d => { logs.push('dialog: ' + d.message()); d.accept(); });
    await q.exposeFunction('gotChunk', (pos, s) => { file.push([pos, Buffer.from(s, 'base64')]); });
    // 24 kHz mono tone, 0.35 s per word
    await q.route('**/voice/*.wav', async r => { const words = await q.evaluate(u => said[u], r.request().url().match(/(\w+)\.wav/)[1]), n = Math.round(24000 * .35 * words), w = Buffer.alloc(44 + n * 2); w.write('RIFF', 0); w.writeUInt32LE(36 + n * 2, 4); w.write('WAVEfmt ', 8); w.writeUInt32LE(16, 16); w.writeUInt16LE(1, 20); w.writeUInt16LE(1, 22); w.writeUInt32LE(24000, 24); w.writeUInt32LE(48000, 28); w.writeUInt16LE(2, 32); w.writeUInt16LE(16, 34); w.write('data', 36); w.writeUInt32LE(n * 2, 40); for (let i = 0; i < n; i++) w.writeInt16LE(Math.round(9000 * Math.sin(i * .06)), 44 + i * 2); r.fulfill({ body: w, contentType: 'audio/wav' }); });
    await q.addInitScript(answers => { window.calls = []; window.said = {}; const n = k => (...a) => { calls.push([k, ...a]); return ''; };
      window.Android = { begin: n('begin'), finish: n('finish'), abort: n('abort'), open: n('open'), keepAwake() {}, aiFree() {}, write: (p, d) => { gotChunk(p, d); return ''; }, voices: () => '[]', picture: (d, name) => { window.pic = d; return ''; },
        speak(id, text) { calls.push(['speak', text]); said[id] = text.split(/\s+/).length; setTimeout(() => onNative('voice', { id, error: null }), 30); },
        aiStatus: () => JSON.stringify({ ready: answers.length ? 'm' : null, models: [{ id: 'm', name: 'Test model', note: 'Note', size: 2.7e9, state: answers.length ? 'ready' : 'loading', done: 1.1e9 }] }), aiStop() {},
        aiAsk(run, prompt, grammar, temp) { calls.push(['ask', prompt.length, !!grammar]); const t = answers.shift(); let i = 0; const go = () => { if (i < t.length) { onNative('ai', { run, kind: 'text', text: t.slice(i, i += 40) }); setTimeout(go, 2); } else onNative('ai', { run, kind: 'done', text: '' }); }; onNative('ai', { run, kind: 'read', text: '50' }); setTimeout(go, 30); return ''; } }; }, answers);
    await q.goto(p.url()); q.file = () => { const buf = Buffer.alloc(Math.max(...file.map(([o, d]) => o + d.length))); for (const [o, d] of file) d.copy(buf, o); return buf; }; return q;
  };
  const tiny = { title: 'Test', music: 'epic', shots: [{ type: 'title', world: 'sunset', model: 'fish', title: 'Tiny film', seconds: 1.5 }, { type: 'giant', model: 'human', world: 'mountains', name: 'Human', size: '6 feet', seconds: 2, say: 'One two three four' }, { type: 'giant', model: 'giant', world: 'city', name: 'Giant', size: '1.1 km', seconds: 2 }] };
  if (want('film')) {
    const q = await phone(); await q.click('[data-id=gods]'); await q.waitForSelector('.shot');
    ok(await q.locator('.shot').count() === 11, 'storyboard cards'); await q.waitForTimeout(2500); await q.screenshot({ path: `${out}/film.png` });
    await q.locator('.shot summary').nth(3).click(); await q.waitForTimeout(3000); await q.screenshot({ path: `${out}/shot.png` });
    await q.locator('.shot[open] label:has-text("Name") input').first().fill('Bajrangbali'); ok(await q.evaluate(() => JSON.parse(localStorage.projects)[0].code.includes('Bajrangbali')), 'card edit reaches the code');
    await q.click('[data-tab=sound]'); await q.screenshot({ path: `${out}/sound.png` });
    await q.click('[data-tab=code]'); await q.click('.cm-content'); await q.keyboard.press('Control+a'); await q.evaluate(t => { const d = new DataTransfer(); d.setData('text/plain', t); document.querySelector('.cm-content').dispatchEvent(new ClipboardEvent('paste', { clipboardData: d, bubbles: true, cancelable: true })); }, 'film(' + JSON.stringify(tiny) + ');');
    await q.waitForFunction(() => calls.some(c => c[1] === 'One two three four'), null, { timeout: 60000 }); await q.waitForTimeout(1500);
    // a one-triangle GLB as an imported model
    const pos = Buffer.from(new Float32Array([0, 0, 0, 1, 0, 0, 0, 2, 0]).buffer), pad = (x, c) => Buffer.concat([x, Buffer.alloc((4 - x.length % 4) % 4, c)]), js = pad(Buffer.from(JSON.stringify({ asset: { version: '2.0' }, scene: 0, scenes: [{ nodes: [0] }], nodes: [{ mesh: 0 }], meshes: [{ primitives: [{ attributes: { POSITION: 0 } }] }], accessors: [{ bufferView: 0, componentType: 5126, count: 3, type: 'VEC3', min: [0, 0, 0], max: [1, 2, 0] }], bufferViews: [{ buffer: 0, byteLength: 36 }], buffers: [{ byteLength: 36 }] })), 32), u32 = (...v) => Buffer.from(new Uint32Array(v).buffer);
    const glb = Buffer.concat([u32(0x46546c67, 2, 28 + js.length + 36, js.length, 0x4e4f534a), js, u32(36, 0x004e4942), pos]);
    await q.click('[data-tab=files]'); const ch = q.waitForEvent('filechooser'); await q.click('#addFile'); await (await ch).setFiles([{ name: 'my statue.glb', mimeType: 'model/gltf-binary', buffer: glb }]); await q.waitForSelector('#fileList li');
    await q.click('[data-tab=fields]'); await q.locator('.shot summary').nth(2).click(); await q.locator('.shot[open] label:has-text("Model") select').selectOption('file:my statue.glb'); await q.waitForTimeout(4000); ok(await q.isHidden('#error'), 'imported model', await q.textContent('#error'));
    await q.click('[data-tab=format]'); await q.click('text=720p, faster'); await q.click('#fps button >> nth=0'); await q.click('#export');
    await q.waitForFunction(() => /ready|not made/.test(document.getElementById('xtitle').textContent), null, { timeout: 280000 }); ok(/ready/.test(await q.textContent('#xtitle')), 'film export', await q.textContent('#xtext')); await q.click('#xshare');
    fs.writeFileSync(`${out}/film.mp4`, q.file()); const st = JSON.parse(execFileSync('ffprobe', ['-v', 'error', '-show_streams', '-of', 'json', `${out}/film.mp4`])).streams;
    ok(st.length === 2 && st.every(s => Math.abs(s.duration - st[0].duration) < .15), 'picture and sound', st.map(s => s.codec_name + ' ' + s.duration).join(', '));
    const vol = require('child_process').spawnSync('ffmpeg', ['-i', `${out}/film.mp4`, '-af', 'volumedetect', '-f', 'null', '-']).stderr + ''; ok(/mean_volume: -(1|2)\d\./.test(vol), 'sound level', /mean_volume.*|max_volume.*/g.exec(vol)?.[0]);
    const calls = await q.evaluate(() => calls.map(c => c[0]).filter(k => k !== 'speak').join()); ok(calls === 'begin,finish,open', 'bridge calls', calls);
    await q.click('#xcancel'); await q.waitForTimeout(2500); await q.click('#picture'); await q.waitForFunction(() => window.pic, null, { timeout: 30000 }); const png = Buffer.from(await q.evaluate(() => pic), 'base64'); ok(png.readUInt32BE(16) === 1920 && png.readUInt32BE(20) === 1080, 'saved picture', `${png.readUInt32BE(16)}x${png.readUInt32BE(20)}`); await q.close();
  }
  // Script + voiceover -> video. The voice is made by espeak-ng (see align.mjs).
  if (want('epic')) {
    // an old story, acted in 3D. SCRIPT and VOICE can name a text and a recording to use
    const q = await phone([]), text = process.env.SCRIPT ? fs.readFileSync(process.env.SCRIPT, 'utf8') : 'कर्ण बोले, "मुझे अपनी कीर्ति प्यारी है।" फिर इंद्र ब्राह्मण बनकर आए। कर्ण ने अपना कवच काटकर दे दिया।';
    await q.fill('#scriptText', text); if (process.env.SHAPE) await q.selectOption('#scriptShape', process.env.SHAPE);
    if (process.env.VOICE) { const ch = q.waitForEvent('filechooser'); await q.click('#scriptVoice'); await (await ch).setFiles(process.env.VOICE); await q.waitForFunction(() => /, \d:\d\d/.test(document.getElementById('scriptInfo').textContent)); }
    await q.click('#scriptGo'); await q.waitForSelector('.shot'); await q.waitForTimeout(3000); ok(await q.isHidden('#error'), 'story runs', await q.textContent('#error'));
    await q.locator('.shot summary').nth(1).click(); await q.waitForTimeout(2500); await q.screenshot({ path: `${out}/epic-edit.png` });
    await q.selectOption('.shot[open] label:has-text("Second person") select', 'krishna'); await q.waitForTimeout(4000); ok(await q.isHidden('#error') && await q.evaluate(() => localStorage.projects.includes('krishna')), 'another person chosen', await q.textContent('#error'));
    await q.selectOption('.shot[open] label:has-text("Second person") select', process.env.SECOND ?? 'karna'); await q.waitForTimeout(700); await q.click('#back'); await q.waitForTimeout(300);
    await q.evaluate(([w, f, own]) => { const p = JSON.parse(localStorage.projects); p[0].quality = w; p[0].fps = f; if (own) { const s = JSON.parse(p[0].code.trim().slice(5, -2)); s.music = ''; s.effects = false; p[0].code = `film(${JSON.stringify(s, null, 2)});\n`; } localStorage.projects = JSON.stringify(p); }, [+(process.env.QUALITY || 180), +(process.env.FPS || 8), !!process.env.VOICE]);
    await q.reload(); await q.click('#projects .open'); await q.waitForSelector('.shot'); await q.click('#export'); await q.waitForFunction(() => /ready|not made/.test(document.getElementById('xtitle').textContent), null, { timeout: 3000000 });
    ok(/ready/.test(await q.textContent('#xtitle')) && await q.isHidden('#xwarn'), 'story exported without a freeze', await q.textContent('#xtext') + ' ' + await q.textContent('#xwarn')); fs.writeFileSync(`${out}/epic.mp4`, q.file()); await q.close();
  }
  if (want('script')) {
    execFileSync('node', ['--experimental-default-type=module', path.join(__dirname, 'align.mjs'), out], { stdio: ['ignore', 'ignore', 'ignore'] });
    const T = JSON.parse(fs.readFileSync(path.join(__dirname, 'scripts.json')));
    await Promise.all(T.map(async ({ lang, text }) => {
      const scenes = i => '[' + Array.from({ length: i }, (_, k) => `{"n":${k + 1},"place":"park","who":"aman","mood":"khushi"}`).join(',') + ']';
      const q = await phone(lang === 'en' ? [scenes(12)] : []); if (lang === 'hi') await q.screenshot({ path: `${out}/form.png` });
      await q.click('#scriptGo'); ok(/Paste your script/.test(await q.textContent('#scriptInfo')), 'asks for a script');
      await q.fill('#scriptText', text); let ch = q.waitForEvent('filechooser'); await q.click('#scriptVoice'); await (await ch).setFiles(path.join(out, lang + '.wav')); await q.waitForFunction(() => /\.wav, \d:\d\d/.test(document.getElementById('scriptInfo').textContent));
      if (lang === 'en') { await q.selectOption('#scriptShape', '9:16'); }
      await q.click('#scriptGo'); await q.waitForSelector('.shot'); const spec = await q.evaluate(() => JSON.parse(JSON.parse(localStorage.projects)[0].code.trim().slice(5, -2)));
      ok(spec.voiceover && spec.shots.filter(s => s.say).every(s => s.stop > s.start), lang + ' film from script', spec.shots.length + ' shots'); await q.waitForTimeout(1500); ok(await q.isHidden('#error'), 'runs', await q.textContent('#error'));
      ok(!(await q.evaluate(() => calls.some(c => c[0] === 'speak'))), 'phone voice stays silent');
      await q.locator('.shot summary').nth(2).click(); await q.waitForTimeout(700); await q.screenshot({ path: `${out}/${lang}-edit.png` });
      const n = await q.locator('.shot').count(); await q.click('.shot[open] >> text=Split in two'); await q.waitForTimeout(500); ok(await q.locator('.shot').count() === n + 1, 'split'); await q.click('.shot[open] >> text=Join with the one before'); await q.waitForTimeout(500); ok(await q.locator('.shot').count() === n, 'join');
      if (lang === 'en') { await q.click('[data-tab=ai]'); await q.click('#aiScenes'); await q.waitForSelector('#undo:visible'); ok(await q.evaluate(() => JSON.parse(localStorage.projects)[0].code.includes('"aman"')), 'AI chooses scenes'); await q.click('#undo'); }
      else { // the same words at another speed: every shot must follow the new recording
        execFileSync('ffmpeg', ['-v', 'error', '-y', '-i', `${out}/hi.wav`, '-af', 'atempo=0.8', `${out}/slow.wav`]); const before = await q.evaluate(() => JSON.parse(JSON.parse(localStorage.projects)[0].code.trim().slice(5, -2)).shots.map(s => s.start));
        await q.click('[data-tab=sound]'); ch = q.waitForEvent('filechooser'); await q.click('#pickVoice'); await (await ch).setFiles(`${out}/slow.wav`); await q.waitForFunction(b => JSON.parse(JSON.parse(localStorage.projects)[0].code.trim().slice(5, -2)).shots[8].start > b * 1.1, before[8]);
        const after = await q.evaluate(() => JSON.parse(JSON.parse(localStorage.projects)[0].code.trim().slice(5, -2)).shots.map(s => s.start)), off = after.filter(x => x).map((x, i) => Math.abs(x - before.filter(y => y)[i] / .8)); ok(Math.max(...off) < 1, 'new recording, new times', 'off by at most ' + Math.max(...off).toFixed(2) + ' s'); }
      await q.click('#back'); await q.waitForTimeout(300); await q.evaluate(([w, f]) => { const p = JSON.parse(localStorage.projects); p[0].quality = w; p[0].fps = f; localStorage.projects = JSON.stringify(p); }, [+(process.env.QUALITY || 180), +(process.env.FPS || 8)]);
      await q.reload(); await q.click('#projects .open'); await q.waitForSelector('.shot'); await q.click('#export'); await q.waitForFunction(() => /ready|not made/.test(document.getElementById('xtitle').textContent), null, { timeout: 1500000 });
      ok(/ready/.test(await q.textContent('#xtitle')) && await q.isHidden('#xwarn'), lang + ' exported without a freeze', await q.textContent('#xtext') + ' ' + await q.textContent('#xwarn')); fs.writeFileSync(`${out}/${lang}.mp4`, q.file());
      const st = JSON.parse(execFileSync('ffprobe', ['-v', 'error', '-show_streams', '-of', 'json', `${out}/${lang}.mp4`])).streams; ok(st.length === 2, 'picture and sound', st.map(x => x.codec_name + ' ' + x.duration).join(', ')); await q.close();
    }));
  }
  // QUALITY=720 FPS=24 CODE=file.js ONLY=gods renders any code as a normal video.
  // Whole films, small and at few frames per second: do they run to the end, and does anything stand still for 3 s?
  if (want('films')) await Promise.all((only || ['gods', 'universe', 'beasts']).map(async id => {
    const q = await phone(); await q.click(`[data-id=${id}]`); await q.waitForSelector('.shot');
    await q.locator('[data-tab=sound]').click(); await q.uncheck('#voiceOn'); await q.click('[data-tab=fields]'); await q.click('#back');
    await q.evaluate(([w, f, code]) => { const p = JSON.parse(localStorage.projects); p[0].quality = w; p[0].fps = f; if (code) p[0].code = code; localStorage.projects = JSON.stringify(p); }, [+(process.env.QUALITY || 180), +(process.env.FPS || 6), process.env.CODE && fs.readFileSync(process.env.CODE, 'utf8')]);
    await q.reload(); await q.click('#projects .open'); await q.waitForSelector('.shot'); await q.click('#export');
    await q.waitForFunction(() => /ready|not made/.test(document.getElementById('xtitle').textContent), null, { timeout: 3500000 });
    ok(/ready/.test(await q.textContent('#xtitle')) && await q.isHidden('#xwarn'), id + ' runs to the end without a freeze', await q.textContent('#xtext') + ' ' + await q.textContent('#xwarn')); fs.writeFileSync(`${out}/${id}.mp4`, q.file()); await q.close();
  }));
  if (want('ai')) {
    const spec = JSON.stringify({ title: 'Tallest towers', music: 'epic', shots: [{ type: 'title', world: 'city', model: 'tower', title: 'Tallest towers', subtitle: '', say: 'Hello' }, { type: 'giant', name: 'Burj Khalifa', about: 'Dubai', model: 'tower', world: 'city', size: '828 m', say: 'b' }, { type: 'giant', name: 'Eiffel Tower', about: 'Paris', model: 'tower', world: 'city', size: '330 m', say: 'a' }, { type: 'giant', name: 'Burj Khalifa', about: 'again', model: 'tower', world: 'city', size: '828 m', say: 'c' }, { type: 'ending', world: 'sunset', model: 'tower', title: 'End', subtitle: '', say: '' }] });
    const q = await phone([spec, spec.replace('Tallest towers', 'New name'), '```js\nvideo({ duration: 2, frame(t) { oops(); } });\n```', '```js\nvideo({ duration: 2, frame(t) { circle(W/2, H/2, 40 + t * 90, "#f80"); } });\n```']);
    await q.click('#other summary'); await q.fill('#askText', 'tallest towers'); await q.click('#ask .main'); await q.waitForTimeout(150); await q.screenshot({ path: `${out}/writing.png` }); await q.waitForSelector('.shot');
    const names = await q.locator('.shot summary span').allTextContents(); ok(names.join() === 'Tallest towers,Eiffel Tower,Burj Khalifa,End', 'AI film, sorted and without repeats', names.join());
    await q.waitForTimeout(3000); ok(await q.isHidden('#error'), 'AI film runs', await q.textContent('#error'));
    await q.click('[data-tab=ai]'); await q.fill('#changeText', 'rename'); await q.click('#change .main'); await q.waitForSelector('#undo:visible'); ok(await q.evaluate(() => JSON.parse(localStorage.projects)[0].code.includes('New name')), 'AI change'); await q.click('#undo'); ok(await q.evaluate(() => !JSON.parse(localStorage.projects)[0].code.includes('New name')), 'undo');
    await q.click('#back'); if (await q.isHidden('#askText')) await q.click('#other summary'); await q.fill('#askText', 'a growing dot'); await q.selectOption('#askKind', 'code'); await q.click('#ask .main'); await q.waitForFunction(() => calls.filter(c => c[0] === 'ask').length === 4 && !document.getElementById('writing').open, null, { timeout: 60000 }); await q.waitForTimeout(1500);
    ok(await q.isHidden('#error') && await q.evaluate(() => JSON.parse(localStorage.projects).at(-1).code.includes('circle')), 'AI repairs its own code', await q.textContent('#error')); await q.close();
    const n = await phone(); await n.click('#other summary'); await n.click('#aiSetup'); await n.waitForTimeout(300); await n.screenshot({ path: `${out}/models.png` }); ok(/1\.1 GB of 2\.7 GB/.test(await n.textContent('#modelList')), 'download progress'); await n.close();
  }
  ok(!logs.length, 'no page errors', logs.join(' | '));
  await b.close(); server.close(); console.log('files in', out); process.exit(failed ? 1 : 0);
})().catch(e => { console.error(e); process.exit(1); });
