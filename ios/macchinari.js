// KORE Training · "Fotografa il macchinario".
// Scatti una foto all'attrezzo, lo tocchi in una griglia illustrata e vedi gli esercizi che si fanno lì,
// con il manichino animato e il tasto per aggiungerli all'allenamento in corso.
// Nessuna IA e nessun invio in rete: la foto resta solo in memoria come promemoria mentre scegli.
// Si appoggia a app.js (VIEWS, actions, ui, data, update, render, go, icon, ...), schede.js (figThumb, figAnimate) e data.js (MACHINES).
'use strict';

Object.assign(ICONS, {
  camera: '<path d="M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z"/><circle cx="12" cy="13" r="4"/>',
  image: '<rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="8.5" cy="8.5" r="1.5"/><polyline points="21 15 16 10 5 21"/>',
  run: '<circle cx="13" cy="4" r="2"/><path d="M7 21l3-6 3 2v5M10 15l1-5 4 2 3 2M8 10l3-1"/>'
});

const Machines = {
  find: id => MACHINES.find(m => m.id === id) || null,
  own: m => m.exercises.length > 0,
  // esercizi dedicati, altrimenti quelli del catalogo per lo stesso muscolo (prima macchine e cavi)
  exercisesFor(m) {
    const own = m.exercises.map(id => Ex.find(id)).filter(Boolean);
    if (own.length || !m.muscle) return own;
    const same = EXERCISES.filter(e => e.muscle === m.muscle);
    const machines = same.filter(e => e.equipment === 'MACCHINA' || e.equipment === 'CAVI');
    return machines.length ? machines : same;
  },
  muscles: m => new Set([...Machines.exercisesFor(m).map(e => e.muscle), ...(m.muscle ? [m.muscle] : [])])
};

Object.assign(ui, { scanPhoto: null, scanSkip: false, scanQuery: '', scanMuscle: null, scanEx: {} });

/** Aggiunge l'esercizio in fondo all'allenamento; se non ce n'è uno aperto avvia quello di oggi. false = era già presente. */
function addExerciseFromPhoto(id) {
  if (!data.active) startSession(data.program.dayIndex);
  const s = data.active; if (!s) return false;
  if (s.exercises.some(e => e.exerciseId === id)) return false;
  const ex = Ex.get(id);
  update(() => {
    s.exercises.push({ slotKey: 'foto:' + ex.id, exerciseId: ex.id, repMin: 10, repMax: 10, rir: 2,
      restSec: ex.category === 'BASE' ? 150 : 90, tempo: '2-0-1-0', technique: 'NESSUNA', note: '',
      sets: [0, 1, 2].map(() => ({ type: 'WORK', weight: 0, reps: 10, rir: 2, done: false })) });
  });
  return true;
}

function scanTile(m) {
  const fig = Machines.exercisesFor(m).find(e => KoreFig.has(e.id));
  const art = fig ? KoreFig.svg(fig.id, 0.5, { thumb: true }) : icon(m.id === 'cardio' ? 'run' : 'dumbbell');
  return `<button class="mc-tile" data-a="go" data-v="scan/${m.id}"><div class="mc-art">${art}</div><div class="mc-txt"><b>${esc(m.name)}</b><small>${esc(m.looks)}</small></div></button>`;
}

function scanGrid() {
  const q = ui.scanQuery.trim().toLowerCase();
  const list = MACHINES.filter(m => (!ui.scanMuscle || Machines.muscles(m).has(ui.scanMuscle)) &&
    (!q || m.name.toLowerCase().includes(q) || m.looks.toLowerCase().includes(q) || Machines.exercisesFor(m).some(e => e.name.toLowerCase().includes(q))));
  if (!list.length) return '<p class="muted t13 mv10">Nessun macchinario trovato. Prova un\'altra parola o togli il filtro.</p>';
  return `<div class="mc-grid">${list.map(scanTile).join('')}</div>`;
}

const scanPhotoBox = compact => ui.scanPhoto ? `<div class="mc-photo${compact ? ' compact' : ''}"><img src="${ui.scanPhoto}" alt="La tua foto"><button data-a="scanCamera">${icon('camera')}Rifai</button></div>` : '';

VIEWS.scan = arg => {
  const m = arg ? Machines.find(arg) : null;
  const fileIn = '<input type="file" accept="image/*" capture="environment" id="scan-cam" hidden><input type="file" accept="image/*" id="scan-gal" hidden>';
  if (!m) {
    let h = topBar('Fotografa il macchinario') + fileIn + '<div class="pad">';
    if (!ui.scanPhoto && !ui.scanSkip) {
      h += `<div class="mc-start"><div class="mc-ic">${icon('camera')}</div><h2>Trova l'esercizio dal macchinario</h2>
        <p class="muted t13">Fotografa l'attrezzo che hai davanti, poi toccalo nella griglia: ti mostro come si usa e lo aggiungi all'allenamento con un tocco.</p>
        <div class="mt16">${gradBtn('Scatta la foto', 'data-a="scanCamera"')}</div>
        <div class="mt8">${outBtn(`${icon('image')} Scegli dalla galleria`, 'data-a="scanGallery"', 'var(--accent)', 'style="width:100%"')}</div>
        <button class="text-btn wide muted" data-a="scanSkip">Salta la foto e scegli direttamente</button></div>`;
      h += section('Privacy') + '<p class="muted t12">La foto resta sul telefono e serve solo come promemoria mentre scegli. Non viene inviata a nessuno.</p>';
      return h + '</div>';
    }
    h += scanPhotoBox(false) + section('Che macchinario è?');
    h += `<div class="search">${icon('search')}<input type="search" placeholder="Cerca: pressa, cavi, panca…" value="${esc(ui.scanQuery)}" data-in="scanQuery"></div></div>`;
    h += `<div class="chips"><button class="chip ${!ui.scanMuscle ? 'on' : ''}" data-a="scanMuscle" data-v="">Tutti</button>${Object.entries(MUSCLES).map(([k, l]) =>
      `<button class="chip ${ui.scanMuscle === k ? 'on' : ''}" data-a="scanMuscle" data-v="${k}">${esc(l)}</button>`).join('')}</div>`;
    return h + `<div class="pad" id="scan-grid">${scanGrid()}</div><div class="sp24"></div>`;
  }

  const list = Machines.exercisesFor(m);
  let h = topBar(m.name) + fileIn + '<div class="pad">' + scanPhotoBox(true);
  if (m.note || !Machines.own(m)) h += card((!Machines.own(m) && list.length ? '<p class="t13">Questa macchina non ha ancora un esercizio KORE dedicato: ecco quelli del catalogo per lo stesso muscolo.</p>' : '') +
    (m.note ? `<p class="muted t13">${esc(m.note)}</p>` : ''), { cls: 'mt10' });
  if (!list.length) return h + `<button class="text-btn wide accent" data-a="back">Non è questo? Torna alla griglia</button></div>`;
  const ex = list.find(e => e.id === ui.scanEx[m.id]) || list[0];
  if (list.length > 1) h += section(Machines.own(m) ? 'Esercizi con questo macchinario' : 'Esercizi simili nel catalogo') + '</div>' +
    `<div class="chips">${list.map(e => `<button class="chip ${e.id === ex.id ? 'on' : ''}" data-a="scanEx" data-m="${m.id}" data-v="${e.id}">${esc(e.name)}</button>`).join('')}</div><div class="pad">`;
  h += `<h2 class="t-lg xb mt12">${esc(ex.name)}</h2><div class="pills mt6">${pill(CATEGORIES[ex.category].label)}${pill(MUSCLES[ex.muscle], 'var(--blue)')}${pill(EQUIPMENT[ex.equipment].label, 'var(--muted)')}</div>`;
  if (ex.secondary.length) h += `<p class="muted t12 mt6">Sinergici: ${ex.secondary.map(x => MUSCLES[x]).join(', ')}</p>`;
  if (KoreFig.has(ex.id)) {
    const note = KoreFig.note(ex.id);
    h += `<div class="mt12"><div class="fig-anim" data-fig="${ex.id}"><span class="tag">${icon('eye')}Vista laterale</span><span class="ph" id="fig-ph">Pronto</span><div class="fig" id="fig-box">${KoreFig.svg(ex.id, 1)}</div></div>
      <div class="fig-ctl"><button class="${ui.figPaused ? 'on' : ''}" data-a="figPlay">${icon(ui.figPaused ? 'play' : 'pause')}${ui.figPaused ? 'Riproduci' : 'Pausa'}</button><button class="${ui.figSlow ? 'on' : ''}" data-a="figSpeed">${ui.figSlow ? 'Lento 0,5×' : 'Velocità 1×'}</button><span class="muted t12 grow right">Su 1 s · giù 2 s</span></div>
      ${note ? `<p class="muted t12 mt6">${esc(note)}</p>` : ''}</div>`;
  }
  h += section('Come si esegue') + card(ex.cues.map(bullet).join(''));
  h += `<div class="mt16">${gradBtn(data.active ? "Aggiungi all'allenamento" : "Inizia e aggiungi", `data-a="scanAdd" data-v="${ex.id}"`)}</div>`;
  if (!data.active) h += '<p class="muted t12 mt6">Non hai un allenamento aperto: avvio quello di oggi e aggiungo l\'esercizio in fondo.</p>';
  h += `<div class="row mt6"><button class="text-btn accent" data-a="go" data-v="exercise/${ex.id}">Scheda completa</button><span class="grow"></span><button class="text-btn muted" data-a="back">Non è questo macchinario</button></div>`;
  return h + '<div class="sp24"></div></div>';
};

function scanPick(id) {
  const el = document.getElementById(id);
  if (el) { el.value = ''; el.click(); }
}

Object.assign(actions, {
  scanCamera: () => scanPick('scan-cam'),
  scanGallery: () => scanPick('scan-gal'),
  scanSkip: () => { ui.scanSkip = true; render(); },
  scanMuscle: el => { ui.scanMuscle = el.dataset.v || null; render(); },
  scanEx: el => { ui.scanEx[el.dataset.m] = el.dataset.v; render(); },
  scanAdd: el => {
    const ex = Ex.get(el.dataset.v);
    const added = addExerciseFromPhoto(ex.id);
    toast(added ? `${ex.name} aggiunto all'allenamento` : `${ex.name} è già nell'allenamento`);
    if (typeof requestWakeLock === 'function') requestWakeLock();
    go('workout');
  }
});
inputs.scanQuery = el => { ui.scanQuery = el.value; const g = $('#scan-grid'); if (g) g.innerHTML = scanGrid(); };

// foto scelta o scattata: resta solo in memoria (URL locale del browser), poi si mostra la griglia
document.addEventListener('change', ev => {
  const el = ev.target;
  if (!el || (el.id !== 'scan-cam' && el.id !== 'scan-gal')) return;
  const f = el.files && el.files[0]; if (!f) return;
  if (ui.scanPhoto) URL.revokeObjectURL(ui.scanPhoto);
  ui.scanPhoto = URL.createObjectURL(f);
  if (route().arg) go('scan', true); else render();
});

// accesso rapido: dall'allenamento, dalla libreria e dagli strumenti
const _workoutView = VIEWS.workout;
VIEWS.workout = arg => _workoutView(arg).replace('<button class="icon-btn" data-a="workoutMenu"',
  `<button class="icon-btn accent" data-a="go" data-v="scan" aria-label="Fotografa il macchinario">${icon('camera')}</button><button class="icon-btn" data-a="workoutMenu"`);
const _libraryView = VIEWS.library;
VIEWS.library = arg => _libraryView(arg).replace('<div class="tb-right"></div>',
  `<div class="tb-right"><button class="icon-btn accent" data-a="go" data-v="scan" aria-label="Fotografa il macchinario">${icon('camera')}</button></div>`);
const _toolsView = VIEWS.tools;
VIEWS.tools = arg => {
  const h = _toolsView(arg);
  const row = card(`<div class="row"><div class="tool-ic">${icon('camera')}</div><div class="grow ml14"><b>Fotografa il macchinario</b><p class="muted t12">Scatta una foto all'attrezzo e trova subito l'esercizio da fare</p></div><span class="muted">${icon('right')}</span></div>`, { action: 'data-a="go" data-v="scan"', cls: 'mv5' });
  const i = h.indexOf('<div class="card tap mv5" data-a="go" data-v="library"');
  return i >= 0 ? h.slice(0, i) + row + h.slice(i) : h + row;
};
