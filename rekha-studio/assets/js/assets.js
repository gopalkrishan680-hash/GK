/* Rekha Studio — user assets (uploaded pictures, SVGs, sounds, fonts). Blobs live in IndexedDB; decoded copies stay in memory. */
'use strict';
const ASSETS = (() => {
  const mem = new Map();   // id → { id, kind, name, blob, img, parts, buffer, dur, white }
  let actx = null; const ac = () => actx || (actx = new (window.AudioContext || window.webkitAudioContext)());
  async function decode(rec) {
    const e = { ...rec }; mem.set(rec.id, e);
    try {
      if (rec.kind === 'image') { e.img = await blobImage(rec.blob); e.white = VEC.whiteShare(e.img); }
      else if (rec.kind === 'svg') { const txt = await rec.blob.text(); e.parts = VEC.svgToParts(txt); e.img = await blobImage(rec.blob); }
      else if (rec.kind === 'audio') { e.buffer = await ac().decodeAudioData(await rec.blob.arrayBuffer()); e.dur = e.buffer.duration; }
      else if (rec.kind === 'font') { const f = new FontFace(rec.name, await rec.blob.arrayBuffer()); await f.load(); document.fonts.add(f); }
    } catch (err) { e.error = err.message || String(err); }
    e.ready = true; if (window.onAssetReady) window.onAssetReady(rec.id);
    return e;
  }
  function blobImage(blob) { return new Promise((res, rej) => { const i = new Image(); i.onload = () => res(i); i.onerror = () => rej(new Error('Could not read the picture')); i.src = URL.createObjectURL(blob); }); }
  async function add(kind, blob, name, extra = {}) {
    const rec = { id: 'a' + uid(), kind, name: name || kind, blob, type: blob.type, added: Date.now(), ...extra };
    await DB.put('assets', rec); return decode(rec);
  }
  async function load(id) { if (mem.has(id)) return mem.get(id); const rec = await DB.get('assets', id); if (!rec) return null; return decode(rec); }
  async function loadAll() { const all = await DB.all('assets'); await Promise.all(all.filter(r => !mem.has(r.id)).map(decode)); return all.length; }
  async function remove(id) { mem.delete(id); await DB.del('assets', id); }
  return {
    add, load, loadAll, remove, mem,
    get: id => mem.get(id) || null,
    img: id => { const e = mem.get(id); return e && e.img || null; },
    list: kind => [...mem.values()].filter(e => e.kind === kind).sort((a, b) => b.added - a.added),
    audioCtx: ac,
  };
})();
