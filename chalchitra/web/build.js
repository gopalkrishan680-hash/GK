// Bundles the web part into the Android assets folder.
const esbuild = require('esbuild'), fs = require('fs'), path = require('path');
const out = path.join(__dirname, '../android/app/src/main/assets/www');
fs.rmSync(out, { recursive: true, force: true });
fs.mkdirSync(path.join(out, 'fonts'), { recursive: true });
const opts = { bundle: true, minify: true, format: 'iife', target: 'chrome100', legalComments: 'eof', logLevel: 'warning' };
esbuild.buildSync({ ...opts, entryPoints: [path.join(__dirname, 'src/engine.js')], outfile: path.join(out, 'engine.js') });
esbuild.buildSync({ ...opts, entryPoints: [path.join(__dirname, 'src/app.js')], outfile: path.join(out, 'app.js') });
for (const f of ['index.html', 'style.css']) fs.copyFileSync(path.join(__dirname, 'src', f), path.join(out, f));
fs.cpSync(path.join(__dirname, 'static'), out, { recursive: true });
for (const [fam, weight] of [['baloo-2', 500], ['baloo-2', 800], ['martel', 700]])
  for (const sub of ['latin', 'devanagari']) {
    const n = `${fam}-${sub}-${weight}-normal.woff2`;
    fs.copyFileSync(path.join(__dirname, 'node_modules/@fontsource', fam, 'files', n), path.join(out, 'fonts', n));
  }
console.log('web build ->', path.relative(process.cwd(), out));
