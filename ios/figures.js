// KORE Training · figure viste di lato che eseguono gli esercizi.
// I dati (FIGURES) sono JSON puro: lo stesso file viene letto anche dall'app Android (assets/figures.json).
// Angoli assoluti dei segmenti in gradi: 0 = su, 90 = avanti (la figura guarda a destra), 180 = giù, 270 = indietro.
// a = posizione di partenza, b = posizione di arrivo; l'animazione va a → b → a.
// m (facoltativa): posizione a metà movimento; la traiettoria passa per m con una curva morbida (es. nello stacco le ginocchia si distendono prima delle anche).
// work: muscoli che lavorano, illuminati in arancione: chest, back, lowback, shoulder, biceps, triceps, forearm, abs, quads, hams, glutes, calves.
// cue: punti di attenzione in rosso: 'spine' (schiena neutra), 'knee' (ginocchio in linea con il piede).
// bal: 'hand' o 'bar': l'inclinazione del busto viene calcolata perché manubrio/bilanciere resti sopra il centro del piede.
// anchor: il punto che resta fermo ('ankle' in piedi, 'hand' alla sbarra, 'hip' seduti o sdraiati) e dove si trova.
// ka: accorciamento prospettico del braccio (1 = lunghezza piena) quando il braccio esce dal piano laterale.
// f*: angoli del braccio/gamba lontani quando sono diversi da quelli vicini.
// face: direzione del viso rispetto al busto (90 = avanti, 270 = verso il basso se sdraiati a pancia in giù).
// gear: attrezzi; i riferimenti 'hand', 'sh', 'hip', 'ankle', 'knee' indicano le articolazioni.
'use strict';

const FIGURES = {
  // ---------------------------------------------------------------- PETTO
  panca_piana: { work: ['chest', 'triceps'], anchor: ['hip', 118, 142], a: { torso: 270, thigh: 100, shin: 175, upper: 0, fore: 0 }, b: { upper: 118, fore: 0 }, gear: [['bench', 36, 136, 150], ['bar', 'hand']] },
  panca_inclinata_bil: { work: ['chest', 'shoulder', 'triceps'], anchor: ['hip', 96, 150], a: { torso: 320, thigh: 95, shin: 180, upper: 0, fore: 0 }, b: { upper: 200, fore: 15 }, gear: [['seat', 96, 159], ['rest', 'hip', 320, 66], ['bar', 'hand']] },
  panca_inclinata_man: { work: ['chest', 'shoulder', 'triceps'], anchor: ['hip', 96, 150], a: { torso: 320, thigh: 95, shin: 180, upper: 0, fore: 0 }, b: { upper: 200, fore: 15 }, gear: [['seat', 96, 159], ['rest', 'hip', 320, 66], ['db', 'hand']] },
  panca_piana_man: { work: ['chest', 'triceps'], anchor: ['hip', 118, 142], a: { torso: 270, thigh: 100, shin: 175, upper: 0, fore: 0 }, b: { upper: 118, fore: 0 }, gear: [['bench', 36, 136, 150], ['db', 'hand']] },
  dip: { work: ['chest', 'triceps'], anchor: ['hand', 104, 112], a: { torso: 12, thigh: 192, shin: 236, upper: 176, fore: 180 }, b: { torso: 25, upper: 262, fore: 176 }, gear: [['post', 'hand'], ['knob', 'hand']] },
  chest_press: { work: ['chest', 'triceps'], anchor: ['hip', 84, 150], a: { torso: 352, thigh: 95, shin: 180, upper: 200, fore: 90 }, b: { upper: 92, fore: 90 }, gear: [['seat', 84, 159], ['rest', 'hip', 352, 70], ['handle', 'hand']] },
  croci_cavi: { work: ['chest'], anchor: ['ankle', 96, 192], a: { torso: 14, thigh: 180, shin: 180, upper: 90, fore: 90, ka: 0.3 }, b: { ka: 1 }, gear: [['cable', 'hand', 40, 24], ['handle', 'hand']] },
  pec_deck: { work: ['chest'], anchor: ['hip', 92, 150], a: { torso: 0, thigh: 92, shin: 180, upper: 90, fore: 0, ka: 0.35 }, b: { ka: 1 }, gear: [['seat', 92, 159], ['rest', 'hip', 0, 78], ['upright', 'hand']], note: 'Dal lato le braccia si chiudono davanti al petto.' },
  croci_man: { work: ['chest'], anchor: ['hip', 96, 150], a: { torso: 320, thigh: 95, shin: 180, upper: 0, fore: 0 }, b: { upper: -20, fore: -20, ka: 0.4 }, gear: [['seat', 96, 159], ['rest', 'hip', 320, 66], ['db', 'hand']] },

  // ---------------------------------------------------------------- DORSO
  lat_machine: { work: ['back', 'biceps'], anchor: ['hip', 92, 150], a: { torso: 348, thigh: 92, shin: 180, upper: 8, fore: 6 }, b: { torso: 342, upper: 176, fore: 20 }, gear: [['seat', 96, 159], ['kneepad'], ['cable', 'hand', 'hand', -18], ['longhandle', 'hand']] },
  trazioni: { work: ['back', 'biceps'], anchor: ['hand', 100, -14], a: { torso: 0, thigh: 190, shin: 236, upper: 0, fore: 0 }, b: { torso: 8, thigh: 180, shin: 230, upper: 168, fore: 14 }, gear: [['pullbar', -14]] },
  stacco: { cue: ['spine'], work: ['lowback', 'glutes', 'hams', 'quads'], anchor: ['ankle', 100, 192], a: { torso: 62, thigh: 112, shin: 202, upper: 192, fore: 192 }, m: { torso: 40, thigh: 160, shin: 184, upper: 186, fore: 186 }, b: { torso: 0, thigh: 180, shin: 180, upper: 180, fore: 180 }, gear: [['bar', 'hand']] },
  rematore_bil: { cue: ['spine'], work: ['back', 'biceps'], anchor: ['ankle', 100, 192], a: { torso: 72, thigh: 166, shin: 192, upper: 180, fore: 180 }, b: { upper: 236, fore: 176 }, gear: [['bar', 'hand']] },
  rematore_man: { cue: ['spine'], work: ['back', 'biceps'], anchor: ['ankle', 76, 192], a: { torso: 84, thigh: 172, shin: 186, upper: 180, fore: 180, fupper: 176, ffore: 180 }, b: { upper: 240, fore: 178 }, gear: [['bench', 118, 184, 160], ['db', 'hand']] },
  pulley: { cue: ['spine'], work: ['back', 'biceps'], anchor: ['hip', 70, 160], a: { torso: 14, thigh: 96, shin: 100, upper: 92, fore: 90 }, b: { torso: -6, upper: 196, fore: 86 }, gear: [['lowseat', 40, 104, 168], ['footplate', 'ankle'], ['cable', 'hand', 182, 'hand'], ['handle', 'hand']] },
  lat_stretta: { work: ['back', 'biceps'], anchor: ['hip', 92, 150], a: { torso: 348, thigh: 92, shin: 180, upper: 10, fore: 8 }, b: { torso: 340, upper: 182, fore: 16 }, gear: [['seat', 96, 159], ['kneepad'], ['cable', 'hand', 'hand', -18], ['handle', 'hand']] },
  pullover_cavo: { work: ['back'], anchor: ['ankle', 92, 192], a: { torso: 42, thigh: 170, shin: 186, upper: 28, fore: 28 }, b: { upper: 162, fore: 162 }, gear: [['cable', 'hand', 190, -10], ['longhandle', 'hand']] },

  // ---------------------------------------------------------------- SPALLE
  military: { work: ['shoulder', 'triceps'], anchor: ['ankle', 96, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 150, fore: 8 }, b: { upper: 2, fore: 0 }, gear: [['bar', 'hand']] },
  lento_man: { work: ['shoulder', 'triceps'], anchor: ['hip', 92, 150], a: { torso: 0, thigh: 92, shin: 180, upper: 200, fore: 8 }, b: { upper: 2, fore: 0 }, gear: [['seat', 92, 159], ['rest', 'hip', 0, 74], ['db', 'hand']] },
  alzate_laterali: { work: ['shoulder'], anchor: ['ankle', 96, 192], a: { torso: 4, thigh: 180, shin: 180, upper: 180, fore: 180 }, b: { upper: 120, fore: 120, ka: 0.18 }, gear: [['db', 'hand']], note: 'Dal lato le braccia salgono verso l’esterno fino all’altezza delle spalle.' },
  alzate_cavo: { work: ['shoulder'], anchor: ['ankle', 96, 192], a: { torso: 4, thigh: 180, shin: 180, upper: 180, fore: 180 }, b: { upper: 120, fore: 120, ka: 0.18 }, gear: [['cable', 'hand', 70, 192], ['handle', 'hand']], note: 'Dal lato il braccio sale verso l’esterno fino all’altezza della spalla.' },
  alzate_post: { work: ['shoulder', 'back'], anchor: ['ankle', 90, 192], a: { torso: 78, thigh: 168, shin: 190, upper: 180, fore: 180 }, b: { upper: 180, fore: 180, ka: 0.2 }, gear: [['db', 'hand']], note: 'Dal lato le braccia si aprono verso l’esterno.' },
  face_pull: { work: ['shoulder', 'back'], anchor: ['ankle', 84, 192], a: { torso: 350, thigh: 186, shin: 180, upper: 84, fore: 86 }, m: { upper: 30, fore: 60, ka: 0.5 }, b: { upper: -82, fore: 12 }, gear: [['cable', 'hand', 192, 'sh'], ['rope', 'hand']] },

  // ---------------------------------------------------------------- BICIPITI
  curl_bil: { work: ['biceps'], anchor: ['ankle', 96, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 184, fore: 184 }, b: { fore: 28 }, gear: [['bar', 'hand']] },
  curl_man: { work: ['biceps'], anchor: ['ankle', 96, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 184, fore: 184 }, b: { fore: 28 }, gear: [['db', 'hand']] },
  curl_inclinata: { work: ['biceps'], anchor: ['hip', 96, 150], a: { torso: 325, thigh: 95, shin: 180, upper: 184, fore: 184 }, b: { fore: 40 }, gear: [['seat', 96, 159], ['rest', 'hip', 325, 66], ['db', 'hand']] },
  curl_scott: { work: ['biceps'], anchor: ['hip', 80, 150], a: { torso: 14, thigh: 92, shin: 180, upper: 140, fore: 140 }, b: { fore: 24 }, gear: [['seat', 80, 159], ['scott', 'sh'], ['bar', 'hand']] },
  hammer: { work: ['biceps', 'forearm'], anchor: ['ankle', 96, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 184, fore: 184 }, b: { fore: 28 }, gear: [['db', 'hand']] },
  curl_concentrato: { work: ['biceps'], anchor: ['hip', 84, 150], a: { torso: 52, thigh: 92, shin: 180, upper: 172, fore: 180 }, b: { fore: 40 }, gear: [['seat', 84, 159], ['db', 'hand']] },

  // ---------------------------------------------------------------- TRICIPITI
  panca_stretta: { work: ['triceps', 'chest'], anchor: ['hip', 118, 142], a: { torso: 270, thigh: 100, shin: 175, upper: 0, fore: 0 }, b: { upper: 128, fore: 4 }, gear: [['bench', 36, 136, 150], ['bar', 'hand']] },
  french_press: { work: ['triceps'], anchor: ['hip', 112, 142], a: { torso: 270, thigh: 100, shin: 175, upper: 352, fore: 352 }, b: { fore: 232 }, gear: [['bench', 36, 136, 150], ['ez', 'hand']] },
  pushdown: { work: ['triceps'], anchor: ['ankle', 92, 192], a: { torso: 8, thigh: 182, shin: 180, upper: 186, fore: 62 }, b: { fore: 176 }, gear: [['cable', 'hand', 120, -18], ['longhandle', 'hand']] },
  estensioni_sopra: { work: ['triceps'], anchor: ['ankle', 104, 192], a: { torso: 24, thigh: 172, shin: 186, upper: 18, fore: 226 }, b: { fore: 382 }, gear: [['cable', 'hand', 30, 40], ['rope', 'hand']] },

  // ---------------------------------------------------------------- QUADRICIPITI
  squat: { bal: 'bar', cue: ['spine', 'knee'], work: ['quads', 'glutes'], anchor: ['ankle', 100, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 210, fore: 30 }, b: { torso: 40, thigh: 100, shin: 206, upper: 236, fore: 64 }, gear: [['backbar', 'sh']] },
  pressa: { cue: ['knee'], work: ['quads', 'glutes'], anchor: ['hip', 84, 166], a: { torso: 300, thigh: 46, shin: 46, upper: 150, fore: 110 }, b: { thigh: 14, shin: 128 }, gear: [['sled', 'hip'], ['footplate45', 'ankle']] },
  hack_squat: { cue: ['knee'], work: ['quads'], anchor: ['ankle', 104, 192], a: { torso: 350, thigh: 180, shin: 180, upper: 0, fore: 160 }, b: { torso: 346, thigh: 100, shin: 214 }, gear: [['hackpad', 'sh']] },
  affondi: { cue: ['knee'], work: ['quads', 'glutes'], anchor: ['ankle', 120, 192], a: { torso: 0, thigh: 180, shin: 180, fthigh: 180, fshin: 180, upper: 182, fore: 182 }, b: { thigh: 98, shin: 182, fthigh: 206, fshin: 266 }, gear: [['db', 'hand']] },
  leg_extension: { work: ['quads'], anchor: ['hip', 84, 150], a: { torso: 352, thigh: 92, shin: 182, upper: 170, fore: 120 }, b: { shin: 96 }, gear: [['seat', 84, 159], ['rest', 'hip', 352, 70], ['pad', 'ankle', 4, 0, 7]] },
  sissy: { work: ['quads'], anchor: ['ankle', 96, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 90, fore: 90 }, b: { torso: -30, thigh: 128, shin: 232 } },

  // ---------------------------------------------------------------- FEMORALI
  stacco_rumeno: { cue: ['spine'], work: ['hams', 'glutes', 'lowback'], anchor: ['ankle', 100, 192], a: { torso: 0, thigh: 180, shin: 180, upper: 180, fore: 180 }, b: { torso: 72, thigh: 150, shin: 176, upper: 200, fore: 200 }, gear: [['bar', 'hand']] },
  hip_thrust: { work: ['glutes', 'hams'], anchor: ['ankle', 150, 192], a: { torso: 300, thigh: 58, shin: 172, upper: 200, fore: 120 }, b: { torso: 272, thigh: 98, shin: 176 }, gear: [['bench', 18, 64, 152], ['bar', 'hip']] },
  leg_curl: { work: ['hams'], face: 270, anchor: ['hip', 104, 142], a: { torso: 270, thigh: 90, shin: 90, upper: 200, fore: 260 }, b: { shin: 10 }, gear: [['bench', 42, 172, 151], ['pad', 'ankle', 2, -8, 6]] },

  // ---------------------------------------------------------------- POLPACCI
  calf_piedi: { work: ['calves'], anchor: ['ankle', 98, 184], a: { torso: 0, thigh: 180, shin: 180, upper: 180, fore: 180, toe: 110 }, b: { toe: 150, lift: 9 }, gear: [['step', 'ankle'], ['shoulderpad', 'sh']] },
  calf_seduto: { work: ['calves'], anchor: ['hip', 70, 150], a: { torso: 6, thigh: 92, shin: 180, upper: 150, fore: 100, toe: 110 }, b: { toe: 150, lift: 7 }, gear: [['seat', 70, 159], ['pad', 'knee', 0, -9, 7], ['step', 'ankle']] },

  // ---------------------------------------------------------------- ADDOME
  crunch_cavo: { work: ['abs'], anchor: ['knee', 104, 190], a: { torso: 12, thigh: 180, shin: 270, upper: 10, fore: 200 }, b: { torso: 112, upper: 100, fore: 280 }, gear: [['cable', 'hand', 'hand', -18], ['rope', 'hand']] },
  leg_raise: { work: ['abs'], anchor: ['hand', 100, -14], a: { torso: 0, thigh: 182, shin: 182, upper: 2, fore: 0 }, b: { torso: -8, thigh: 84, shin: 90 }, gear: [['pullbar', -14]] }
};

const KoreFig = (() => {
  const L = { torso: 52, neck: 10, thigh: 44, shin: 42, upper: 31, fore: 31 };
  // manichino anatomico grigio (écorché), pantaloncini e scarpe neri, muscoli che lavorano in arancione luminoso, punti di attenzione in rosso
  const C = {
    S: ['#A9AAB1', '#E3E4E9'], SF: ['#74757D', '#A0A1A9'], W: ['#F0682A', '#FFC08A'], WF: ['#B4501F', '#E8874F'],
    SH: ['#141417', '#2E2E35'], SHF: ['#0C0C0E', '#1C1C21'], SHOE: ['#1B1B1F', '#3A3A42'], SHOEF: ['#111114', '#26262C'], SOLE: ['#E9E9EC', '#FFFFFF'],
    line: '#6E6F77', detail: '#6C6D75', glow: '#FF7A30', cue: '#FF3B30',
    metal: '#B4B6BE', dark: '#2A2B31', gold: '#F2B544', cable: '#9EA0A8', floor: '#2E2E35'
  };
  const rad = a => a * Math.PI / 180;
  const P = (p, a, l) => [p[0] + l * Math.sin(rad(a)), p[1] - l * Math.cos(rad(a))];
  const add = (p, q) => [p[0] + q[0], p[1] + q[1]];
  const f1 = n => (Math.round(n * 10) / 10).toString();
  const seg = (p, q, w, c, op) => `<path d="M${f1(p[0])} ${f1(p[1])}L${f1(q[0])} ${f1(q[1])}" stroke="${c}" stroke-width="${w}" stroke-linecap="round"${op ? ` opacity="${op}"` : ''}/>`;
  const norm = a => { a = ((a % 360) + 360) % 360; return a > 180 ? a - 360 : a; };
  const clamp = (x, lo, hi) => Math.max(lo, Math.min(hi, x));

  // ---------------------------------------------------------------- pose
  // a = partenza, b = arrivo, m (facoltativa) = posizione a metà movimento: la traiettoria è una curva morbida che passa per m.
  const DEF = key => key === 'ka' ? 1 : 0;
  function pose(f, k) {
    const q = {}, m = f.m || {};
    const keys = new Set([...Object.keys(f.a), ...Object.keys(f.b), ...Object.keys(m)]);
    for (const key of keys) {
      const va = f.a[key] ?? DEF(key), vb = f.b[key] ?? va;
      if (key in m) { const c = 2 * m[key] - (va + vb) / 2; q[key] = (1 - k) * (1 - k) * va + 2 * k * (1 - k) * c + k * k * vb; }
      else q[key] = va + (vb - va) * k;
    }
    return q;
  }

  const NOGROUND = new Set(['step', 'footplate', 'footplate45', 'pullbar', 'sled']);
  function chain(f, q, torso) {
    const ka = q.ka ?? 1;
    const hip = [0, 0];
    const sh = P(hip, torso, L.torso);
    const knee = P(hip, q.thigh, L.thigh), ankle = P(knee, q.shin, L.shin);
    const fknee = P(hip, q.fthigh ?? q.thigh, L.thigh), fankle = P(fknee, q.fshin ?? q.shin, L.shin);
    const foreL = L.fore * (ka < 1 ? 0.25 + 0.75 * ka : 1);
    const el = P(sh, q.upper, L.upper * ka), hand = P(el, q.fore, foreL);
    const fel = P(sh, q.fupper ?? q.upper, L.upper * ka), fhand = P(fel, q.ffore ?? q.fore, foreL);
    const j = { q, hip, sh, knee, ankle, fknee, fankle, el, hand, fel, fhand };
    const [name, ax, ay] = f.anchor;
    const ref = j[name];
    const dx = ax - ref[0], dy = ay - ref[1] - (q.lift || 0);
    for (const key of ['hip', 'sh', 'knee', 'ankle', 'fknee', 'fankle', 'el', 'hand', 'fel', 'fhand']) j[key] = [j[key][0] + dx, j[key][1] + dy];
    return j;
  }
  // punto che deve restare sopra il centro del piede (equilibrio): mani o bilanciere sulla schiena
  const balPt = (j, what, t) => what === 'bar' ? P(j.sh, t - 90, 7) : j.hand;

  function foot(ankle, shin, q, ground) {
    if (q.toe != null) return q.toe;
    let a = shin - 90;
    // il piede appoggiato a terra resta piatto, o in punta se il tallone si alza
    if (ground && ankle[1] - 13 * Math.cos(rad(a)) > 192) a = Math.acos(clamp((ankle[1] - 192) / 13, -1, 1)) * 180 / Math.PI;
    return a;
  }

  function joints(f, k) {
    const q = pose(f, k);
    let t = q.torso;
    if (f.bal) {
      // busto calcolato perché il peso resti sopra il centro del piede
      const target = f.anchor[1] + (f.bal === 'bar' ? -2 : 5);
      let lo = -20, hi = 100;
      for (let i = 0; i < 24; i++) { const mid = (lo + hi) / 2; const j = chain(f, q, mid); if (balPt(j, f.bal, mid)[0] < target) lo = mid; else hi = mid; }
      t = (lo + hi) / 2; q.torso = t;
    }
    const j = chain(f, q, t);
    const nt = norm(t);
    // la testa tende a restare dritta: lo sguardo non segue del tutto l'inclinazione del busto
    j.hx = (f.face ?? 90) === 90 && Math.abs(nt) <= 100 ? t - clamp(nt * 0.35, -22, 22) : t;
    j.neck = P(j.sh, j.hx, L.neck);
    j.head = P(j.sh, j.hx, L.neck + 9);
    const ground = !(f.gear || []).some(g => NOGROUND.has(g[0]));
    j.toeA = foot(j.ankle, q.shin, q, ground);
    j.ftoeA = foot(j.fankle, q.fshin ?? q.shin, q, ground);
    j.toe = P(j.ankle, j.toeA, 13);
    j.ftoe = P(j.fankle, j.ftoeA, 13);
    return j;
  }

  // ---------------------------------------------------------------- corpo
  // capsula affusolata da p (raggio r1) a q (raggio r2): poligono
  function cap(p, q, r1, r2) {
    const dx = q[0] - p[0], dy = q[1] - p[1], L0 = Math.hypot(dx, dy);
    const out = [];
    if (L0 < 0.01) { for (let i = 0; i < 16; i++) { const a = i / 16 * 2 * Math.PI; out.push([p[0] + r1 * Math.cos(a), p[1] + r1 * Math.sin(a)]); } return out; }
    const au = Math.atan2(dy, dx), th = Math.acos(clamp((r1 - r2) / L0, -0.99, 0.99));
    const N = 7;
    for (let i = 0; i <= N; i++) { const a = au + th - 2 * th * i / N; out.push([q[0] + r2 * Math.cos(a), q[1] + r2 * Math.sin(a)]); }
    for (let i = 0; i <= N; i++) { const a = au - th - (2 * Math.PI - 2 * th) * i / N; out.push([p[0] + r1 * Math.cos(a), p[1] + r1 * Math.sin(a)]); }
    return out;
  }

  // elenco delle forme del corpo, dalla più lontana alla più vicina: [tipo, ...]
  // ['c', p, q, r1, r2, stile] capsula; ['l', p, q, larghezza] linea di definizione muscolare; ['g', p, r] bagliore rosso di attenzione
  function body(f, j) {
    const W = n => (f.work || []).includes(n);
    const cue = n => (f.cue || []).includes(n);
    const o = [];
    const st = (w, far) => w ? (far ? 'WF' : 'W') : (far ? 'SF' : 'S');
    const c = (p, q, r1, r2, s) => o.push(['c', p, q, r1, r2, s]);
    const ln = (p, q, w = 0.7) => o.push(['l', p, q, w]);

    function arm(sh, el, hand, up, fo, far) {
      const d = far ? [-4, -1] : [0, 0];
      sh = add(sh, d); el = add(el, d); hand = add(hand, d);
      const lu = Math.hypot(el[0] - sh[0], el[1] - sh[1]), lf = Math.hypot(hand[0] - el[0], hand[1] - el[1]);
      c(sh, el, 5.6, 4.2, st(false, far));
      c(add(P(sh, up, lu * 0.3), P([0, 0], up + 90, 1.8)), add(P(sh, up, lu * 0.85), P([0, 0], up + 90, 1.2)), 4.2, 3.2, st(W('triceps'), far));
      c(add(P(sh, up, lu * 0.3), P([0, 0], up - 90, 1.8)), add(P(sh, up, lu * 0.8), P([0, 0], up - 90, 1.4)), 4.4, 3.4, st(W('biceps'), far));
      c(sh, P(sh, up, Math.min(12, lu * 0.45)), 7.2, 4.8, st(W('shoulder'), far));
      c(el, hand, 4.3, 2.8, st(false, far));
      c(add(el, P([0, 0], fo - 90, 0.8)), P(el, fo, lf * 0.5), 4.8, 3.3, st(W('forearm'), far));
      c(hand, P(hand, fo, 4), 3.6, 3.1, st(false, far));
      if (!far) ln(P(sh, up, 4), P(sh, up, Math.max(4.5, lu * 0.8)), 0.6);
    }
    function leg(hip, knee, ankle, toe, th, sn, ta, far) {
      const d = far ? [-4, -1] : [0, 0];
      hip = add(hip, d); knee = add(knee, d); ankle = add(ankle, d); toe = add(toe, d);
      const fr = P([0, 0], th - 90, 1), bk = P([0, 0], sn + 90, 1);
      c(hip, knee, 9, 5.8, st(false, far));
      c(add(P(hip, th, 8), [fr[0] * 2.4, fr[1] * 2.4]), add(P(hip, th, 37), [fr[0] * 1.2, fr[1] * 1.2]), 7, 4.6, st(W('quads'), far));
      c(add(P(hip, th, 10), [-fr[0] * 2.6, -fr[1] * 2.6]), add(P(hip, th, 36), [-fr[0] * 1.6, -fr[1] * 1.6]), 6.2, 4.2, st(W('hams'), far));
      c(knee, ankle, 5, 3.1, st(false, far));
      c(add(P(knee, sn, 6), [bk[0] * 2.6, bk[1] * 2.6]), add(P(knee, sn, 25), [bk[0] * 1, bk[1] * 1]), 5.6, 3.2, st(W('calves'), far));
      c(hip, P(hip, th, 15), 10, 8.8, far ? 'SHF' : 'SH');
      const heel = add(P(ankle, ta + 180, 3.5), P([0, 0], ta + 90, 1.5));
      c(heel, P(ankle, ta, 13), 4.4, 3.4, far ? 'SHOEF' : 'SHOE');
      const dn = P([0, 0], ta + 90, 3.4);
      c(add(heel, dn), add(P(ankle, ta, 13), [dn[0] * 0.8, dn[1] * 0.8]), 1.3, 1.1, 'SOLE');
      if (!far) { ln(P(hip, th, 20), P(knee, th + 180, 4)); if (cue('knee')) o.push(['g', knee, 7]); }
    }

    const t = j.q.torso, H = j.hip, S = j.sh, face = f.face ?? 90;
    const n = P([0, 0], t + face, 1), sc = (v, s) => [v[0] * s, v[1] * s];
    const T = d => P(H, t, d);
    arm(j.sh, j.fel, j.fhand, j.q.fupper ?? j.q.upper, j.q.ffore ?? j.q.fore, true);
    leg(j.hip, j.fknee, j.fankle, j.ftoe, j.q.fthigh ?? j.q.thigh, j.q.fshin ?? j.q.shin, j.ftoeA, true);
    // busto
    c(T(4), T(30), 11, 12, 'S');
    c(add(T(26), sc(n, 1.5)), add(T(45), sc(n, 0.5)), 13.5, 12.5, 'S');
    c(add(T(38), sc(n, -3)), add(S, sc(n, -2.5)), 9.5, 7.5, st(W('back'), false));
    c(add(T(18), sc(n, -7.5)), add(T(43), sc(n, -7)), 4.4, 7.6, st(W('back'), false));
    c(add(T(7), sc(n, -8.2)), add(T(26), sc(n, -8)), 4.6, 4, st(W('lowback'), false));
    c(add(T(34), sc(n, 9.5)), add(T(45), sc(n, 8)), 6, 6.6, st(W('chest'), false));
    c(add(T(10), sc(n, 8.2)), add(T(29), sc(n, 9.6)), 4.2, 5, st(W('abs'), false));
    for (const d of [15, 20, 25]) ln(add(T(d), sc(n, 5.5)), add(T(d), sc(n, 12.5)), 0.6);
    ln(add(T(12), sc(n, 9.4)), add(T(31), sc(n, 11)), 0.5);
    ln(add(T(31), sc(n, 4)), add(T(33), sc(n, 13)), 0.7);
    // bacino e glutei dentro i pantaloncini
    c(T(-3), T(11), 12.5, 12, 'SH');
    c(add(H, sc(n, -5)), add(T(5), sc(n, -6)), 10.5, 9.5, W('glutes') ? 'W' : 'SH');
    if (cue('spine')) for (let i = 0; i < 8; i++) o.push(['g', add(T(6 + i * 6), sc(n, -10.5 + i * 0.3)), 1.8]);
    leg(j.hip, j.knee, j.ankle, j.toe, j.q.thigh, j.q.shin, j.toeA, false);
    // collo e testa
    const hx = j.hx, fa = hx + face;
    c(P(S, hx, -2), j.neck, 5, 4.4, 'S');
    c(add(P(S, hx, -1), sc(n, -2)), add(P(S, hx, 8), P([0, 0], fa, 3)), 3, 2.2, 'S');
    const hc = j.head;
    c(P(hc, fa, -1.5), P(hc, fa, 1.5), 10.2, 10.2, 'S');
    c(P(P(hc, hx + 180, 4.5), fa, 4), P(P(hc, hx + 180, 7), fa, 7.5), 5.6, 3.6, 'S');
    c(P(P(hc, hx, 0.5), fa, 9.2), P(P(hc, hx + 180, 2.5), fa, 11.4), 1.6, 1.4, 'S');
    o.push(['e', P(P(hc, hx, 1.6), fa, 7.5), 1.1]);
    c(P(hc, fa, -1.5), P(P(hc, fa, -2.5), hx + 180, 3), 2.2, 1.8, 'SF');
    arm(j.sh, j.el, j.hand, j.q.upper, j.q.fore, false);
    return o;
  }

  function bodySvg(ops) {
    let s = '';
    const poly = (pts, fill, op, stroke) => `<path d="M${pts.map(p => f1(p[0]) + ' ' + f1(p[1])).join('L')}Z" fill="${fill}"${op != null ? ` opacity="${op}"` : ''}${stroke ? ` stroke="${C.line}" stroke-width=".5" stroke-linejoin="round"` : ''}/>`;
    for (const op of ops) {
      if (op[0] === 'c') {
        const [, p, q, r1, r2, sty] = op;
        const col = C[sty];
        if (sty === 'W' || sty === 'WF') { s += poly(cap(p, q, r1 + 4, r2 + 4), C.glow, 0.13) + poly(cap(p, q, r1 + 2, r2 + 2), C.glow, 0.22); }
        s += poly(cap(p, q, r1, r2), col[0], null, sty !== 'SOLE');
        // luce dall'alto a sinistra
        const hl = [-0.28 * Math.min(r1, r2), -0.38 * Math.min(r1, r2)];
        s += poly(cap(add(p, hl), add(q, hl), r1 * 0.55, r2 * 0.55), col[1], 0.55);
      } else if (op[0] === 'l') s += seg(op[1], op[2], op[3], C.detail, 0.7);
      else if (op[0] === 'g') s += `<circle cx="${f1(op[1][0])}" cy="${f1(op[1][1])}" r="${f1(op[2] + 3)}" fill="${C.cue}" opacity=".25"/><circle cx="${f1(op[1][0])}" cy="${f1(op[1][1])}" r="${f1(op[2])}" fill="${C.cue}" opacity=".85"/>`;
      else if (op[0] === 'e') s += `<circle cx="${f1(op[1][0])}" cy="${f1(op[1][1])}" r="${op[2]}" fill="#3A3B42"/>`;
    }
    return s;
  }

  // ---------------------------------------------------------------- attrezzi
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
    const g = f.gear || [];
    let s = '';
    if (!opts.thumb) s += `<path d="M8 196H192" stroke="${C.floor}" stroke-width="2"/>`;
    s += `<ellipse cx="${f1((j.ankle[0] + j.hip[0]) / 2)}" cy="196" rx="44" ry="4" fill="#000" opacity=".45"/>`;
    s += g.map(x => gear(x, j, false)).join('');
    s += bodySvg(body(f, j));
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

  return { has: id => !!FIGURES[id], svg, phase, CYCLE, note: id => FIGURES[id]?.note || '', _joints: joints, _body: body };
})();
