import { EditorView, basicSetup } from 'codemirror';
import { Decoration } from '@codemirror/view';
import { StateEffect, StateField } from '@codemirror/state';
import { javascript } from '@codemirror/lang-javascript';
import { oneDark } from '@codemirror/theme-one-dark';
import { templates } from './templates.js';

const $ = id => document.getElementById(id);
const native = window.Android;                 // only present inside the APK
const FORMATS = { '16:9': [1280, 720], '9:16': [720, 1280], '1:1': [720, 720] };
const DEVANAGARI = 'U+0900-097F,U+1CD0-1CF9,U+200C-200D,U+20A8,U+20B9,U+20F0,U+25CC,U+A830-A839,U+A8E0-A8FF';

// ---- projects ----
let projects = JSON.parse(localStorage.projects || '[]'), project = null;
const save = () => {
  try { localStorage.projects = JSON.stringify(projects); }
  catch { showError({ message: 'Project save nahi hua: jagah bhar gayi. Purane projects hatayein.' }); }
};

function drawHome() {
  $('mine').hidden = !projects.length;
  $('projects').replaceChildren(...[...projects].sort((a, b) => b.at - a.at).map(p => {
    const li = document.createElement('li');
    li.innerHTML = '<button class="open"><b></b><small></small></button><button class="del">Hatao</button>';
    li.querySelector('b').textContent = p.name;
    li.querySelector('small').textContent = `${p.aspect}, ${new Date(p.at).toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })}`;
    li.querySelector('.open').onclick = () => openProject(p);
    li.querySelector('.del').onclick = () => { if (confirm(`"${p.name}" hamesha ke liye hata dein?`)) { projects = projects.filter(x => x !== p); save(); drawHome(); } };
    return li;
  }));
}
for (const t of templates) {
  const b = document.createElement('button');
  b.dataset.id = t.id;
  b.innerHTML = `<img src="thumbs/${t.id}.webp" alt=""><b>${t.name}</b><small>${t.kind}, ${t.format}</small>`;
  b.onclick = () => {
    // Not stored until something is changed, so browsing templates leaves no clutter
    openProject({ id: Date.now(), name: t.name, code: t.code, values: {}, aspect: t.format, quality: 1080, fps: 30, at: Date.now() });
  };
  $('templates').append(b);
}
function touch() { project.at = Date.now(); if (!projects.includes(project)) projects.push(project); save(); }

function openProject(p) {
  project = p; at = 0;
  $('home').hidden = true; $('editor').hidden = false;
  $('name').value = p.name;
  loading = true; view.dispatch({ changes: { from: 0, to: view.state.doc.length, insert: p.code } }); loading = false;
  drawFormat(); tab('fields'); $('fields').replaceChildren();
  history.pushState({}, '');
  start(true);
}
function closeProject() { clearTimeout(timer); stop(); project = null; $('editor').hidden = true; $('home').hidden = false; drawHome(); }
window.onpopstate = () => {
  if ($('exporting').open) { history.pushState({}, ''); if (!$('xcancel').hidden) $('xcancel').click(); }
  else if (project) closeProject();
};
$('back').onclick = () => history.back();
$('name').onchange = e => { project.name = e.target.value.trim() || 'Bina naam'; e.target.value = project.name; touch(); };

// ---- code editor ----
let loading = false, timer = 0;
const setBad = StateEffect.define();
const badField = StateField.define({
  create: () => Decoration.none,
  update(d, tr) {
    d = d.map(tr.changes);
    for (const e of tr.effects) if (e.is(setBad)) d = e.value && e.value <= tr.state.doc.lines
      ? Decoration.set([Decoration.line({ class: 'badline' }).range(tr.state.doc.line(e.value).from)]) : Decoration.none;
    return d;
  },
  provide: f => EditorView.decorations.from(f),
});
const view = new EditorView({
  parent: $('code'),
  extensions: [basicSetup, javascript(), oneDark, badField, EditorView.lineWrapping,
    EditorView.contentAttributes.of({ autocapitalize: 'off', autocorrect: 'off', spellcheck: 'false', 'aria-label': 'Code' }),
    EditorView.updateListener.of(u => {
      if (!u.docChanged || loading) return;
      project.code = view.state.doc.toString(); touch(); later(900);
    })],
});
const later = ms => { clearTimeout(timer); timer = setTimeout(() => start(playing), ms); };

function tab(name) {
  for (const b of document.querySelectorAll('[data-tab]')) b.setAttribute('aria-selected', b.dataset.tab === name);
  for (const id of ['fields', 'code', 'format']) $(id).hidden = id !== name;
  $('editor').classList.toggle('focus-code', name === 'code');
}
for (const b of document.querySelectorAll('[data-tab]')) b.onclick = () => tab(b.dataset.tab);

function drawFields(inputs) {
  // Keep the boxes (and the keyboard) alive if nothing changed
  const key = JSON.stringify(inputs), box = $('fields');
  if (box.dataset.key === key && box.children.length) return;
  box.dataset.key = key;
  if (!inputs.length) { const p = document.createElement('p'); p.textContent = "Is code mein badalne wali cheezein nahi hain. Code mein input('Title', 'Namaste') likhne se yahan box aa jayega."; return box.replaceChildren(p); }
  box.replaceChildren(...inputs.map(i => {
    const l = document.createElement('label'), el = document.createElement('input');
    l.textContent = i.label; el.type = i.type; if (i.type === 'number') el.step = 'any';
    el.value = project.values[i.label] ?? i.value;
    el.oninput = () => { project.values[i.label] = el.value; touch(); later(350); };
    l.append(el); return l;
  }));
}

function drawFormat() {
  const group = (id, key, items) => {
    $(id).querySelectorAll('button').forEach(b => b.remove());
    for (const [value, label] of items) {
      const b = document.createElement('button');
      b.textContent = label; b.setAttribute('aria-pressed', project[key] === value);
      b.onclick = () => { project[key] = value; touch(); drawFormat(); if (key === 'aspect') start(playing); };
      $(id).append(b);
    }
  };
  group('aspect', 'aspect', [['16:9', '16:9 YouTube'], ['9:16', '9:16 Shorts, Reels'], ['1:1', '1:1 Square']]);
  group('quality', 'quality', [[720, '720p (jaldi banega)'], [1080, '1080p (Full HD)']]);
  group('fps', 'fps', [[24, '24'], [30, '30'], [60, '60']]);
}

// ---- engine ----
let worker = null, duration = 0, at = 0, playing = false, beat = 0, limit = 0, watchdog = 0, assets = null;
const loadAssets = () => assets ??= (async () => {
  const text = await (await fetch('engine.js')).text();
  const font = async (family, file, weight, sub) => ({
    family, weight: String(weight), range: sub === 'devanagari' ? DEVANAGARI : 'U+0-8FF,U+2000-200B,U+200E-20B8,U+20BA-FFFF',
    data: await (await fetch(`fonts/${file}-${sub}-${weight}-normal.woff2`)).arrayBuffer(),
  });
  const fonts = await Promise.all([['Baloo 2', 'baloo-2', 500], ['Baloo 2', 'baloo-2', 800], ['Martel', 'martel', 700]]
    .flatMap(f => ['latin', 'devanagari'].map(s => font(...f, s))));
  return { url: URL.createObjectURL(new Blob([text], { type: 'text/javascript' })), fonts };
})();

function stop() { worker?.terminate(); worker = null; clearInterval(watchdog); }

let generation = 0;
async function boot(scale, onMessage, seconds) {
  stop();
  const mine = ++generation, { url, fonts } = await loadAssets();
  if (mine !== generation || !project) return null;
  const [W, H] = FORMATS[project.aspect], canvas = document.createElement('canvas');
  canvas.width = W; canvas.height = H; $('stage').replaceChildren(canvas);
  const w = worker = new Worker(url), off = canvas.transferControlToOffscreen();
  beat = performance.now(); limit = seconds * 1000;
  w.onmessage = e => { beat = performance.now(); if (w === worker) onMessage(e.data); };
  w.onerror = e => { if (w === worker) onMessage({ type: 'error', message: e.message }); };
  w.postMessage({ type: 'init', canvas: off, W, H, scale, code: project.code, values: project.values, fonts, at }, [off]);
  return w;
}
// If the worker goes silent while it should be busy, the scene code is stuck in a loop.
function guard(busy, onStuck) {
  clearInterval(watchdog);
  watchdog = setInterval(() => {
    if (document.hidden || !busy()) beat = performance.now();
    else if (performance.now() - beat > limit) { stop(); onStuck(); }
  }, 500);
}
const STUCK = { message: 'Code atak gaya, isliye rok diya. Shayad koi loop kabhi khatam nahi ho raha.' };

function showError(e) {
  $('error').hidden = !e;
  if (e) $('error').textContent = (e.line ? `Line ${e.line}: ` : '') + e.message;
  view.dispatch({ effects: setBad.of(e?.line || null) });
}
const mmss = s => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, '0')}`;
function showTime(t) { at = t; $('seek').value = t; $('clock').textContent = `${mmss(t)} / ${mmss(duration)}`; }
function setPlaying(p) {
  playing = p;
  $('playicon').setAttribute('d', p ? 'M8 5v14M16 5v14' : 'M8 5l11 7-11 7z');
  $('play').setAttribute('aria-label', p ? 'Roko' : 'Chalao');
}

async function start(autoplay) {
  clearTimeout(timer); setPlaying(autoplay);
  let ready = false;
  const w = await boot(project.quality === 720 ? .75 : 1, m => {
    if (m.type === 'ready') {
      ready = true; showError(null); duration = m.duration; $('seek').max = duration;
      showTime(Math.min(at, duration)); drawFields(m.inputs);
      if (playing) w.postMessage({ type: 'play', at });
    } else if (m.type === 'time') { if (playing) showTime(m.t); }
    else if (m.type === 'error') { ready = true; setPlaying(false); showError(m); }
  }, 10);
  if (w) guard(() => !ready || playing, () => { setPlaying(false); showError(STUCK); });
}
$('play').onclick = () => {
  if (!worker) return start(true);
  setPlaying(!playing); beat = performance.now();
  worker.postMessage(playing ? { type: 'play', at } : { type: 'pause' });
};
$('seek').oninput = e => { setPlaying(false); showTime(+e.target.value); worker?.postMessage({ type: 'seek', t: at }); };
$('run').onclick = () => { at = 0; start(true); };
document.addEventListener('visibilitychange', () => { if (document.hidden && playing && !$('exporting').open) $('play').click(); });

// ---- export ----
// Outside the APK (tests, desktop browser) the file is kept in memory instead.
const memory = { parts: [], begin() { this.parts = []; return ''; }, write(pos, buf) { this.parts.push([pos, new Uint8Array(buf)]); return ''; },
  finish() { let n = 0; for (const [p, d] of this.parts) n = Math.max(n, p + d.length); const all = new Uint8Array(n); for (const [p, d] of this.parts) all.set(d, p); window.lastVideo = all; return ''; }, abort() {} };
const b64 = buf => { const u = new Uint8Array(buf); let s = ''; for (let i = 0; i < u.length; i += 32768) s += String.fromCharCode.apply(null, u.subarray(i, i + 32768)); return btoa(s); };
// Every bridge call returns '' on success or an error text.
const sink = native ? { begin: () => native.begin(), write: (p, b) => native.write(p, b64(b)), finish: n => native.finish(n), abort: () => native.abort() } : memory;

$('export').onclick = async () => {
  if (!$('error').hidden) return;
  clearTimeout(timer); setPlaying(false); at = 0;
  $('xtitle').textContent = 'Video ban raha hai'; $('xtext').textContent = 'Taiyaari ho rahi hai...'; $('xbar').value = 0; $('xbar').hidden = false;
  $('xwarn').hidden = $('xopen').hidden = $('xshare').hidden = true; $('xcancel').hidden = false; $('xcancel').textContent = 'Rok do';
  $('exporting').showModal(); native?.keepAwake(true);
  let running = true, began = 0, shown = 0;
  const end = (title, text) => { running = false; stop(); native?.keepAwake(false); $('xtitle').textContent = title; $('xtext').textContent = text; $('xbar').hidden = true; $('xcancel').textContent = 'Band karo'; };
  const bad = text => { if (running) { sink.abort(); end('Video nahi bana', text); } };
  $('xcancel').onclick = () => { if (running) { running = false; stop(); sink.abort(); native?.keepAwake(false); } $('exporting').close(); start(false); };

  let problem = sink.begin();
  if (problem) return bad(problem);
  const { quality, fps, name } = project;
  const w = await boot(quality / 720, m => {
    if (m.type === 'ready') { began = performance.now(); w.postMessage({ type: 'export', fps, bitrate: (quality === 1080 ? 10e6 : 5e6) * (fps === 60 ? 1.5 : 1) }); }
    else if (m.type === 'chunk') { problem = sink.write(m.position, m.data); if (problem) bad(problem); else w.postMessage({ type: 'written' }); }
    else if (m.type === 'restart') { sink.abort(); problem = sink.begin(); if (problem) bad(problem); began = performance.now(); }
    else if (m.type === 'progress') {
      const now = performance.now(); if (now - shown < 200) return; shown = now;
      const k = m.done / m.total, left = Math.ceil((now - began) / 1000 * (1 - k) / k);
      $('xbar').value = k; $('xtext').textContent = `${Math.round(k * 100)}% ho gaya, lagbhag ${mmss(left)} baaki. App khula rakhein.`;
    } else if (m.type === 'error') bad((m.line ? `Line ${m.line}: ` : '') + m.message);
    else if (m.type === 'done') {
      problem = sink.finish(name); if (problem) return bad(problem);
      window.lastExport = m;
      end('Video taiyaar hai', native ? 'Gallery mein, Movies/Chalchitra folder mein save ho gaya.' : 'Video ban gaya.');
      if (m.stills.length) { $('xwarn').hidden = false; $('xwarn').textContent = 'Dhyan dein: ' + m.stills.map(([a, b]) => `${mmss(a)} se ${mmss(b)}`).join(', ') + ' tak video ruka hua lagta hai (3 second se zyada).'; }
      if (native) { $('xopen').hidden = $('xshare').hidden = false; }
    }
  }, 25);
  if (w) guard(() => running, () => bad(STUCK.message));
};
$('exporting').oncancel = e => { e.preventDefault(); $('xcancel').click(); };
$('xopen').onclick = () => native.open(false);
$('xshare').onclick = () => native.open(true);

drawHome();
