// Test page: draws chosen moments of a storyboard through the real engine worker.
import { films, filmCode, readFilm } from '../src/films.js';
import { filmModels } from '../src/myth.js';
window.still = async ({ id, spec, code, times, w = 1280, h = 720, scale = .5 }) => {
  code ??= filmCode(spec || films.find(f => f.id === id).spec);
  const get = async u => (await fetch(u)).arrayBuffer(), models = {}, names = ['human', 'prince', 'giant', 'vanara', 'vishnu', 'ganesha', 'demonhead', 'boar', 'turtle', 'fish', 'serpent', 'elephant', 'whale', 'trex'];
  for (const n of names) if (n === 'human' || code.includes(`"${n}"`) || code.includes(`'${n}'`)) models[n] = await get(`/www/models/${n}.bin`);
  for (const n of filmModels(readFilm(code))) models[n] ??= await get(`/www/models/${n}.bin`);
  const fonts = []; for (const [family, f, weight] of [['Cinzel', 'cinzel-latin-700', '700'], ['Cormorant Garamond', 'cormorant-garamond-latin-600', '600'], ['Baloo 2', 'baloo-2-latin-800', '800'], ['Baloo 2', 'baloo-2-devanagari-800', '800'], ['Martel', 'martel-devanagari-700', '700'], ['Martel', 'martel-latin-700', '700']]) fonts.push({ family, weight, range: f.includes('devanagari') ? 'U+0900-097F,U+200C-200D,U+20B9' : 'U+0-8FF,U+2000-200B', data: await get(`/www/fonts/${f}-normal.woff2`) });
  const worker = new Worker('/www/engine.js'), out = document.createElement('canvas'), cols = Math.min(3, times.length); out.width = w * scale * cols; out.height = h * scale * Math.ceil(times.length / cols); const x = out.getContext('2d'); document.body.replaceChildren(out);
  const c = document.createElement('canvas'), off = c.transferControlToOffscreen(); let info;
  const next = type => new Promise((ok, no) => { worker.onmessage = e => e.data.type === 'error' ? no(new Error(e.data.message + ' line ' + e.data.line)) : e.data.type === type && ok(e.data); });
  let p = next('ready'); worker.postMessage({ type: 'init', canvas: off, W: w, H: h, scale, code, values: {}, fonts, models, files: {}, at: 0 }, [off]); info = await p;
  for (const [i, t] of times.entries()) { p = next('time'); const at = t < 1 && info.shots ? 0 : t, shot = Array.isArray(t) ? info.shots[t[0]] : null; worker.postMessage({ type: 'seek', t: shot ? shot.at + shot.d * t[1] : at }); await p; await new Promise(r => setTimeout(r, 120)); x.drawImage(c, (i % cols) * w * scale, Math.floor(i / cols) * h * scale); }
  worker.terminate(); return info.duration;
};
