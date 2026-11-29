// Copia localmente le librerie three.js (MIT) usate dal visualizzatore: nessuna richiesta a CDN esterne.
import { cpSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
const nm = new URL('../node_modules/three/', import.meta.url);
const out = new URL('../vendor/', import.meta.url);
mkdirSync(new URL('addons/controls/', out), { recursive: true });
mkdirSync(new URL('addons/loaders/', out), { recursive: true });
mkdirSync(new URL('addons/utils/', out), { recursive: true });
cpSync(new URL('build/three.module.min.js', nm), new URL('three.module.min.js', out));
cpSync(new URL('LICENSE', nm), new URL('LICENSE-three.txt', out));
for (const f of ['controls/OrbitControls.js', 'loaders/GLTFLoader.js', 'utils/BufferGeometryUtils.js'])
  cpSync(new URL('examples/jsm/' + f, nm), new URL('addons/' + f, out));
const v = JSON.parse(readFileSync(new URL('package.json', nm))).version;
writeFileSync(new URL('VERSION.txt', out), `three.js ${v} (MIT) — copiato da node_modules con tools/vendor.mjs\n`);
console.log('vendor three', v);
