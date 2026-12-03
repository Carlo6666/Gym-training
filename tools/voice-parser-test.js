// Prova il parser vocale della versione iPhone con gli stessi casi dei test Android.
// Uso: node tools/voice-parser-test.js
'use strict';
const fs = require('fs'), path = require('path'), vm = require('vm');
const ctx = { console };
vm.createContext(ctx);
for (const f of ['data.js', 'logic.js', 'voice.js']) {
  vm.runInContext(fs.readFileSync(path.join(__dirname, '..', 'ios', f), 'utf8').replace(/^const (\w+) =/gm, 'var $1 ='), ctx, { filename: f });
}
const P = ctx.VoiceParser;
let fail = 0, n = 0;
const eq = (a, b, msg) => { n++; const A = JSON.stringify(a), B = JSON.stringify(b); if (A !== B) { fail++; console.log('FAIL', msg, '\n  atteso', B, '\n  avuto ', A); } };
const sets = c => c.sets.map(s => [s.weight ?? -1, s.reps]);
const log = (t, p = []) => { const c = P.parse(t, p); if (c.type !== 'Log') { fail++; console.log('FAIL non Log:', t, c); return { sets: [], exerciseId: null }; } return c; };

let c = log('Fatto panca piana, 100 kg bilanciere, 6 ripetizioni, poi 4, poi 3, poi 2 con 110');
eq(c.exerciseId, 'panca_piana', 'esempio'); eq(c.done, true, 'esempio done'); eq(sets(c), [[100, 6], [100, 4], [100, 3], [110, 2]], 'esempio sets');
eq(sets(log('fatto panca piana 100 kg bilanciere 6 ripetizioni poi 4 poi 3 poi 2 con 110')), [[100, 6], [100, 4], [100, 3], [110, 2]], 'senza virgole');
eq(sets(log('panca piana cento chili sei ripetizioni poi quattro poi tre poi due con centodieci')), [[100, 6], [100, 4], [100, 3], [110, 2]], 'lettere');
eq(log('panca piana manubri 30 kg 10 ripetizioni').exerciseId, 'panca_piana_man', 'manubri');
eq(log('panca piana bilanciere 80 kg 8 ripetizioni').exerciseId, 'panca_piana', 'bilanciere');
eq(log('panca inclinata con i manubri 28 chili 10').exerciseId, 'panca_inclinata_man', 'inclinata');
c = log('squat 3 serie da 8 a 120 kg'); eq(c.exerciseId, 'squat', 'squat'); eq(sets(c), [[120, 8], [120, 8], [120, 8]], 'serie da');
eq(sets(log('lat machine 4x10 con 60 kg')), [[60, 10], [60, 10], [60, 10], [60, 10]], '4x10');
eq(sets(log('panca piana 100 per 6')), [[100, 6]], '100 per 6');
eq(sets(log('panca 102,5 kg 5 ripetizioni')), [[102.5, 5]], 'decimale');
eq(sets(log('panca 102 e mezzo chili 5 ripetizioni')), [[102.5, 5]], 'e mezzo');
eq(sets(log('fatto squat 6, 4 e 3 con 100')), [[100, 6], [100, 4], [100, 3]], 'carico dopo');
eq(sets(log('rematore 8 ripetizioni con 80 poi 6 con 90')), [[80, 8], [90, 6]], 'rematore');
eq(P.parse('fatto'), { type: 'Done', weight: null, reps: null }, 'fatto');
eq(P.parse('Ok').type, 'Done', 'ok');
eq(P.parse('fatto, 8 ripetizioni con 100'), { type: 'Done', weight: 100, reps: 8 }, 'fatto 8 con 100');
eq(P.parse('fatta 5'), { type: 'Done', weight: null, reps: 5 }, 'fatta 5');
c = log('metti 100 chili'); eq([c.exerciseId, c.weight, c.sets.length], [null, 100, 0], 'solo carico');
c = log('passiamo allo stacco da terra'); eq([c.exerciseId, c.sets.length], ['stacco', 0], 'solo esercizio');
for (const [t, ty] of [['stop', 'Stop'], ['ripeti', 'Repeat'], ['salta il recupero', 'SkipRest'], ['quanto manca?', 'RestLeft'], ['prossimo esercizio', 'NextExercise'],
  ['aggiungi una serie', 'AddSet'], ['annulla', 'Undo'], ['aiuto', 'Help'], ['termina allenamento', 'Finish'], ['che bella giornata', 'Unknown']]) eq(P.parse(t).type, ty, t);
eq(log('curl 14 chili 10', ['curl_man']).exerciseId, 'curl_man', 'preferenza seduta');
eq(log('panca 100 kg 6 ripetizioni rir 2').sets[0].rir, 2, 'rir');
for (const [w, v] of [['ventidue', 22], ['ventotto', 28], ['trentuno', 31], ['centodieci', 110], ['duecentoventicinque', 225], ['centotto', 108]]) eq(P.wordToNumber(w), v, w);
console.log(fail ? `${fail} di ${n} controlli falliti` : `Tutti i ${n} controlli passati`);
process.exit(fail ? 1 : 0);
