// Elenca i video in media/tutorial/<coach>/<id>.mp4 e riscrive la riga `const TUTORIALS = ...` di ios/tutorials.js.
// Uso: node tools/tutorials-index.js   (lo esegue il workflow di GitHub Pages prima della pubblicazione)
const fs = require('fs');
const path = require('path');
const root = path.join(__dirname, '..');
const media = path.join(root, 'media', 'tutorial');
const index = {};
for (const coach of ['lora', 'carlo']) {
  const dir = path.join(media, coach);
  index[coach] = fs.existsSync(dir) ? fs.readdirSync(dir).filter(f => f.endsWith('.mp4')).map(f => f.slice(0, -4)).sort() : [];
}
const file = path.join(root, 'ios', 'tutorials.js');
const src = fs.readFileSync(file, 'utf8');
const out = src.replace(/^const TUTORIALS = .*;$/m, `const TUTORIALS = ${JSON.stringify(index)};`);
if (out === src && !src.includes(`const TUTORIALS = ${JSON.stringify(index)};`)) throw new Error('riga TUTORIALS non trovata');
fs.writeFileSync(file, out);
console.log('Video tutorial:', Object.entries(index).map(([c, l]) => `${c} ${l.length}`).join(', '));
