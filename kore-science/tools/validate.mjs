// Controlli del database scientifico comune KORE (node kore-science/tools/validate.mjs)
// - ID unici e identici a Android (Exercises.kt) e PWA (ios/data.js), stessi nome/gruppo/categoria/attrezzatura
// - integrità dei riferimenti (ref_id esistenti), tipi di evidenza e ruoli ammessi
// - muscoli usati nelle schede presenti nel vocabolario anatomico
// - nessuna percentuale di attivazione nei testi, nessuna scheda pubblicabile senza revisore
import { readFileSync } from 'node:fs';
const root = new URL('../../', import.meta.url);
const read = p => readFileSync(new URL(p, root), 'utf8');
const db = JSON.parse(read('kore-science/exercises.json'));
const refs = JSON.parse(read('kore-science/references.json'));
const anat = JSON.parse(read('kore-science/anatomy.json'));
const errors = []; const ok = m => console.log('  ✓ ' + m); const fail = m => errors.push(m);

const kt = [...read('app/src/main/java/it/kore/training/data/Exercises.kt').matchAll(/Exercise\("([a-z_0-9]+)", "([^"]*)", Muscle\.([A-Z_]+), Category\.([A-Z]+), Equipment\.([A-Z_]+)/g)].map(m => m.slice(1));
const js = [...read('ios/data.js').matchAll(/E\("([a-z_0-9]+)", "([^"]*)", "([A-Z_]+)", "([A-Z]+)", "([A-Z_]+)"/g)].map(m => m.slice(1));
const ids = db.esercizi.map(e => e.id);

if (new Set(ids).size !== ids.length) fail('ID duplicati nel database'); else ok(`${ids.length} ID unici`);
if (kt.length !== 46 || js.length !== 46) fail(`attesi 46 esercizi, Android ${kt.length}, PWA ${js.length}`); else ok('46 esercizi in Android e PWA');
if (JSON.stringify(kt) !== JSON.stringify(js)) fail('Android e PWA differiscono (id/nome/gruppo/categoria/attrezzatura/ordine)'); else ok('Android e PWA identici per id, nome, gruppo, categoria, attrezzatura e ordine');
const ktIds = kt.map(r => r[0]);
const missing = ktIds.filter(i => !ids.includes(i)), extra = ids.filter(i => !ktIds.includes(i));
if (missing.length || extra.length) fail(`ID non allineati: mancano ${missing}, in più ${extra}`); else ok('database allineato agli ID delle app');
for (const e of db.esercizi) {
  const k = kt.find(r => r[0] === e.id);
  if (k && (e.nome !== k[1] || e.app.muscolo_principale !== k[2] || e.app.categoria !== k[3] || e.app.attrezzatura !== k[4])) fail(`${e.id}: dati app diversi dal codice`);
}
ok('nomi e campi app coerenti con il codice');

const refIds = new Set(refs.riferimenti.map(r => r.ref_id));
if (refIds.size !== refs.riferimenti.length) fail('ref_id duplicati');
const pmids = refs.riferimenti.map(r => r.pmid).filter(Boolean);
if (new Set(pmids).size !== pmids.length) fail('PMID duplicati'); else ok(`${refs.riferimenti.length} fonti, PMID unici`);
for (const r of refs.riferimenti) if (!refs.stati_ammessi.includes(r.stato)) fail(`${r.ref_id}: stato ${r.stato} non ammesso`);
if (refs.riferimenti.some(r => ['approved', 'published'].includes(r.stato) && !r.revisore)) fail('fonte approvata senza revisore');
ok('stati delle fonti validi, nessuna approvata senza revisore');

const EVID = ['anatomia', 'emg', 'forza', 'cinematica', 'stima_modellistica', 'esito_longitudinale', 'revisione_sistematica', 'metodologia', 'sicurezza'];
const ROLES = ['motore_principale', 'sinergico', 'stabilizzatore'];
for (const e of db.esercizi) {
  for (const r of e.riferimenti) {
    if (!refIds.has(r.ref_id)) fail(`${e.id}: riferimento ${r.ref_id} inesistente`);
    if (!EVID.includes(r.tipo_evidenza)) fail(`${e.id}: tipo di evidenza ${r.tipo_evidenza} non ammesso`);
    if (!r.claim_id) fail(`${e.id}: riferimento senza claim_id`);
  }
  for (const g of e.anatomia.gruppi_muscolari) {
    if (!ROLES.includes(g.ruolo)) fail(`${e.id}: ruolo ${g.ruolo}`);
    if (!anat.muscoli[g.id]) fail(`${e.id}: muscolo ${g.id} non nel vocabolario`);
  }
  const text = JSON.stringify(e);
  if (/\d+\s?%/.test(text)) fail(`${e.id}: contiene percentuali`);
  if (['approvata'].includes(e.revisione.stato) && !e.revisione.revisore) fail(`${e.id}: approvata senza revisore`);
}
ok('riferimenti, ruoli e vocabolario coerenti; nessuna percentuale; nessuna scheda approvata senza revisore');
if (errors.length) { console.error('\nERRORI:\n- ' + errors.join('\n- ')); process.exit(1); }
console.log('\nDatabase valido.');
