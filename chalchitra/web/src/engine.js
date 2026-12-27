// Runs inside a Web Worker: executes the user's scene code, previews it and exports MP4.
// Being a separate worker means broken code can be terminated and never reaches the app's own bridge.
import * as THREE from 'three';
import * as acorn from 'acorn';
import { Muxer, StreamTarget } from 'mp4-muxer';
import { makeHelpers } from './helpers.js';

let canvas, ctx, S, W, H, def, gl, scene, camera, playing = false, startedAt = 0, now = 0, writesPending = 0;

const post = (type, data = {}, transfer = []) => self.postMessage({ type, ...data }, transfer);

function fail(e) {
  playing = false;
  const m = /scene\.js:(\d+):(\d+)/.exec(e?.stack || '');
  post('error', { message: String(e?.message || e), line: e?.loc ? e.loc.line : m ? +m[1] - 2 : null });
}

async function init(msg) {
  ({ canvas, W, H, scale: S } = msg);
  canvas.width = Math.round(W * S); canvas.height = Math.round(H * S);
  ctx = canvas.getContext('2d', { alpha: false });
  for (const f of msg.fonts) {
    const face = new FontFace(f.family, f.data, { weight: f.weight, unicodeRange: f.range });
    await face.load(); self.fonts.add(face);
  }
  acorn.parse(msg.code, { ecmaVersion: 2022, allowReturnOutsideFunction: true, locations: true });

  const inputs = [];
  const api = {
    ...makeHelpers({ ctx, W, H, S, THREE, getScene: () => scene, getCamera: () => camera }),
    ctx, W, H, THREE,
    input(label, value) {
      const type = typeof value === 'number' ? 'number' : /^#[0-9a-f]{6}$/i.test(value) ? 'color' : 'text';
      inputs.push({ label, type, value });
      const v = msg.values?.[label];
      if (v === undefined) return value;
      return type === 'number' ? (v === '' || isNaN(v) ? value : Number(v)) : v;
    },
    video(d) { def = d; },
  };
  scene = new THREE.Scene();
  camera = new THREE.PerspectiveCamera(50, W / H, 0.1, 2000);
  if (W < H) camera.fov = 2 * Math.atan(Math.tan(25 * Math.PI / 180) * 0.8 * H / W) * 180 / Math.PI;
  camera.position.set(0, 3, 10); camera.lookAt(0, 0, 0); camera.updateProjectionMatrix();
  api.scene = scene; api.camera = camera;

  // Same "random" numbers in preview and export.
  let seed = 7;
  Math.random = () => { seed = (seed * 16807) % 2147483647; return (seed - 1) / 2147483646; };

  new Function(...Object.keys(api), msg.code + '\n//# sourceURL=scene.js')(...Object.values(api));
  if (!def || typeof def.frame !== 'function') throw new Error('Code mein video({ duration, frame(t) { ... } }) hona zaroori hai');
  const duration = Number(def.duration);
  if (!(duration > 0 && duration <= 900)) throw new Error('duration 0 se 900 second ke beech hona chahiye');
  def.duration = duration;
  if (def.three) {
    gl = new THREE.WebGLRenderer({ canvas: new OffscreenCanvas(canvas.width, canvas.height), antialias: true, preserveDrawingBuffer: true });
    gl.setSize(canvas.width, canvas.height, false);
    gl.shadowMap.enabled = true; gl.shadowMap.type = THREE.PCFSoftShadowMap;
    gl.toneMapping = THREE.NeutralToneMapping;
  }
  await def.setup?.();
  render(Math.min(msg.at || 0, duration));
  post('ready', { duration, inputs, three: !!def.three });
}

function render(t) {
  now = t;
  // reset() clears state leaked by a missing ctx.restore() in user code
  ctx.reset(); ctx.setTransform(S, 0, 0, S, 0, 0);
  ctx.fillStyle = '#000'; ctx.fillRect(0, 0, W, H);
  def.frame(t);
  if (def.three) {
    gl.render(scene, camera);
    ctx.setTransform(S, 0, 0, S, 0, 0);
    ctx.globalAlpha = 1;
    ctx.drawImage(gl.domElement, 0, 0, W, H);
    def.overlay?.(t);
  }
}

function tick(ts) {
  if (!playing) return;
  try { render(((ts - startedAt) / 1000) % def.duration); } catch (e) { return fail(e); }
  post('time', { t: now });
  requestAnimationFrame(tick);
}

// ---- export ----
const sleep = ms => new Promise(r => setTimeout(r, ms));

async function exportVideo({ fps, bitrate }) {
  const width = canvas.width, height = canvas.height;
  const candidates = [['avc', 'avc1.64002a'], ['avc', 'avc1.4d002a'], ['avc', 'avc1.42002a'], ['vp9', 'vp09.00.41.08']];
  let last;
  for (const [kind, codec] of candidates) {
    const config = { codec, width, height, bitrate, framerate: fps, ...(kind === 'avc' ? { avc: { format: 'avc' } } : {}) };
    try { if (!(await VideoEncoder.isConfigSupported(config)).supported) continue; } catch { continue; }
    try { return await encode(kind, config, fps); }
    catch (e) { if (!e.encoder) throw e; last = e; post('restart'); }   // this codec failed on the phone: try the next
  }
  throw new Error('Is phone ka video encoder nahi chala' + (last ? ': ' + last.message : '') + '. 720p try karein.');
}

async function encode(kind, config, fps) {
  const { width, height } = config;
  const muxer = new Muxer({
    target: new StreamTarget({
      chunked: true, chunkSize: 1 << 20,
      onData(data, position) { const d = data.slice(); writesPending++; post('chunk', { data: d.buffer, position }, [d.buffer]); },
    }),
    video: { codec: kind, width, height, frameRate: fps }, fastStart: false,
  });
  let err = null;
  const enc = new VideoEncoder({ output: (c, m) => muxer.addVideoChunk(c, m), error: e => { err = e; } });
  const check = () => { if (err) throw Object.assign(new Error(err.message), { encoder: true }); };
  const wrap = f => { try { return f(); } catch (e) { throw Object.assign(new Error(e.message), { encoder: true }); } };
  wrap(() => enc.configure(config));

  // "No-freeze" check, same thresholds as tools/stillcheck.py
  const probe = new OffscreenCanvas(160, 90).getContext('2d', { willReadFrequently: true });
  const step = Math.max(1, Math.round(fps / 4)), stills = [];
  let prev = null, stillFrom = null;
  const endStill = t => { if (stillFrom !== null && t - stillFrom >= 3) stills.push([stillFrom, t]); stillFrom = null; };

  const total = Math.max(1, Math.round(def.duration * fps));
  for (let i = 0; i < total; i++) {
    check();
    render(i / fps);
    if (i % step === 0) {
      probe.drawImage(canvas, 0, 0, 160, 90);
      const px = probe.getImageData(0, 0, 160, 90).data, g = new Float32Array(160 * 90);
      let diff = 0;
      for (let k = 0; k < g.length; k++) {
        g[k] = 0.299 * px[k * 4] + 0.587 * px[k * 4 + 1] + 0.114 * px[k * 4 + 2];
        if (prev) diff += Math.abs(g[k] - prev[k]);
      }
      if (prev && diff / g.length < 0.6) stillFrom ??= (i - step) / fps; else endStill(i / fps);
      prev = g;
    }
    const frame = new VideoFrame(canvas, { timestamp: Math.round(i * 1e6 / fps), duration: Math.round(1e6 / fps) });
    try { wrap(() => enc.encode(frame, { keyFrame: i % (fps * 2) === 0 })); } finally { frame.close(); }
    post('progress', { done: i + 1, total });
    do { await sleep(0); check(); } while (enc.encodeQueueSize > 4 || writesPending > 6);
  }
  endStill(def.duration);
  try { await enc.flush(); } catch (e) { throw Object.assign(new Error((err || e).message), { encoder: true }); }
  check();
  enc.close();
  muxer.finalize();
  post('done', { stills, codec: config.codec });
}

self.onmessage = async ({ data: m }) => {
  try {
    if (m.type === 'init') await init(m);
    else if (m.type === 'play') { playing = true; startedAt = performance.now() - (m.at >= def.duration ? 0 : m.at) * 1000; requestAnimationFrame(tick); }
    else if (m.type === 'pause') playing = false;
    else if (m.type === 'seek') { playing = false; render(m.t); post('time', { t: now }); }
    else if (m.type === 'export') await exportVideo(m);
    else if (m.type === 'written') writesPending--;
  } catch (e) { fail(e); }
};
self.addEventListener('unhandledrejection', e => fail(e.reason));
