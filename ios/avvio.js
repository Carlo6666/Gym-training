// KORE Training · Home e primo avvio a passi (design v5): titolo grande a sinistra, lince a destra, una domanda per schermata.
// Si appoggia a app.js, logic.js, figures.js e schede.js.
'use strict';

Object.assign(ICONS, { star: '<path d="M12 2l2.9 6.6 7.1.6-5.4 4.7 1.6 7L12 17.3 5.8 21l1.6-7L2 9.2l7.1-.6z" fill="currentColor" stroke="none"/>' });

const LYNX = 'brand/lince-full.png';
const LYNX_HALF = 'brand/lince-meta.png';
const WEEKDAYS = ['L', 'M', 'M', 'G', 'V', 'S', 'D'];
const WEEKDAY_NAMES = ['lunedì', 'martedì', 'mercoledì', 'giovedì', 'venerdì', 'sabato', 'domenica'];

const GOALS = {
  MASSA: ['Più massa muscolare', 'Più volume, più crescita'],
  FORZA: ['Più forza', 'Carichi alti, poche ripetizioni'],
  DIMAGRIRE: ['Meno grasso', 'Mantieni i muscoli mentre dimagrisci'],
  FORMA: ['Stare in forma', 'Costanza senza stress']
};
const LEVEL_TEXT = {
  PRINCIPIANTE: ['Sto iniziando', 'Meno di un anno di palestra'],
  INTERMEDIO: ['Mi alleno da un po\'', 'Da 1 a 3 anni, conosco i fondamentali'],
  AVANZATO: ['Sono esperto', 'Più di 3 anni, carichi importanti']
};
const FOCUS = { PETTO: 'Petto', DORSO: 'Dorso', SPALLE: 'Spalle', BRACCIA: 'Braccia', GAMBE: 'Gambe', GLUTEI: 'Glutei', ADDOME: 'Addome', POLPACCI: 'Polpacci' };
const GEAR = { BILANCIERE: 'Bilanciere', MANUBRI: 'Manubri', CAVI: 'Cavi', PANCA: 'Panca', SBARRA: 'Sbarra', MACCHINE: 'Macchine' };

// piccoli attrezzi disegnati in codice
const GEAR_SVG = {
  BILANCIERE: '<svg width="34" height="22" viewBox="0 0 34 22" aria-hidden="true"><rect x="2" y="10" width="30" height="2.4" rx="1" fill="#8F8797"/><rect x="5" y="3" width="4" height="16" rx="1.5" fill="#F2B544"/><rect x="25" y="3" width="4" height="16" rx="1.5" fill="#F2B544"/></svg>',
  MANUBRI: '<svg width="34" height="22" viewBox="0 0 34 22" aria-hidden="true"><rect x="9" y="9.6" width="16" height="3" rx="1" fill="#8F8797"/><rect x="5" y="5" width="6" height="12" rx="2" fill="#F2B544"/><rect x="23" y="5" width="6" height="12" rx="2" fill="#F2B544"/></svg>',
  CAVI: '<svg width="34" height="24" viewBox="0 0 34 24" aria-hidden="true"><path d="M6 2v20M6 4h18" stroke="#8F8797" stroke-width="2.4"/><path d="M24 4v12" stroke="#B9AEBD" stroke-dasharray="2 2"/><rect x="19" y="16" width="10" height="4" rx="2" fill="#F2B544"/></svg>',
  PANCA: '<svg width="34" height="22" viewBox="0 0 34 22" aria-hidden="true"><rect x="3" y="8" width="28" height="5" rx="2.5" fill="#F2B544"/><path d="M8 13v7M26 13v7" stroke="#8F8797" stroke-width="2.6"/></svg>',
  SBARRA: '<svg width="34" height="24" viewBox="0 0 34 24" aria-hidden="true"><path d="M5 22V3h24v19" stroke="#8F8797" stroke-width="2.4" fill="none"/><path d="M5 5h24" stroke="#F2B544" stroke-width="3"/></svg>',
  MACCHINE: '<svg width="34" height="24" viewBox="0 0 34 24" aria-hidden="true"><rect x="4" y="2" width="8" height="20" rx="2" fill="#8F8797"/><rect x="6" y="5" width="4" height="3" fill="#F2B544"/><rect x="6" y="10" width="4" height="3" fill="#F2B544"/><path d="M12 14h16v8" stroke="#F2B544" stroke-width="3" fill="none"/></svg>',
  GYM: '<svg width="40" height="30" viewBox="0 0 40 30" aria-hidden="true"><path d="M3 28V10l17-8 17 8v18" stroke="#8F8797" stroke-width="2.4" fill="none"/><rect x="10" y="17" width="20" height="2.6" fill="#8F8797"/><rect x="11" y="12" width="4" height="12" rx="1.5" fill="#F2B544"/><rect x="25" y="12" width="4" height="12" rx="1.5" fill="#F2B544"/></svg>'
};
const PROP = {
  watch: '<svg class="ob-prop" style="right:150px;top:60px" width="44" height="50" viewBox="0 0 44 50" aria-hidden="true"><rect x="18" y="1" width="8" height="5" rx="1.5" fill="#8F8797"/><circle cx="22" cy="28" r="19" fill="#28212E" stroke="#F2B544" stroke-width="3"/><circle cx="22" cy="28" r="14" fill="#F6F1EA"/><path d="M22 28V18M22 28l7 4" stroke="#1B1209" stroke-width="2.4" stroke-linecap="round"/></svg>',
  bag: '<svg class="ob-prop" style="right:8px;top:150px" width="62" height="44" viewBox="0 0 62 44" aria-hidden="true"><path d="M20 12a11 9 0 0 1 22 0" stroke="#8F8797" stroke-width="3.2" fill="none"/><rect x="2" y="12" width="58" height="30" rx="12" fill="#3A3342"/><rect x="2" y="22" width="58" height="5" fill="#FF7A30"/><text x="31" y="38" text-anchor="middle" font-family="Inter,sans-serif" font-weight="800" font-size="8" fill="#F2B544">KORE</text></svg>',
  clip: '<svg class="ob-prop" style="right:96px;bottom:4px" width="40" height="52" viewBox="0 0 40 52" aria-hidden="true"><rect x="2" y="6" width="36" height="44" rx="5" fill="#F6F1EA"/><rect x="12" y="2" width="16" height="8" rx="3" fill="#8F8797"/><path d="M9 20l3 3 5-6M9 31l3 3 5-6M9 42l3 3 5-6" stroke="#FF7A30" stroke-width="2.4" fill="none" stroke-linecap="round"/><path d="M21 21h11M21 32h11M21 43h8" stroke="#B9AEBD" stroke-width="2.4" stroke-linecap="round"/></svg>',
  book: '<svg class="ob-prop" style="right:100px;bottom:4px" width="38" height="48" viewBox="0 0 38 48" aria-hidden="true"><rect x="3" y="3" width="32" height="42" rx="4" fill="#3A3342" stroke="#F2B544" stroke-width="2"/><path d="M10 14h18M10 21h18M10 28h12" stroke="#B9AEBD" stroke-width="2.2" stroke-linecap="round"/></svg>'
};
// sagome per le zone (davanti / dietro): i gruppi scelti si colorano
const bodySvg = (back, sel) => {
  const on = k => sel.includes(k) ? '#FF7A30' : '#4A4052';
  const zones = back
    ? `<path data-a="obFocus" data-v="DORSO" d="M27 32h20l2 22H25z" fill="${on('DORSO')}"/><path data-a="obFocus" data-v="GLUTEI" d="M26 70h22l1 12H25z" fill="${on('GLUTEI')}"/><path data-a="obFocus" data-v="POLPACCI" d="M25 112h9l-1 18h-7zM40 112h9l-1 18h-7z" fill="${on('POLPACCI')}"/><path data-a="obFocus" data-v="SPALLE" d="M18 30h8v8h-9zM48 30h8l1 8h-9z" fill="${on('SPALLE')}"/>`
    : `<path data-a="obFocus" data-v="PETTO" d="M26 32h22l1 12H25z" fill="${on('PETTO')}"/><path data-a="obFocus" data-v="ADDOME" d="M28 46h18l-1 20H29z" fill="${on('ADDOME')}"/><path data-a="obFocus" data-v="GAMBE" d="M25 84h10l-1 26h-8zM39 84h10l-1 26h-8z" fill="${on('GAMBE')}"/><path data-a="obFocus" data-v="BRACCIA" d="M12 44l5 2-5 20-5-2zM62 44l-5 2 5 20 5-2z" fill="${on('BRACCIA')}"/><path data-a="obFocus" data-v="SPALLE" d="M18 30h8v8h-9zM48 30h8l1 8h-9z" fill="${on('SPALLE')}"/>`;
  return `<svg width="74" height="150" viewBox="0 0 74 150" aria-hidden="true"><g fill="#2E2836" stroke="#5A4E62" stroke-width="1"><circle cx="37" cy="14" r="10"/><path d="M22 28h30l6 6 8 34-6 2-9-28-1 30 3 40-4 34h-8l-2-34-1-22-1 22-2 34h-8l-4-34 3-40-1-30-9 28-6-2 8-34z"/></g>${zones}</svg>`;
};

// ------------------------------------------------------------------ stato del primo avvio
const OB_STEPS = 8; // passi con la barra (1..8)
function obState() {
  if (!ui.ob) {
    const p = data.profile;
    ui.ob = {
      goal: p.goal || 'MASSA', days: Array.isArray(p.trainingDays) && p.trainingDays.length ? [...p.trainingDays] : [0, 1, 3, 4],
      level: p.level || 'INTERMEDIO', focus: [...(p.focus || [])], gear: Array.isArray(p.equipment) ? [...p.equipment] : Object.keys(GEAR),
      name: p.name || '', sex: p.sex || 'M', age: '', heightCm: '', weightKg: ''
    };
  }
  return ui.ob;
}
const obSplit = n => n >= 5 ? 'PPL' : 'SPLIT_A';
const splitDays = split => Program.templates(split).map(t => t.name).join(' · ');

const obTop = (step, backTo) => `<div class="ob-top"><button class="icon-btn" data-a="go" data-v="onboarding/${backTo}" aria-label="Indietro">${icon('back')}</button>
  <div class="ob-steps" role="progressbar" aria-valuemin="1" aria-valuemax="${OB_STEPS}" aria-valuenow="${step}">${Array.from({ length: OB_STEPS }, (_, i) => `<b class="${i < step ? 'on' : ''}"></b>`).join('')}</div></div>`;
const obHead = (title, sub, extra = '') => `<div class="ob-head"><div class="ob-tx"><h1 class="ob-h1">${title}</h1><p class="ob-sub">${sub}</p></div><img class="ob-lynx" src="${LYNX}" alt="">${extra}</div>`;
const obCta = (label, attrs, disabled) => `<div class="ob-foot"><button class="ob-cta" ${attrs}${disabled ? ' disabled' : ''}>${label}</button></div>`;
const obOpt = (on, title, sub, attrs) => `<button class="ob-opt${on ? ' on' : ''}" ${attrs} aria-pressed="${on}"><img class="ob-mini" src="${LYNX}" alt=""><span><b>${title}</b><small>${sub}</small></span></button>`;

const OB = [];
// 0 · benvenuto
OB[0] = () => `<div class="ob ob-welcome"><div class="ob-glow"></div>
  <picture class="ob-wave"><source srcset="brand/lince-saluto-ferma.png" media="(prefers-reduced-motion: reduce)"><img src="brand/lince-saluto.gif" alt="La lince di KORE saluta con la zampa"></picture>
  <div class="ob-center"><span class="logo xl">KORE</span><h1 class="ob-h1 mt14">Sono la tua lince<br>in palestra.</h1><p class="ob-sub">Qualche domanda veloce e preparo la tua prima scheda. Ci vuole un minuto.</p></div>
  <div class="ob-foot"><button class="ob-cta" data-a="go" data-v="onboarding/1">Iniziamo</button><button class="ob-link" data-a="importBackup">Ho già un backup di KORE</button></div></div>`;
// 1 · obiettivo
OB[1] = () => {
  const s = obState();
  return `<div class="ob">${obTop(1, 0)}${obHead('Per cosa ti <em>alleni?</em>', 'Scegli quello che conta di più per te adesso.')}
  <div class="ob-opts">${Object.entries(GOALS).map(([k, [t, d]]) => obOpt(s.goal === k, t, d, `data-a="obSet" data-k="goal" data-v="${k}"`)).join('')}</div>
  ${obCta('Avanti', 'data-a="go" data-v="onboarding/2"')}</div>`;
};
// 2 · il metodo
OB[2] = () => `<div class="ob">${obTop(2, 1)}<div class="ob-center ob-msg"><h1 class="ob-h1 sm">Il muscolo cresce con il volume che <em>riesci a ripetere</em></h1>
  <p class="ob-sub">Per questo la prima settimana parti con carichi che controlli bene. Dalla seconda KORE li alza, quando le tue serie dicono che sei pronto.</p></div>
  <div class="ob-glow low"></div><img class="ob-lynx-big" src="${LYNX}" alt="">${obCta('Avanti', 'data-a="go" data-v="onboarding/3"')}</div>`;
// 3 · giorni
OB[3] = () => {
  const s = obState(); const n = s.days.length;
  return `<div class="ob">${obTop(3, 2)}${obHead('Quali giorni<br>sono <em>tuoi?</em>', 'Li distribuiamo per farti recuperare. Tocca un giorno per aggiungerlo o toglierlo.', PROP.watch)}
  <div class="ob-days">${WEEKDAYS.map((d, i) => `<button class="${s.days.includes(i) ? 'on' : ''}" data-a="obDay" data-v="${i}" aria-pressed="${s.days.includes(i)}" aria-label="${WEEKDAY_NAMES[i]}">${d}</button>`).join('')}</div>
  <p class="ob-count">${n} ${n === 1 ? 'giorno' : 'giorni'} su 7</p>
  <p class="ob-sub center t13">${n < 3 ? 'Scegline almeno 3: il metodo KORE lavora su più sedute a settimana.' : `Programma consigliato: ${esc(splitDays(obSplit(n)))}`}</p>
  ${obCta('Avanti', 'data-a="go" data-v="onboarding/4"', n < 3)}</div>`;
};
// 4 · esperienza
OB[4] = () => {
  const s = obState();
  return `<div class="ob">${obTop(4, 3)}${obHead('Da quanto ti <em>alleni?</em>', 'Decide serie, margine di ripetizioni e tecniche di intensità.')}
  <div class="ob-opts">${Object.entries(LEVEL_TEXT).map(([k, [t, d]]) => obOpt(s.level === k, t, d, `data-a="obSet" data-k="level" data-v="${k}"`)).join('')}</div>
  ${obCta('Avanti', 'data-a="go" data-v="onboarding/5"')}</div>`;
};
// 5 · zone
OB[5] = () => {
  const s = obState();
  const names = s.focus.map(k => FOCUS[k]);
  return `<div class="ob">${obTop(5, 4)}<div class="ob-center ob-msg tight"><h1 class="ob-h1 sm">Vuoi dare più spazio a qualche muscolo?</h1><p class="ob-sub t14">Scegline quanti vuoi, oppure nessuno: la scheda resta completa.</p></div>
  <p class="ob-sub center t12 mt10">Tocca un muscolo sul corpo o sceglilo qui sotto</p>
  <div class="ob-bodies"><div>${bodySvg(false, s.focus)}<span>Davanti</span></div><div>${bodySvg(true, s.focus)}<span>Dietro</span></div></div>
  <p class="ob-count sm">${names.length ? esc(names.join(', ')) + ' in evidenza' : 'Nessuna scelta: alleni tutto in modo equilibrato'}</p>
  <div class="ob-grid">${Object.entries(FOCUS).map(([k, l]) => `<button class="ob-box${s.focus.includes(k) ? ' on' : ''}" data-a="obFocus" data-v="${k}" aria-pressed="${s.focus.includes(k)}">${l}</button>`).join('')}</div>
  ${obCta(names.length ? 'Avanti' : 'Allena tutto in modo uniforme', 'data-a="go" data-v="onboarding/6"')}</div>`;
};
// 6 · attrezzatura
OB[6] = () => {
  const s = obState(); const all = Object.keys(GEAR).every(k => s.gear.includes(k));
  return `<div class="ob">${obTop(6, 5)}${obHead('Con cosa ti <em>alleni?</em>', 'Segna quello che hai a disposizione.', PROP.bag)}
  <div class="ob-opts"><button class="ob-opt row-gym${all ? ' on' : ''}" data-a="obGym" aria-pressed="${all}">${GEAR_SVG.GYM}<span><b>Vado in palestra</b><small>Ho tutto: seleziono già tutto io</small></span></button></div>
  <div class="ob-grid pills">${Object.entries(GEAR).map(([k, l]) => `<button class="ob-pill${s.gear.includes(k) ? ' on' : ''}" data-a="obGear" data-v="${k}" aria-pressed="${s.gear.includes(k)}">${GEAR_SVG[k]}${l}</button>`).join('')}</div>
  ${obCta('Avanti', 'data-a="go" data-v="onboarding/7"')}</div>`;
};
// 7 · dati (facoltativi)
OB[7] = () => {
  const s = obState();
  const f = (k, label, unit, mode = 'numeric') => `<label class="field"><span>${label}</span><div class="field-in"><input inputmode="${mode}" value="${esc(s[k])}" data-in="ob" data-k="${k}"${unit ? '' : ' autocomplete="given-name"'}>${unit ? `<em>${unit}</em>` : ''}</div></label>`;
  return `<div class="ob">${obTop(7, 6)}${obHead('Due dati <em>su di te</em>', 'Servono per calorie e progressi. Puoi saltarli e aggiungerli dopo nel Profilo.')}
  <div class="ob-form">${f('name', 'Come ti chiami?', '', 'text')}
  <div class="seg mt10">${Object.entries(SEX).map(([k, l]) => `<button class="${s.sex === k ? 'on' : ''}" data-a="obSet" data-k="sex" data-v="${k}">${l}</button>`).join('')}</div>
  <div class="grid3 mt10">${f('age', 'Età', '')}${f('heightCm', 'Altezza', 'cm')}${f('weightKg', 'Peso', 'kg', 'decimal')}</div></div>
  <div class="ob-foot"><button class="ob-cta" data-a="go" data-v="onboarding/8">Avanti</button><button class="ob-link" data-a="obSkip">Salta</button></div></div>`;
};
// 8 · ogni settimana
OB[8] = () => `<div class="ob">${obTop(8, 7)}<div class="ob-pad"><h1 class="ob-h1 xl">Ogni settimana<br><em>un passo avanti</em></h1><p class="ob-sub">KORE ti dice quanto caricare, serie dopo serie, e ti avvisa quando batti un record.</p></div>
  <div class="ob-chart"><p>Panca piana · carico migliore <span class="demo-tag">Esempio</span></p>
  <svg viewBox="0 0 300 200" aria-hidden="true"><defs><linearGradient id="obg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FF7A30" stop-opacity=".35"/><stop offset="1" stop-color="#FF7A30" stop-opacity="0"/></linearGradient></defs>
  <path d="M0 170 L40 160 L80 150 L120 140 L160 118 L200 104 L240 84 L290 52 L290 200 L0 200Z" fill="url(#obg)"/><path d="M0 170 L40 160 L80 150 L120 140 L160 118 L200 104 L240 84 L290 52" stroke="#FF7A30" stroke-width="3.5" fill="none" stroke-linecap="round"/><circle cx="290" cy="52" r="6" fill="#F2B544"/></svg></div>
  <div class="ob-record"><small>NUOVO RECORD</small><b>80 kg <span>× 6</span></b><small class="muted">Panca piana · esempio</small></div>
  <img class="ob-lynx-corner" src="${LYNX}" alt="">${obCta('Avanti', 'data-a="go" data-v="onboarding/9"')}</div>`;
// 9 · come iniziare
OB[9] = () => `<div class="ob"><div class="ob-top"><button class="icon-btn" data-a="go" data-v="onboarding/8" aria-label="Indietro">${icon('back')}</button></div>
  <img class="ob-lynx-top" src="${LYNX}" alt=""><div class="ob-pad start"><h1 class="ob-h1">Come vuoi <em>iniziare?</em></h1><p class="ob-sub">Puoi sempre cambiare idea dopo.</p></div>
  <div class="ob-choices"><button class="ob-big on" data-a="obFinish"><span class="ob-reco">${icon('star')} Consigliato</span><b>Preparami la scheda</b><small>Uso le tue risposte e il metodo KORE: 3 fasi, progressioni automatiche.</small><img src="${LYNX}" alt="">${PROP.clip}</button>
  <button class="ob-big" data-a="go" data-v="onboarding/10"><b>Ho già una scheda</b><small>Ripristina un backup di KORE. L'importazione da foto o file arriva presto.</small><img src="${LYNX}" alt="">${PROP.book}</button></div></div>`;
// 10 · importa
OB[10] = () => {
  const li = (ic, t, s, attrs, soon) => `<button class="ob-li"${attrs ? ' ' + attrs : ' disabled'}><span class="ob-li-ic">${ic}</span><span class="grow"><b>${t}${soon ? ' <em class="soon">In arrivo</em>' : ''}</b><small>${s}</small></span>${attrs ? icon('right') : ''}</button>`;
  const sv = d => `<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${d}</svg>`;
  return `<div class="ob"><div class="ob-top"><button class="icon-btn" data-a="go" data-v="onboarding/9" aria-label="Indietro">${icon('back')}</button></div>
  <div class="ob-center ob-msg tight"><h1 class="ob-h1 sm">Importa la tua scheda</h1><p class="ob-sub t14">Ripristina subito un backup di KORE. Presto potrai anche mandarmi una foto o un file della tua scheda.</p></div>
  <div class="ob-list">${li(sv('<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/>'), 'Backup di KORE', 'Il file .json salvato dall\'app iPhone o Android', 'data-a="importBackup"')}
  ${li(sv('<rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="9" cy="9" r="2"/><path d="M21 15l-5-5L5 21"/>'), 'Dalla galleria', 'Uno o più screenshot della scheda', '', 1)}
  ${li(sv('<path d="M4 6h16M4 12h16M4 18h10"/>'), 'Incolla il testo', 'Da un messaggio o da una nota', '', 1)}
  ${li(sv('<path d="M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z"/><circle cx="12" cy="13" r="4"/>'), 'Scatta una foto', 'Al foglio della tua scheda', '', 1)}</div>
  <p class="ob-sub center t13 mt14">Oppure <button class="ob-inline" data-a="obFinish">lascia fare a KORE</button>.</p></div>`;
};

VIEWS.onboarding = arg => {
  const step = Math.max(0, Math.min(OB.length - 1, +arg || 0));
  obState();
  return OB[step]();
};

Object.assign(actions, {
  obSet: el => { obState()[el.dataset.k] = el.dataset.v; render(); },
  obDay: el => { const s = obState(), i = +el.dataset.v; s.days = s.days.includes(i) ? s.days.filter(x => x !== i) : [...s.days, i].sort((a, b) => a - b); render(); },
  obFocus: el => { const s = obState(), k = el.dataset.v; s.focus = s.focus.includes(k) ? s.focus.filter(x => x !== k) : [...s.focus, k]; render(); },
  obGear: el => { const s = obState(), k = el.dataset.v; s.gear = s.gear.includes(k) ? s.gear.filter(x => x !== k) : [...s.gear, k]; render(); },
  obGym: () => { const s = obState(); s.gear = Object.keys(GEAR).every(k => s.gear.includes(k)) ? [] : Object.keys(GEAR); render(); },
  obSkip: () => { const s = obState(); s.age = s.heightCm = s.weightKg = ''; go('onboarding/8'); },
  obFinish: () => {
    const s = obState();
    const int = v => { const n = parseInt(v, 10); return isNaN(n) ? null : n; };
    update(d => {
      const p = d.profile;
      const n = Math.max(3, Math.min(6, s.days.length));
      d.profile = {
        ...p, name: s.name.trim(), sex: s.sex, goal: s.goal, level: s.level, trainingDays: s.days, focus: s.focus, equipment: s.gear,
        daysPerWeek: n, split: obSplit(n),
        age: int(s.age) ?? p.age, heightCm: int(s.heightCm) ?? p.heightCm, weightKg: parseNum(s.weightKg) ?? p.weightKg,
        onboarded: true
      };
      d.program = { ...defaultData().program, startedAt: Date.now() };
    });
    ui.ob = null; ui.homeDay = null;
    go('home', true);
  }
});
// campi di testo del primo avvio (nome, età, altezza, peso)
document.addEventListener('input', e => {
  const t = e.target;
  if (t.dataset && t.dataset.in === 'ob') obState()[t.dataset.k] = t.value;
});

// ------------------------------------------------------------------ Home
VIEWS.home = () => {
  const st = data.program, p = data.profile;
  const nDays = Program.templates(p.split).length;
  const sel = data.active ? data.active.dayIndex : Math.min(nDays - 1, ui.homeDay ?? st.dayIndex);
  const plan = Program.plan(data, sel);
  const today = todayEpochDay(), ws = weekStartDay(today);
  const doneDays = new Set(data.history.map(s => epochDayOf(s.startedAt)).filter(d => d >= ws));
  const thisWeek = data.history.filter(s => epochDayOf(s.startedAt) >= ws).length;
  const last = [...data.history].sort((a, b) => b.startedAt - a.startedAt)[0];
  const rec = Stats.records(data.history)[0];
  const standalone = window.navigator.standalone === true || matchMedia('(display-mode: standalone)').matches;
  const planned = Array.isArray(p.trainingDays) ? p.trainingDays : [];
  const dateStr = dateOfEpochDay(today).toLocaleDateString('it-IT', { weekday: 'long', day: 'numeric', month: 'long' });
  const name = p.name.trim();

  let h = `<div class="hm-head"><p class="hm-date">${esc(dateStr.charAt(0).toUpperCase() + dateStr.slice(1))}</p>
    <h1 class="hm-title">${name ? `Ciao,<br><em>${esc(name)}</em>` : 'Pronto ad<br><em>allenarti?</em>'}</h1>
    <p class="hm-phase">${esc(PHASES[st.phase].name)} · Settimana ${st.week} di ${Program.WEEKS_PER_MESO}${plan.deload ? ' · scarico' : ''}</p>
    <img class="hm-lynx" src="${LYNX_HALF}" alt="La lince di KORE"></div><div class="pad">`;
  h += `<div class="hm-week">${WEEKDAYS.map((d, i) => {
    const ed = ws + i, done = doneDays.has(ed), isToday = ed === today;
    return `<div><span>${d}</span><i class="${done ? 'done' : ''}${isToday ? ' today' : ''}${planned.includes(i) ? ' plan' : ''}">${done ? icon('check') : dateOfEpochDay(ed).getDate()}</i></div>`;
  }).join('')}</div>`;

  if (!standalone && !ui.installHidden) {
    h += `<div class="install mt14">${icon('share')}<div><b>Installa KORE sull'iPhone</b><span>In Safari tocca <b>Condividi</b> e poi <b>Aggiungi alla schermata Home</b>. Così l'app funziona anche offline e i dati restano al sicuro sul telefono.</span></div><button class="icon-btn" data-a="hideInstall" aria-label="Chiudi">${icon('close')}</button></div>`;
  }
  const awayDays = last && !data.active ? Math.floor((Date.now() - (last.endedAt || last.startedAt)) / 86400000) : 0;
  if (awayDays >= 7) {
    h += `<div class="comeback mt14"><img class="lynx-face" src="brand/lince-muso.png" alt="La lince di KORE"><div><b>Bentornato! Sono passati ${awayDays} giorni.</b><span>Ripartiamo da qui: oggi ascolta il corpo e, se serve, scala un po' i carichi suggeriti.</span></div></div>`;
  }

  h += section(data.active ? 'Allenamento in corso' : 'Scegli l\'allenamento');
  h += `<div class="day-pick" role="tablist" aria-label="Scegli il giorno">${Program.templates(p.split).map((t, i) =>
    `<button role="tab" aria-selected="${i === sel}" class="${i === sel ? 'on' : ''}" data-a="homeDay" data-v="${i}"><small>Giorno ${i + 1}${i === st.dayIndex ? ' · prossimo' : ''}</small><b>${esc(t.name)}</b></button>`).join('')}</div>`;
  const label = data.active ? 'In corso' : sel === st.dayIndex ? 'Prossima sessione' : 'Scelta da te';
  h += `<div class="hm-sess"><small>${label}</small><h2>Giorno ${sel + 1} · ${esc(plan.template.name)}</h2>
    <span class="xc">${plan.items.length} esercizi</span><span class="xc">circa ${dayMinutes(plan)} min</span>
    <button class="hm-figs" data-a="openDay" data-v="${sel}" aria-label="Apri la scheda">${plan.items.map(pe => `<span>${KoreFig.has(pe.exercise.id) ? KoreFig.svg(pe.exercise.id, 1, { thumb: true }) : icon('dumbbell')}</span>`).join('')}</button>
    <button class="cta" data-a="startWorkout" data-v="${sel}">${data.active ? 'Riprendi allenamento' : 'Inizia allenamento'}</button>
    <button class="text-btn accent wide" data-a="openDay" data-v="${sel}">${icon('edit')} Vedi e modifica la scheda</button></div>`;
  h += `<div class="hm-tiles"><div><small>Questa settimana</small><b>${thisWeek} di ${p.daysPerWeek}</b><span>allenamenti</span></div>`;
  h += rec ? `<button data-a="go" data-v="progress"><small>Miglior record</small><b class="ell">${esc(rec.exercise.name.split(' ')[0])} ${Calc.fmt(rec.heaviest)} kg</b><span>× ${rec.heaviestReps}</span></button>`
    : last ? `<button data-a="go" data-v="session/${last.id}"><small>Ultima seduta</small><b class="ell">${esc(last.title)}</b><span>${fmtDate(epochDayOf(last.startedAt))}</span></button>`
      : `<button data-a="go" data-v="guide"><small>Il metodo</small><b>3 fasi</b><span>Scopri come funziona</span></button>`;
  h += `</div><div class="sp24"></div></div>`;
  return h;
};

// la Home e il primo avvio nuovi sostituiscono quelli di app.js: ridisegno
render();
