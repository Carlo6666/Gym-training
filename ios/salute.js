// KORE Training · Salute e attività su iPhone.
// La web app non può leggere Apple Salute né usare il Bluetooth (Apple lo consente solo alle app native):
// qui c'è la registrazione di camminata, corsa o bici con il GPS, con KORE aperta e lo schermo acceso.
// I percorsi restano su questo telefono (chiave separata, esclusa dal backup di KORE).
'use strict';

const HEALTH_KEY = 'kore_health';
const health = (() => { try { const h = JSON.parse(localStorage.getItem(HEALTH_KEY)); return h && Array.isArray(h.activities) ? h : { activities: [] }; } catch (e) { return { activities: [] }; } })();
const saveHealth = () => { try { localStorage.setItem(HEALTH_KEY, JSON.stringify(health)); } catch (e) { toast('Spazio di archiviazione non disponibile'); } };

const ACT = [['Camminata', 'walk', 'Inizia camminata'], ['Corsa', 'run', 'Inizia corsa'], ['Bici', 'bike', 'Inizia giro in bici']];
Object.assign(ICONS, {
  walk: '<circle cx="13" cy="4" r="2"/><path d="M10 21l2-7 2 3v4M12 14l-1-6-3 3v3M11 8l4 3h2"/>',
  run: '<circle cx="15" cy="4" r="2"/><path d="M6 21l3-6 3 2v4M9 15l2-6 4 3 3-1M11 9l-4 2-1 3"/>',
  bike: '<circle cx="6" cy="17" r="3.5"/><circle cx="18" cy="17" r="3.5"/><path d="M6 17l4-8h5l3 8M10 9l2 8"/>',
  pin: '<path d="M12 21s-7-6-7-11a7 7 0 0 1 14 0c0 5-7 11-7 11z"/><circle cx="12" cy="10" r="2.5"/>',
  heart: '<path d="M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.5A4 4 0 0 1 19 10c0 5.5-7 10-7 10z"/>',
  bt: '<path d="M7 7l10 10-5 4V3l5 4L7 17"/>',
  pause: '<path d="M8 5v14M16 5v14"/>', stopsq: '<rect x="6" y="6" width="12" height="12" rx="2" fill="currentColor"/>',
  play: '<path d="M7 4l13 8-13 8z" fill="currentColor"/>'
});

// ------------------------------------------------------------------ calcoli GPS (come HealthAggregations.gpsDetail su Android)
function haversine(a, b) {
  const R = 6371000, toR = x => x * Math.PI / 180;
  const dLat = toR(b.lat - a.lat), dLon = toR(b.lon - a.lon);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(toR(a.lat)) * Math.cos(toR(b.lat)) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h));
}
function gpsDetail(segments, maxAcc = 30, minStep = 3, maxV = 15) {
  let dist = 0, gain = 0, anyAlt = false, moving = 0, vmax = null, nextKm = 1000, lastSplit = 0;
  const route = [], splits = [];
  for (const seg of segments) {
    let last = null;
    for (const f of seg.filter(f => f.acc <= maxAcc)) {
      if (!last) { last = f; route.push({ lat: f.lat, lon: f.lon, gap: route.length > 0 }); continue; }
      const d = haversine(last, f), dt = Math.max(1, f.t - last.t);
      if (d < minStep) continue;
      const v = d / (dt / 1000);
      if (v > maxV) continue;
      while (dist + d >= nextKm) { const at = moving + dt * (nextKm - dist) / d; splits.push(Math.round((at - lastSplit) / 1000)); lastSplit = at; nextKm += 1000; }
      dist += d; moving += dt;
      if (dt >= 2000) vmax = Math.max(vmax || 0, v);
      if (last.alt != null && f.alt != null) { anyAlt = true; if (f.alt - last.alt > 1) gain += f.alt - last.alt; }
      route.push({ lat: f.lat, lon: f.lon }); last = f;
    }
  }
  return { dist, gain: anyAlt ? gain : null, moving, route, splits, vmax };
}

const kmStr = m => m == null ? '–' : (m / 1000).toFixed(2).replace('.', ',');
const kmhStr = v => v == null || v <= 0 ? '–' : (v * 3.6).toFixed(1).replace('.', ',');
const paceStr = (m, sec) => (m == null || m < 50 || sec <= 0) ? '–' : mmss(sec / (m / 1000));

function routeSvg(route, live) {
  const grid = `<pattern id="rg" width="26" height="26" patternUnits="userSpaceOnUse"><path d="M26 0H0V26" fill="none" stroke="#231B28"/></pattern>`;
  let inner = '';
  if (route.length >= 2) {
    const lat0 = route.reduce((a, p) => a + p.lat, 0) / route.length, kx = Math.cos(lat0 * Math.PI / 180);
    const xs = route.map(p => p.lon * kx), ys = route.map(p => p.lat);
    const minX = Math.min(...xs), maxY = Math.max(...ys);
    const w = Math.max(1e-6, Math.max(...xs) - minX), h = Math.max(1e-6, maxY - Math.min(...ys));
    const W = 322, H = 164, sc = Math.min(W / w, H / h), ox = 18 + (W - w * sc) / 2, oy = 18 + (H - h * sc) / 2;
    const pt = i => [ox + (xs[i] - minX) * sc, oy + (maxY - ys[i]) * sc].map(v => v.toFixed(1));
    const d = route.map((p, i) => (i === 0 || p.gap ? 'M' : 'L') + pt(i).join(' ')).join(' ');
    const [sx, sy] = pt(0), [ex, ey] = pt(route.length - 1);
    inner = `<path d="${d}" fill="none" stroke="#FF7A30" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/><circle cx="${sx}" cy="${sy}" r="6" fill="#7FD6A4"/>` +
      (live ? `<circle cx="${ex}" cy="${ey}" r="9" fill="#fff"/><circle cx="${ex}" cy="${ey}" r="6.5" fill="#FF7A30"/>` : `<circle cx="${ex}" cy="${ey}" r="6" fill="#FF7A30"/>`);
  } else inner = `<text x="179" y="105" text-anchor="middle" fill="#B9AEBD" font-size="13">${live ? 'In attesa del segnale GPS…' : 'Nessun percorso'}</text>`;
  return `<div class="hl-map"><svg viewBox="0 0 358 200" width="100%" height="100%"><defs>${grid}</defs><rect width="358" height="200" fill="url(#rg)"/>${inner}</svg></div>`;
}

// ------------------------------------------------------------------ registrazione
const rec = { on: false, type: 0, start: 0, pausedAt: null, pausedTotal: 0, segs: [[]], det: null, acc: null, speed: null, watch: null, lock: null, timer: null };
const recElapsed = () => ((rec.pausedAt || Date.now()) - rec.start - rec.pausedTotal) / 1000;

async function keepAwake() { try { if ('wakeLock' in navigator) rec.lock = await navigator.wakeLock.request('screen'); } catch (e) { /* non disponibile */ } }
document.addEventListener('visibilitychange', () => { if (rec.on && document.visibilityState === 'visible') keepAwake(); });

function recStart() {
  if (!('geolocation' in navigator)) { toast('Il GPS non è disponibile su questo dispositivo'); return; }
  Object.assign(rec, { on: true, start: Date.now(), pausedAt: null, pausedTotal: 0, segs: [[]], det: null, acc: null, speed: null });
  rec.watch = navigator.geolocation.watchPosition(p => {
    rec.acc = p.coords.accuracy;
    if (rec.pausedAt) return;
    rec.speed = p.coords.speed;
    rec.segs[rec.segs.length - 1].push({ t: p.timestamp, lat: p.coords.latitude, lon: p.coords.longitude, acc: p.coords.accuracy || 999, alt: p.coords.altitude });
    rec.det = gpsDetail(rec.segs);
  }, err => { if (err.code === 1) { toast('Permesso di posizione negato: attivalo in Impostazioni › Safari › Posizione'); } }, { enableHighAccuracy: true, maximumAge: 0, timeout: 20000 });
  keepAwake();
  rec.timer = setInterval(() => { if (route().name === 'attivita') render(); }, 1000);
  render();
}
function recStop(save) {
  if (rec.watch != null) navigator.geolocation.clearWatch(rec.watch);
  clearInterval(rec.timer);
  try { rec.lock && rec.lock.release(); } catch (e) { /* ignore */ }
  if (rec.pausedAt) { rec.pausedTotal += Date.now() - rec.pausedAt; rec.pausedAt = null; }
  const sec = recElapsed(); rec.on = false;
  if (!save) { render(); return; }
  if (sec < 30) { toast('Attività troppo breve (meno di 30 secondi): non salvata'); render(); return; }
  const d = gpsDetail(rec.segs);
  const a = { id: rec.start, type: ACT[rec.type][0], startMs: rec.start, endMs: rec.start + sec * 1000, distanceM: d.dist > 0 ? d.dist : null, elevationGainM: d.gain, maxSpeedMs: d.vmax, route: d.route, splitsSec: d.splits };
  health.activities = [...health.activities, a].slice(-200); saveHealth();
  go('attivitaDet/' + a.id, true);
}

VIEWS.attivita = () => {
  if (!rec.on) {
    return topBar('Nuova attività') + `<div class="pad"><div class="section"><span>Che attività fai?</span></div>
      <div class="hl-types">${ACT.map(([l, ic], i) => `<button class="${i === rec.type ? 'on' : ''}" data-a="actType" data-v="${i}">${icon(ic)}<b>${l}</b></button>`).join('')}</div>
      <div class="section"><span>Cosa misuro</span></div>
      ${card(`<div class="hl-li"><span class="hl-ic">${icon('pin')}</span><div class="grow"><b>GPS: distanza e percorso</b><p class="muted t12">Velocità, ritmo, dislivello</p></div>${pill('Attivo', 'var(--good)')}</div>
        <div class="hl-li"><span class="hl-ic muted">${icon('walk')}</span><div class="grow"><b>Passi</b><p class="muted t12">Non disponibili nella web app</p></div>${pill('No', 'var(--muted)')}</div>
        <div class="hl-li"><span class="hl-ic muted">${icon('heart')}</span><div class="grow"><b>Battito</b><p class="muted t12">Serve l'app KORE per iPhone</p></div>${pill('In arrivo', 'var(--muted)')}</div>`)}
      <p class="hl-note">Tieni KORE aperta e lo schermo acceso: su iPhone la web app non può registrare a schermo spento. Il percorso resta solo su questo telefono.</p>
      ${actList()}<div class="sp24"></div>
      <div class="ob-foot"><button class="ob-cta" data-a="actStart">${icon('play')} ${ACT[rec.type][2]}</button></div></div>`;
  }
  const sec = recElapsed(), d = rec.det, paused = !!rec.pausedAt;
  const gpsLbl = rec.acc == null ? 'cerco il GPS' : rec.acc <= 15 ? 'GPS buono' : rec.acc <= 30 ? 'GPS discreto' : 'GPS debole';
  return `<div class="pad hl-live"><div class="row mt10 mb10"><span class="hl-rec${paused ? ' p' : ''}">${paused ? 'IN PAUSA' : '● REGISTRAZIONE'}</span><span class="grow"></span><span class="muted t13">${ACT[rec.type][0]} · ${gpsLbl}</span></div>
    ${routeSvg(d ? d.route : [], true)}
    <div class="center mv10"><span class="muted t13">Tempo</span><div class="hl-time">${mmss(sec)}</div></div>
    <div class="hl-grid"><div><small>Distanza</small><b>${kmStr(d && d.dist)}</b><span>km</span></div><div><small>Ritmo</small><b>${paceStr(d && d.dist, sec)}</b><span>/km</span></div>
      <div><small>Velocità</small><b>${paused ? '–' : kmhStr(rec.speed)}</b><span>km/h</span></div><div><small>Dislivello</small><b>${d && d.gain != null ? '+' + Math.round(d.gain) : '–'}</b><span>m</span></div></div>
    <div class="hl-btns"><button class="out-btn" data-a="actPause">${icon(paused ? 'play' : 'pause')} ${paused ? 'Riprendi' : 'Pausa'}</button><button class="hl-stop" data-a="actStop">${icon('stopsq')} Fine</button></div>
    <button class="link-btn" data-a="actCancel">Annulla senza salvare</button></div>`;
};

function actList() {
  const acts = [...health.activities].sort((a, b) => b.startMs - a.startMs).slice(0, 20);
  if (!acts.length) return '';
  return section('Attività registrate') + acts.map(a => card(`<div class="row"><div class="grow"><b>${a.type} · ${fmtDate(epochDayOf(a.startMs))} ${new Date(a.startMs).toTimeString().slice(0, 5)}</b>
    <p class="muted t12">${[Math.round((a.endMs - a.startMs) / 60000) + ' min', a.distanceM ? kmStr(a.distanceM) + ' km' : null].filter(Boolean).join(' · ')}</p></div><span class="muted">${icon('right')}</span></div>`,
    { action: `data-a="go" data-v="attivitaDet/${a.id}"`, cls: 'mv5' })).join('');
}

VIEWS.attivitaDet = id => {
  const a = health.activities.find(x => String(x.id) === String(id));
  if (!a) return topBar('Attività') + '<div class="pad"><p class="muted">Attività non trovata.</p></div>';
  const sec = (a.endMs - a.startMs) / 1000;
  const t = (l, v, u) => `<div><small>${l}</small><b>${v}</b><span>${u}</span></div>`;
  let h = topBar(a.type, `<button class="icon-btn" data-a="actDel" data-v="${a.id}" aria-label="Elimina">${icon('close')}</button>`) + `<div class="pad"><p class="muted t13 mb8">${fmtDate(epochDayOf(a.startMs))} · ${new Date(a.startMs).toTimeString().slice(0, 5)}</p>`;
  if (a.route && a.route.length >= 2) h += routeSvg(a.route, false);
  h += `<div class="hl-grid g3 mt10">${t('Distanza', kmStr(a.distanceM), 'km')}${t('Tempo', mmss(sec), '')}${t('Ritmo medio', paceStr(a.distanceM, sec), '/km')}${t('Velocità max', kmhStr(a.maxSpeedMs), 'km/h')}${t('Dislivello', a.elevationGainM != null ? '+' + Math.round(a.elevationGainM) : '–', 'm')}${t('Passi', '–', '')}</div>`;
  if (a.splitsSec && a.splitsSec.length) {
    const best = Math.min(...a.splitsSec), worst = Math.max(...a.splitsSec);
    h += section('Tempi per chilometro') + card(a.splitsSec.map((s, i) => `<div class="hl-split"><span class="muted">km ${i + 1}</span><i><b style="width:${worst === best ? 85 : 55 + 45 * (worst - s) / (worst - best)}%"></b></i><b>${mmss(s)}</b></div>`).join(''));
  }
  return h + `<p class="muted t12 center mt10">GPS del telefono · salvato solo su questo telefono</p><div class="sp24"></div></div>`;
};

VIEWS.salute = () => topBar('Salute e attività') + `<div class="pad"><div class="center mv10"><img src="brand/lince-muso.png" alt="" class="hl-lynx"></div>
  ${card(`<div class="hl-li"><span class="hl-ic muted">${icon('heart')}</span><div class="grow"><b>Apple Salute e Apple Watch</b><p class="muted t12">Non disponibili nella web app</p></div>${pill('Non disponibile', 'var(--muted)')}</div>
    <p class="muted t13 mt6">Apple consente di leggere Salute e i sensori Bluetooth solo alle app installate dall'App Store. Arriveranno con l'app KORE per iPhone.</p>`)}
  ${card(`<div class="hl-li"><span class="hl-ic">${icon('pin')}</span><div class="grow"><b>Camminata o corsa con GPS</b><p class="muted t12">Distanza, ritmo e percorso</p></div>${pill('Disponibile', 'var(--good)')}</div>
    <p class="muted t13 mt6">Funziona tenendo KORE aperta e lo schermo acceso. I passi non sono disponibili nella web app.</p>`)}
  ${card(`<div class="hl-li"><span class="hl-ic muted">${icon('bt')}</span><div class="grow"><b>Fascia cardio Bluetooth</b><p class="muted t12">Solo con l'app per iPhone</p></div>${pill('In arrivo', 'var(--muted)')}</div>`)}
  ${actList()}
  ${health.activities.length ? `<button class="link-btn mt10" data-a="healthWipe" style="color:var(--bad)">Cancella tutti i dati salute</button>` : ''}
  <div class="sp24"></div><div class="ob-foot"><button class="ob-cta" data-a="go" data-v="attivita">${icon('play')} Registra con il GPS</button></div></div>`;

/** Scheda della Home: attività registrate oggi con il GPS. */
function todayActivityCard() {
  const today = epochDayOf(Date.now());
  const acts = health.activities.filter(a => epochDayOf(a.startMs) === today);
  const dist = acts.reduce((s, a) => s + (a.distanceM || 0), 0), min = acts.reduce((s, a) => s + (a.endMs - a.startMs) / 60000, 0);
  return `<button class="hl-today" data-a="go" data-v="salute"><div class="row"><b class="grow">Attività di oggi</b><span class="muted">${icon('right')}</span></div>
    <div class="hl-tg"><div><small>${icon('pin')} Distanza</small><b>${acts.length ? (dist / 1000).toFixed(1).replace('.', ',') : '–'}</b><span>km</span></div><div><small>${icon('walk')} Attività</small><b>${acts.length ? Math.round(min) : '–'}</b><span>min</span></div></div>
    <p class="muted t11">${acts.length ? acts.length + (acts.length === 1 ? ' attività' : ' attività') + ' con il GPS oggi' : 'Registra una camminata o una corsa con il GPS'}</p></button>`;
}

Object.assign(actions, {
  actType: el => { rec.type = +el.dataset.v; render(); },
  actStart: () => recStart(),
  actPause: () => { if (rec.pausedAt) { rec.pausedTotal += Date.now() - rec.pausedAt; rec.pausedAt = null; rec.segs.push([]); } else { rec.pausedAt = Date.now(); rec.speed = null; } render(); },
  actStop: () => recStop(true),
  actCancel: () => { if (confirm('Annullare l\'attività senza salvarla?')) recStop(false); },
  actDel: el => { if (!confirm('Eliminare questa attività? Percorso e dati vengono cancellati da questo telefono.')) return; health.activities = health.activities.filter(a => String(a.id) !== el.dataset.v); saveHealth(); go('salute', true); },
  healthWipe: () => { if (!confirm('Cancellare tutti i dati salute da questo telefono?')) return; health.activities = []; saveHealth(); render(); }
});
