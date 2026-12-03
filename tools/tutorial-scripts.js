// Genera i copioni dei video tutorial (Lora e Carlo) dai cue degli esercizi di ios/data.js.
// Uso: node tools/tutorial-scripts.js  → docs/video-tutorial-copioni.md e docs/video-tutorial-copioni.csv
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const root = path.join(__dirname, '..');
const ctx = {};
vm.createContext(ctx);
vm.runInContext(fs.readFileSync(path.join(root, 'ios', 'data.js'), 'utf8') + '\nthis.EXERCISES = EXERCISES; this.MUSCLES = MUSCLES;', ctx);
const { EXERCISES } = ctx;

const MUSCLE = { PETTO: 'il petto', DORSO: 'la schiena', SPALLE: 'le spalle', BICIPITI: 'i bicipiti', TRICIPITI: 'i tricipiti',
  QUADRICIPITI: 'i quadricipiti', FEMORALI: 'femorali e glutei', POLPACCI: 'i polpacci', ADDOME: "l'addome" };
const OF = { PETTO: 'del petto', DORSO: 'della schiena', SPALLE: 'delle spalle', BICIPITI: 'dei bicipiti', TRICIPITI: 'dei tricipiti',
  QUADRICIPITI: 'dei quadricipiti', FEMORALI: 'di glutei e femorali', POLPACCI: 'dei polpacci', ADDOME: "dell'addome" };
const KIND = { BASE: 'un esercizio fondamentale', COMPLEMENTARE: 'un esercizio complementare', ISOLAMENTO: 'un esercizio di isolamento' };
const USE = {
  BASE: "Lo fai a inizio seduta, con carichi pesanti e poche ripetizioni. Tieni sempre una o due ripetizioni di margine: la tecnica viene prima del carico.",
  COMPLEMENTARE: "Usa carichi medi, tra sei e dodici ripetizioni. Tieni un paio di ripetizioni di margine nelle prime serie e spingi di più nell'ultima.",
  ISOLAMENTO: "Carichi leggeri e ripetizioni alte, a fine seduta. Qui puoi arrivare vicino al cedimento in ogni serie, sempre con movimento pulito."
};
const LINK = ['Primo punto: ', 'Poi, ', 'Inoltre, ', 'E ancora: ', 'Infine, '];

// testo più facile da leggere per la sintesi vocale
const speakable = t => t.replace(/(\d+)\s*-\s*(\d+)/g, '$1 o $2').replace(/°/g, ' gradi').replace(/\s+/g, ' ').trim();
const lower = t => t.charAt(0).toLowerCase() + t.slice(1);
const list = a => a.length < 2 ? a.join('') : a.slice(0, -1).join(', ') + ' e ' + a[a.length - 1];

function script(ex, coach) {
  const cues = ex.cues.map(speakable);
  const steps = cues.map((c, i) => (i === 0 ? LINK[0] + lower(c) : (i === cues.length - 1 && i > 1 ? LINK[4] : LINK[Math.min(i, 3)]) + lower(c)) + '.');
  const help = ex.secondary.length ? `, con l'aiuto ${list(ex.secondary.map(m => OF[m]))}` : '';
  return [
    `Ciao, sono ${coach}. Oggi vediamo insieme ${ex.name.toLowerCase()}.`,
    `È ${KIND[ex.category]}: lavora soprattutto ${MUSCLE[ex.muscle]}${help}.`,
    'Ecco come si esegue.', ...steps, USE[ex.category], 'Buon allenamento!'
  ].join(' ');
}

const coaches = ['Lora', 'Carlo'];
let md = `# Copioni dei video tutorial KORE\n\nUn copione per esercizio e per coach, da incollare in HeyGen (avatar a mezzo busto, voce italiana).\n` +
  `Esporta in MP4 verticale 9:16 e salva il file come indicato in **File** (cartella \`media/tutorial/\` del repo).\n` +
  `Generato da \`node tools/tutorial-scripts.js\` a partire dai punti "Esecuzione" dell'app: rileggi e personalizza pure.\n` +
  `Durata stimata: 30-45 secondi ciascuno.\n`;
const csv = [['id', 'coach', 'file', 'esercizio', 'copione']];
for (const ex of EXERCISES) {
  md += `\n## ${ex.name}\n\n`;
  for (const c of coaches) {
    const file = `media/tutorial/${c.toLowerCase()}/${ex.id}.mp4`;
    const text = script(ex, c);
    md += `**${c}** · File: \`${file}\`\n\n> ${text}\n\n`;
    csv.push([ex.id, c, file, ex.name, text]);
  }
}
fs.mkdirSync(path.join(root, 'docs'), { recursive: true });
fs.writeFileSync(path.join(root, 'docs', 'video-tutorial-copioni.md'), md);
fs.writeFileSync(path.join(root, 'docs', 'video-tutorial-copioni.csv'), csv.map(r => r.map(v => `"${String(v).replace(/"/g, '""')}"`).join(',')).join('\n') + '\n');
console.log(`${EXERCISES.length} esercizi, ${csv.length - 1} copioni`);
