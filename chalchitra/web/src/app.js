import { EditorView, basicSetup } from 'codemirror';
import { Decoration } from '@codemirror/view';
import { StateEffect, StateField } from '@codemirror/state';
import { javascript } from '@codemirror/lang-javascript';
import { oneDark } from '@codemirror/theme-one-dark';
import { templates } from './templates.js';
import { films, filmCode, readFilm } from './films.js';
import { SCULPTS, BUILT, WORLDS } from './stage-names.js';
import { CAST as EPIC, GROUPS, ITEMS, EPIC_ACTS, EPIC_WORLDS, filmModels } from './myth.js';
import { mix, decode, MUSIC } from './audio.js';
import { makeStory, retime, readSrt, PLACES, PEOPLE, MOODS, PROPS } from './direct.js';
import { mono, pace, weight } from './align.js';
import { lint } from './lint.js';
import * as ai from './ai.js';

const $ = id => document.getElementById(id);
const el = (tag, props = {}, ...kids) => { const e = Object.assign(document.createElement(tag), props); e.append(...kids); return e; };
const native = window.Android;                 // only present inside the APK
const FORMATS = { '16:9': [1280, 720], '9:16': [720, 1280], '1:1': [720, 720] };
const DEVANAGARI = 'U+0900-097F,U+1CD0-1CF9,U+200C-200D,U+20A8,U+20B9,U+20F0,U+25CC,U+A830-A839,U+A8E0-A8FF';
const LABEL = { human: 'Human', prince: 'Prince with bow', giant: 'Giant king', vanara: 'Hanuman', vishnu: 'Vishnu', ganesha: 'Ganesha', demonhead: 'Demon head', boar: 'Boar', turtle: 'Turtle', fish: 'Golden fish', serpent: 'Cobra', elephant: 'Elephant', whale: 'Whale', trex: 'Dinosaur', mountain: 'Mountain', goldmountain: 'Golden mountain', tower: 'Skyscraper', galaxy: 'Galaxy', pillar: 'Pillar of light', redgiant: 'Red star', bluestar: 'Blue star' };
const nice = s => LABEL[s] || s[0].toUpperCase() + s.slice(1);

// ---- events from the Android side: window.onNative(kind, data) ----
const waiting = new Map();
window.onNative = (kind, data) => { const w = waiting.get(kind + ':' + (data.id ?? '')) || waiting.get(kind); w?.(data); };

// ---- storage ----
let projects = JSON.parse(localStorage.projects || '[]'), project = null;
const save = () => {
  try { localStorage.projects = JSON.stringify(projects); }
  catch { showError({ message: 'The project could not be saved because storage is full. Delete old projects.' }); }
};
const db = new Promise((ok, no) => { const q = indexedDB.open('files', 1); q.onupgradeneeded = () => q.result.createObjectStore('files'); q.onsuccess = () => ok(q.result); q.onerror = () => no(q.error); });
const store = async (mode, f) => { const d = await db; return new Promise((ok, no) => { const t = d.transaction('files', mode), q = f(t.objectStore('files')); t.oncomplete = () => ok(q?.result); t.onerror = t.onabort = () => no(t.error || new Error('Storage is full')); }); };
const files = {
  put: (name, buf, id = project.id) => store('readwrite', s => s.put(buf, `${id}/${name}`)),
  get: (name, id = project.id) => store('readonly', s => s.get(`${id}/${name}`)),
  del: (name, id = project.id) => store('readwrite', s => s.delete(`${id}/${name}`)),
};

function drawHome() {
  $('mine').hidden = !projects.length;
  $('projects').replaceChildren(...[...projects].sort((a, b) => b.at - a.at).map(p => {
    const open = el('button', { className: 'open', onclick: () => openProject(p) }, el('b', { textContent: p.name }), el('small', { textContent: `${p.aspect}, ${new Date(p.at).toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })}` }));
    const del = el('button', { className: 'del', textContent: 'Delete', onclick() { if (!confirm(`Delete "${p.name}" forever?`)) return; projects = projects.filter(x => x !== p); for (const f of p.files || []) files.del(f, p.id); files.del('narration', p.id); save(); drawHome(); } });
    return el('li', {}, open, del);
  }));
}
const fresh = (name, code, aspect) => ({ id: Date.now(), name, code, values: {}, aspect, quality: 1080, fps: 30, at: Date.now(), files: [], sound: {} });
const card = (id, name, note, make) => { const b = el('button', { onclick: () => openProject(make()) }); b.dataset.id = id; b.append(el('img', { src: `thumbs/${id}.webp`, alt: '' }), el('b', { textContent: name }), el('small', { textContent: note })); return b; };
// A template is stored only once something is changed, so browsing leaves no clutter
$('films').append(...films.map(f => card(f.id, f.name, f.format, () => fresh(f.name, filmCode(f.spec), f.format))));
$('templates').append(...templates.map(t => card(t.id, t.name, `${t.kind}, ${t.format}`, () => fresh(t.name, t.code, t.format))));
function touch() { project.at = Date.now(); if (!projects.includes(project)) projects.push(project); save(); }

function openProject(p) {
  project = p; p.files ||= []; p.sound ||= {}; at = 0; undoCode = null; mixKey = ''; shotsKey = ''; $('fields').dataset.key = '';
  $('home').hidden = true; $('editor').hidden = false; $('undo').hidden = true; $('changeText').value = '';
  $('name').value = p.name; setCode(p.code); drawFormat(); drawFiles(); drawSound(); tab('fields'); $('fields').replaceChildren();
  history.pushState({}, ''); start(true);
}
function closeProject() { clearTimeout(timer); stopRecording(); stop(); project = null; $('editor').hidden = true; $('home').hidden = false; drawHome(); }
window.onpopstate = () => {
  const d = document.querySelector('dialog[open]');
  if (d) { history.pushState({}, ''); d.querySelector('.actions button:not([hidden])').click(); } else if (project) closeProject();
};
$('back').onclick = () => history.back();
$('name').onchange = e => { project.name = e.target.value.trim() || 'Untitled'; e.target.value = project.name; touch(); };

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
    EditorView.updateListener.of(u => { if (!u.docChanged || loading) return; project.code = view.state.doc.toString(); touch(); later(900); })],
});
function setCode(c) { loading = true; view.dispatch({ changes: { from: 0, to: view.state.doc.length, insert: c } }); loading = false; }
const later = ms => { clearTimeout(timer); timer = setTimeout(() => start(playing), ms); };

const TABS = ['fields', 'ai', 'sound', 'files', 'format', 'code'];
function tab(name) {
  for (const b of document.querySelectorAll('[data-tab]')) b.setAttribute('aria-selected', b.dataset.tab === name);
  for (const id of TABS) $(id).hidden = id !== name;
  $('editor').classList.toggle('focus-code', name === 'code');
}
for (const b of document.querySelectorAll('[data-tab]')) b.onclick = () => tab(b.dataset.tab);

// ---- edit tab: storyboard cards for films, simple boxes for everything else ----
let shotsKey = '', shotTimes = null;
const PERSON = { maa: 'Maa (mother)', papa: 'Papa (father)', aman: 'Aman (friend)', dadu: 'Dadu (grandfather)', rakesh: 'Rakesh Chacha', khanna: 'Mr. Khanna', extra: 'Someone else', crowd: 'Many people' }, FEEL = { gussa: 'Anger', jalan: 'Jealousy', darr: 'Fear', khushi: 'Joy', udaasi: 'Sadness' }, THING = { paper: 'Result, letter', broken: 'Broken heart', up: 'Growth', down: 'Loss', chat: 'Message', ring: 'Ring', medicine: 'Medicine' };
const TYPES = [['scene', 'Characters'], ['epic', '3D story'], ['title', 'Opening title'], ['giant', 'Subject and size'], ['fact', '3D scene'], ['lineup', 'All side by side'], ['ending', 'Ending']];
function changeFilm(spec, redraw) { project.code = filmCode(spec); setCode(project.code); touch(); if (redraw) { shotsKey = ''; drawFields([]); } later(redraw ? 200 : 700); }
function drawShots(spec) {
  const timed = !!spec.voiceover && spec.shots.some(s => s.start >= 0), key = JSON.stringify([spec.shots.map(s => s.type), timed, project.files]), box = $('fields');
  if (key === shotsKey && box.children.length) return; shotsKey = key; box.dataset.key = '';
  const open = [...box.querySelectorAll('.shot')].findIndex(d => d.open);
  const models = [['', 'None'], ...project.files.filter(f => /\.(glb|gltf|png|jpe?g|webp)$/i.test(f)).map(f => ['file:' + f, f]), ...[...SCULPTS, ...BUILT].map(m => [m, nice(m)])];
  const cards = spec.shots.map((s, i) => {
    const d = el('details', { className: 'shot', open: i === open }), body = el('div', { className: 'body' });
    const head = () => sum.replaceChildren(el('i', { textContent: i + 1 }), el('span', { textContent: s.type === 'scene' || s.type === 'epic' || timed ? s.say || s.big || s.title || 'No words' : s.name || s.title || 'Untitled' }), el('small', { textContent: timed && s.start >= 0 ? mmss(s.start) : s.type === 'giant' ? s.size || '' : TYPES.find(t => t[0] === s.type)?.[1] || '' }));
    const sum = el('summary'); head();
    let made = false; const fill = () => { if (made) return; made = true;
    const set = (k, v) => { if (v === '') delete s[k]; else s[k] = v; head(); };
    const put = (label, k, o = {}) => {
      const input = o.list ? el('select') : el(o.long ? 'textarea' : 'input', o.long ? { rows: 3 } : { type: 'text' });
      if (o.list) input.append(...o.list.map(([v, t]) => el('option', { value: v, textContent: t })));
      input.value = s[k] ?? ''; if (o.hint) input.placeholder = o.hint;
      input[o.list ? 'onchange' : 'oninput'] = () => { set(k, o.num ? (parseFloat(input.value) || '') : input.value); jump(i); changeFilm(spec, k === 'type'); };
      body.append(el('label', { className: o.half ? '' : 'wide' }, label, input));
    };
    put('Kind of shot', 'type', { list: TYPES });
    const named = (l, o, none) => [['', none], ...l.map(x => [x, o[x] || nice(x)])];
    if (s.type === 'scene') {
      put('Place', 'place', { half: 1, list: named(PLACES, { black: 'Black screen', dark: 'Dark night', phone: 'Phone screen' }, 'Room') }); put('Person', 'who', { half: 1, list: named(PEOPLE, PERSON, 'Rohan') });
      put('Second person', 'with', { half: 1, list: named(PEOPLE.filter(x => x !== 'crowd'), PERSON, 'Nobody') }); put('Feeling', 'mood', { half: 1, list: named(MOODS, FEEL, 'Calm') });
      put('Object', 'prop', { half: 1, list: named(PROPS, THING, 'None') }); put('Big words', 'big', { half: 1 });
      put('Your picture instead', 'picture', { list: [['', project.files.some(isPicture) ? 'None' : 'None (add pictures in Files)'], ...project.files.filter(isPicture).map(f => ['file:' + f, f])] });
    } else if (s.type === 'epic') {
      const who = Object.entries(EPIC).map(([k, c]) => [k, c.label]), of = o => Object.entries(o).map(([k, v]) => [k, v.label || v]);
      put('Place', 'world', { half: 1, list: EPIC_WORLDS.map(w => [w, nice(w)]) }); put('What happens', 'act', { half: 1, list: of(EPIC_ACTS) });
      put('Person', 'who', { half: 1, list: [['', 'Nobody'], ...who] }); put('Second person', 'with', { half: 1, list: [['', 'Nobody'], ...who] });
      put('Object', 'item', { half: 1, list: [['', 'None'], ...of(ITEMS)] }); put('In the background', 'group', { half: 1, list: [['', 'Nobody'], ...of(GROUPS)] });
      put('Feeling', 'mood', { half: 1, list: [['', 'Calm'], ...MOODS.map(x => [x, FEEL[x]])] }); put('Big words', 'big', { half: 1 });
      const say = el('input', { type: 'checkbox', checked: !!s.talk }); say.onchange = () => { set('talk', say.checked || ''); changeFilm(spec); }; body.append(el('label', { className: 'check wide' }, say, 'The person speaks these words'));
    } else if (s.type === 'giant') { put('Name', 'name'); put('Small line', 'about'); put('Size', 'size', { half: 1, hint: '8,849 m or 90 yojanas' }); put('Seconds', 'seconds', { half: 1, num: 1, hint: 'automatic' }); }
    else { put(s.type === 'fact' ? 'Big text' : 'Title', 'title'); if (s.type !== 'lineup') put('Small line', 'subtitle'); }
    if (!['lineup', 'scene', 'epic'].includes(s.type)) put('Model', 'model', { half: 1, list: models });
    if (s.type !== 'scene' && s.type !== 'epic') put('World', 'world', { half: 1, list: [['', 'Automatic'], ...WORLDS.map(w => [w, nice(w)])] });
    put(timed ? 'Words spoken here' : 'Narration', 'say', { long: 1 });
    if (s.type === 'giant') { put('Comparison', 'compare', { hint: 'taller than the Burj Khalifa' }); put('Source', 'source'); }
    const move = (to, copy) => { const [x] = copy ? [JSON.parse(JSON.stringify(s))] : spec.shots.splice(i, 1); if (to >= 0) spec.shots.splice(to, 0, x); changeFilm(spec, true); };
    if (timed) {
      // the recording decides the order, so shots are not moved; their borders are
      const here = () => { const t = +(at - .3).toFixed(2), lo = spec.shots[i - 1]?.start ?? -1, hi = spec.shots.slice(i + 1).find(x => x.start >= 0)?.start ?? duration; if (!(t > lo + .3 && t < hi - .3)) return showError({ message: 'Pause the video at the moment where this shot should begin, between the shots before and after it.' }); s.start = t; if (s.stop < t + .3) s.stop = hi; if (i && spec.shots[i - 1].stop > t) spec.shots[i - 1].stop = t; changeFilm(spec, true); };
      const split = () => { const w = (s.say || '').split(/\s+/), h = Math.ceil(w.length / 2), a = w.slice(0, h).join(' '), b = w.slice(h).join(' '); if (!b) return; const mid = +(s.start + (s.stop - s.start) * weight(a) / (weight(a) + weight(b))).toFixed(2); spec.shots.splice(i + 1, 0, { ...s, say: b, start: mid }); s.say = a; s.stop = mid; delete s.big; changeFilm(spec, true); };
      const join = () => { const q = spec.shots[i - 1]; q.say = [q.say, s.say].filter(Boolean).join(' '); if (s.stop) q.stop = s.stop; spec.shots.splice(i, 1); changeFilm(spec, true); };
      body.append(el('div', { className: 'row wide' }, el('button', { textContent: 'Start at the current time', disabled: !i || !(s.start >= 0), onclick: here }), el('button', { textContent: 'Split in two', disabled: !(s.start >= 0), onclick: split }), el('button', { textContent: 'Join with the one before', disabled: !i, onclick: join })));
    } else body.append(el('div', { className: 'row wide' },
      el('button', { textContent: 'Move up', disabled: !i, onclick: () => move(i - 1) }), el('button', { textContent: 'Move down', disabled: i === spec.shots.length - 1, onclick: () => move(i + 1) }),
      el('button', { textContent: 'Copy', onclick: () => move(i + 1, true) }), el('button', { textContent: 'Delete', disabled: spec.shots.length === 1, onclick: () => { move(-1); } })));
    }; if (d.open) fill();
    d.append(sum, body); d.ontoggle = () => { if (d.open) { fill(); for (const o of box.querySelectorAll('.shot[open]')) if (o !== d) o.open = false; if (shotTimes?.[i] && !$('seek').disabled) { setPlaying(false); jump(i); worker?.postMessage({ type: 'seek', t: at }); showTime(at); } } };
    return d;
  });
  const add = el('button', { id: 'addShot', textContent: 'Add a shot', onclick() { const last = spec.shots.at(-1)?.type === 'ending' ? spec.shots.length - 1 : spec.shots.length; spec.shots.splice(last, 0, { type: 'giant', name: 'New subject', model: 'human', size: '1.7 m' }); changeFilm(spec, true); setTimeout(() => { const c = $('fields').querySelectorAll('.shot')[last]; if (c) { c.open = true; c.scrollIntoView(); } }); } });
  add.hidden = timed; box.replaceChildren(...cards, add);
}
// a moment of shot i where its subject and size are both on screen
const jump = i => { const s = shotTimes?.[i]; if (s) at = s.at + s.d * .78; };
function drawFields(inputs) {
  const spec = readFilm(project.code); $('aiScenes').hidden = !spec?.shots.some(s => s.type === 'scene'); $('change').hidden = !!spec?.shots.some(s => s.type === 'scene'); if (spec) return drawShots(spec);
  const key = JSON.stringify(inputs), box = $('fields'); shotsKey = '';
  if (box.dataset.key === key && box.children.length) return;       // keep the keyboard open while typing
  box.dataset.key = key;
  if (!inputs.length) return box.replaceChildren(el('p', { textContent: "This code has nothing to fill in. Write input('Title', 'Hello') in the code to get a box here." }));
  box.replaceChildren(...inputs.map(i => {
    const e = el('input', { type: i.type, value: project.values[i.label] ?? i.value }); if (i.type === 'number') e.step = 'any';
    e.oninput = () => { project.values[i.label] = e.value; touch(); later(350); };
    return el('label', { className: 'plain' }, i.label, e);
  }));
}

function drawFormat() {
  const group = (id, key, items) => {
    $(id).querySelectorAll('button').forEach(b => b.remove());
    for (const [value, label] of items) {
      const b = el('button', { textContent: label, onclick() { project[key] = value; touch(); drawFormat(); if (key === 'aspect') start(playing); } });
      b.setAttribute('aria-pressed', project[key] === value); $(id).append(b);
    }
  };
  group('aspect', 'aspect', [['16:9', '16:9 YouTube'], ['9:16', '9:16 Shorts, Reels'], ['1:1', '1:1 Square']]);
  group('quality', 'quality', [[720, '720p, faster'], [1080, '1080p Full HD']]);
  group('fps', 'fps', [[24, '24, like cinema'], [30, '30'], [60, '60, much slower']]);
}

// ---- files ----
const pick = (accept, multiple) => new Promise(ok => { const p = $('picker'); p.accept = accept; p.multiple = multiple; p.value = ''; p.onchange = () => ok([...p.files]); p.oncancel = () => ok([]); p.click(); });
function drawFiles() {
  $('fileList').replaceChildren(...project.files.map(f => el('li', {}, el('div', {}, el('span', { textContent: f }), el('button', { textContent: 'Delete', async onclick() { if (project.code.includes(`file:${f}`) && !confirm(`"${f}" is used in this video. Delete it anyway?`)) return; await files.del(f); project.files = project.files.filter(x => x !== f); if (project.sound.music === 'file:' + f) delete project.sound.music; touch(); drawFiles(); drawSound(); shotsKey = ''; start(false); } })))));
}
$('addFile').onclick = async () => {
  // Android cannot filter .glb by type, so everything is offered and checked here
  for (const f of await pick('*/*', true)) {
    const name = f.name.replace(/["'`\\]/g, '');
    if (!/\.(glb|gltf|png|jpe?g|webp|mp3|m4a|aac|wav|ogg|flac)$/i.test(name)) { showError({ message: `${f.name}: this kind of file cannot be used. Add .glb, pictures or sound files.` }); continue; }
    try { await files.put(name, await f.arrayBuffer()); } catch (e) { showError({ message: `${f.name} could not be saved: ${e.message}` }); continue; }
    if (!project.files.includes(name)) project.files.push(name);
  }
  touch(); drawFiles(); drawSound(); shotsKey = ''; start(false);
};

// ---- sound ----
let voices = [], recorder = null;
const wantsHindi = s => /[\u0900-\u097f]/.test(s);
const isPicture = f => /\.(png|jpe?g|webp)$/i.test(f);
const isSound = f => /\.(mp3|m4a|aac|wav|ogg|flac)$/i.test(f);
function drawSound() {
  const s = project.sound, auto = 'From the video';
  $('music').replaceChildren(el('option', { value: '', textContent: auto }), ...MUSIC.map(m => el('option', { value: m, textContent: nice(m) })), ...project.files.filter(isSound).map(f => el('option', { value: 'file:' + f, textContent: f })), el('option', { value: 'none', textContent: 'No music' }));
  $('music').value = s.music || ''; $('volume').value = s.volume ?? .6;
  $('voiceOn').checked = s.voice !== false; $('rate').value = s.rate ?? .95; $('pitch').value = s.pitch ?? .85;
  try { voices = JSON.parse(native?.voices?.() || '[]'); } catch { voices = []; }
  $('voice').replaceChildren(el('option', { value: '', textContent: voices.length ? 'Automatic' : 'Default voice of this phone' }), ...voices.map(v => el('option', { value: v.name, textContent: v.label })));
  $('voice').value = s.voiceName || '';
  $('narrationInfo').textContent = s.narration ? 'Your recording is used instead of the phone voice.' : 'Record or add your own narration. It plays from the start of the video and replaces the phone voice.';
  $('dropVoice').hidden = !s.narration;
}
const setSound = (k, v, again) => { if (v === undefined) delete project.sound[k]; else project.sound[k] = v; touch(); mixKey = ''; again ? start(playing) : makeMix(); };
$('music').onchange = e => setSound('music', e.target.value || undefined);
$('volume').onchange = e => setSound('volume', +e.target.value);
$('voiceOn').onchange = e => setSound('voice', e.target.checked, true);
$('voice').onchange = e => setSound('voiceName', e.target.value || undefined, true);
$('rate').onchange = e => setSound('rate', +e.target.value, true);
$('pitch').onchange = e => setSound('pitch', +e.target.value, true);
async function useNarration(buf) { try { const sound = await decode(buf), spec = readFilm(project.code); if (spec && retime(spec, mono(sound), sound.sampleRate)) { project.code = filmCode(spec); setCode(project.code); shotsKey = ''; } await files.put('narration', buf); setSound('narration', Date.now(), true); } catch (e) { showError(e); } drawSound(); }
$('pickVoice').onclick = async () => { const [f] = await pick('audio/*', false); if (f) useNarration(await f.arrayBuffer()); };
$('dropVoice').onclick = () => { files.del('narration'); const spec = readFilm(project.code); if (spec?.voiceover) { delete spec.voiceover; project.code = filmCode(spec); setCode(project.code); shotsKey = ''; } setSound('narration', undefined, true); drawSound(); };
function stopRecording() { if (recorder?.state === 'recording') recorder.stop(); }
$('record').onclick = async () => {
  if (recorder?.state === 'recording') return recorder.stop();
  let stream; try { stream = await navigator.mediaDevices.getUserMedia({ audio: true }); } catch { return showError({ message: 'The microphone is not allowed. Turn it on for Chalchitra in the phone settings.' }); }
  const parts = [], owner = project; recorder = new MediaRecorder(stream);
  recorder.ondataavailable = e => parts.push(e.data);
  recorder.onstop = async () => { stream.getTracks().forEach(t => t.stop()); $('record').textContent = 'Record'; if (project === owner) { setPlaying(false); useNarration(await new Blob(parts).arrayBuffer()); } };
  // the video plays silently while you speak over it
  silence(); recorder.start(); $('record').textContent = 'Stop recording'; at = 0; setPlaying(true); beat = performance.now(); worker?.postMessage({ type: 'play', at: 0 });
};

// The phone's own text-to-speech, one sentence group at a time. Results are kept for this session.
const spoken = new Map(), voiceKey = t => JSON.stringify([t, project.sound.voiceName, project.sound.rate ?? .95, project.sound.pitch ?? .85]);
let voiceProblem = '';
async function speak(text) {
  const key = voiceKey(text); if (spoken.has(key)) return spoken.get(key);
  const id = 'v' + Math.random().toString(36).slice(2), s = project.sound;
  const r = await new Promise(ok => { const t = setTimeout(() => ok({ error: 'The phone voice did not answer' }), 40000); waiting.set('voice:' + id, d => { clearTimeout(t); ok(d); }); native.speak(id, text, s.voiceName || '', wantsHindi(text) ? 'hi-IN' : 'en-IN', s.rate ?? .95, s.pitch ?? .85); });
  waiting.delete('voice:' + id);
  if (r.error) throw new Error(r.error);
  const buf = await decode(await (await fetch(`/voice/${id}.wav`)).arrayBuffer()); spoken.set(key, buf); return buf;
}
const useVoice = () => native?.speak && project.sound.voice !== false && !project.sound.narration;

// ---- mix and playback ----
let cues = [], ownMusic = null, mixed = null, mixKey = '', mixJob = 0, actx = null, source = null;
async function makeMix() {
  const s = project.sound, job = ++mixJob, music = s.music === 'none' ? null : s.music || ownMusic;
  const key = JSON.stringify([project.id, duration, cues, music, s, voiceProblem]); if (key === mixKey) return mixed;
  const v = new Map(); if (useVoice()) for (const c of cues) if (c.kind === 'say' && spoken.has(voiceKey(c.text))) v.set(c.text, spoken.get(voiceKey(c.text)));
  const file = async n => { const b = await files.get(n); if (!b) throw new Error(`The file "${n}" is missing`); return decode(b); };
  const m = await mix({ duration, cues, music, musicVolume: s.volume ?? .6, voices: v, musicFile: music?.startsWith('file:') ? await file(music.slice(5)) : null, narration: s.narration ? await file('narration') : null });
  if (job !== mixJob) return null;
  mixed = m; mixKey = key; if (playing) sing(); return m;
}
function silence() { try { source?.stop(); } catch { /* already stopped */ } source = null; }
function sing() {
  silence(); if (!mixed || recorder?.state === 'recording') return;
  actx ??= new AudioContext(); actx.resume(); source = actx.createBufferSource(); source.buffer = mixed; source.connect(actx.destination); source.loop = true; source.start(0, Math.min(at, mixed.duration - .01));
}

// ---- engine ----
let worker = null, duration = 0, at = 0, playing = false, beat = 0, limit = 0, watchdog = 0, assets = null;
const bin = async u => { const r = await fetch(u); if (!r.ok) throw new Error('Missing app file ' + u); return r.arrayBuffer(); };
const loadAssets = () => assets ??= (async () => {
  const text = await (await fetch('engine.js')).text();
  const font = async (family, file, weight, sub) => ({ family, weight: String(weight), range: sub === 'devanagari' ? DEVANAGARI : 'U+0-8FF,U+2000-200B,U+200E-20B8,U+20BA-FFFF', data: await bin(`fonts/${file}-${sub}-${weight}-normal.woff2`) });
  const fonts = await Promise.all([...[['Baloo 2', 'baloo-2', 500], ['Baloo 2', 'baloo-2', 800], ['Martel', 'martel', 700]].flatMap(f => ['latin', 'devanagari'].map(s => font(...f, s))), font('Cinzel', 'cinzel', 700, 'latin'), font('Cormorant Garamond', 'cormorant-garamond', 600, 'latin')]);
  return { url: URL.createObjectURL(new Blob([text], { type: 'text/javascript' })), fonts };
})();
const sculpts = {};
async function sceneData(code) {
  const models = {}, own = {}, film = /\bfilm\(/.test(code);
  await Promise.all(SCULPTS.map(async n => { if ((film && n === 'human') || new RegExp(`["'\`]${n}["'\`]`).test(code)) models[n] = await (sculpts[n] ??= bin(`models/${n}.bin`)); }));
  await Promise.all([...filmModels(readFilm(code))].map(async n => { models[n] ??= await (sculpts[n] ??= bin(`models/${n}.bin`)); }));
  for (const f of project.files) if (code.includes('file:' + f)) { const b = await files.get(f); if (b) own[f] = b; }
  return { models, files: own };
}
const voiceLengths = () => useVoice() ? Object.fromEntries(cues.filter(c => c.kind === 'say' && spoken.has(voiceKey(c.text))).map(c => [c.text, spoken.get(voiceKey(c.text)).duration])) : {};

function stop() { worker?.terminate(); worker = null; clearInterval(watchdog); silence(); }
let generation = 0;
async function boot(scale, onMessage, seconds) {
  stop();
  const mine = ++generation, p = project; let kit, data;
  try { kit = await loadAssets(); data = await sceneData(p.code); } catch (e) { if (mine === generation) onMessage({ type: 'error', message: e.message }); return null; }
  if (mine !== generation || project !== p) return null;
  const [W, H] = FORMATS[p.aspect], canvas = document.createElement('canvas');
  canvas.width = W; canvas.height = H; $('stage').replaceChildren(canvas);
  const w = worker = new Worker(kit.url), off = canvas.transferControlToOffscreen();
  beat = performance.now(); limit = seconds * 1000;
  w.onmessage = e => { beat = performance.now(); if (w === worker) onMessage(e.data); };
  w.onerror = e => { if (w === worker) onMessage({ type: 'error', message: e.message }); };
  w.postMessage({ type: 'init', canvas: off, W, H, scale, code: p.code, values: p.values, fonts: kit.fonts, voice: voiceLengths(), at, ...data }, [off]);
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
const STUCK = { message: 'The code got stuck and was stopped. A loop probably never ends.' };

function showError(e) {
  $('error').hidden = !e;
  if (e) $('error').textContent = (e.line && project && !readFilm(project.code) ? `Line ${e.line}: ` : '') + e.message;
  view.dispatch({ effects: setBad.of(e?.line || null) });
}
const mmss = s => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, '0')}`;
function showTime(t) {
  at = t; $('seek').value = t; $('clock').textContent = `${mmss(t)} / ${mmss(duration)}`;
  if (shotTimes && shotsKey) { const i = shotTimes.findLastIndex(s => t >= s.at); $('fields').querySelectorAll('.shot').forEach((d, k) => d.classList.toggle('now', k === i)); }
}
function setPlaying(p) {
  playing = p; if (!p) silence();
  $('playicon').setAttribute('d', p ? 'M8 5v14M16 5v14' : 'M8 5l11 7-11 7z');
  $('play').setAttribute('aria-label', p ? 'Pause' : 'Play');
}

// Runs the project once to learn its sound cues, speaks the narration, and if that changed the timing runs it again.
let starting = null;
function start(autoplay) { return starting = begin(autoplay); }
async function begin(autoplay, again) {
  clearTimeout(timer); setPlaying(autoplay);
  let ready = false; const flat = !!readFilm(project.code)?.shots.every(s => s.type === 'scene'), film = !flat && /\b(film|world|model)\(/.test(project.code);
  return new Promise(async done => {
    const w = await boot(film ? .6 : project.quality === 720 ? .75 : 1, async m => {
      if (m.type === 'ready') {
        ready = true; showError(null); duration = m.duration; cues = m.cues; ownMusic = m.music; shotTimes = m.shots; $('seek').max = duration;
        showTime(at > duration ? 0 : at); drawFields(m.inputs);
        const lines = useVoice() && !again ? cues.filter(c => c.kind === 'say' && !spoken.has(voiceKey(c.text))) : [];
        if (playing) w.postMessage({ type: 'play', at });
        if (lines.length || (!again && cues.some(c => c.kind === 'say') && useVoice() && m.shots && !Object.keys(voiceLengths()).length)) {
          voiceProblem = '';
          for (const c of lines) { try { await speak(c.text); } catch (e) { voiceProblem = e.message; break; } if (w !== worker) return done(false); }
          if (w !== worker) return done(false);
          if (voiceProblem) showError({ message: `Narration is silent: ${voiceProblem}. Check text-to-speech in the phone settings, or record your own voice.` });
          else if (m.shots) return done(begin(playing, true));
        }
        try { await makeMix(); } catch (e) { showError(e); }
        done(true);
      } else if (m.type === 'time') { if (playing) { if (m.t < at - .5 && mixed && source) { at = m.t; sing(); } showTime(m.t); } }
      else if (m.type === 'error') { ready = true; setPlaying(false); showError(m); done(m); }
    }, 25);
    if (w) guard(() => !ready || playing, () => { setPlaying(false); showError(STUCK); done(STUCK); }); else done(false);
  });
}
$('play').onclick = () => {
  if (!worker) return start(true);
  if (!playing && at >= duration - .05) at = 0;
  setPlaying(!playing); beat = performance.now();
  worker.postMessage(playing ? { type: 'play', at } : { type: 'pause' }); if (playing) sing();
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
  if (!$('error').hidden && !voiceProblem) return;
  $('xtitle').textContent = 'Making your video'; $('xtext').textContent = 'Preparing sound'; $('xbar').removeAttribute('value'); $('xbar').hidden = false;
  $('xwarn').hidden = $('xopen').hidden = $('xshare').hidden = true; $('xcancel').textContent = 'Stop'; $('exporting').showModal(); native?.keepAwake(true); native?.aiFree?.();
  let running = true, began = 0, shown = 0;
  const end = (title, text) => { running = false; stop(); native?.keepAwake(false); $('xtitle').textContent = title; $('xtext').textContent = text; $('xbar').hidden = true; $('xcancel').textContent = 'Close'; };
  const bad = text => { if (running) { sink.abort(); end('The video was not made', text); } };
  $('xcancel').onclick = () => { if (running) { running = false; stop(); sink.abort(); native?.keepAwake(false); } $('exporting').close(); start(false); };
  setPlaying(false); await starting; if (!running) return;
  clearTimeout(timer); setPlaying(false); at = 0;
  let audio; try { audio = await makeMix(); } catch (e) { return bad(e.message); } if (!running) return;
  let problem = sink.begin(); if (problem) return bad(problem);
  const { quality, fps, name } = project, film = /\b(film|world)\(/.test(project.code);
  const w = await boot(quality / 720, m => {
    if (m.type === 'ready') { began = performance.now(); const L = audio && new Float32Array(audio.getChannelData(0)), R = audio && new Float32Array(audio.getChannelData(1)); w.postMessage({ type: 'export', fps, bitrate: (quality === 1080 ? 10e6 : 5e6) * (fps === 60 ? 1.5 : 1) * (film ? 1.5 : 1), audio: audio && { rate: audio.sampleRate, left: L, right: R } }, audio ? [L.buffer, R.buffer] : []); }
    else if (m.type === 'chunk') { problem = sink.write(m.position, m.data); if (problem) bad(problem); else w.postMessage({ type: 'written' }); }
    else if (m.type === 'restart') { sink.abort(); problem = sink.begin(); if (problem) bad(problem); began = performance.now(); }
    else if (m.type === 'progress') {
      const now = performance.now(); if (now - shown < 200) return; shown = now;
      const k = m.done / m.total, left = Math.ceil((now - began) / 1000 * (1 - k) / k);
      $('xbar').value = k; $('xtext').textContent = `${Math.round(k * 100)}% done, about ${mmss(left)} left. Keep the app open.`;
    } else if (m.type === 'error') bad((m.line ? `Line ${m.line}: ` : '') + m.message);
    else if (m.type === 'done') {
      problem = sink.finish(name); if (problem) return bad(problem);
      window.lastExport = m;
      end('Your video is ready', native ? 'Saved in the gallery, in Movies/Chalchitra.' : 'The video is finished.');
      const warn = []; if (audio && !m.audio) warn.push('This phone could not encode sound, so the video is silent.'); if (m.stills.length) warn.push('The picture stands still for more than 3 seconds at ' + m.stills.map(([a, b]) => `${mmss(a)} to ${mmss(b)}`).join(', ') + '.');
      $('xwarn').hidden = !warn.length; $('xwarn').textContent = warn.join(' ');
      if (native) $('xopen').hidden = $('xshare').hidden = false;
    }
  }, 45);
  if (w) guard(() => running, () => bad(STUCK.message));
};
$('exporting').oncancel = e => { e.preventDefault(); $('xcancel').click(); };
$('xopen').onclick = () => native.open(false);
$('xshare').onclick = () => native.open(true);

$('picture').onclick = async () => {
  if (!worker || !$('error').hidden) return;
  setPlaying(false); const t = at; $('picture').disabled = true;
  const finish = e => { $('picture').disabled = false; start(false).then(() => e && showError({ message: e })); };
  const w = await boot(1.5, m => {
    if (m.type === 'ready') w.postMessage({ type: 'snapshot', t });
    else if (m.type === 'picture') { window.lastPicture = m.data; finish(native ? native.picture(b64(m.data), project.name) : ''); }
    else if (m.type === 'error') finish(m.message);
  }, 25);
  if (!w) finish('');
};

// ---- AI ----
let undoCode = null, aiInfo = { ready: null, models: [] }, poll = 0;
function readAi() { try { aiInfo = JSON.parse(native?.aiStatus?.() || '{"ready":null,"models":[]}'); } catch { aiInfo = { ready: null, models: [] }; } const m = aiInfo.models.find(x => x.id === aiInfo.ready); $('scriptAiRow').hidden = !m; for (const b of [$('aiSetup'), $('aiSetup2')]) b.textContent = m ? `Using ${m.name}, on this phone. Change` : 'Set up the AI (one download)'; return !!m; }
const gb = n => (n / 1e9).toFixed(1) + ' GB';
function drawModels() {
  readAi(); clearTimeout(poll);
  $('modelList').replaceChildren(...aiInfo.models.map(m => {
    const act = (textContent, f, className = '') => el('button', { textContent, className, onclick() { const e = f(); if (e) alert(e); drawModels(); } }), row = el('div', {}, el('span', {}, m.name, el('small', { textContent: `${m.note}. ${gb(m.size)}` })));
    const li = el('li', {}, row);
    if (m.state === 'ready') row.append(m.id === aiInfo.ready ? el('small', { textContent: 'In use' }) : act('Use', () => native.aiUse(m.id)), act('Delete', () => confirm(`Delete ${m.name} from this phone?`) ? native.aiDelete(m.id) : ''));
    else if (m.state === 'loading') { row.append(act('Cancel', () => native.aiDelete(m.id))); li.append(el('progress', { max: m.size, value: m.done }), el('small', { textContent: m.message || `${gb(m.done)} of ${gb(m.size)}` })); }
    else { row.append(act('Download', () => native.aiDownload(m.id), aiInfo.ready ? '' : 'main')); if (m.message) li.append(el('small', { textContent: m.message })); }
    return li;
  }));
  if (!aiInfo.models.length) $('modelList').replaceChildren(el('li', { textContent: 'The AI works only inside the Android app.' }));
  if ($('models').open && aiInfo.models.some(m => m.state === 'loading')) poll = setTimeout(drawModels, 1000);
}
for (const b of [$('aiSetup'), $('aiSetup2')]) b.onclick = () => { $('models').showModal(); drawModels(); };
$('mclose').onclick = () => { clearTimeout(poll); $('models').close(); readAi(); };

// One request to the model. Shows what is being written and resolves with the text, or null if stopped.
let aiRun = 0;
function askAi(title, prompt, grammar, temp) {
  const id = ++aiRun; let text = '';
  $('wtitle').textContent = title; $('wbar').removeAttribute('value'); $('wtext').textContent = 'Starting the AI. The first time takes a little longer.'; $('wlist').replaceChildren();
  if (!$('writing').open) $('writing').showModal(); native.keepAwake(true); stop(); setPlaying(false);
  return new Promise((ok, no) => {
    waiting.set('ai', d => {
      if (d.run !== id) return;
      if (d.kind === 'read') { $('wbar').value = d.text; $('wtext').textContent = 'Reading your request'; }
      else if (d.kind === 'text') {
        if (!text) { $('wbar').removeAttribute('value'); } text += d.text; $('wtext').textContent = 'Writing';
        const names = grammar ? [...text.matchAll(/"type":"(\w+)"(?:,"(?!name|title)\w+":"[^"]*")*,"(?:name|title)":"([^"]*)"/g)].map(m => m[2]) : text.split('\n').slice(-6);
        $('wlist').replaceChildren(...names.map(n => el('li', { textContent: n }))); $('wlist').scrollTop = 1e6;
      } else { waiting.delete('ai'); native.keepAwake(false); if (d.kind === 'done') ok(text); else if (d.text === 'stopped') ok(null); else no(new Error(d.text)); }
    });
    $('wstop').onclick = () => native.aiStop();
    const e = native.aiAsk(id, prompt, grammar || '', temp); if (e) { waiting.delete('ai'); native.keepAwake(false); no(new Error(e)); }
  });
}
$('writing').oncancel = e => { e.preventDefault(); $('wstop').click(); };

function finishFilm(text, old) {
  const s = ai.mergeFilm(text, old);
  if (s._sort) { delete s._sort; const g = s.shots.filter(x => x.type === 'giant').sort((a, b) => (metres(a.size) ?? 0) - (metres(b.size) ?? 0)); s.shots = s.shots.map(x => x.type === 'giant' ? g.shift() : x); }
  return s;
}
import { metres } from './units.js';
// Custom code can fail, so it is run once and the error is given back to the AI up to two times.
async function settle(code) {
  for (let i = 0; ; i++) {
    project.code = code; setCode(code); shotsKey = ''; $('fields').dataset.key = '';
    const wrong = lint(code), r = wrong && i < 2 ? { message: wrong } : await start(false); if (r === true || r === false || i === 2) return;
    const t = await askAi(`Fixing a mistake (${i + 1} of 2)`, ai.codeFixPrompt(code, (r.line ? `line ${r.line}: ` : '') + r.message), '', .3); if (t === null) return; code = ai.cleanCode(t);
  }
}
$('ask').onsubmit = async e => {
  e.preventDefault(); const q = $('askText').value.trim(); if (!q) return $('askText').focus();
  if (!readAi()) return $('aiSetup').click();
  const film = $('askKind').value === 'film';
  try {
    const t = await askAi('Writing your video', film ? ai.filmPrompt(q) : ai.codePrompt(q), film ? ai.FILM_GRAMMAR : '', film ? .5 : .3);
    if (t !== null) {
      const spec = film && finishFilm(t), p = fresh((film ? spec.title : q).slice(0, 60), film ? filmCode(spec) : ai.cleanCode(t), /short|reel|vertical|9:16/i.test(q) ? '9:16' : '16:9');
      openProject(p); touch(); $('askText').value = ''; if (!film) { await starting; await settle(p.code); touch(); }
    }
  } catch (x) { alert(x.message); }
  $('writing').close(); if (project && !worker) start(true);
};
$('change').onsubmit = async e => {
  e.preventDefault(); const q = $('changeText').value.trim(); if (!q) return $('changeText').focus();
  if (!readAi()) return $('aiSetup2').click();
  const old = project.code, spec = readFilm(old);
  try {
    const t = await askAi('Changing your video', spec ? ai.filmChangePrompt(spec, q) : ai.codeChangePrompt(old, q), spec ? ai.FILM_GRAMMAR : '', .3);
    if (t !== null) { if (spec) { const s = { ...spec, ...finishFilm(t, spec) }; project.code = filmCode(s); setCode(project.code); shotsKey = ''; } else await settle(ai.cleanCode(t)); undoCode = old; $('undo').hidden = false; $('changeText').value = ''; at = 0; touch(); }
  } catch (x) { alert(x.message); }
  $('writing').close(); start(true);
};
$('undo').onclick = () => { [project.code, undoCode] = [undoCode, project.code]; setCode(project.code); shotsKey = ''; touch(); start(true); };

// ---- script and voiceover ----
let voiceFile = null, voiceSound = null;
const say = (t, bad) => { $('scriptInfo').textContent = t; $('scriptInfo').classList.toggle('bad', !!bad); };
$('scriptVoice').onclick = async () => {
  if (voiceFile) { voiceFile = voiceSound = null; $('scriptVoice').textContent = 'Add your voiceover'; return say(''); }
  const [f] = await pick('audio/*', false); if (!f) return; say('Reading ' + f.name);
  try { const b = await f.arrayBuffer(); voiceSound = await decode(b); if (voiceSound.duration > 880) throw new Error('The voiceover is longer than 14 minutes. Split it into parts.'); voiceFile = b; $('scriptVoice').textContent = 'Remove voiceover'; say(`${f.name}, ${mmss(voiceSound.duration)}`); } catch (e) { voiceFile = voiceSound = null; say(e.message, true); }
};
$('scriptFile').onclick = async () => { const [f] = await pick('*/*', false); if (!f) return; if (f.size > 500000 || !/\.(txt|srt|vtt|md)$/i.test(f.name)) return say('Choose a .txt or .srt file. From Word or Docs, copy the text and paste it above.', true); $('scriptText').value = (await f.text()).replace(/^\ufeff/, ''); };
$('scriptText').value = localStorage.script || ''; $('scriptText').oninput = () => { try { localStorage.script = $('scriptText').value; } catch { /* storage full: only the draft is lost */ } };
$('script').onsubmit = async e => {
  e.preventDefault(); const text = $('scriptText').value.trim(); if (!text) { say('Paste your script first.', true); return $('scriptText').focus(); }
  $('scriptGo').disabled = true; say('Matching the script with the voice'); await new Promise(r => setTimeout(r, 30));
  try {
    const look = $('scriptLook').value, samples = voiceSound && mono(voiceSound), rate = voiceSound?.sampleRate;
    const speed = samples && !readSrt(text) ? pace([{ text }], samples, rate) : 5;
    if ((speed < 2 || speed > 11) && !confirm(`The script looks much ${speed < 2 ? 'shorter' : 'longer'} than the voiceover, so the pictures may not match the words. Is it the right file? Continue anyway?`)) return say('Check that the script and the voiceover belong together.', true);
    const spec = makeStory({ text, title: $('scriptTitle').value, look, samples, rate }); if (!samples) delete spec.voiceover;
    if ($('scriptAi').checked && !$('scriptAiRow').hidden) await aiScenes(spec);
    const p = fresh(spec.title.slice(0, 60), filmCode(spec), $('scriptShape').value);
    if (voiceFile) { await files.put('narration', voiceFile, p.id); p.sound.narration = p.id; }
    openProject(p); touch(); say(''); delete localStorage.script; $('scriptText').value = $('scriptTitle').value = ''; voiceFile = voiceSound = null; $('scriptVoice').textContent = 'Add your voiceover';
  } catch (x) { say(x.message, true); }
  finally { $('scriptGo').disabled = false; if ($('writing').open) $('writing').close(); }
};
// The AI improves the choice made from the words. Twelve lines at a time, so that a long script fits; stopping keeps what is done.
async function aiScenes(spec) {
  const list = spec.shots.filter(s => s.type === 'scene' && s.place !== 'black' && s.say); let before = null;
  for (let i = 0; i < list.length; i += 12) {
    const part = list.slice(i, i + 12), t = await askAi(`Choosing scenes ${i + 1} to ${i + part.length} of ${list.length}`, ai.scenePrompt(part.map(s => (s.talk ? `(${s.name || s.who} speaks) ` : '') + s.say), list[i - 1]), ai.sceneGrammar(part.length), .3);
    if (t === null) break; const ruled = part.at(-1).place; ai.applyScenes(part, t, before); before = { place: part.at(-1).place, ruled };
  }
}
$('aiScenes').onclick = async () => {
  if (!readAi()) return $('aiSetup2').click(); const old = project.code, spec = readFilm(old);
  try { await aiScenes(spec); project.code = filmCode(spec); setCode(project.code); shotsKey = ''; undoCode = old; $('undo').hidden = false; touch(); } catch (x) { alert(x.message); }
  $('writing').close(); start(false);
};

readAi(); drawHome();
