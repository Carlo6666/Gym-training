// KORE Training · scheda del giorno modificabile, figure animate viste di lato e registrazione rapida delle serie.
// Si appoggia a app.js (VIEWS, actions, inputs, ui, data, update, render, go, icon, ...) e a figures.js (KoreFig).
'use strict';

Object.assign(ICONS, {
  edit: '<path d="M4 20h4L19 9l-4-4L4 16z"/><path d="M14 6l4 4"/>',
  grip: '<circle cx="9" cy="6" r="1"/><circle cx="15" cy="6" r="1"/><circle cx="9" cy="12" r="1"/><circle cx="15" cy="12" r="1"/><circle cx="9" cy="18" r="1"/><circle cx="15" cy="18" r="1"/>',
  eye: '<path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>',
  pause: '<rect x="6" y="4" width="4" height="16" rx="1"/><rect x="14" y="4" width="4" height="16" rx="1"/>',
  minus: '<path d="M5 12h14"/>'
});

const LETTERS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
const figThumb = id => `<div class="fig-th">${KoreFig.has(id) ? KoreFig.svg(id, 1, { thumb: true }) : icon('dumbbell')}</div>`;
const kgLabel = pe => pe.suggestedKg != null && pe.suggestedKg > 0 ? `${Calc.fmt(pe.suggestedKg)} kg` : 'kg da scegliere';
const dayMinutes = plan => Math.round(plan.items.reduce((m, pe) => m + pe.rx.sets * (45 + pe.rx.restSec), 0) / 60 / 5) * 5;

// ------------------------------------------------------------------ scheda del giorno
VIEWS.day = arg => {
  const di = Math.max(0, Math.min(Program.templates(data.profile.split).length - 1, +arg || 0));
  const plan = Program.plan(data, di);
  const isActive = data.active && data.active.dayIndex === di;
  let h = topBar(`Giorno ${di + 1} · ${plan.template.name}`, `<button class="ed-btn" data-a="editDay" data-v="${di}">${icon('edit')}Modifica</button>`);
  h += `<div class="pad"><p class="muted t13 mt4">${plan.items.length} esercizi · circa ${dayMinutes(plan)} min${plan.deload ? ' · settimana di scarico' : ''}</p>`;
  h += plan.items.map((pe, i) => `<button class="ex-card" data-a="go" data-v="exercise/${pe.exercise.id}">${figThumb(pe.exercise.id)}
    <div class="grow"><b>${esc(pe.exercise.name)}</b><div class="xchips"><span>${pe.rx.sets} × ${Program.repsLabel(pe.rx)}</span><span>${kgLabel(pe)}</span></div>${pe.custom ? '<small class="accent">Modificato da te</small>' : ''}</div>
    <span class="letter">${LETTERS[i]}</span></button>`).join('');
  h += `<div style="height:96px"></div></div>`;
  const cta = data.active ? (isActive ? `<button class="cta" data-a="go" data-v="workout">Riprendi allenamento</button>` : `<button class="cta" data-a="homeDay" data-v="${di}">Passa a questo allenamento</button><p class="muted t12 center mt6">Hai già iniziato ${esc(data.active.title)}.</p>`)
    : `<button class="cta" data-a="startWorkout" data-v="${di}">Inizia allenamento</button>`;
  return h + `<div class="foot-cta">${cta}</div>`;
};

// ------------------------------------------------------------------ modifica della scheda
function draftFor(di) {
  const key = Program.dayKey(data.profile.split, di);
  if (!ui.edit || ui.edit.key !== key) {
    const c = data.custom[key] || {};
    ui.edit = {
      key, di,
      order: Array.isArray(c.order) ? [...c.order] : Program.templates(data.profile.split)[di].slots.map(s => s.key),
      added: { ...(c.added || {}) },
      rx: JSON.parse(JSON.stringify(c.rx || {})),
      once: data.oneOff && data.oneOff.dayKey === key ? JSON.parse(JSON.stringify(data.oneOff.rx || {})) : {},
      swaps: { ...data.swaps }
    };
  }
  return ui.edit;
}
function draftData(ed) {
  return { ...data, swaps: ed.swaps, custom: { ...data.custom, [ed.key]: { order: ed.order, added: ed.added, rx: ed.rx } }, oneOff: { dayKey: ed.key, rx: ed.once } };
}

VIEWS.dayEdit = arg => {
  const di = +arg || 0;
  const ed = draftFor(di);
  const plan = Program.plan(draftData(ed), di);
  let h = `<header class="topbar"><button class="icon-btn" data-a="editCancel" aria-label="Annulla">${icon('close')}</button><h1>Modifica Giorno ${di + 1}</h1><div class="tb-right"><button class="text-btn accent" data-a="editRestore">Ripristina</button></div></header>`;
  h += `<div class="pad"><p class="muted t13 mt4">Tocca serie o carico per cambiarli. Trascina ${icon('grip', 'ic-sm')} per cambiare l'ordine.</p><div id="edit-list">`;
  h += plan.items.map((pe, i) => `<div class="ed-row" data-key="${pe.slot.key}">
      <button class="grip" data-drag="${i}" aria-label="Trascina per riordinare">${icon('grip')}</button>${figThumb(pe.exercise.id)}
      <div class="grow" style="min-width:0"><b class="ell">${esc(pe.exercise.name)}</b><div class="xchips ed"><button data-a="rxOpen" data-v="${pe.slot.key}">${pe.rx.sets} × ${Program.repsLabel(pe.rx)}</button><button data-a="rxOpen" data-v="${pe.slot.key}">${kgLabel(pe)}</button></div></div>
      <button class="icon-btn del" data-a="edRemove" data-v="${pe.slot.key}" aria-label="Rimuovi ${esc(pe.exercise.name)}">${icon('trash')}</button></div>`).join('');
  h += `</div><button class="add-row" data-a="addExOpen">${icon('plus')} Aggiungi esercizio</button><div style="height:96px"></div></div>`;
  return h + `<div class="foot-cta"><button class="cta" data-a="editSave">Salva scheda</button></div>`;
};

function rxSheet(m) {
  const ed = ui.edit; const dd = draftData(ed);
  const pe = Program.plan(dd, ed.di).items.find(x => x.slot.key === m.key);
  if (!pe) return '';
  const v = m.v;
  const stp = (k, val, unit, label) => `<div class="stp-row"><span>${label}</span><div class="stp"><button data-a="rxStep" data-k="${k}" data-d="-1" aria-label="Meno">${icon('minus')}</button><div class="v">${val}<small>${unit}</small></div><button data-a="rxStep" data-k="${k}" data-d="1" aria-label="Più">${icon('plus')}</button></div></div>`;
  return `<div class="scrim" data-a="closeModal"></div><div class="sheet" role="dialog" aria-label="Modifica esercizio"><span class="grab"></span>
    <div class="row">${figThumb(pe.exercise.id)}<div class="ml12"><b class="t-md">${esc(pe.exercise.name)}</b><p class="muted t12">${esc(MUSCLES[pe.exercise.muscle])} · ${esc(EQUIPMENT[pe.exercise.equipment].label)}</p></div></div>
    ${stp('sets', v.sets, 'serie', 'Serie')}
    ${stp('repMax', v.repMin < v.repMax ? `${v.repMin}-${v.repMax}` : v.repMax, 'ripetizioni', 'Ripetizioni')}
    ${stp('kg', v.kg > 0 ? Calc.fmt(v.kg) : '–', 'kg', 'Carico')}
    ${stp('restSec', mmss(v.restSec), 'min', 'Recupero')}
    <div class="seg mt4"><button class="${m.once ? 'on' : ''}" data-a="rxWhen" data-v="1">Solo oggi</button><button class="${m.once ? '' : 'on'}" data-a="rxWhen" data-v="0">Tutte le settimane</button></div>
    <div class="grid2"><button class="out-btn" data-a="slotSwapOpen" data-v="${m.key}">${icon('swap')} Sostituisci</button><button class="out-btn" style="color:var(--bad)" data-a="edRemove" data-v="${m.key}">${icon('trash')} Rimuovi</button></div>
    <button class="cta" data-a="rxSave">Salva</button></div>`;
}

function exercisePicker(m) {
  const q = (m.q || '').trim().toLowerCase();
  const list = (m.mode === 'swap' ? Ex.alternatives(Ex.get(m.current)) : EXERCISES).filter(e => !q || e.name.toLowerCase().includes(q));
  return `<div class="scrim" data-a="closeModal"></div><div class="sheet tall" role="dialog"><span class="grab"></span>
    <div class="row"><b class="t-md grow">${m.mode === 'swap' ? 'Sostituisci con…' : 'Aggiungi esercizio'}</b><button class="icon-btn" data-a="closeModal" aria-label="Chiudi">${icon('close')}</button></div>
    <div class="search">${icon('search')}<input type="search" placeholder="Cerca esercizio" value="${esc(m.q || '')}" data-in="pickQuery"></div>
    <div class="pick-list" id="pick-list">${pickRows(list, m.mode)}</div></div>`;
}
const pickRows = (list, mode) => list.map(ex => `<button class="pick-row" data-a="${mode === 'swap' ? 'slotSwapDo' : 'addExDo'}" data-v="${ex.id}">${figThumb(ex.id)}<div class="grow ml10"><b class="sb">${esc(ex.name)}</b><small class="muted">${esc(MUSCLES[ex.muscle])} · ${esc(EQUIPMENT[ex.equipment].label)}</small></div></button>`).join('') || '<p class="muted mt10">Nessun esercizio trovato</p>';

const _renderOverlay = renderOverlay;
renderOverlay = function () {
  const m = ui.modal;
  if (m && (m.type === 'rx' || m.type === 'pick')) {
    const root = $('#modal');
    root.innerHTML = m.type === 'rx' ? rxSheet(m) : exercisePicker(m);
    root.classList.add('open', 'sheet-mode'); document.body.classList.add('locked');
    return;
  }
  $('#modal').classList.remove('sheet-mode');
  _renderOverlay();
};

Object.assign(actions, {
  openDay: el => go('day/' + el.dataset.v),
  editDay: el => { ui.edit = null; draftFor(+el.dataset.v); go('dayEdit/' + el.dataset.v); },
  editCancel: () => { const di = ui.edit ? ui.edit.di : 0; ui.edit = null; go('day/' + di, true); },
  editRestore: () => {
    const ed = ui.edit; if (!ed) return;
    ed.order = Program.templates(data.profile.split)[ed.di].slots.map(s => s.key); ed.added = {}; ed.rx = {}; ed.once = {};
    toast('Scheda originale ripristinata: salva per confermare'); render();
  },
  editSave: () => {
    const ed = ui.edit; if (!ed) return;
    update(d => {
      d.custom = { ...(d.custom || {}) };
      const base = Program.templates(d.profile.split)[ed.di].slots.map(s => s.key);
      const untouched = ed.order.join() === base.join() && !Object.keys(ed.rx).length;
      if (untouched) delete d.custom[ed.key]; else d.custom[ed.key] = { order: ed.order, added: ed.added, rx: ed.rx };
      d.oneOff = Object.keys(ed.once).length ? { dayKey: ed.key, rx: ed.once } : (d.oneOff && d.oneOff.dayKey === ed.key ? null : d.oneOff);
      d.swaps = ed.swaps;
    });
    const di = ed.di; ui.edit = null; toast('Scheda salvata'); go('day/' + di, true);
  },
  edRemove: el => {
    const ed = ui.edit; const k = el.dataset.v;
    if (ed.order.length <= 1) { toast('La scheda deve avere almeno un esercizio'); return; }
    ed.order = ed.order.filter(x => x !== k); delete ed.rx[k]; delete ed.once[k];
    ui.modal = null; render();
  },
  rxOpen: el => {
    const ed = ui.edit; const k = el.dataset.v;
    const pe = Program.plan(draftData(ed), ed.di).items.find(x => x.slot.key === k);
    const once = !!ed.once[k];
    openModal({ type: 'rx', key: k, once, exerciseId: pe.exercise.id, step: EQUIPMENT[pe.exercise.equipment].step,
      v: { sets: pe.rx.sets, repMin: pe.rx.repMin, repMax: pe.rx.repMax, kg: pe.suggestedKg || 0, restSec: pe.rx.restSec } });
  },
  rxStep: el => {
    const m = ui.modal, v = m.v, d = +el.dataset.d;
    switch (el.dataset.k) {
      case 'sets': v.sets = Math.max(1, Math.min(10, v.sets + d)); break;
      case 'repMax': v.repMax = Math.max(1, Math.min(30, v.repMax + d)); v.repMin = Math.min(v.repMin, v.repMax); break;
      case 'kg': v.kg = Math.max(0, Calc.round(v.kg + d * m.step, m.step)); break;
      case 'restSec': v.restSec = Math.max(15, Math.min(600, v.restSec + d * 15)); break;
    }
    renderOverlay();
  },
  rxWhen: el => { ui.modal.once = el.dataset.v === '1'; renderOverlay(); },
  rxSave: () => {
    const m = ui.modal, ed = ui.edit;
    const val = { sets: m.v.sets, repMin: m.v.repMin, repMax: m.v.repMax, restSec: m.v.restSec, kg: m.v.kg > 0 ? m.v.kg : null, exerciseId: m.exerciseId, kgAt: Date.now() };
    if (m.once) ed.once[m.key] = val; else { ed.rx[m.key] = val; delete ed.once[m.key]; }
    ui.modal = null; render();
  },
  addExOpen: () => openModal({ type: 'pick', mode: 'add', q: '' }),
  addExDo: el => {
    const ed = ui.edit; const ex = Ex.get(el.dataset.v);
    const k = 'u' + Date.now().toString(36);
    ed.added[k] = { exerciseId: ex.id, category: ex.category };
    ed.order.push(k);
    ui.modal = null; render(); toast(`${ex.name} aggiunto`);
  },
  slotSwapOpen: el => { const m = ui.modal; openModal({ type: 'pick', mode: 'swap', key: el.dataset.v, current: m.exerciseId, q: '' }); },
  slotSwapDo: el => {
    const ed = ui.edit; const k = ui.modal.key; const id = el.dataset.v;
    if (ed.added[k]) ed.added[k] = { ...ed.added[k], exerciseId: id }; else ed.swaps = { ...ed.swaps, [k]: id };
    delete ed.rx[k]; delete ed.once[k];
    ui.modal = null; render();
  },
  // figura animata
  figPlay: () => { ui.figPaused = !ui.figPaused; render(); },
  figSpeed: () => { ui.figSlow = !ui.figSlow; render(); },
  // allenamento: passo rapido sulla serie corrente
  setStep: el => {
    const ei = +el.dataset.e, si = +el.dataset.s, d = +el.dataset.d;
    const e = data.active.exercises[ei], x = e.sets[si];
    const step = EQUIPMENT[Ex.get(e.exerciseId).equipment].step;
    update(() => {
      const f = el.dataset.f, old = x[f] || 0;
      const nv = f === 'weight' ? Math.max(0, Calc.round(old + d * step, step)) : Math.max(0, old + d);
      x[f] = nv;
      // le serie successive dello stesso tipo ancora da fare seguono il nuovo valore
      e.sets.slice(si + 1).forEach(y => { if (!y.done && y.type === x.type && (y[f] || 0) === old) y[f] = nv; });
    });
    render();
  }
});
Object.assign(inputs, {
  pickQuery: el => {
    const m = ui.modal; m.q = el.value;
    const q = m.q.trim().toLowerCase();
    const list = (m.mode === 'swap' ? Ex.alternatives(Ex.get(m.current)) : EXERCISES).filter(e => !q || e.name.toLowerCase().includes(q));
    $('#pick-list').innerHTML = pickRows(list, m.mode);
  }
});

// ------------------------------------------------------------------ riordino trascinando
(() => {
  let drag = null;
  document.addEventListener('pointerdown', ev => {
    const g = ev.target.closest('[data-drag]'); if (!g || !ui.edit) return;
    const row = g.closest('.ed-row'); const list = $('#edit-list');
    ev.preventDefault();
    drag = { row, list, startY: ev.clientY, from: [...list.children].indexOf(row) };
    row.classList.add('dragging'); g.setPointerCapture && g.setPointerCapture(ev.pointerId);
  });
  document.addEventListener('pointermove', ev => {
    if (!drag) return;
    drag.row.style.transform = `translateY(${ev.clientY - drag.startY}px)`;
  });
  const end = ev => {
    if (!drag) return;
    const rows = [...drag.list.children];
    const y = ev.clientY;
    let to = rows.length - 1;
    for (let i = 0; i < rows.length; i++) { if (rows[i] === drag.row) continue; const r = rows[i].getBoundingClientRect(); if (y < r.top + r.height / 2) { to = i > drag.from ? i - 1 : i; break; } }
    const ed = ui.edit; const k = ed.order.splice(drag.from, 1)[0]; ed.order.splice(Math.max(0, to), 0, k);
    drag.row.classList.remove('dragging'); drag.row.style.transform = ''; drag = null; render();
  };
  document.addEventListener('pointerup', end);
  document.addEventListener('pointercancel', end);
})();

// ------------------------------------------------------------------ figura animata nel dettaglio esercizio
const _exerciseView = VIEWS.exercise;
VIEWS.exercise = id => {
  const h = _exerciseView(id);
  if (!KoreFig.has(id)) return h;
  const note = KoreFig.note(id);
  const panel = `<div class="fig-anim" data-fig="${id}"><span class="tag">${icon('eye')}Vista laterale</span><span class="ph" id="fig-ph">Pronto</span><div class="fig" id="fig-box">${KoreFig.svg(id, 1)}</div></div>
    <div class="fig-ctl"><button class="${ui.figPaused ? 'on' : ''}" data-a="figPlay">${icon(ui.figPaused ? 'play' : 'pause')}${ui.figPaused ? 'Riproduci' : 'Pausa'}</button><button class="${ui.figSlow ? 'on' : ''}" data-a="figSpeed">${ui.figSlow ? 'Lento 0,5×' : 'Velocità 1×'}</button><span class="muted t12 grow right">Su 1 s · giù 2 s</span></div>
    ${note ? `<p class="muted t12 mt6">${esc(note)}</p>` : ''}`;
  // il pannello va subito sotto i tag dell'esercizio
  const i = h.indexOf('<div class="pad">');
  if (i < 0) return h + panel;
  const j = h.indexOf('</div>', h.indexOf('<div class="pills">', i)) + 6;
  return h.slice(0, j) + `<div class="mt12">${panel}</div>` + h.slice(j);
};

let figRaf = 0;
function figAnimate() {
  cancelAnimationFrame(figRaf);
  const box = $('#fig-box'); if (!box) return;
  const id = box.parentNode.dataset.fig, ph = $('#fig-ph');
  const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (ui.figPaused || (reduce && ui.figPaused !== false)) { box.innerHTML = KoreFig.svg(id, 1); ph.textContent = reduce && ui.figPaused == null ? 'Ferma: Riduci movimento' : 'In pausa'; return; }
  const t0 = performance.now();
  let lastLabel = '';
  const loop = t => {
    if (!document.body.contains(box)) return;
    const p = KoreFig.phase((t - t0) / 1000 * (ui.figSlow ? 0.5 : 1));
    box.innerHTML = KoreFig.svg(id, p.k);
    if (p.label !== lastLabel) { ph.textContent = p.label; lastLabel = p.label; }
    figRaf = requestAnimationFrame(loop);
  };
  figRaf = requestAnimationFrame(loop);
}

// ------------------------------------------------------------------ allenamento: figura e serie corrente
const _exerciseCard = exerciseCard;
exerciseCard = function (e, ei, startedAt) {
  let h = _exerciseCard(e, ei, startedAt);
  const ex = Ex.get(e.exerciseId);
  if (KoreFig.has(ex.id)) {
    h = h.replace('<h3 class="t-lg', `<button class="wk-fig" data-a="go" data-v="exercise/${ex.id}" aria-label="Guarda l'esecuzione di ${esc(ex.name)}">${figThumb(ex.id)}<span>${icon('eye')}Esecuzione</span></button><h3 class="t-lg`);
  }
  const si = e.sets.findIndex(x => !x.done);
  if (si >= 0) {
    const x = e.sets[si];
    const n = x.type === 'WARMUP' ? 'Riscaldamento' : x.type === 'EXTRA' ? 'Serie extra' : `Serie ${e.sets.slice(0, si + 1).filter(s => s.type === 'WORK').length} di ${e.sets.filter(s => s.type === 'WORK').length}`;
    const stp = (f, val, unit) => `<div class="stp"><button data-a="setStep" data-e="${ei}" data-s="${si}" data-f="${f}" data-d="-1" aria-label="Meno">${icon('minus')}</button><div class="v">${val}<small>${unit}</small></div><button data-a="setStep" data-e="${ei}" data-s="${si}" data-f="${f}" data-d="1" aria-label="Più">${icon('plus')}</button></div>`;
    const panel = `<div class="cur-set"><div class="row"><b class="accent grow">${n}</b><span class="muted t12">Dalla scheda, modificabili</span></div>
      <div class="grid2 mt8">${stp('weight', x.weight > 0 ? Calc.fmt(x.weight) : '–', 'kg')}${stp('reps', x.reps > 0 ? x.reps : '–', 'ripetizioni')}</div>
      <button class="cta mt10" data-a="toggleDone" data-e="${ei}" data-s="${si}">${icon('check')} Conferma ${n.toLowerCase()}</button></div>`;
    const k = h.indexOf('<div class="set-head">');
    if (k >= 0) h = h.slice(0, k) + panel + h.slice(k);
  }
  return h;
};

// ------------------------------------------------------------------ collegamenti dalla Home e dal Programma
const _homeView = VIEWS.home;
VIEWS.home = () => {
  const h = _homeView();
  const n = Program.templates(data.profile.split).length;
  const di = data.active ? data.active.dayIndex : Math.min(n - 1, ui.homeDay ?? data.program.dayIndex);
  const link = `<button class="text-btn accent wide" data-a="openDay" data-v="${di}">${icon('edit')} Vedi e modifica la scheda</button>`;
  const i = h.indexOf('<button class="grad-btn"');
  if (i < 0) return h;
  const j = h.indexOf('</button>', i) + 9;
  return h.slice(0, j) + link + h.slice(j);
};
const _programView = VIEWS.program;
VIEWS.program = () => _programView().replace(/(<div class="mt10"><button class="out-btn"[^>]*data-a="startWorkout" data-v="(\d+)"[^>]*>[\s\S]*?<\/button><\/div>)/g,
  (m0, m1, di) => `${m1}<div class="mt8">${outBtn(`${icon('edit')} Apri e modifica la scheda`, `data-a="openDay" data-v="${di}"`, 'var(--text)', 'style="width:100%"')}</div>`);

// ------------------------------------------------------------------ avvio
const _render = render;
render = function (...a) { _render(...a); figAnimate(); };
render();
