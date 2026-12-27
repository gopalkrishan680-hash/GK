// Finds out when each piece of the script is spoken. There is no speech recognition: the pauses in the
// voiceover are matched with the ends of phrases and sentences, using how long each piece should take to say.

// How long a text takes to say, in rough syllables. Works for Devanagari and Latin letters.
export function weight(text) {
  let n = 0;
  for (const w of String(text).split(/\s+/)) {
    const dev = (w.match(/[\u0904-\u0914\u0915-\u0939\u0958-\u0961]/g) || []).length - (w.match(/\u094d/g) || []).length;
    const lat = (w.toLowerCase().replace(/e\b/, '').match(/[aeiouy]+/g) || []).length, digits = (w.match(/[0-9\u0966-\u096f]/g) || []).length;
    n += Math.max(dev * .8, 0) + lat + digits * 1.8 || (/[\p{L}\p{N}]/u.test(w) ? 1 : 0);
  }
  return Math.max(n, .5);
}

// Loudness in steps of 20 ms -> where someone speaks and where the pauses are
export function pauses(samples, rate) {
  const hop = Math.round(rate * .02), n = Math.floor(samples.length / hop), db = new Float32Array(n);
  for (let i = 0; i < n; i++) { let s = 0; for (let k = i * hop; k < (i + 1) * hop; k++) s += samples[k] * samples[k]; db[i] = 10 * Math.log10(s / hop + 1e-10); }
  const sorted = Float32Array.from(db).sort(), floor = sorted[Math.floor(n * .05)], loud = sorted[Math.floor(n * .9)];
  const limit = Math.max(floor + (loud - floor) * .35, loud - 32), on = Array.from(db, v => v > limit);
  const list = []; let first = on.indexOf(true), last = on.lastIndexOf(true);
  if (first < 0) return null;
  // one click is not speech
  while (first < last && on.slice(first, first + 8).filter(Boolean).length < 4) first = on.indexOf(true, first + 1);
  let q = null; for (let i = first; i <= last; i++) { if (!on[i]) q ??= i; else if (q !== null) { if (i - q >= 7) list.push([q * .02, i * .02]); q = null; } }
  return { start: first * .02, end: (last + 1) * .02, list };
}

// pieces: [{ text, hard }] in spoken order; hard = the piece ends a sentence. Returns [[from, to], ...] in seconds.
export function align(pieces, samples, rate) {
  const p = pauses(samples, rate); if (!p) throw new Error('No voice was found in the voiceover');
  // nodes: the places where a piece may end. talk[j] = seconds of real speech before node j
  const node = [[p.start, p.start], ...p.list, [p.end, p.end]], P = node.length, N = pieces.length, talk = [0], long = [0];
  for (let j = 1; j < P; j++) { talk[j] = talk[j - 1] + node[j][0] - node[j - 1][1]; long[j] = long[j - 1] + (j < P - 1 ? Math.max(0, node[j][1] - node[j][0] - .3) : 0); }
  const w = pieces.map(x => weight(x.text)), W = [0]; w.forEach((x, i) => { W[i + 1] = W[i] + x; });
  const speed = talk[P - 1] / W[N];                       // seconds per syllable
  // best[i][j]: the first i pieces end at node j. One step covers 1 to 6 pieces that were spoken without a pause between them.
  const best = Array.from({ length: N + 1 }, () => new Float64Array(P).fill(Infinity)), from = Array.from({ length: N + 1 }, () => new Array(P));
  best[0][0] = 0;
  const run = wide => {
    for (let i = 0; i < N; i++) for (let j = 0; j < P - 1; j++) {
      const b = best[i][j]; if (b === Infinity) continue; let skip = 0;
      for (let k = 1; k <= (wide ? N : 6) && i + k <= N; k++) {
        if (k > 1) skip += pieces[i + k - 2].hard ? 2.6 : .5;
        const want = (W[i + k] - W[i]) * speed;
        for (let m = j + 1; m < P; m++) {
          const got = talk[m] - talk[j]; if (!wide && got > want * 2.4 + 1.2) break; if (!wide && got < want * .4 - .4) continue;
          if (i + k === N && m !== P - 1) continue; if (i + k < N && m === P - 1) break;
          const gap = node[m][1] - node[m][0], hard = pieces[i + k - 1].hard;
          const c = b + skip + (got - want) ** 2 / (.05 + want * .09) + (long[m - 1] - long[j]) * 2.2 - (m < P - 1 ? Math.min(gap, .9) * (hard ? 2.4 : 1) - (hard && gap < .22 ? .8 : 0) : 0);
          if (c < best[i + k][m]) { best[i + k][m] = c; from[i + k][m] = [i, j]; }
        }
      }
    }
  };
  run(false); if (best[N][P - 1] === Infinity && N * N * P * P < 4e7) run(true);
  const out = new Array(N);
  if (best[N][P - 1] === Infinity) return spread(0, N, 0, P - 1), out;     // nothing fits: share the speech evenly
  for (let i = N, j = P - 1; i > 0;) { const [a, b] = from[i][j]; spread(a, i, b, j); [i, j] = [a, b]; }
  return out;
  // pieces a..b-1 were spoken between nodes j and m: divide the speech inside by length, skipping the pauses
  function spread(a, b, j, m) {
    const time = x => { let k = j + 1; while (k < m && talk[k] < x - 1e-6) k++; return node[k][0] - (talk[k] - x); }, total = talk[m] - talk[j];
    for (let i = a; i < b; i++) out[i] = [i === a ? node[j][1] : out[i - 1][1], i === b - 1 ? node[m][0] : time(talk[j] + total * (W[i + 1] - W[a]) / (W[b] - W[a]))];
  }
}
// Syllables per second the match implies; people speak about 3 to 8
export const pace = (pieces, samples, rate) => { const p = pauses(samples, rate); return p ? pieces.reduce((a, x) => a + weight(x.text), 0) / Math.max(.1, p.end - p.start - p.list.reduce((a, [x, y]) => a + y - x, 0)) : 0; };
export function mono(buffer) { const a = buffer.getChannelData(0); if (buffer.numberOfChannels < 2) return a; const b = buffer.getChannelData(1), m = new Float32Array(a.length); for (let i = 0; i < m.length; i++) m[i] = (a[i] + b[i]) / 2; return m; }
