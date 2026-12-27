// Drives the real app in Chromium: every template is previewed and exported, and the MP4 checked with ffprobe.
// PART=templates or PART=editor runs one half; ONLY=title,gend picks templates.
// node test/run.js [--thumbs]   (--thumbs also refreshes static/thumbs)
const { chromium } = require('playwright'), fs = require('fs'), path = require('path'), http = require('http'), os = require('os');
const { execFileSync } = require('child_process');
const root = path.join(__dirname, '../../android/app/src/main/assets/www'), out = process.env.OUT || fs.mkdtempSync(path.join(os.tmpdir(), 'chalchitra-'));
const types = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.webp': 'image/webp', '.woff2': 'font/woff2' };
const server = http.createServer((q, r) => fs.readFile(path.join(root, q.url === '/' ? 'index.html' : q.url), (e, d) => e ? r.writeHead(404).end() : r.writeHead(200, { 'content-type': types[path.extname(q.url)] || 'text/html' }).end(d)));
let failed = 0;
const ok = (c, name, extra = '') => { console.log(c ? 'ok  ' : 'FAIL', name, extra); if (!c) failed++; };
(async () => {
  await new Promise(r => server.listen(0, r));
  const b = await chromium.launch({ args: ['--enable-unsafe-swiftshader'] });
  const p = await b.newPage({ viewport: { width: 412, height: 915 } });
  const logs = []; p.on('pageerror', e => logs.push(e.message)); p.on('console', m => m.type() === 'error' && !/404/.test(m.text()) && logs.push(m.text()));
  const errText = () => p.locator('#error').evaluate(e => e.hidden ? '' : e.textContent);
  const setCode = async c => { await p.click('[data-tab=code]'); await p.click('.cm-content'); await p.keyboard.press('Control+a'); await p.evaluate(t => { const d = new DataTransfer(); d.setData('text/plain', t); document.querySelector('.cm-content').dispatchEvent(new ClipboardEvent('paste', { clipboardData: d, bubbles: true, cancelable: true })); }, c); };
  const xport = async () => { await p.click('#export'); await p.waitForFunction(() => /taiyaar|nahi bana/.test(document.getElementById('xtitle').textContent), null, { timeout: 900000 }); return p.textContent('#xtitle'); };
  const grab = async f => fs.writeFileSync(f, Buffer.from(await p.evaluate(() => { let s = ''; const u = window.lastVideo; for (let i = 0; i < u.length; i += 32768) s += String.fromCharCode(...u.subarray(i, i + 32768)); return btoa(s); }), 'base64'));
  const size = q => p.click(`#format button:has-text("${q}")`);
  await p.goto(`http://localhost:${server.address().port}/`);
  await p.screenshot({ path: `${out}/home.png` });
  const only = process.env.ONLY?.split(','), part = process.env.PART;
  if (part !== 'editor') {
  const ids = await p.locator('#templates button').evaluateAll(l => l.map(e => e.dataset.id));
  for (const id of ids.filter(i => !only || only.includes(i))) {
    await p.click(`[data-id=${id}]`);
    await p.waitForFunction(() => !document.getElementById('clock').textContent.endsWith('/ 0:00') || !document.getElementById('error').hidden, null, { timeout: 60000 });
    if (id === 'kahani') { await p.waitForTimeout(800); await p.screenshot({ path: `${out}/editor.png` }); }
    await p.click('[data-tab=format]'); await size('720p'); await size('24');
    const title = await xport(), f = `${out}/${id}.mp4`;
    if (!/taiyaar/.test(title)) { ok(false, id, await p.textContent('#xtext')); }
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
  if (part !== 'templates') {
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
  await setCode('while(true){}'); await p.waitForTimeout(13500);
  ok(/atak gaya/.test(await errText()), 'infinite loop stopped', await errText());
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
  // same flow through a stand-in for the Android bridge (base64 writes at file positions)
  const q = await b.newPage({ viewport: { width: 412, height: 915 } }), file = [];
  await q.exposeFunction('gotChunk', (pos, s) => { file.push([pos, Buffer.from(s, 'base64')]); });
  await q.addInitScript(() => { window.calls = []; const n = k => (...a) => { calls.push([k, ...a]); return ''; };
    window.Android = { begin: n('begin'), finish: n('finish'), abort: n('abort'), open: n('open'), keepAwake: n('awake'), write: (p, d) => { gotChunk(p, d); return ''; } }; });
  await q.goto(p.url()); await q.click('[data-id=gend]'); await q.waitForSelector('#fields input'); await q.click('#export');
  await q.waitForSelector('#xshare:visible', { timeout: 100000 }); await q.click('#xshare');
  const buf = Buffer.alloc(Math.max(...file.map(([o, d]) => o + d.length))); for (const [o, d] of file) d.copy(buf, o);
  fs.writeFileSync(`${out}/bridge.mp4`, buf);
  ok(execFileSync('ffmpeg', ['-v', 'error', '-i', `${out}/bridge.mp4`, '-f', 'null', '-']).length === 0, 'bridge file decodes', `${buf.length} bytes`);
  const calls = JSON.stringify(await q.evaluate(() => calls));
  ok(calls === '[["awake",true],["begin"],["awake",false],["finish","Uchhalti gend"],["open",true]]' || calls === '[["awake",true],["begin"],["finish","Uchhalti gend"],["awake",false],["open",true]]', 'bridge calls', calls);
  }
  ok(!logs.length, 'no page errors', logs.join(' | '));
  await b.close(); server.close(); console.log('files in', out); process.exit(failed ? 1 : 0);
})().catch(e => { console.error(e); process.exit(1); });
