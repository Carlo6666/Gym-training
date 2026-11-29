// Test del modello: contatti, sincronizzazione, lunghezze dei segmenti, angoli, loop. node tools/test-model.mjs
import { computePose, machineState, phaseAt, buildScene, applyAt, BODIES, CYCLE, FPS } from '../src/model.js';
let fails = 0; const check = (c, m) => { if (!c) { fails++; console.log('  ✗ ' + m); } };
for (const id of ['m', 'f']) {
  const b = BODIES[id]; let maxContact = 0, maxLenErr = 0, maxSync = 0, elbowMin = 999, elbowMax = 0;
  const n = Math.round(CYCLE * FPS);
  const ms0 = machineState(b, 0);
  for (let i = 0; i <= n; i++) {
    const p = phaseAt(i / FPS), P = computePose(b, p), ms = machineState(b, p);
    for (const side of [1, -1]) {
      const S = P.sides[side];
      // contatto mano-impugnatura: il punto di presa coincide con la barra
      maxContact = Math.max(maxContact, Math.hypot(S.grip.y - ms.bar.y, S.grip.z - ms.bar.z));
      // l'avambraccio raggiunge la presa: |gomito-presa| = avambraccio + mano
      const L2 = S.elbow.distanceTo(S.grip), U = S.shoulder.distanceTo(S.elbow);
      maxLenErr = Math.max(maxLenErr, Math.abs(U - P.d.upper), Math.abs(L2 - (P.d.fore + P.d.grip)));
      const u = S.elbow.clone().sub(S.shoulder).normalize(), v = S.grip.clone().sub(S.elbow).normalize();
      const flex = Math.acos(Math.max(-1, Math.min(1, u.dot(v)))) * 180 / Math.PI;
      elbowMin = Math.min(elbowMin, flex); elbowMax = Math.max(elbowMax, flex);
      for (const k of ['shoulder', 'elbow', 'wrist', 'grip']) check(Number.isFinite(S[k].x + S[k].y + S[k].z), `${id} NaN ${k}`);
    }
    // sincronizzazione: discesa della barra ≈ salita del pacco (cavo quasi verticale)
    maxSync = Math.max(maxSync, Math.abs((ms0.bar.y - ms.bar.y) - ms.rise));
  }
  const loop = phaseAt(0) === phaseAt(CYCLE - 1e-9);
  console.log(`${b.label}: contatto mano-barra max ${(maxContact * 1000).toFixed(2)} mm · errore lunghezze ossa max ${(maxLenErr * 1000).toFixed(2)} mm · scarto barra/pacco max ${(maxSync * 1000).toFixed(1)} mm · flessione gomito ${elbowMin.toFixed(0)}–${elbowMax.toFixed(0)}° · loop ${loop ? 'continuo' : 'SALTO'}`);
  check(maxContact < 1e-6, `${id}: la mano si stacca dalla barra`);
  check(maxLenErr < 1e-3, `${id}: lunghezza dei segmenti non costante`);
  check(maxSync < 0.02, `${id}: barra e pacco non sincronizzati`);
  check(elbowMin >= 0 && elbowMax <= 150, `${id}: flessione del gomito fuori dal range anatomico`);
  check(loop, `${id}: il loop salta`);
  // scena: nomi unici e nodi animati
  const sc = buildScene(id); const names = new Set(); let dup = 0; sc.root.traverse(o => { if (names.has(o.name)) dup++; names.add(o.name); });
  check(dup === 0, `${id}: nomi di nodo duplicati`);
  applyAt(sc, 1.2);
}
console.log(fails ? `\n${fails} controlli falliti` : '\nTutti i controlli superati');
process.exit(fails ? 1 : 0);
