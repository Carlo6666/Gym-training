// KORE Training · Figura del corpo (davanti/dietro), misure corporee, plicometria e valutazione.
// La figura è un disegno originale di KORE; stessa geometria dell'app Android (BodyFigure.kt).
'use strict';

Object.assign(ICONS, { tape: '<circle cx="9" cy="10" r="6"/><circle cx="9" cy="10" r="1.5"/><path d="M9 16h12v-4M17 16v-2M13 16v-2"/>' });

const KBody = (function () {
  const E = (id, cx, cy, rx, ry, r = 0) => `<ellipse${id ? ` data-z="${id}"` : ''} cx="${cx}" cy="${cy}" rx="${rx}" ry="${ry}"${r ? ` transform="rotate(${r} ${cx} ${cy})"` : ''}/>`;
  const P = (id, d) => `<path${id ? ` data-z="${id}"` : ''} d="${d}"/>`;
  const SIL = 'M100 44 L92 46 Q82 58 64 63 Q50 68 49 86 L45 124 L38 158 Q33 176 35 196 L47 197 L53 172 L61 142 L67 122 L71 134 Q72 150 69 166 Q65 186 66 208 Q66 236 74 254 Q70 274 72 302 L75 328 Q70 338 77 341 L93 341 L92 320 Q95 296 94 270 L96 252 Q99 228 99.5 200 L100 200 Z';
  const front = [
    P('SPALLE', 'M92 50 Q82 58 68 66 Q80 68 93 64Z'), E('SPALLE', 65, 80, 13, 17, -18),
    P('PETTO', 'M99 68 Q82 64 72 74 Q68 92 80 101 Q94 104 99 95Z'),
    E('BRACCIA', 57, 112, 9.5, 21, 12), E('BRACCIA', 49, 152, 8, 24, 14), E('', 42, 186, 5.5, 9, 14),
    P('ADDOME', 'M86 104h11.5v13H86z'), P('ADDOME', 'M86 119h11.5v13H86z'), P('ADDOME', 'M86 134h11.5v14H86z'),
    P('ADDOME', 'M86 150h11.5 Q98 168 97 172 Q88 166 86 158Z'), P('ADDOME', 'M83 102 Q73 110 74 132 Q76 146 84 154 L84 104Z'),
    P('', 'M82 156 Q72 160 70 174 L84 172Z'),
    E('GAMBE', 80, 210, 13.5, 38, 5), E('GAMBE', 93, 222, 7.5, 28, -4), E('', 86, 255, 8, 7),
    E('POLPACCI', 81, 293, 9, 30, 3), E('', 88, 296, 4, 26), E('', 84, 332, 8.5, 5.5)
  ].join('');
  const back = [
    P('DORSO', 'M100 50 Q86 56 70 68 Q86 74 100 98Z'), E('SPALLE', 65, 80, 13, 17, -18),
    P('DORSO', 'M98 98 Q84 82 72 84 Q70 108 82 140 Q92 146 99 140Z'),
    E('BRACCIA', 57, 112, 9.5, 21, 12), E('BRACCIA', 49, 152, 8, 24, 14), E('', 42, 186, 5.5, 9, 14),
    P('DORSO', 'M99 142 Q86 144 80 150 L84 160 Q94 156 99 156Z'), P('GLUTEI', 'M99 158 Q80 156 74 172 Q74 192 90 194 Q98 192 99 182Z'),
    E('GAMBE', 80, 224, 12, 31, 4), E('GAMBE', 93, 226, 7.5, 27, -4),
    E('POLPACCI', 80, 283, 10, 24, 4), E('POLPACCI', 90, 285, 7, 22, -3), E('', 84, 318, 5, 12), E('', 84, 334, 8, 5)
  ].join('');
  const defs = `<defs><linearGradient id="kbm" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#6A6476"/><stop offset=".55" stop-color="#3D3746"/><stop offset="1" stop-color="#2A2531"/></linearGradient>
    <radialGradient id="kbh" cx=".4" cy=".35" r=".7"><stop offset="0" stop-color="#7A7386"/><stop offset="1" stop-color="#34303C"/></radialGradient></defs>`;
  /** opt: width, on (zone evidenziate), tap (nome dell'azione al tocco di una zona), over (SVG sopra la figura). */
  function svg(side, opt = {}) {
    const on = opt.on || [], w = opt.width || 160;
    let half = side === 'back' ? back : front;
    if (opt.tap) half = half.replace(/data-z="(\w+)"/g, `data-z="$1" data-a="${opt.tap}" data-v="$1"`);
    half = half.replace(/data-z="(\w+)"/g, (m, z) => on.includes(z) ? `${m} style="fill:#FF7A30;stroke:#FFB07A"` : m);
    return `<svg class="kb${opt.tap ? ' kb-tap' : ''}" width="${w}" height="${Math.round(w * 1.75)}" viewBox="0 0 200 350" aria-hidden="true">${defs}
      <g fill="#24202A" stroke="#3A3442"><path d="${SIL}"/><path d="${SIL}" transform="translate(200 0) scale(-1 1)"/></g>
      <g fill="url(#kbm)" stroke="#16131A" stroke-width="1.1"><ellipse cx="100" cy="28" rx="15" ry="19" fill="url(#kbh)"/><path d="M93 44h14v${side === 'back' ? 12 : 10}H93z"/>
      <g>${half}</g><g transform="translate(200 0) scale(-1 1)">${half}</g></g>${opt.over || ''}</svg>`;
  }
  return { svg };
})();

// ------------------------------------------------------------------ punti di misura e formule (come data/Body.kt)
const BODY_CIRC = [
  ['petto', 'Petto', "Torace all'altezza dei capezzoli, a fine espirazione normale.", 100, 86, 34],
  ['bicipite', 'Bicipite', 'Braccio rilassato lungo il fianco, nel punto più largo.', 57, 112, 11],
  ['vita', 'Vita', "Punto più stretto del busto, sopra l'ombelico. Metro aderente ma senza stringere.", 100, 138, 27],
  ['pancia', 'Pancia', "All'altezza dell'ombelico, addome rilassato.", 100, 156, 30],
  ['glutei', 'Glutei', 'Punto più sporgente dei glutei, piedi uniti.', 100, 182, 35],
  ['cosciaAlta', 'Coscia alta', "Subito sotto la piega del gluteo, vicino all'inguine.", 121, 196, 16],
  ['cosciaMedia', 'Coscia media', 'A metà tra inguine e rotula.', 120, 222, 14],
  ['polpaccio', 'Polpaccio', 'Punto più largo del polpaccio, in piedi.', 119, 292, 11]
].map(([key, label, how, x, y, rx]) => ({ key, label, how, x, y, rx }));
const BODY_LOWER = ['vita', 'pancia', 'glutei'];
const BODY_SKIN = [
  ['pettorale', 'Pettorale', "Piega diagonale a metà tra ascella e capezzolo (donne: a un terzo dall'ascella).", 80, 84],
  ['ascellare', 'Ascellare media', "Piega verticale sulla linea dell'ascella, all'altezza della punta dello sterno.", 68, 122],
  ['tricipite', 'Tricipite', 'Piega verticale dietro il braccio, a metà tra spalla e gomito.', 57, 108, true],
  ['sottoscapolare', 'Sottoscapolare', 'Piega diagonale 1-2 cm sotto la punta della scapola.', 82, 100, true],
  ['addominale', 'Addominale', "Piega verticale 2 cm a lato dell'ombelico.", 110, 152],
  ['soprailiaca', 'Soprailiaca', "Piega diagonale appena sopra la cresta dell'anca.", 76, 166],
  ['coscia', 'Coscia', 'Piega verticale davanti alla coscia, a metà tra inguine e rotula.', 121, 214]
].map(([key, label, how, x, y, back]) => ({ key, label, how, x, y, back: !!back }));
const skin3 = sex => sex === 'F' ? ['tricipite', 'soprailiaca', 'coscia'] : ['pettorale', 'addominale', 'coscia'];

/** Jackson e Pollock (7 o 3 pliche) + Siri. Stima: errore tipico ±3-4 punti. */
function bodyFat(skin, sex, age) {
  const s7 = BODY_SKIN.map(p => skin[p.key]).filter(v => v > 0);
  let d, method, sum;
  if (s7.length === 7) {
    sum = s7.reduce((a, b) => a + b, 0); method = 'Jackson e Pollock, 7 pliche';
    d = sex === 'F' ? 1.097 - 0.00046971 * sum + 0.00000056 * sum * sum - 0.00012828 * age : 1.112 - 0.00043499 * sum + 0.00000055 * sum * sum - 0.00028826 * age;
  } else {
    const s3 = skin3(sex).map(k => skin[k]).filter(v => v > 0);
    if (s3.length < 3) return null;
    sum = s3.reduce((a, b) => a + b, 0); method = 'Jackson e Pollock, 3 pliche';
    d = sex === 'F' ? 1.0994921 - 0.0009929 * sum + 0.0000023 * sum * sum - 0.0001392 * age : 1.10938 - 0.0008267 * sum + 0.0000016 * sum * sum - 0.0002574 * age;
  }
  if (d <= 0.9) return null;
  return { pct: Math.round((495 / d - 450) * 10) / 10, method, sum };
}

const f1 = v => Calc.fmt(Math.round(v * 10) / 10);
const dif = v => { const r = Math.round(v * 10) / 10; return (r > 0 ? '+' : r < 0 ? '−' : '') + Calc.fmt(Math.abs(r)); };
const firstLast = get => { const v = data.bodyChecks.map(get).filter(x => x != null && x > 0); return [v[0] ?? null, v.length >= 2 ? v[v.length - 1] : null]; };
const badge = (x, y, n, r = 8) => `<circle cx="${x}" cy="${y}" r="${r}" fill="#FF7A30"/><text x="${x}" y="${y + r * 0.45}" text-anchor="middle" font-size="${r * 1.25}" font-weight="800" fill="#1B1209" font-family="Inter,-apple-system,sans-serif">${n}</text>`;
const tapes = only => BODY_CIRC.map((p, i) => {
  if (only && only !== p.key) return '';
  const bx = p.key === 'bicipite' ? p.x - p.rx - 12 : p.x + p.rx + 11;
  return `<ellipse cx="${p.x}" cy="${p.y}" rx="${p.rx}" ry="${Math.max(3, p.rx / 6)}" fill="none" stroke="#F2B544" stroke-width="${only ? 3 : 2}"${only ? '' : ' stroke-dasharray="4 3"'}/>${badge(bx, p.y, i + 1)}`;
}).join('');
const skinDots = (back, keys, only) => BODY_SKIN.map((p, i) => (p.back !== back || !keys.includes(p.key) || (only && only !== p.key)) ? ''
  : `${only ? `<circle cx="${p.x}" cy="${p.y}" r="16" fill="rgba(255,122,48,.33)"/>` : ''}<circle cx="${p.x}" cy="${p.y}" r="10" fill="#FFD27A"/>${badge(p.x, p.y, i + 1, 9)}`).join('');
const nb = n => `<span class="bd-n">${n}</span>`;
const nextCheckDay = () => { const l = data.bodyChecks[data.bodyChecks.length - 1]; return l ? l.epochDay + 28 : null; };

// ------------------------------------------------------------------ misure corporee
VIEWS.measures = () => {
  const ch = data.bodyChecks;
  const [w0, w1] = firstLast(c => c.weightKg);
  let h = topBar('Misure corporee') + `<div class="pad"><div class="bd-top"><div class="bd-fig">${KBody.svg('front', { width: 150, over: tapes() })}</div><div class="grow">
    ${card(`<small class="muted t12">Peso</small><div><b class="bd-big">${w1 ?? w0 ? f1(w1 ?? w0) : '–'}</b><span class="muted t13"> kg</span></div>${w0 && w1 ? `<span class="muted t12">${dif(w1 - w0)} kg dalla partenza</span>` : ''}`)}
    ${card(`<small class="muted t12">Partenza</small><b class="db">${ch.length ? fmtDate(ch[0].epochDay) : 'Da fare'}</b>${ch.length >= 2 ? `<small class="muted t12 db mt6">Ultimo controllo</small><b class="db">${fmtDate(ch[ch.length - 1].epochDay)}</b>` : ''}${ch.length ? `<small class="muted t12 db mt6">Prossimo</small><b class="db accent">${fmtDate(nextCheckDay())}</b>` : ''}`)}
  </div></div>`;
  if (!ch.length) h += card('<b>Prendi le misure di partenza</b><p class="muted t13">Ti guido punto per punto con il metro da sarta. Poi ripeti il controllo ogni 4 settimane, alla stessa ora e prima di allenarti.</p>', { highlight: true });
  else h += card(`<div class="bd-tr bd-th"><span class="grow">Circonferenza (cm)</span><span>Inizio</span><span>Contr.</span><span>Diff.</span></div>` + BODY_CIRC.map((p, i) => {
    const [a, b] = firstLast(c => c.circ[p.key]);
    const d = a != null && b != null ? b - a : null;
    const good = d != null && (BODY_LOWER.includes(p.key) ? d < 0 : d > 0);
    return `<div class="bd-tr">${nb(i + 1)}<b class="grow">${p.label}</b><span class="muted">${a != null ? f1(a) : '–'}</span><b>${b != null ? f1(b) : '–'}</b><b style="color:${d == null || Math.abs(d) < 0.05 ? 'var(--muted)' : good ? 'var(--good)' : 'var(--accent)'}">${d != null ? dif(d) : ''}</b></div>`;
  }).join(''));
  h += `<div class="row gap10 mt10">${outBtn('Plicometria', 'data-a="go" data-v="skinfolds"', 'var(--text)', 'style="flex:1"')}${outBtn('Valutazione', 'data-a="go" data-v="bodyeval"', 'var(--text)', 'style="flex:1"')}</div>`;
  if (ch.length) h += section('Controlli') + [...ch].reverse().map(c => `<div class="row bw-row"><div class="grow"><b>${fmtDate(c.epochDay)}</b><p class="muted t12">${[c.weightKg ? f1(c.weightKg) + ' kg' : null, Object.keys(c.circ).length ? Object.keys(c.circ).length + ' misure' : null, Object.keys(c.skin).length ? Object.keys(c.skin).length + ' pliche' : null].filter(Boolean).join(' · ')}</p></div><button class="icon-btn" data-a="delCheck" data-v="${c.epochDay}" aria-label="Elimina">${icon('close')}</button></div>`).join('');
  return h + `<div class="sp24"></div><div class="ob-foot"><button class="ob-cta" data-a="mStart" data-v="circ">${ch.length ? '+ Nuovo controllo' : '+ Misure di partenza'}</button></div></div>`;
};

// ------------------------------------------------------------------ inserimento guidato
function mSteps(mode) {
  if (mode === 'circ') return [{ kind: 'w', key: 'peso', label: 'Peso', how: 'Al mattino, a digiuno e dopo il bagno, senza scarpe.', unit: 'kg', inc: 0.1 }]
    .concat(BODY_CIRC.map(p => ({ kind: 'c', key: p.key, label: p.label, how: p.how, unit: 'cm', inc: 0.5 })));
  const keys = mode === 'skin7' ? BODY_SKIN.map(p => p.key) : mode === 'skin3' ? skin3(data.profile.sex) : [];
  return keys.map(k => BODY_SKIN.find(p => p.key === k)).map(p => ({ kind: 's', key: p.key, label: p.label, how: p.how, unit: 'mm', inc: 0.5, back: p.back }));
}
function mPrev(st) { const l = data.bodyChecks[data.bodyChecks.length - 1]; if (!l) return null; return st.kind === 'w' ? l.weightKg : st.kind === 'c' ? l.circ[st.key] : l.skin[st.key]; }
function mSave() {
  const m = ui.mst, day = epochDayOf(Date.now());
  update(d => {
    const base = d.bodyChecks.find(c => c.epochDay === day) || { epochDay: day, weightKg: null, circ: {}, skin: {} };
    const c = { epochDay: day, weightKg: m.values.peso ?? base.weightKg, circ: { ...base.circ }, skin: { ...base.skin } };
    for (const [k, v] of Object.entries(m.values)) { if (BODY_CIRC.some(p => p.key === k)) c.circ[k] = v; else if (BODY_SKIN.some(p => p.key === k)) c.skin[k] = v; }
    d.bodyChecks = [...d.bodyChecks.filter(x => x.epochDay !== day), c].sort((a, b) => a.epochDay - b.epochDay);
    if (c.weightKg) { d.bodyWeight = [...d.bodyWeight.filter(e => e.epochDay !== day), { epochDay: day, kg: c.weightKg }].sort((a, b) => a.epochDay - b.epochDay); d.profile.weightKg = c.weightKg; }
  });
}
VIEWS.mnew = () => {
  const m = ui.mst;
  if (!m) { go('measures', true); return ''; }
  const title = data.bodyChecks.length ? 'Nuovo controllo' : 'Misure di partenza';
  if (m.mode === 'skin?') return topBar(title) + `<div class="pad"><h2 class="ob-h1 mt8">Vuoi aggiungere le pliche?</h2><p class="muted mt6">Con il plicometro stimi la percentuale di grasso. Servono 5 minuti e qualcuno che ti aiuti per tricipite e scapola.</p>
    <div class="row center gap10 mv10">${KBody.svg('front', { width: 120, over: skinDots(false, BODY_SKIN.map(p => p.key)) })}${KBody.svg('back', { width: 120, over: skinDots(true, BODY_SKIN.map(p => p.key)) })}</div>
    <button class="ob-cta" data-a="mMode" data-v="skin7">Sì, 7 pliche (più precisa)</button><div class="mt10">${outBtn('3 pliche (rapida)', 'data-a="mMode" data-v="skin3"', 'var(--text)')}</div>
    <button class="link-btn mt10" data-a="mMode" data-v="done">Salva senza pliche</button></div>`;
  const steps = mSteps(m.mode), st = steps[m.idx], prev = mPrev(st);
  const def = st.kind === 'w' ? data.profile.weightKg : st.kind === 'c' ? 50 : 15;
  const val = m.values[st.key] ?? prev ?? def;
  const fig = st.kind === 'c' ? KBody.svg('front', { width: 170, over: tapes(st.key) })
    : st.kind === 's' ? KBody.svg(st.back ? 'back' : 'front', { width: 170, over: skinDots(st.back, [st.key], st.key) })
    : `<div class="bd-scale">${icon('scale')}</div>`;
  const next = steps[m.idx + 1];
  return topBar(title, `<button class="link-btn" data-a="mSkip">Salta</button>`) + `<div class="pad">
    <div class="bd-steps">${steps.map((_, i) => `<b class="${i === m.idx ? 'cur' : i < m.idx ? 'on' : ''}"></b>`).join('')}</div>
    <p class="muted t12 mt6">${st.kind === 's' ? 'Plica' : 'Misura'} ${m.idx + 1} di ${steps.length}</p>
    <div class="bd-hero">${fig}</div><h2 class="center bd-lbl">${st.label}</h2><p class="muted center t14 bd-how">${st.how}</p>
    <div class="bd-input"><button class="bd-pm" data-a="mInc" data-v="-${st.inc}" aria-label="Meno">−</button>
      <input id="m-val" type="text" inputmode="decimal" value="${f1(val).replace(',', '.')}" aria-label="${st.label}"><em>${st.unit}</em>
      <button class="bd-pm" data-a="mInc" data-v="${st.inc}" aria-label="Più">+</button></div>
    <p class="muted center t13">${prev != null ? `Ultima volta: ${f1(prev)} ${st.unit} · ` : ''}passo ${Calc.fmt(st.inc)} ${st.unit}</p>
    <div class="ob-foot"><button class="ob-cta" data-a="mNext">${next ? 'Avanti: ' + next.label : 'Fatto'}</button></div></div>`;
};
function mReadInput() {
  const el = document.getElementById('m-val'); if (!el) return null;
  const v = parseFloat(el.value.replace(',', '.')); return v > 0 ? v : null;
}
function mAdvance() {
  const m = ui.mst, steps = mSteps(m.mode);
  if (m.idx < steps.length - 1) m.idx++;
  else if (m.mode === 'circ') { m.mode = 'skin?'; m.idx = 0; }
  else { mSave(); ui.mst = null; go('bodyeval', true); return; }
  render();
}

// ------------------------------------------------------------------ plicometria
VIEWS.skinfolds = () => {
  const keys = ui.skinQuick ? skin3(data.profile.sex) : BODY_SKIN.map(p => p.key);
  let s0 = 0, s1 = 0, n0 = 0, n1 = 0;
  const rows = BODY_SKIN.map((p, i) => {
    if (!keys.includes(p.key)) return '';
    const [a, b] = firstLast(c => c.skin[p.key]);
    if (a != null) { s0 += a; n0++; } if (b != null) { s1 += b; n1++; }
    return `<div class="bd-tr">${nb(i + 1)}<div class="grow" style="min-width:0"><b class="t14">${p.label}</b><p class="muted t11 ell">${p.how}</p></div><span class="muted">${a != null ? f1(a) : '–'}</span><b>${b != null ? f1(b) : '–'}</b></div>`;
  }).join('');
  return topBar('Plicometria') + `<div class="pad">${segmented(['7 pliche', '3 pliche (rapida)'], ui.skinQuick ? 1 : 0, i => `data-a="skinQuick" data-v="${i}"`)}
    <div class="row center">${KBody.svg('front', { width: 128, over: skinDots(false, keys) })}${KBody.svg('back', { width: 128, over: skinDots(true, keys) })}</div>
    ${card(`<div class="bd-tr bd-th bd-skin"><span class="grow">Plica (mm)</span><span>Inizio</span><span>Contr.</span></div><div class="bd-skin">${rows}
      <div class="bd-tr"><b class="grow">Somma</b><span class="muted">${n0 === keys.length ? f1(s0) : '–'}</span><b class="accent">${n1 === keys.length ? f1(s1) : '–'}</b></div></div>`)}
    <p class="muted t11 center mt8">Lato destro del corpo, 2 prese per punto e si tiene la media. Plicometro a 1 cm dalle dita, lettura dopo 2 secondi.</p>
    <div class="sp24"></div><div class="ob-foot"><button class="ob-cta" data-a="mStart" data-v="skin">+ Misura le pliche</button></div></div>`;
};

// ------------------------------------------------------------------ valutazione corporea
VIEWS.bodyeval = () => {
  const p = data.profile, age = +p.age || 30;
  const wf = data.bodyChecks.map(c => [c, bodyFat(c.skin, p.sex, age)]).filter(x => x[1]);
  const [c0, F0] = wf[0] || [], [c1, F1] = wf.length >= 2 ? wf[wf.length - 1] : [];
  let h = topBar('Valutazione corporea') + '<div class="pad">';
  if (!F0) h += card(`<b>Serve almeno un controllo con le pliche</b><p class="muted t13">Con le pliche stimo la percentuale di grasso e i kg di massa grassa e magra.</p><div class="mt10"><button class="ob-cta" data-a="mStart" data-v="skin">Misura le pliche</button></div>`, { highlight: true });
  else {
    const weeks = c1 ? Math.floor((c1.epochDay - c0.epochDay) / 7) : 0;
    h += `<div class="card hl bd-eval"><small class="muted t12">Grasso corporeo stimato</small><div class="row bd-fat">${F1
      ? `<div><span class="muted t13">Inizio</span><b class="bd-f0">${f1(F0.pct)}%</b></div><span class="muted bd-arr">→</span><div><span class="muted t13">Controllo</span><b class="bd-f1">${f1(F1.pct)}%</b></div>`
      : `<div><span class="muted t13">Partenza</span><b class="bd-f1">${f1(F0.pct)}%</b></div>`}</div>
      ${F1 ? pill(`${dif(F1.pct - F0.pct)} punti${weeks > 0 ? ` in ${weeks} settimane` : ''}`, F1.pct <= F0.pct ? 'var(--good)' : 'var(--accent)') : ''}
      <p class="muted t11 mt8">${(F1 || F0).method} + formula di Siri · ${p.sex === 'F' ? 'donna' : 'uomo'}, ${age} anni</p></div>`;
    const w0 = c0.weightKg || p.weightKg, w1 = c1 && c1.weightKg;
    const line = (l, a, b, lower) => `<div class="bd-tr"><b class="grow">${l}</b>${b != null ? `<span class="muted t13">${f1(a)} →</span>` : ''}<b>${f1(b ?? a)} kg</b>${b != null ? `<b style="color:${(b - a < 0) === lower ? 'var(--good)' : 'var(--accent)'}">${dif(b - a)}</b>` : ''}</div>`;
    h += card(line('Peso', w0, w1 || null, true) + line('Massa grassa', w0 * F0.pct / 100, w1 && F1 ? w1 * F1.pct / 100 : null, true) + line('Massa magra', w0 * (1 - F0.pct / 100), w1 && F1 ? w1 * (1 - F1.pct / 100) : null, false), { cls: 'bd-mass' });
  }
  const changes = BODY_CIRC.map(pt => { const [a, b] = firstLast(c => c.circ[pt.key]); return a != null && b != null && Math.abs(b - a) >= 0.5 ? { pt, d: b - a, good: BODY_LOWER.includes(pt.key) ? b < a : b > a } : null; })
    .filter(Boolean).sort((x, y) => Math.abs(y.d) - Math.abs(x.d)).slice(0, 4);
  if (changes.length) {
    h += section('Cosa è cambiato') + `<div class="grid2">${changes.map(c => card(`<small class="muted t12">${c.pt.label}</small><b class="db" style="font-size:19px;color:${c.good ? 'var(--good)' : 'var(--accent)'}">${dif(c.d)} cm</b>`, { cls: 'm0' })).join('')}</div>`;
    const waist = changes.find(c => ['vita', 'pancia'].includes(c.pt.key)), grow = changes.find(c => ['bicipite', 'petto', 'cosciaMedia'].includes(c.pt.key) && c.good);
    const msg = waist && waist.good && grow ? 'Meno centimetri sul giro vita e più muscolo: stai perdendo grasso senza perdere massa.'
      : waist && waist.good ? 'Il giro vita scende: la direzione è quella giusta.' : grow ? 'Le misure crescono dove alleni: bene per la massa muscolare.' : '';
    if (msg) h += `<div class="row mt10 gap10"><img src="brand/lince-muso.png" alt="" class="bd-lynx"><p class="muted t13">${msg}</p></div>`;
  }
  return h + `<p class="muted t11 center mt14">Stima basata sulle pliche: errore tipico di ±3-4 punti. Conta l'andamento tra controlli fatti dalla stessa persona, nello stesso modo. Non è una valutazione medica.</p>
    <div class="sp24"></div><div class="ob-foot">${outBtn('Vedi tutte le misure', 'data-a="go" data-v="measures"', 'var(--text)')}</div></div>`;
};

Object.assign(actions, {
  mStart: el => { ui.mst = { mode: el.dataset.v === 'skin' ? 'skin?' : 'circ', idx: 0, values: {} }; go('mnew'); },
  mMode: el => { const v = el.dataset.v; if (v === 'done') { mSave(); ui.mst = null; go('bodyeval', true); return; } ui.mst.mode = v; ui.mst.idx = 0; render(); },
  mInc: el => {
    const inc = +el.dataset.v, cur = mReadInput() ?? 0, step = Math.abs(inc);
    const v = Math.max(0, Math.round((cur + inc) / step) * step);
    document.getElementById('m-val').value = f1(v).replace(',', '.');
  },
  mNext: () => { const v = mReadInput(); const st = mSteps(ui.mst.mode)[ui.mst.idx]; if (v != null) ui.mst.values[st.key] = v; mAdvance(); },
  mSkip: () => mAdvance(),
  skinQuick: el => { ui.skinQuick = el.dataset.v === '1'; render(); },
  delCheck: el => { const day = +el.dataset.v; if (!confirm('Eliminare il controllo del ' + fmtDate(day) + '?')) return; update(d => { d.bodyChecks = d.bodyChecks.filter(c => c.epochDay !== day); }); render(); }
});
