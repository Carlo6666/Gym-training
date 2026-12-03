// KORE Training · modalità vocale (porting di it.kore.training.voice dall'app Android).
// Parser della frase in italiano, frasi del coach e controller (riconoscimento vocale + sintesi del browser).
'use strict';

// =============================================================================== PARSER
const VoiceParser = (() => {
  const set = a => new Set(a);
  const KG = set(['kg', 'k', 'chili', 'chilo', 'kili', 'kilo', 'chilogrammi', 'chilogrammo', 'kilogrammi', 'kilogrammo', 'kgs']);
  const REPS = set(['ripetizioni', 'ripetizione', 'rip', 'reps', 'rep', 'volte', 'colpi', 'ripetute']);
  const SETS = set(['serie', 'set']);
  const SEP = set([',', 'poi', 'dopo', 'quindi', 'successivamente', 'e', 'ancora', 'altre', 'seguito']);
  const TIMES = set(['x', 'per']);
  const WEIGHT_PREP = set(['con', 'a', 'carico', 'caricato', 'peso']);
  const RIR = set(['rir', 'buffer', 'riserva']);
  const DONE = set(['fatto', 'fatta', 'fatte', 'fatti', 'finito', 'finita', 'finite', 'ok', 'okay', 'check', 'completato', 'completata',
    'completate', 'eseguito', 'eseguita', 'eseguite', 'presa', 'chiusa', 'chiuso']);
  const STOP = set(['il', 'lo', 'la', 'i', 'gli', 'le', 'un', 'uno', 'una', 'di', 'a', 'da', 'in', 'con', 'su', 'per', 'al', 'alla', 'alle', 'ai',
    'allo', 'agli', 'del', 'della', 'dei', 'degli', 'delle', 'dello', 'e', 'ed', 'poi', 'dopo', 'quindi', 'ho', 'abbiamo', 'hai',
    'sono', 'fatto', 'fatta', 'fatte', 'fatti', 'ok', 'okay', 'check', 'serie', 'set', 'x', 'kg', 'chili', 'chilo', 'kili', 'kilo',
    'ripetizioni', 'ripetizione', 'rip', 'reps', 'volte', 'adesso', 'ora', 'allora', 'metti', 'mettere', 'segna', 'segnare',
    'registra', 'carico', 'peso', 'rir', 'buffer', 'riserva', 'eseguito', 'eseguita', 'completato', 'completata', 'finito',
    'finita', 'mezzo', 'virgola', 'altre', 'altra', 'ancora', 'esercizio', 'seguito', 'successivamente', 'cioe', 'tipo', 'che',
    'mi', 'si', 'ne', 'tutte', 'tutti', 'prima', 'ultima', 'ultime', 'k', 'kgs', 'colpi', 'ripetute', 'chilogrammi', 'kilogrammi']);
  const EQUIPMENT_WORDS = {
    bilanciere: 'BILANCIERE', bilancere: 'BILANCIERE', bilanceri: 'BILANCIERE',
    manubri: 'MANUBRI', manubrio: 'MANUBRI', manubrii: 'MANUBRI',
    macchina: 'MACCHINA', macchinario: 'MACCHINA', macchine: 'MACCHINA',
    cavi: 'CAVI', cavo: 'CAVI', libero: 'CORPO_LIBERO'
  };
  const ALIASES = {
    panca_piana: ['panca', 'distensioni panca piana'],
    military: ['lento avanti', 'shoulder press', 'spinte sopra la testa'],
    lento_man: ['lento manubri', 'shoulder press manubri'],
    lat_machine: ['lat', 'lat pulldown', 'lat machine'],
    trazioni: ['pull up', 'trazione', 'pullup'],
    dip: ['dips', 'parallele'],
    pushdown: ['pushdown', 'push down', 'tricipiti al cavo'],
    pec_deck: ['pec deck', 'peck deck', 'croci macchina', 'butterfly'],
    croci_cavi: ['croci cavi', 'cable crossover', 'croci'],
    crunch_cavo: ['crunch', 'addominali al cavo'],
    leg_raise: ['leg raise', 'addominali alla sbarra', 'sollevamento gambe'],
    calf_piedi: ['calf', 'polpacci', 'polpacci in piedi'],
    calf_seduto: ['polpacci seduto'],
    stacco: ['stacco', 'deadlift', 'stacchi'],
    stacco_rumeno: ['rumeno', 'rdl'],
    squat: ['squat'],
    pressa: ['pressa', 'leg press'],
    curl_bil: ['curl'],
    hammer: ['martello', 'hammer'],
    alzate_laterali: ['laterali', 'alzate'],
    alzate_post: ['posteriori', 'alzate posteriori'],
    rematore_bil: ['rematore'],
    pulley: ['pulley', 'seated row'],
    hip_thrust: ['hip thrust', 'ponte glutei'],
    affondi: ['affondi', 'lunges'],
    french_press: ['french'],
    chest_press: ['chest press']
  };

  function normalize(text) {
    let s = text.toLowerCase().normalize('NFD').replace(/\p{Mn}+/gu, '');
    s = s.replace(/[’']/g, ' ').replace(/×/g, 'x');
    s = s.replace(/(\d)[,.](\d)/g, '$1.$2');
    s = s.replace(/(\d)([a-z])/g, '$1 $2');
    s = s.replace(/([a-z])(\d)/g, '$1 $2');
    s = s.replace(/(?<!\d)\.|\.(?!\d)/g, ' , ');
    s = s.replace(/[,;:]/g, ' , ');
    s = s.replace(/[^a-z0-9., ]/g, ' ');
    return s.replace(/\s+/g, ' ').trim();
  }

  const UNITS = { zero: 0, uno: 1, due: 2, tre: 3, quattro: 4, cinque: 5, sei: 6, sette: 7, otto: 8, nove: 9 };
  const TEENS = { dieci: 10, undici: 11, dodici: 12, tredici: 13, quattordici: 14, quindici: 15, sedici: 16, diciassette: 17, diciotto: 18, diciannove: 19 };
  const TENS = [['venti', 20], ['trenta', 30], ['quaranta', 40], ['cinquanta', 50], ['sessanta', 60], ['settanta', 70], ['ottanta', 80], ['novanta', 90]];

  function below100(w) {
    if (w === '') return 0;
    if (w in UNITS) return UNITS[w];
    if (w in TEENS) return TEENS[w];
    for (const [word, v] of TENS) {
      if (w === word) return v;
      let rest;
      if (w.startsWith(word)) rest = w.slice(word.length);
      else if (w.startsWith(word.slice(0, -1))) rest = w.slice(word.length - 1);
      else continue;
      const u = UNITS[rest];
      if (u != null && u > 0) return v + u;
    }
    return null;
  }

  function wordToNumber(w) {
    const i = w.indexOf('cento');
    if (i < 0) return below100(w);
    let mult = 1;
    if (i > 0) { mult = UNITS[w.slice(0, i)]; if (!(mult >= 2)) return null; }
    let rest = w.slice(i + 5);
    if (rest.startsWith('tto')) rest = 'o' + rest;
    const r = below100(rest);
    return r == null ? null : mult * 100 + r;
  }

  const isNum = w => /^\d+(\.\d+)?$/.test(w);

  function tokenize(norm) {
    const raw = norm.split(' ').filter(Boolean);
    const out = [];
    let i = 0;
    while (i < raw.length) {
      const w = raw[i];
      let n = isNum(w) ? parseFloat(w) : null;
      if (n == null) {
        if (w === 'un' || w === 'una') {
          const next = raw[i + 1];
          if (next == null || REPS.has(next) || SETS.has(next) || KG.has(next) || next === 'con' || next === ',' || next === 'poi') n = 1;
        } else n = wordToNumber(w);
      }
      if (n == null) { out.push({ text: w, num: null }); i++; continue; }
      let v = n, j = i + 1;
      if (raw[j] === 'e' && raw[j + 1] === 'mezzo') { v += 0.5; j += 2; }
      else if (raw[j] === 'virgola') {
        const d = raw[j + 1];
        const dv = d == null ? null : (isNum(d) ? parseInt(d, 10) : wordToNumber(d));
        if (dv != null) { v += parseFloat('0.' + dv); j += 2; }
      }
      out.push({ text: w, num: v });
      i = j;
    }
    return out;
  }

  function readSets(toks) {
    const groups = [];
    let carried = null, open = null, pendingCount = null;
    const words = [];
    const weight = w => { if (open && !open.explicit) { open.weight = w; open.explicit = true; } carried = w; };
    const reps = r => { const g = { count: pendingCount ?? 1, reps: r, weight: carried, explicit: false, rir: null }; pendingCount = null; groups.push(g); open = g; };
    const txt = k => toks[k] ? toks[k].text : undefined;
    let i = 0;
    while (i < toks.length) {
      const t = toks[i], n = t.num;
      if (n == null) {
        if (SEP.has(t.text)) open = null;
        else if (RIR.has(t.text) && toks[i + 1] && toks[i + 1].num != null) { (open || groups[groups.length - 1] || {}).rir = Math.trunc(toks[i + 1].num); i++; }
        else words.push(t.text);
        i++; continue;
      }
      const next = txt(i + 1), prev = txt(i - 1), isInt = n % 1 === 0;
      if (KG.has(next)) {
        weight(n); i++;
        if (TIMES.has(txt(i + 1)) && toks[i + 2] && toks[i + 2].num != null) {
          reps(Math.trunc(toks[i + 2].num)); open.weight = n; open.explicit = true; i += 2;
          if (REPS.has(txt(i + 1))) i++;
        }
      } else if (REPS.has(next)) { reps(Math.trunc(n)); i++; }
      else if (SETS.has(next)) { pendingCount = Math.trunc(n); i++; }
      else if (TIMES.has(next) && toks[i + 2] && toks[i + 2].num != null) {
        const b = toks[i + 2].num;
        if (n > 12 || !isInt) { weight(n); reps(Math.trunc(b)); open.weight = n; open.explicit = true; }
        else { pendingCount = Math.trunc(n); reps(Math.trunc(b)); }
        i += 2;
        if (REPS.has(txt(i + 1))) i++;
        if (KG.has(txt(i + 1))) i++;
      } else if (WEIGHT_PREP.has(prev)) weight(n);
      else if (prev === 'da') reps(Math.trunc(n));
      else if (!isInt) weight(n);
      else reps(Math.trunc(n));
      i++;
    }
    const firstW = groups.find(g => g.weight != null)?.weight;
    if (firstW != null) for (const g of groups) { if (g.weight == null) g.weight = firstW; else break; }
    return { groups, lone: groups.length ? null : carried, words };
  }

  function has(norm, phrases) {
    const padded = ' ' + norm.replace(/,/g, ' ').replace(/\s+/g, ' ').trim() + ' ';
    return phrases.some(p => padded.includes(' ' + p + ' '));
  }

  function command(norm) {
    if (has(norm, ['stop', 'esci', 'basta', 'disattiva', 'spegni', 'fine modalita', 'chiudi modalita', 'smetti'])) return { type: 'Stop' };
    if (has(norm, ['annulla', 'cancella', 'sbagliato', 'torna indietro', 'elimina ultima'])) return { type: 'Undo' };
    if (has(norm, ['aiuto', 'comandi', 'cosa posso dire', 'che posso dire'])) return { type: 'Help' };
    if (has(norm, ['termina allenamento', 'fine allenamento', 'finito allenamento', 'chiudi allenamento', 'termina la seduta', 'concludi allenamento', 'abbiamo finito'])) return { type: 'Finish' };
    if (has(norm, ['prossimo esercizio', 'esercizio successivo', 'salta esercizio', 'salta l esercizio', 'cambia esercizio', 'passa al prossimo'])) return { type: 'NextExercise' };
    if (has(norm, ['salta recupero', 'salta il recupero', 'salta riposo', 'via', 'vai', 'pronto', 'pronta', 'ripartiamo', 'riparto', 'fine recupero'])) return { type: 'SkipRest' };
    if (has(norm, ['quanto manca', 'quanto recupero', 'tempo di recupero', 'quanto tempo', 'quanti secondi'])) return { type: 'RestLeft' };
    if (has(norm, ['aggiungi serie', 'aggiungi una serie', 'un altra serie', 'altra serie', 'serie in piu'])) return { type: 'AddSet' };
    if (has(norm, ['ripeti', 'ripetere', 'cosa devo fare', 'che serie', 'quale serie', 'dove siamo', 'a che punto', 'come', 'non ho capito', 'prossima serie'])) return { type: 'Repeat' };
    return null;
  }

  function stem(a, b) {
    if (a === b) return true;
    if (a.length < 4 || b.length < 4) return false;
    let p = 0; while (p < a.length && p < b.length && a[p] === b[p]) p++;
    return p >= Math.min(a.length, b.length) - 1 && p >= 4;
  }
  const nameTokens = s => normalize(s).split(' ').filter(w => w && w !== ',' && !STOP.has(w) && !isNum(w));

  function matchExercise(words, preferIds = [], all = EXERCISES) {
    const q = words.filter(w => !STOP.has(w) && w !== ',');
    if (!q.length) return null;
    const equip = q.map(w => EQUIPMENT_WORDS[w]).find(Boolean) || null;
    const content = q.filter(w => !(w in EQUIPMENT_WORDS) && w !== 'corpo');
    if (!content.length) return null;
    let best = null;
    for (const ex of all) {
      let score = 0;
      for (const n of [ex.name, ...(ALIASES[ex.id] || [])]) {
        const nt = nameTokens(n);
        const matched = content.filter(w => nt.some(t => stem(w, t))).length;
        if (!matched) continue;
        const unmatchedName = nt.filter(t => !content.some(w => stem(w, t)) && !(t in EQUIPMENT_WORDS)).length;
        const s = matched * 2 - unmatchedName * 0.5 - (content.length - matched) * 0.2;
        if (s > score) score = s;
      }
      if (score <= 0) continue;
      if (equip) score += ex.equipment === equip ? 1 : -0.8;
      if (preferIds.includes(ex.id)) score += 1;
      if (ex.category === 'BASE') score += 0.05;
      if (!best || score > best.score) best = { id: ex.id, score };
    }
    return best ? best.id : null;
  }

  function parse(text, preferIds = []) {
    const norm = normalize(text);
    if (!norm) return { type: 'Unknown', text };
    const toks = tokenize(norm);
    const hasNumbers = toks.some(t => t.num != null);
    const done = toks.some(t => DONE.has(t.text));
    if (!hasNumbers) { const c = command(norm); if (c) return c; }
    const r = readSets(toks);
    const exId = matchExercise(r.words, preferIds);
    const spoken = r.groups.flatMap(g => Array.from({ length: Math.min(10, Math.max(1, g.count)) }, () => ({ weight: g.weight, reps: g.reps, rir: g.rir })));
    if (exId == null && spoken.length <= 1 && done) {
      const s = spoken[0];
      return { type: 'Done', weight: s ? (s.weight ?? r.lone) : r.lone, reps: s ? s.reps : null };
    }
    if (exId != null || spoken.length || r.lone != null) return { type: 'Log', exerciseId: exId, sets: spoken, done, weight: r.lone };
    if (done) return { type: 'Done', weight: null, reps: null };
    return command(norm) || { type: 'Unknown', text };
  }

  return { parse, normalize, wordToNumber, matchExercise };
})();

// =============================================================================== FRASI DEL COACH
const TRAINERS = {
  LORA: { name: 'Lora', female: true, tagline: 'La tua personal trainer', intro: 'Ciao, sono Lora, la tua personal trainer.' },
  CARLO: { name: 'Carlo', female: false, tagline: 'Il tuo personal trainer', intro: 'Ciao, sono Carlo, il tuo personal trainer.' }
};

const VoiceScript = {
  current(s, focus) {
    if (focus != null && s.exercises[focus]) {
      const si = s.exercises[focus].sets.findIndex(x => !x.done);
      if (si >= 0) return { ei: focus, si };
    }
    for (let ei = 0; ei < s.exercises.length; ei++) {
      const si = s.exercises[ei].sets.findIndex(x => !x.done);
      if (si >= 0) return { ei, si };
    }
    return null;
  },
  kg: w => String(+(+w).toFixed(2)).replace('.', ','),
  exName: e => Ex.get(e.exerciseId).name,
  setLabel(e, si) {
    const x = e.sets[si];
    if (x.type === 'WARMUP') return 'Riscaldamento';
    if (x.type === 'EXTRA') return 'Serie extra';
    return `Serie ${e.sets.slice(0, si + 1).filter(y => y.type === 'WORK').length} di ${e.sets.filter(y => y.type === 'WORK').length}`;
  },
  target(e, x) {
    const reps = x.reps === 1 ? '1 ripetizione' : x.reps > 0 ? `${x.reps} ripetizioni` : e.repMin === e.repMax ? `${e.repMax} ripetizioni` : `da ${e.repMin} a ${e.repMax} ripetizioni`;
    const load = x.weight > 0 ? ` con ${VoiceScript.kg(x.weight)} chili` : Ex.get(e.exerciseId).equipment === 'CORPO_LIBERO' ? ' a corpo libero' : '';
    return reps + load;
  },
  setLine(s, c, withName = true) {
    const e = s.exercises[c.ei];
    return `${withName ? VoiceScript.exName(e) + '. ' : ''}${VoiceScript.setLabel(e, c.si)}: ${VoiceScript.target(e, e.sets[c.si])}.`;
  },
  restPhrase(sec) {
    const m = Math.floor(sec / 60), r = sec % 60;
    if (sec < 60) return `${sec} secondi`;
    const mm = m === 1 ? '1 minuto' : `${m} minuti`;
    return r === 0 ? mm : `${mm} e ${r}`;
  },
  setsSummary: sets => sets.map(x => x.weight > 0 ? `${VoiceScript.kg(x.weight)} per ${x.reps}` : `${x.reps} ripetizioni`).join(', '),
  afterDone(s, done, restSec, next) {
    let t = 'Serie registrata.';
    if (!next) return t + ' Hai completato tutte le serie, grande lavoro! Quando vuoi tocca Termina allenamento per salvare la seduta.';
    if (restSec > 0) t += ` Recupero ${VoiceScript.restPhrase(restSec)}.`;
    if (next.ei !== done.ei) t += ' Esercizio completato. Il prossimo è ' + VoiceScript.setLine(s, next);
    else { const l = VoiceScript.setLine(s, next, false); t += ' Poi ' + l[0].toLowerCase() + l.slice(1); }
    return t;
  },
  HELP: 'Puoi dire: fatto, quando finisci una serie, anche con i numeri, per esempio fatto 8 con 100. ' +
    'Oppure detta un esercizio intero: panca piana, 100 chili, 6 ripetizioni, poi 4, poi 3 con 110. ' +
    'Poi ci sono: ripeti, salta recupero, quanto manca, prossimo esercizio, aggiungi serie, annulla, e stop per uscire.'
};


// =============================================================================== CONTROLLER (solo nel browser)
// Il coach parla con la sintesi vocale del browser e ascolta con il riconoscimento vocale (Safari / Chrome).
// Usa le funzioni di app.js: data, update, render, startRest, skipRest, timer, actions, ui, icon, esc.
const Voice = (() => {
  if (typeof window === 'undefined') return null;
  const KEY_TRAINER = 'kore-voice-trainer', KEY_VOICE = 'kore-voice-name-';
  const st = { phase: 'OFF', heard: '', said: '', problem: null, voiceName: null };
  let trainer = 'LORA';
  try { trainer = localStorage.getItem(KEY_TRAINER) || 'LORA'; } catch (e) { /* ignore */ }
  if (!TRAINERS[trainer]) trainer = 'LORA';
  let focus = null, undo = null, rec = null, hardErrors = 0, utter = 0, safety = null, retryT = null;
  const Rec = window.SpeechRecognition || window.webkitSpeechRecognition;
  const synth = window.speechSynthesis;
  const active = () => st.phase !== 'OFF';

  const FEMALE = ['alice', 'federica', 'paola', 'elsa', 'emma', 'isabella', 'bianca', 'carla', 'giulia', 'silvia', 'female', 'donna'];
  const MALE = ['luca', 'cosimo', 'diego', 'giorgio', 'pietro', 'roberto', 'marco', 'male', 'uomo'];
  const gender = v => { const n = v.name.toLowerCase(); if (FEMALE.some(w => n.includes(w)) && !n.includes('male ')) return true; if (MALE.some(w => n.includes(w))) return false; return null; };
  const itVoices = () => (synth ? synth.getVoices() : []).filter(v => (v.lang || '').toLowerCase().startsWith('it'));
  function pickVoice() {
    const t = TRAINERS[trainer], list = itVoices();
    let saved = null; try { saved = localStorage.getItem(KEY_VOICE + trainer); } catch (e) { /* ignore */ }
    const v = list.find(x => x.name === saved) || list.find(x => gender(x) === t.female) || list[0] || null;
    st.voiceName = v ? v.name : null;
    return { v, pitch: v && (saved || gender(v) != null) ? 1 : (t.female ? 1.15 : 0.85) };
  }
  if (synth && synth.addEventListener) synth.addEventListener('voiceschanged', () => pickVoice());

  // ---------------------------------------------------------------- parlare / ascoltare
  function say(text, listenAfter = true, stopAfter = false) {
    if (!active()) return;
    clearTimeout(retryT); clearTimeout(safety);
    try { rec && rec.abort(); } catch (e) { /* ignore */ }
    st.phase = 'SPEAKING'; st.said = text; renderBar();
    const id = ++utter;
    const next = () => {
      if (id !== utter) return;
      utter++; clearTimeout(safety);
      if (stopAfter) { stop(); return; }
      if (listenAfter && st.phase !== 'PAUSED' && active()) retryT = setTimeout(listen, 250);
    };
    if (!synth) { safety = setTimeout(next, 800); return; }
    synth.cancel();
    const u = new SpeechSynthesisUtterance(text);
    const { v, pitch } = pickVoice();
    u.lang = 'it-IT'; if (v) u.voice = v; u.pitch = pitch; u.rate = 1;
    u.onend = next; u.onerror = next;
    synth.speak(u);
    // Safari a volte non chiama onend: si va avanti comunque
    safety = setTimeout(next, 2500 + text.length * 85);
  }

  function listen() {
    if (!active() || st.phase === 'PAUSED') return;
    if (!Rec) { st.phase = 'PAUSED'; st.problem = 'Questo browser non ha il riconoscimento vocale. Su iPhone usa Safari aggiornato.'; renderBar(); return; }
    if (!rec) {
      rec = new Rec();
      rec.lang = 'it-IT'; rec.continuous = false; rec.interimResults = false; rec.maxAlternatives = 4;
      rec.onresult = ev => {
        const r = ev.results[ev.results.length - 1];
        const alts = []; for (let i = 0; i < r.length; i++) if (r[i].transcript.trim()) alts.push(r[i].transcript.trim());
        if (!alts.length) return;
        hardErrors = 0; st.heard = alts[0]; st.problem = null; st.phase = 'THINKING';
        const reply = handle(alts);
        if (active() && reply) say(reply);
      };
      rec.onerror = ev => {
        if (st.phase !== 'LISTENING') return;
        if (ev.error === 'no-speech' || ev.error === 'aborted') return; // onend riparte
        if (ev.error === 'not-allowed' || ev.error === 'service-not-allowed') {
          st.phase = 'PAUSED';
          st.problem = "Il microfono è bloccato. Consenti il microfono a Safari (Impostazioni › Safari › Microfono). Se hai aperto KORE dall'icona sulla Home e non funziona, prova ad aprirlo in Safari.";
          renderBar(); return;
        }
        hardErrors++;
        if (hardErrors >= 3) { st.phase = 'PAUSED'; st.problem = `Non riesco ad ascoltare (${ev.error}). Tocca Riprendi per riprovare.`; renderBar(); }
      };
      rec.onend = () => { if (st.phase === 'LISTENING') retryT = setTimeout(listen, 200 + 600 * hardErrors); };
    }
    st.phase = 'LISTENING'; renderBar();
    try { rec.start(); } catch (e) { retryT = setTimeout(listen, 600); }
  }

  function start() {
    if (!data.active) return;
    st.phase = 'STARTING'; st.problem = Rec ? null : 'Questo browser non ha il riconoscimento vocale: il coach parla ma non ti sente. Su iPhone usa Safari aggiornato.';
    st.heard = ''; st.said = ''; focus = null; undo = null; hardErrors = 0;
    unlockAudio(); requestWakeLock();
    say(`${TRAINERS[trainer].intro} ${status()} Quando finisci una serie di' fatto. Per sentire i comandi di' aiuto.`);
  }
  function stop() {
    clearTimeout(retryT); clearTimeout(safety); utter++;
    try { rec && rec.abort(); } catch (e) { /* ignore */ }
    try { synth && synth.cancel(); } catch (e) { /* ignore */ }
    st.phase = 'OFF'; renderBar(); if (route().name === 'workout') render();
  }
  function pause() { if (!active()) return; clearTimeout(retryT); clearTimeout(safety); utter++; try { rec && rec.abort(); synth && synth.cancel(); } catch (e) { /* ignore */ } st.phase = 'PAUSED'; renderBar(); }
  function resume() { if (!active()) return; hardErrors = 0; st.problem = null; st.phase = 'STARTING'; say(status()); }

  // ---------------------------------------------------------------- logica (come AppViewModel su Android)
  const restLeft = () => timer ? Math.max(0, Math.round((timer.endAt - Date.now()) / 1000)) : null;
  function status() {
    const s = data.active; if (!s) return "Non c'è un allenamento in corso.";
    const c = VoiceScript.current(s, focus);
    if (!c) return 'Hai completato tutte le serie. Quando vuoi tocca Termina allenamento per salvare.';
    const r = restLeft();
    return (r != null ? `Sei in recupero, mancano ${VoiceScript.restPhrase(r)}. Poi: ` : '') + VoiceScript.setLine(s, c);
  }
  function markDone(ei, si) {
    const s = data.active, e = s.exercises[ei], x = e.sets[si];
    update(() => { x.done = true; });
    const isLast = e.sets.slice(si + 1).every(y => y.done);
    if (!isLast || ei < s.exercises.length - 1) startRest(x.type === 'WARMUP' ? 60 : e.restSec, Ex.get(e.exerciseId).name);
  }
  const afterDoneText = (ei, si) => VoiceScript.afterDone(data.active, { ei, si }, timer ? timer.total : null, VoiceScript.current(data.active, focus));
  const snapshot = () => { undo = JSON.parse(JSON.stringify(data.active)); };

  function handle(alts) {
    const s = data.active;
    if (!s) { say("Non c'è un allenamento in corso.", false, true); return ''; }
    const prefer = s.exercises.map(e => e.exerciseId);
    const cmd = alts.map(a => VoiceParser.parse(a, prefer)).find(c => c.type !== 'Unknown') || { type: 'Unknown', text: alts[0] };
    let out;
    switch (cmd.type) {
      case 'Done': out = doDone(s, cmd); break;
      case 'Log': out = doLog(s, cmd); break;
      case 'Repeat': out = status(); break;
      case 'SkipRest': skipRest(); out = status(); break;
      case 'RestLeft': { const r = restLeft(); out = r != null ? `Mancano ${VoiceScript.restPhrase(r)} di recupero.` : 'Non sei in recupero. ' + status(); break; }
      case 'NextExercise': {
        const cur = VoiceScript.current(s, focus)?.ei ?? -1, n = s.exercises.length;
        let next = null;
        for (let k = 1; k <= n; k++) { const i = (cur + k) % n; if (i !== cur && s.exercises[i].sets.some(x => !x.done)) { next = i; break; } }
        if (next == null) out = 'Non ci sono altri esercizi da fare. ' + status();
        else { focus = next; skipRest(); out = 'Passiamo a ' + status(); }
        break;
      }
      case 'AddSet': {
        const ei = VoiceScript.current(s, focus)?.ei ?? s.exercises.length - 1;
        if (ei < 0) { out = 'Non ci sono esercizi.'; break; }
        snapshot();
        const e = s.exercises[ei], last = [...e.sets].reverse().find(x => x.type !== 'WARMUP') || e.sets[e.sets.length - 1];
        update(() => { e.sets.push({ type: 'WORK', weight: last ? last.weight : 0, reps: last ? last.reps : e.repMax, rir: e.rir, done: false }); });
        out = `Aggiunta una serie a ${VoiceScript.exName(e)}: ora sono ${e.sets.filter(x => x.type === 'WORK').length}.`;
        break;
      }
      case 'Undo':
        if (!undo) { out = "Non c'è niente da annullare."; break; }
        { const prev = undo; undo = null; skipRest(); update(d => { if (d.active && d.active.id === prev.id) d.active = prev; }); }
        out = "Ho annullato l'ultima modifica. " + status();
        break;
      case 'Help': out = VoiceScript.HELP; break;
      case 'Finish': out = 'Per salvare la seduta tocca Termina allenamento, così puoi anche dire come ti sei sentito.'; break;
      case 'Stop': say('Modalità vocale disattivata. Buon allenamento!', false, true); out = ''; break;
      default: out = `Non ho capito: ${cmd.text}. Di' aiuto per sentire i comandi.`;
    }
    render();
    return out;
  }

  function doDone(s, cmd) {
    const c = VoiceScript.current(s, focus);
    if (!c) return 'Hai già completato tutte le serie. Tocca Termina allenamento per salvare.';
    snapshot();
    const e = s.exercises[c.ei], x = e.sets[c.si], oldW = x.weight;
    if (cmd.weight != null || cmd.reps != null) update(() => {
      e.sets.forEach((y, i) => {
        if (i === c.si) { if (cmd.weight != null) y.weight = cmd.weight; if (cmd.reps != null) y.reps = cmd.reps; }
        else if (cmd.weight != null && i > c.si && !y.done && y.type === x.type && y.weight === oldW) y.weight = cmd.weight;
      });
    });
    markDone(c.ei, c.si);
    return afterDoneText(c.ei, c.si);
  }

  function doLog(s, cmd) {
    snapshot();
    let ei = cmd.exerciseId ? s.exercises.findIndex(e => e.exerciseId === cmd.exerciseId) : -1;
    if (cmd.exerciseId && ei < 0) {
      const ex = Ex.get(cmd.exerciseId), reps = cmd.sets.length ? cmd.sets.map(x => x.reps) : [10];
      update(() => {
        s.exercises.push({ slotKey: 'voce:' + ex.id, exerciseId: ex.id, repMin: Math.min(...reps), repMax: Math.max(...reps), rir: 2,
          restSec: ex.category === 'BASE' ? 150 : 90, tempo: '2-0-1-0', technique: 'NESSUNA', note: '',
          sets: cmd.sets.length ? [] : [0, 1, 2].map(() => ({ type: 'WORK', weight: 0, reps: 10, rir: 2, done: false })) });
      });
      ei = s.exercises.length - 1;
    }
    if (ei < 0) { const c = VoiceScript.current(s, focus); if (!c) return "Dimmi anche l'esercizio, per esempio: panca piana, 100 chili, 6 ripetizioni."; ei = c.ei; }
    focus = ei;
    const e = s.exercises[ei], name = VoiceScript.exName(e);
    if (!cmd.sets.length && cmd.weight == null) {
      undo = null;
      if (e.sets.every(x => x.done)) { focus = null; return `Hai già completato ${name}. ` + status(); }
      return 'Ok, ' + status();
    }
    if (!cmd.sets.length) {
      update(() => e.sets.forEach(x => { if (!x.done && x.type !== 'WARMUP') x.weight = cmd.weight; }));
      return `Ok, ${VoiceScript.kg(cmd.weight)} chili sulle prossime serie di ${name}. ` + status();
    }
    const applied = [];
    update(() => {
      // "fatto panca: 6, 4, 3, 2" descrive l'esercizio dall'inizio; altrimenti si riempiono le serie ancora da fare
      const fromStart = cmd.done && cmd.sets.length > 1;
      const targets = e.sets.map((x, i) => i).filter(i => (fromStart || !e.sets[i].done) && e.sets[i].type !== 'WARMUP');
      let lastW = targets.length ? e.sets[targets[0]].weight : (e.sets.length ? e.sets[e.sets.length - 1].weight : 0);
      cmd.sets.forEach((sp, k) => {
        const base = k < targets.length ? e.sets[targets[k]] : { type: 'WORK', weight: lastW, reps: sp.reps, rir: e.rir, done: false };
        const w = sp.weight ?? (base.weight > 0 ? base.weight : lastW);
        lastW = w;
        const y = { ...base, weight: w, reps: sp.reps, rir: sp.rir ?? base.rir, done: cmd.done };
        applied.push(y);
        if (k < targets.length) e.sets[targets[k]] = y; else e.sets.push(y);
      });
      if (cmd.done) e.sets.forEach(x => { if (x.type === 'WARMUP') x.done = true; });
    });
    const summary = VoiceScript.setsSummary(applied);
    if (cmd.done) { if (e.sets.every(x => x.done)) focus = null; return `Registrato ${name}: ${summary}. ` + status(); }
    return `Ho impostato ${name}: ${summary}. ` + status() + " Di' fatto alla fine di ogni serie.";
  }

  // ---------------------------------------------------------------- interfaccia
  function avatar(key, size, ring = false) {
    const t = TRAINERS[key];
    return `<span class="trainer-av${t.female ? ' f' : ''}${ring ? ' ring' : ''}" style="width:${size}px;height:${size}px;font-size:${Math.round(size * 0.42)}px"><b>${t.name[0]}</b><img src="brand/trainers/${key.toLowerCase()}.jpg" alt="${t.name}" onerror="this.remove()"></span>`;
  }
  function renderBar() {
    let bar = document.getElementById('voicebar');
    if (!bar) { bar = document.createElement('div'); bar.id = 'voicebar'; document.body.appendChild(bar); }
    if (active() && (route().name !== 'workout' || !data.active)) { stop(); return; }
    if (!active()) { bar.innerHTML = ''; bar.style.display = 'none'; return; }
    const rb = document.getElementById('restbar');
    const below = rb && rb.style.display !== 'none' ? rb.offsetHeight : 0;
    bar.style.display = ''; bar.style.bottom = below + 'px'; bar.classList.toggle('above', below > 0);
    const labels = { STARTING: ['Mi preparo…', 'muted'], SPEAKING: ['Sta parlando', 'accent'], LISTENING: ['Ti ascolto…', 'good'], THINKING: ['Ho capito…', 'accent'], PAUSED: ['In pausa', 'warn'] };
    const [lbl, cls] = labels[st.phase] || ['', 'muted'];
    const t = TRAINERS[trainer];
    bar.innerHTML = `<div class="row">${avatar(trainer, 48, st.phase === 'SPEAKING' || st.phase === 'LISTENING')}
      <div class="grow ml8"><b>${t.name}</b><div class="t12 sb vb-${cls}">${st.phase === 'LISTENING' ? icon('mic') + ' ' : ''}${lbl}</div></div>
      <button class="icon-btn" data-a="voiceNext" aria-label="Cambia voce">${icon('voice')}</button>
      ${st.phase === 'PAUSED' ? `<button class="icon-btn accent" data-a="voiceResume" aria-label="Riprendi">${icon('play')}</button>` : `<button class="icon-btn accent" data-a="voicePause" aria-label="Pausa">${icon('pause')}</button>`}
      <button class="icon-btn" data-a="voiceStop" aria-label="Esci dalla modalità vocale">${icon('close')}</button></div>
      ${st.said ? `<p class="t13 mt6 vb-said">${esc(st.said)}</p>` : ''}
      ${st.heard ? `<p class="t12 accent2 mt4">Hai detto: “${esc(st.heard)}”</p>` : ''}
      ${st.problem ? `<p class="t12 mt4" style="color:var(--bad)">${esc(st.problem)}</p>` : ''}`;
  }
  function dialog(dlg, btn) {
    return dlg('Modalità vocale', `<p class="muted t13">Allenati a mani libere: il coach ti dice esercizio, carico e ripetizioni, aspetta il tuo "fatto" e ti annuncia la serie dopo. Puoi anche dettare: "panca piana, 100 chili, 6 ripetizioni, poi 4, poi 2 con 110".</p>
      <p class="sb mt12">Scegli il tuo coach</p><div class="trainer-pick mt8">${Object.keys(TRAINERS).map(k => `<button class="${k === trainer ? 'on' : ''}" data-a="voicePick" data-v="${k}">${avatar(k, 64)}<b>${TRAINERS[k].name}</b><small>${TRAINERS[k].tagline}</small></button>`).join('')}</div>
      <p class="muted t12 mt10">Usa la voce e il riconoscimento vocale del telefono, in italiano.${Rec ? '' : ' <b>Attenzione:</b> questo browser non ha il riconoscimento vocale, il coach potrà solo parlare.'}</p>`,
    btn('Annulla', 'data-a="closeModal"', 'var(--text)') + btn('<b>Avvia</b>', 'data-a="voiceStart"'));
  }

  // pulsanti
  Object.assign(ICONS, {
    mic: '<rect x="9" y="2" width="6" height="12" rx="3"/><path d="M5 10v1a7 7 0 0 0 14 0v-1M12 18v4M8 22h8"/>',
    micoff: '<path d="M2 2l20 20M9 9v2a3 3 0 0 0 5.1 2.1M15 9.3V5a3 3 0 0 0-5.9-.8M17 16.9A7 7 0 0 1 5 11v-1M19 10v1c0 .8-.1 1.5-.4 2.2M12 18v4M8 22h8"/>',
    pause: '<rect x="6" y="4" width="4" height="16" rx="1"/><rect x="14" y="4" width="4" height="16" rx="1"/>',
    voice: '<path d="M3 11v2M7 7v10M11 4v16M15 8v8M19 10v4"/>'
  });
  Object.assign(actions, {
    voiceAsk: () => { if (active()) stop(); else openModal({ type: 'voice' }); },
    voicePick: el => { trainer = el.dataset.v; try { localStorage.setItem(KEY_TRAINER, trainer); } catch (e) { /* ignore */ } renderOverlay(); },
    voiceStart: () => { closeModal(); start(); render(); },
    voiceStop: () => stop(),
    voicePause: () => pause(),
    voiceResume: () => resume(),
    voiceNext: () => {
      const list = itVoices(); if (!list.length) { toast('Nessuna voce italiana installata'); return; }
      const i = list.findIndex(v => v.name === st.voiceName), v = list[(i + 1) % list.length];
      try { localStorage.setItem(KEY_VOICE + trainer, v.name); } catch (e) { /* ignore */ }
      if (active()) say('Ti piace questa voce? ' + status()); else toast('Voce: ' + v.name);
    }
  });
  const origToggle = actions.toggleDone;
  actions.toggleDone = el => {
    const ei = +el.dataset.e, si = +el.dataset.s, was = data.active.exercises[ei].sets[si].done;
    origToggle(el);
    if (active() && !was) say(afterDoneText(ei, si));
  };

  return {
    get active() { return active(); },
    renderBar, dialog,
    onRestOver: () => { if (active()) say('Recupero finito! ' + status()); }
  };
})();
