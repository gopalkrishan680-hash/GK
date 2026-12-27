// How well are script and voice matched? Speaks a script with espeak-ng, whose true timing is known because every sentence is made alone.
import { execFileSync } from 'child_process'; import fs from 'fs'; import os from 'os'; import path from 'path';
import { readScript, chop, makeStory } from '../src/direct.js'; import { align } from '../src/align.js';
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'align-')), T = JSON.parse(fs.readFileSync(new URL('./scripts.json', import.meta.url)));
let seed = 5; const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647; let bad = 0;
for (const { lang, text } of T) {
  const pieces = chop(readScript(text).pieces), rate = 22050, parts = [], truth = []; let n = Math.round(rate * .8); parts.push(new Float32Array(n));
  pieces.forEach((p, i) => { const f = path.join(dir, 'a.wav'); execFileSync('espeak-ng', ['-v', lang, '-s', String(130 + Math.round(rnd() * 40)), '-w', f, '--', p.text]); const b = fs.readFileSync(f), k = b.indexOf('data') + 8, s = new Float32Array((b.length - k) >> 1); for (let j = 0; j < s.length; j++) s[j] = b.readInt16LE(k + j * 2) / 32768;
    let a = 0, z = s.length; while (a < z && Math.abs(s[a]) < .01) a++; while (z > a && Math.abs(s[z - 1]) < .01) z--; const v = s.subarray(a, z); truth.push([n / rate, (n + v.length) / rate]); parts.push(v); n += v.length;
    const gap = new Float32Array(Math.round(rate * (p.hard ? .3 + rnd() * .5 : rnd() < .4 ? .02 : .1 + rnd() * .25))); parts.push(gap); n += gap.length; });
  const all = new Float32Array(n); let o = 0; for (const p of parts) { all.set(p, o); o += p.length; } for (let i = 0; i < n; i++) all[i] += (rnd() - .5) * .004;     // room noise
  const t0 = Date.now(), got = align(pieces, all, rate), err = got.map(([a], i) => Math.abs(a - truth[i][0])).sort((a, b) => a - b), at = q => err[Math.floor((err.length - 1) * q)].toFixed(2);
  if (+at(.9) > .6) bad++;
  console.log(+at(.9) > .6 ? 'FAIL' : 'ok  ', `${lang}: ${pieces.length} pieces, ${(n / rate).toFixed(0)} s. Start is off by ${at(.5)} s (middle), ${at(.9)} s (90%), ${at(1)} s (worst). ${Date.now() - t0} ms`);
  if (process.argv[2]) { const w = Buffer.alloc(44 + n * 2); w.write('RIFF', 0); w.writeUInt32LE(36 + n * 2, 4); w.write('WAVEfmt ', 8); w.writeUInt32LE(16, 16); w.writeUInt16LE(1, 20); w.writeUInt16LE(1, 22); w.writeUInt32LE(rate, 24); w.writeUInt32LE(rate * 2, 28); w.writeUInt16LE(2, 32); w.writeUInt16LE(16, 34); w.write('data', 36); w.writeUInt32LE(n * 2, 40); for (let i = 0; i < n; i++) w.writeInt16LE(Math.round(Math.max(-1, Math.min(1, all[i])) * 32767), 44 + i * 2); fs.writeFileSync(path.join(process.argv[2], lang + '.wav'), w); fs.writeFileSync(path.join(process.argv[2], lang + '.json'), JSON.stringify(makeStory({ text, title: '', look: 'mix', samples: all, rate }), null, 1)); }
}
fs.rmSync(dir, { recursive: true }); process.exitCode = bad ? 1 : 0;
