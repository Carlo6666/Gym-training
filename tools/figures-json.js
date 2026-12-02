// Genera app/src/main/assets/figures.json dai dati di ios/figures.js (le figure sono le stesse sulle due app).
// Uso: node tools/figures-json.js
const fs = require('fs'), path = require('path'), vm = require('vm');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'ios/figures.js'), 'utf8');
const ctx = {}; vm.createContext(ctx);
vm.runInContext(src + '\nthis.__F = FIGURES;', ctx);
const out = path.join(root, 'app/src/main/assets/figures.json');
fs.writeFileSync(out, JSON.stringify(ctx.__F, null, 1) + '\n');
console.log('scritto', out, Object.keys(ctx.__F).length, 'esercizi');
