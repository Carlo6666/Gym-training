// KORE Training · figure viste di lato che eseguono gli esercizi.
// I dati (FIGURES) sono JSON puro: lo stesso file viene letto anche dall'app Android (assets/figures.json).
// Angoli assoluti dei segmenti in gradi: 0 = su, 90 = avanti (la figura guarda a destra), 180 = giù, 270 = indietro.
// a = posizione di partenza, b = posizione di arrivo; l'animazione va a → b → a.
// anchor: il punto che resta fermo ('ankle' in piedi, 'hand' alla sbarra, 'hip' seduti o sdraiati) e dove si trova.
// ka: accorciamento prospettico del braccio (1 = lunghezza piena) quando il braccio esce dal piano laterale.
// f*: angoli del braccio/gamba lontani quando sono diversi da quelli vicini.
// face: direzione del viso rispetto al busto (90 = avanti, 270 = verso il basso se sdraiati a pancia in giù).
// gear: attrezzi; i riferimenti 'hand', 'sh', 'hip', 'ankle', 'knee' indicano le articolazioni.
'use strict';

const FIGURES = {
  // ---------------------------------------------------------------- PETTO
  panca_piana: { work: ['chest', 'fore'], anchor: ['hip', 118, 142], a: { torso: 270, thigh: 100, shin: 175, upper: 0, fore: 0 }, b: { upper: 150, fore: 0 }, gear: [['bench', 36, 136, 150], ['bar', 'hand']] },
  panca_inclinata_bil: { work: ['chest', 'fore'], anchor: ['hip', 96, 150], a: { torso: 320, thigh: 95, shin: 180, upper: 0, fore: 0 }, b: { upper: 200, fore: 15 }, gear: [['seat', 96, 159], ['rest', 'hip', 320, 66], ['bar', 'hand']] },
  panca_inclinata_man: { work: ['chest', 'fore'], anchor: ['hip', 96, 150], a: { torso: 320, thigh: 95, shin: 180, upper: 0, fore: 0 }, b: { upper: 200, fore: 15 }, gear: [['seat', 96, 159], ['rest', 'hip', 320, 66], ['db', 'hand']] },
  panca_piana_man: { work: ['chest', 'fore'], anchor: ['hip', 118, 142], a: { torso: 270, thigh: 100, shin: 175, upper: 0, fore: 0 }, b: { upper: 150, fore: 0 }, gear: [['bench', 36, 136, 150], ['db', 'hand']] },
  dip: { work: ['chest', 'fore'], anchor: ['hand', 104, 112], a: { torso: 12, thigh: 192, shin: 236, upper: 176, fore: 180 }, b: { torso: 25, upper: 262, fore: 176 }, gear: [['post', 'hand'], ['knob', 'hand']] },
  chest_press: { work: ['chest', 'fore'], anchor: ['hip', 84, 150], a: { torso: 352, thigh: 95, shin: 180, upper: 200, fore: 90 }, b: { upper: 92, fore: 90 }, gear: [['seat', 84, 159], ['rest', 'hip', 352, 70], ['handle', 'hand']] },
  croci_cavi: { work: ['chest'], anchor: ['ankle', 96, 192], a: { torso: 14, thigh: 180, shin: 180, upper: 90, fore: 90, ka: 0.3 }, b: { ka: 1 }, gear: [['cable', 'hand', 40, 24], ['handle', 'hand']] },
  pec_deck: { work: ['chest'], anchor: ['hip', 92, 150], a: { torso: 0, thigh: 92, shin: 180, upper: 90, fore: 0, ka: 0.35 }, b: { ka: 1 }, gear: [['seat', 92, 159], ['rest', 'hip', 0, 78], ['upright', 'hand']], note: 'Dal lato le braccia si chiudono davanti al petto.' },
  croci_man: { work: ['chest'], anchor: ['hip', 96, 150], a: { torso: 320, thigh: 95, shin: 180, upper: 0, fore: 0 }, b: { upper: 340, fore: 340, ka: 0.4 }, gear: [['seat', 96, 159], ['rest', 'hip', 320, 66], ['db', 'hand']] },

  // ---------------------------------------------------------------- DORSO
  lat_machine: { work: ['upper', 'back'], anchor: ['hip', 92, 150], a: { torso: 348, thigh: 92, shin: 180, upper: 8, fore: 6 }, b: { torso: 342, upper: 176, fore: 20 }, gear: [['seat', 96, 159], ['kneepad'], ['cable', 'hand', 'hand', -18], ['longhandle', 'hand']] },
  trazioni: { work: ['upper', 'back'], anchor: ['hand', 100, -14], a: { torso: 0, thigh: 190, shin: 236, upper: 0, fore: 0 }, b: { torso: 8, thigh: 180, shin: 230, upper: 168, fore: 14 }, gear: [['pullbar', -14]] },
  stacco: { work: ['back', 'thigh'], anchor: ['ankle', 100, 192], a: { torso: 58, thigh: 116, shin: 198, upper: 180, fore: 180 }, b: { torso: 0, thigh: 180, shin: 180 }, gear: [['bar', 'hand']] },
  rematore_bil: { work: ['upper', 'back'], anchor: ['ankle', 100, 192], a: { torso: 72, thigh: 166, shin: 192, upper: 180, fore: 180 }, b: { upper: 236, fore: 176 }, gear: [['bar', 'hand']] },
  rematore_man: { work: ['upper', 'back'], anchor: ['ankle', 76, 192], a: { torso: 84, thigh: 172, shin: 186, upper: 180, fore: 180, fupper: 176, ffore: 180 }, b: { upper: 240, fore: 178 }, gear: [['bench', 118, 184, 160], ['db', 'hand']] },
  pulley: { work: ['upper', 'back'], anchor: ['hip', 70, 160], a: { torso: 14, thigh: 96, shin: 100, upper: 92, fore: 90 }, b: { torso: 354, upper: 196, fore: 86 }, gear: [['lowseat', 40, 104, 168], ['footplate', 'ankle'], ['cable', 'hand', 182, 'hand'], ['handle', 'hand']] },
  lat_stretta: { work: ['upper', 'back'], anchor: ['hip', 92, 150], a: { torso: 348, thigh: 92, shin: 180, upper: 10, fore: 8 }, b: { torso: 340, upper: 182, fore: 16 }, gear: [['seat', 96, 159], ['kneepad'], ['cable', 'hand', 'hand', -18], ['handle', 'hand']] },
  pullover_cavo: { work: ['back'], anchor: ['ankle', 92, 192], a: { torso: 42, thigh: 170, shin: 186, upper: 28, fore: 28 }, b: { upper: 162, fore: 162 }, gear: [['cable', 'hand', 190, -10], ['longhandle', 'hand']] },

  // ---------------------------------------------------------------- SPALLE
  military: { work: ['shoulder', 'fore'], anchor: ['ankle', 96, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 150, fore: 8 }, b: { upper: 2, fore: 0 }, gear: [['bar', 'hand']] },
  lento_man: { work: ['shoulder', 'fore'], anchor: ['hip', 92, 150], a: { torso: 0, thigh: 92, shin: 180, upper: 200, fore: 8 }, b: { upper: 2, fore: 0 }, gear: [['seat', 92, 159], ['rest', 'hip', 0, 74], ['db', 'hand']] },
  alzate_laterali: { work: ['shoulder'], anchor: ['ankle', 96, 192], a: { torso: 4, thigh: 180, shin: 180, upper: 180, fore: 180 }, b: { upper: 120, fore: 120, ka: 0.18 }, gear: [['db', 'hand']], note: 'Dal lato le braccia salgono verso l’esterno fino all’altezza delle spalle.' },
  alzate_cavo: { work: ['shoulder'], anchor: ['ankle', 96, 192], a: { torso: 4, thigh: 180, shin: 180, upper: 180, fore: 180 }, b: { upper: 120, fore: 120, ka: 0.18 }, gear: [['cable', 'hand', 70, 192], ['handle', 'hand']], note: 'Dal lato il braccio sale verso l’esterno fino all’altezza della spalla.' },
  alzate_post: { work: ['shoulder', 'back'], anchor: ['ankle', 90, 192], a: { torso: 78, thigh: 168, shin: 190, upper: 180, fore: 180 }, b: { upper: 180, fore: 180, ka: 0.2 }, gear: [['db', 'hand']], note: 'Dal lato le braccia si aprono verso l’esterno.' },
  face_pull: { work: ['shoulder', 'back'], anchor: ['ankle', 84, 192], a: { torso: 350, thigh: 186, shin: 180, upper: 84, fore: 86 }, b: { upper: 278, fore: 12 }, gear: [['cable', 'hand', 192, 'sh'], ['rope', 'hand']] },

  // ---------------------------------------------------------------- BICIPITI
  curl_bil: { work: ['fore'], anchor: ['ankle', 96, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 184, fore: 184 }, b: { fore: 28 }, gear: [['bar', 'hand']] },
  curl_man: { work: ['fore'], anchor: ['ankle', 96, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 184, fore: 184 }, b: { fore: 28 }, gear: [['db', 'hand']] },
  curl_inclinata: { work: ['fore'], anchor: ['hip', 96, 150], a: { torso: 325, thigh: 95, shin: 180, upper: 184, fore: 184 }, b: { fore: 40 }, gear: [['seat', 96, 159], ['rest', 'hip', 325, 66], ['db', 'hand']] },
  curl_scott: { work: ['fore'], anchor: ['hip', 80, 150], a: { torso: 14, thigh: 92, shin: 180, upper: 140, fore: 140 }, b: { fore: 24 }, gear: [['seat', 80, 159], ['scott', 'sh'], ['bar', 'hand']] },
  hammer: { work: ['fore'], anchor: ['ankle', 96, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 184, fore: 184 }, b: { fore: 28 }, gear: [['db', 'hand']] },
  curl_concentrato: { work: ['fore'], anchor: ['hip', 84, 150], a: { torso: 52, thigh: 92, shin: 180, upper: 172, fore: 180 }, b: { fore: 40 }, gear: [['seat', 84, 159], ['db', 'hand']] },

  // ---------------------------------------------------------------- TRICIPITI
  panca_stretta: { work: ['chest', 'fore'], anchor: ['hip', 118, 142], a: { torso: 270, thigh: 100, shin: 175, upper: 0, fore: 0 }, b: { upper: 158, fore: 2 }, gear: [['bench', 36, 136, 150], ['bar', 'hand']] },
  french_press: { work: ['fore'], anchor: ['hip', 112, 142], a: { torso: 270, thigh: 100, shin: 175, upper: 352, fore: 352 }, b: { fore: 232 }, gear: [['bench', 36, 136, 150], ['ez', 'hand']] },
  pushdown: { work: ['fore'], anchor: ['ankle', 92, 192], a: { torso: 8, thigh: 182, shin: 180, upper: 186, fore: 62 }, b: { fore: 176 }, gear: [['cable', 'hand', 120, -18], ['longhandle', 'hand']] },
  estensioni_sopra: { work: ['fore'], anchor: ['ankle', 104, 192], a: { torso: 24, thigh: 172, shin: 186, upper: 18, fore: 226 }, b: { fore: 22 }, gear: [['cable', 'hand', 30, 40], ['rope', 'hand']] },

  // ---------------------------------------------------------------- QUADRICIPITI
  squat: { work: ['thigh'], anchor: ['ankle', 100, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 210, fore: 30 }, b: { torso: 40, thigh: 100, shin: 206, upper: 236, fore: 64 }, gear: [['backbar', 'sh']] },
  pressa: { work: ['thigh'], anchor: ['hip', 84, 166], a: { torso: 300, thigh: 46, shin: 46, upper: 150, fore: 110 }, b: { thigh: 14, shin: 128 }, gear: [['sled', 'hip'], ['footplate45', 'ankle']] },
  hack_squat: { work: ['thigh'], anchor: ['ankle', 104, 192], a: { torso: 350, thigh: 180, shin: 180, upper: 0, fore: 160 }, b: { torso: 346, thigh: 100, shin: 214 }, gear: [['hackpad', 'sh']] },
  affondi: { work: ['thigh'], anchor: ['ankle', 120, 192], a: { torso: 0, thigh: 180, shin: 180, fthigh: 180, fshin: 180, upper: 182, fore: 182 }, b: { thigh: 98, shin: 182, fthigh: 206, fshin: 266 }, gear: [['db', 'hand']] },
  leg_extension: { work: ['thigh'], anchor: ['hip', 84, 150], a: { torso: 352, thigh: 92, shin: 182, upper: 170, fore: 120 }, b: { shin: 96 }, gear: [['seat', 84, 159], ['rest', 'hip', 352, 70], ['pad', 'ankle', 4, 0, 7]] },
  sissy: { work: ['thigh'], anchor: ['ankle', 96, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 90, fore: 90 }, b: { torso: 330, thigh: 128, shin: 232 } },

  // ---------------------------------------------------------------- FEMORALI
  stacco_rumeno: { work: ['back', 'thigh'], anchor: ['ankle', 100, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 180, fore: 180 }, b: { torso: 80, thigh: 170, shin: 186 }, gear: [['bar', 'hand']] },
  hip_thrust: { work: ['thigh'], anchor: ['ankle', 150, 192], a: { torso: 300, thigh: 58, shin: 172, upper: 200, fore: 120 }, b: { torso: 272, thigh: 98, shin: 176 }, gear: [['bench', 18, 64, 152], ['bar', 'hip']] },
  leg_curl: { work: ['shin', 'thigh'], face: 270, anchor: ['hip', 104, 142], a: { torso: 270, thigh: 90, shin: 90, upper: 200, fore: 260 }, b: { shin: 10 }, gear: [['bench', 42, 172, 151], ['pad', 'ankle', 2, -8, 6]] },

  // ---------------------------------------------------------------- POLPACCI
  calf_piedi: { work: ['shin'], anchor: ['ankle', 98, 184], a: { torso: 0, thigh: 180, shin: 180, upper: 180, fore: 180, toe: 110 }, b: { toe: 150, lift: 9 }, gear: [['step', 'ankle'], ['shoulderpad', 'sh']] },
  calf_seduto: { work: ['shin'], anchor: ['hip', 70, 150], a: { torso: 6, thigh: 92, shin: 180, upper: 150, fore: 100, toe: 110 }, b: { toe: 150, lift: 7 }, gear: [['seat', 70, 159], ['pad', 'knee', 0, -9, 7], ['step', 'ankle']] },

  // ---------------------------------------------------------------- ADDOME
  crunch_cavo: { work: ['abs'], anchor: ['knee', 104, 190], a: { torso: 12, thigh: 180, shin: 270, upper: 10, fore: 200 }, b: { torso: 112, upper: 100, fore: 280 }, gear: [['cable', 'hand', 'hand', -18], ['rope', 'hand']] },
  leg_raise: { work: ['abs'], anchor: ['hand', 100, -14], a: { torso: 0, thigh: 182, shin: 182, upper: 2, fore: 0 }, b: { torso: 352, thigh: 84, shin: 90 }, gear: [['pullbar', -14]] }
};

const KoreFig = (() => {
  const L = { torso: 52, neck: 10, thigh: 44, shin: 42, upper: 29, fore: 27 };
  const C = { skin: '#EBC9A6', skinB: '#C9A483', shirt: '#2E2836', shirtB: '#241F2B', shorts: '#4A3F55', hair: '#2A1E16', shoe: '#F6F1EA', work: '#FF7A30', workB: '#D9621F', metal: '#8F8797', dark: '#3A3342', gold: '#F2B544', cable: '#B9AEBD', floor: '#4A4052' };
  const rad = a => a * Math.PI / 180;
  const P = (p, a, l) => [p[0] + l * Math.sin(rad(a)), p[1] - l * Math.cos(rad(a))];
  const f1 = n => (Math.round(n * 10) / 10).toString();
  const seg = (p, q, w, c, op) => `<path d="M${f1(p[0])} ${f1(p[1])}L${f1(q[0])} ${f1(q[1])}" stroke="${c}" stroke-width="${w}" stroke-linecap="round"${op ? ` opacity="${op}"` : ''}/>`;

  function pose(f, k) {
    const q = {};
    for (const key in f.a) q[key] = f.a[key] + ((f.b[key] ?? f.a[key]) - f.a[key]) * k;
    for (const key in f.b) if (!(key in f.a)) q[key] = (key === 'ka' ? 1 : 0) + (f.b[key] - (key === 'ka' ? 1 : 0)) * k;
    return q;
  }

  function joints(f, k) {
    const q = pose(f, k);
    const ka = q.ka ?? 1;
    let hip = [0, 0];
    const lift = q.lift || 0;
    let sh = P(hip, q.torso, L.torso);
    let knee = P(hip, q.thigh, L.thigh), ankle = P(knee, q.shin, L.shin);
    const fknee = P(hip, q.fthigh ?? q.thigh, L.thigh), fankle = P(fknee, q.fshin ?? q.shin, L.shin);
    let el = P(sh, q.upper, L.upper * ka), hand = P(el, q.fore, L.fore * (ka < 1 ? 0.25 + 0.75 * ka : 1));
    const fel = P(sh, q.fupper ?? q.upper, L.upper * ka), fhand = P(fel, q.ffore ?? q.fore, L.fore * (ka < 1 ? 0.25 + 0.75 * ka : 1));
    const j = { q, hip, sh, knee, ankle, fknee, fankle, el, hand, fel, fhand };
    const [name, ax, ay] = f.anchor;
    const ref = j[name];
    const dx = ax - ref[0], dy = ay - ref[1] - lift;
    for (const key of ['hip', 'sh', 'knee', 'ankle', 'fknee', 'fankle', 'el', 'hand', 'fel', 'fhand']) j[key] = [j[key][0] + dx, j[key][1] + dy];
    j.neck = P(j.sh, q.torso, L.neck);
    j.head = P(j.sh, q.torso, L.neck + 10);
    j.toe = P(j.ankle, q.toe ?? (q.shin - 90), 13);
    j.ftoe = P(j.fankle, q.toe ?? ((q.fshin ?? q.shin) - 90), 13);
    return j;
  }

  const pt = (j, r) => typeof r === 'string' ? j[r] : null;
  function gear(g, j, front) {
    const [type, ...a] = g;
    const D = C.dark;
    const at = r => pt(j, r);
    switch (type) {
      case 'bench': return front ? '' : `<rect x="${a[0]}" y="${a[2]}" width="${a[1] - a[0]}" height="9" rx="4" fill="${D}"/><path d="M${a[0] + 10} ${a[2] + 9}V196M${a[1] - 10} ${a[2] + 9}V196" stroke="${D}" stroke-width="5"/>`;
      case 'seat': return front ? '' : `<rect x="${a[0] - 26}" y="${a[1]}" width="52" height="9" rx="4" fill="${D}"/><path d="M${a[0]} ${a[1] + 9}V196" stroke="${D}" stroke-width="6"/>`;
      case 'lowseat': return front ? '' : `<rect x="${a[0]}" y="${a[2]}" width="${a[1] - a[0]}" height="9" rx="4" fill="${D}"/><path d="M${a[0] + 12} ${a[2] + 9}V196M${a[1] - 12} ${a[2] + 9}V196" stroke="${D}" stroke-width="5"/>`;
      case 'rest': { if (front) return ''; const h = at(a[0]); const b0 = P([h[0], h[1] + 4], a[1] + 180, 6), b1 = P([h[0], h[1] + 4], a[1], a[2]); const o = P([0, 0], a[1] - 90, 14); return seg([b0[0] + o[0], b0[1] + o[1]], [b1[0] + o[0], b1[1] + o[1]], 10, D); }
      case 'kneepad': return front ? `<circle cx="${f1(j.knee[0] - 4)}" cy="${f1(j.knee[1] - 11)}" r="6" fill="${D}"/>` : '';
      case 'pad': { if (!front) return ''; const p = at(a[0]); return `<circle cx="${f1(p[0] + a[1])}" cy="${f1(p[1] + a[2])}" r="${a[3]}" fill="${D}"/>`; }
      case 'cable': { if (!front) return ''; const p = at(a[0]); const x = typeof a[1] === 'string' ? at(a[1])[0] : a[1]; const y = typeof a[2] === 'string' ? at(a[2])[1] : a[2]; return `<path d="M${f1(p[0])} ${f1(p[1])}L${f1(x)} ${f1(y)}" stroke="${C.cable}" stroke-width="1.6" stroke-dasharray="3 2"/><circle cx="${f1(x)}" cy="${f1(y)}" r="5" fill="${D}" stroke="${C.metal}" stroke-width="2"/>`; }
      case 'bar': { if (!front) return ''; const p = at(a[0]); return `<circle cx="${f1(p[0])}" cy="${f1(p[1])}" r="15" fill="${D}" stroke="${C.gold}" stroke-width="2"/><circle cx="${f1(p[0])}" cy="${f1(p[1])}" r="3" fill="${C.gold}"/>`; }
      case 'backbar': { if (!front) return ''; const p = P(at(a[0]), j.q.torso - 90, 7); return `<circle cx="${f1(p[0])}" cy="${f1(p[1])}" r="15" fill="${D}" stroke="${C.gold}" stroke-width="2"/><circle cx="${f1(p[0])}" cy="${f1(p[1])}" r="3" fill="${C.gold}"/>`; }
      case 'ez': { if (!front) return ''; const p = at(a[0]); return `<circle cx="${f1(p[0])}" cy="${f1(p[1])}" r="10" fill="${D}" stroke="${C.gold}" stroke-width="2"/><circle cx="${f1(p[0])}" cy="${f1(p[1])}" r="2.5" fill="${C.gold}"/>`; }
      case 'db': { if (!front) return ''; const p = at(a[0]); return `<g transform="translate(${f1(p[0])} ${f1(p[1])})"><rect x="-9" y="-2.5" width="18" height="5" rx="2" fill="${C.metal}"/><rect x="-12" y="-7" width="6" height="14" rx="2" fill="${D}"/><rect x="6" y="-7" width="6" height="14" rx="2" fill="${D}"/></g>`; }
      case 'handle': { if (!front) return ''; const p = at(a[0]); return `<rect x="${f1(p[0] - 7)}" y="${f1(p[1] - 3)}" width="14" height="6" rx="3" fill="${C.metal}"/>`; }
      case 'longhandle': { if (!front) return ''; const p = at(a[0]); return `<rect x="${f1(p[0] - 20)}" y="${f1(p[1] - 3)}" width="40" height="6" rx="3" fill="${C.metal}"/>`; }
      case 'rope': { if (!front) return ''; const p = at(a[0]); return `<path d="M${f1(p[0] - 6)} ${f1(p[1] + 7)}Q${f1(p[0])} ${f1(p[1] - 6)} ${f1(p[0] + 6)} ${f1(p[1] + 7)}" stroke="${C.gold}" stroke-width="3" fill="none"/>`; }
      case 'pullbar': return front ? `<path d="M40 ${a[0]}H160" stroke="${C.metal}" stroke-width="5" stroke-linecap="round"/>` : `<path d="M44 ${a[0]}V196M156 ${a[0]}V196" stroke="${D}" stroke-width="5"/>`;
      case 'post': { if (front) return ''; const p = at(a[0]); return `<path d="M${f1(p[0])} ${f1(p[1])}V196" stroke="${D}" stroke-width="6"/>`; }
      case 'knob': { if (!front) return ''; const p = at(a[0]); return `<circle cx="${f1(p[0])}" cy="${f1(p[1])}" r="5" fill="${C.metal}"/>`; }
      case 'upright': { if (!front) return ''; const p = at(a[0]); return `<rect x="${f1(p[0] - 3)}" y="${f1(p[1] - 16)}" width="7" height="30" rx="3" fill="${C.metal}"/>`; }
      case 'footplate': { if (front) return ''; const p = at(a[0]); return `<rect x="${f1(p[0] + 8)}" y="${f1(p[1] - 20)}" width="7" height="30" rx="3" fill="${D}"/>`; }
      case 'footplate45': { if (!front) return ''; const p = at(a[0]); const o = P(p, 45, 6), e1 = P(o, 315, 20), e2 = P(o, 135, 20); return seg(e1, e2, 7, C.metal); }
      case 'sled': { if (front) return ''; const h = at(a[0]); const b0 = P(h, 120, 14), b1 = P(h, 300, 66); return seg(b0, b1, 12, D) + `<path d="M${f1(b0[0])} ${f1(b0[1])}V196" stroke="${D}" stroke-width="6"/>`; }
      case 'hackpad': { if (front) return ''; const s = at(a[0]); const o = P([0, 0], j.q.torso - 90, 15); const b0 = P(j.hip, j.q.torso + 180, 6), b1 = P(s, j.q.torso, 8); return seg([b0[0] + o[0], b0[1] + o[1]], [b1[0] + o[0], b1[1] + o[1]], 10, D); }
      case 'shoulderpad': { if (!front) return ''; const s = at(a[0]); return `<rect x="${f1(s[0] - 10)}" y="${f1(s[1] - 9)}" width="20" height="8" rx="4" fill="${D}"/>`; }
      case 'scott': { if (front) return ''; const s = at(a[0]); const e0 = [s[0] + 6, s[1] + 4], e1 = P(e0, 140, 34); return seg(e0, e1, 9, D) + `<path d="M${f1(e1[0])} ${f1(e1[1])}V196" stroke="${D}" stroke-width="5"/>`; }
      case 'step': { if (front) return ''; const p = at(a[0]); return `<rect x="${f1(p[0] - 6)}" y="${f1(Math.max(p[1] + 4, 184))}" width="26" height="${f1(196 - Math.max(p[1] + 4, 184))}" rx="3" fill="${D}"/>`; }
      default: return '';
    }
  }

  function svg(id, k = 0, opts = {}) {
    const f = FIGURES[id]; if (!f) return '';
    const j = joints(f, k);
    const W = n => (f.work || []).includes(n);
    const g = f.gear || [];
    let s = '';
    if (!opts.thumb) s += `<path d="M8 196H192" stroke="${C.floor}" stroke-width="2"/>`;
    s += `<ellipse cx="${f1((j.ankle[0] + j.hip[0]) / 2)}" cy="196" rx="44" ry="4" fill="#000" opacity=".3"/>`;
    s += g.map(x => gear(x, j, false)).join('');
    const o = p => [p[0] - 4, p[1] - 1];
    const arm = W('upper') || W('shoulder');
    s += seg(o(j.sh), o(j.fel), 10, arm ? C.workB : C.skinB) + seg(o(j.fel), o(j.fhand), 9, W('fore') ? C.workB : C.skinB);
    s += seg(o(j.hip), o(j.fknee), 14, W('thigh') ? C.workB : C.shorts, W('thigh') ? 0 : 0.8) + seg(o(j.fknee), o(j.fankle), 11, W('shin') ? C.workB : C.skinB) + seg(o(j.fankle), o(j.ftoe), 8, '#CFC7BF');
    s += seg(j.hip, j.knee, 15, W('thigh') ? C.work : C.shorts) + seg(j.knee, j.ankle, 12, W('shin') ? C.work : C.skin) + seg(j.ankle, j.toe, 8, C.shoe);
    const t = j.q.torso;
    s += seg(j.hip, j.sh, 26, W('back') ? C.workB : C.shirt);
    s += seg(P(j.hip, t, 8), P(j.hip, t, 30), 21, W('back') ? C.work : W('abs') ? C.work : C.shirtB);
    if (W('chest')) s += seg(P(j.hip, t, 32), P(j.hip, t, 46), 15, C.work);
    s += seg(j.hip, P(j.hip, t, 7), 27, C.shorts);
    s += seg(j.sh, j.neck, 9, C.skin);
    const face = f.face ?? 90, c = j.head;
    const fc = P(c, t + face, 2.5), nose = P(c, t + face, 12.5), eye = P(P(c, t + face, 6.5), t, 2.5), ear = P(c, t + face, -2);
    s += `<circle cx="${f1(c[0])}" cy="${f1(c[1])}" r="12.5" fill="${C.hair}"/><circle cx="${f1(fc[0])}" cy="${f1(fc[1])}" r="10.5" fill="${C.skin}"/><circle cx="${f1(nose[0])}" cy="${f1(nose[1])}" r="2.4" fill="${C.skin}"/><circle cx="${f1(eye[0])}" cy="${f1(eye[1])}" r="1.5" fill="#1B1209"/><circle cx="${f1(ear[0])}" cy="${f1(ear[1])}" r="2.6" fill="${C.skinB}"/>`;
    if (W('shoulder')) s += `<circle cx="${f1(j.sh[0])}" cy="${f1(j.sh[1])}" r="8" fill="${C.work}"/>`;
    s += seg(j.sh, j.el, 11, arm ? C.work : C.skin) + seg(j.el, j.hand, 10, W('fore') ? C.work : C.skin);
    s += `<circle cx="${f1(j.hand[0])}" cy="${f1(j.hand[1])}" r="5" fill="${C.skin}"/>`;
    s += g.map(x => gear(x, j, true)).join('');
    let vb = '0 -26 200 230';
    if (opts.thumb) {
      const pts = [j.hip, j.sh, j.head, j.knee, j.ankle, j.toe, j.el, j.hand, j.fankle];
      const xs = pts.map(p => p[0]), ys = pts.map(p => p[1]);
      const x0 = Math.min(...xs) - 16, x1 = Math.max(...xs) + 16, y0 = Math.min(...ys) - 16, y1 = Math.max(...ys) + 12;
      const side = Math.max(x1 - x0, y1 - y0), cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
      vb = `${f1(cx - side / 2)} ${f1(cy - side / 2)} ${f1(side)} ${f1(side)}`;
    }
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${vb}" width="100%" height="100%" aria-hidden="true">${s}</svg>`;
  }

  // ciclo dell'animazione: 1 s di spinta/trazione, 0,3 s di pausa, 2 s di ritorno, 0,4 s fermo
  const CYCLE = 3.7;
  function phase(t) {
    t = ((t % CYCLE) + CYCLE) % CYCLE;
    const ease = x => (1 - Math.cos(x * Math.PI)) / 2;
    if (t < 1) return { k: ease(t), label: 'Esegui · 1 s' };
    if (t < 1.3) return { k: 1, label: 'Tieni' };
    if (t < 3.3) return { k: ease(1 - (t - 1.3) / 2), label: 'Torna · 2 s' };
    return { k: 0, label: 'Pronto' };
  }

  return { has: id => !!FIGURES[id], svg, phase, CYCLE, note: id => FIGURES[id]?.note || '' };
})();
