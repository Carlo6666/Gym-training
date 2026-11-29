// KORE – prototipo lat_machine
// Modello procedurale ORIGINALE (nessun asset di terzi): avatar anatomici stilizzati
// adulto uomo / adulta donna + lat machine generica a carrucola alta.
// Lo stesso codice gira in Node (generazione GLB) e nel browser.
//
// Convenzioni (valide per tutto il catalogo futuro):
//   unità = metri, asse Y verso l'alto, l'avatar guarda verso -Z, il suo lato destro è +X.
//   origine = pavimento, sotto il centro del sedile.
//   nodi: skin_*, bone_*, muscle_<id>_<lato>_<n>, joint_*, machine_*.
//   clip unica "lat_machine" (avatar + macchina sulla stessa timeline).

import * as THREE from 'three';

export const GOLD = 0xd4af63;
export const CYCLE = 4.4;          // secondi per ripetizione
export const FPS = 30;

// Proporzioni naturali (frazioni dell'altezza da tabelle antropometriche generali),
// senza idealizzazione: spalle e bacino nella media, addome non scolpito.
export const BODIES = {
  m: { id: 'm', label: 'Adulto uomo', H: 1.76, biac: 0.40, hipW: 0.33, chestW: 0.32, chestD: 0.23, waistW: 0.30, limb: 1.0, breast: 0 },
  f: { id: 'f', label: 'Adulta donna', H: 1.63, biac: 0.355, hipW: 0.345, chestW: 0.29, chestD: 0.21, waistW: 0.275, limb: 0.95, breast: 1 },
};

const V = (x = 0, y = 0, z = 0) => new THREE.Vector3(x, y, z);
const lerp = (a, b, t) => a + (b - a) * t;
const vlerp = (a, b, t) => a.clone().lerp(b, t);
const smooth = t => t * t * (3 - 2 * t);

// Timeline della ripetizione: fase p = 0 braccia distese in alto, p = 1 barra al petto.
export function phaseAt(time) {
  const t = ((time % CYCLE) + CYCLE) % CYCLE;
  if (t < 0.4) return 0;                          // pausa in alto
  if (t < 1.9) return smooth((t - 0.4) / 1.5);    // trazione 1,5 s
  if (t < 2.3) return 1;                          // pausa al petto
  if (t < 4.3) return 1 - smooth((t - 2.3) / 2.0); // ritorno controllato 2 s
  return 0;
}

// ---------------------------------------------------------------- dimensioni
function dims(b) {
  const s = b.H / 1.76;
  const d = {
    s,
    upper: 0.186 * b.H, fore: 0.146 * b.H, grip: 0.075 * s,
    thigh: 0.245 * b.H, shank: 0.246 * b.H - 0.07 * s, ankleH: 0.07 * s, foot: 0.152 * b.H,
    gripHalf: 0.76 * b.biac,
    xs: b.biac / 0.40, xh: b.hipW / 0.33, xc: b.chestW / 0.32,
  };
  d.kneeY = d.ankleH + d.shank;
  d.hipY = d.kneeY + 0.02 * s;
  d.seatY = d.hipY - 0.09 * s;
  d.hipZ = 0.02;
  return d;
}

// Punto del tronco (coordinate locali del tronco, maschio di riferimento) → scala del corpo
function T(d, x, y, z, kind = 'c') {
  const k = kind === 'h' ? d.xh : kind === 's' ? d.xs : d.xc;
  return V(x * k, y * d.s, z * d.s);
}

// ---------------------------------------------------------------- posa
export function computePose(b, p) {
  const d = dims(b);
  const lean = THREE.MathUtils.degToRad(8 + 10 * p);  // lieve inclinazione del busto
  const trunkQ = new THREE.Quaternion().setFromAxisAngle(V(1, 0, 0), lean);
  const hipC = V(0, d.hipY, d.hipZ);
  const W = v => v.clone().applyQuaternion(trunkQ).add(hipC);     // locale tronco → mondo
  const P = { d, trunkQ, hipC, p, sides: {} };

  for (const side of [1, -1]) {
    const S = {};
    // cingolo scapolare: elevazione/rotazione verso l'alto con le braccia sopra la testa (p=0),
    // depressione, retrazione e rotazione verso il basso a fine trazione (p=1)
    S.shoulderL = vlerp(T(d, 0.165 * side, 0.51, 0.0, 's'), T(d, 0.158 * side, 0.475, 0.025, 's'), p);
    S.supAngL = vlerp(T(d, 0.085 * side, 0.495, 0.10, 's'), T(d, 0.068 * side, 0.46, 0.118, 's'), p);
    S.infAngL = vlerp(T(d, 0.14 * side, 0.35, 0.092, 's'), T(d, 0.092 * side, 0.32, 0.112, 's'), p);
    S.acromL = S.shoulderL.clone().add(T(d, 0.012 * side, 0.03, 0.01, 's'));
    S.scR = W(T(d, 0.022 * side, 0.47, -0.065));
    S.shoulder = W(S.shoulderL); S.supAng = W(S.supAngL); S.infAng = W(S.infAngL); S.acrom = W(S.acromL);
    // gambe (statiche, cosce sotto il cuscino)
    S.hip = W(T(d, 0.085 * side, 0, 0, 'h'));
    S.hip = V(0.085 * side * d.xh, d.hipY, d.hipZ);
    S.knee = V(0.10 * side * d.xh, d.kneeY, d.hipZ - d.thigh);
    S.ankle = V(0.11 * side * d.xh, d.ankleH, d.hipZ - d.thigh - 0.03 * d.s);
    S.toe = V(0.12 * side * d.xh, 0.03, d.hipZ - d.thigh - 0.03 * d.s - d.foot * 0.75);
    S.heel = V(0.11 * side * d.xh, 0.03, d.hipZ - d.thigh - 0.03 * d.s + d.foot * 0.25);
    P.sides[side] = S;
  }

  // traiettoria della barra: in alto braccia quasi distese, in basso davanti alla parte alta del petto
  const bar = barPosition(b, p);
  P.bar = bar;
  const pole = side => V(1.0 * side, -0.8, 0.3).normalize();
  for (const side of [1, -1]) {
    const S = P.sides[side];
    S.grip = V(d.gripHalf * side, bar.y, bar.z);
    const L2 = d.fore + d.grip;
    const E = solveIK(S.shoulder, S.grip, d.upper, L2, pole(side));
    S.elbow = E;
    S.wrist = E.clone().add(S.grip.clone().sub(E).normalize().multiplyScalar(d.fore));
  }
  // punti anatomici del tronco (mondo)
  P.W = W;
  P.L = (x, y, z, k) => W(T(d, x, y, z, k));
  return P;
}

const barCache = new Map();
export function barPosition(b, p) {
  if (!barCache.has(b.id)) {
    const d = dims(b);
    // posa "a vuoto" per conoscere spalla e sterno nelle due posizioni estreme
    const ends = [0, 1].map(pp => {
      const lean = THREE.MathUtils.degToRad(8 + 10 * pp);
      const q = new THREE.Quaternion().setFromAxisAngle(V(1, 0, 0), lean);
      const hipC = V(0, d.hipY, d.hipZ);
      const W = v => v.clone().applyQuaternion(q).add(hipC);
      const sh = W(vlerp(T(d, 0.165, 0.51, 0.0, 's'), T(d, 0.158, 0.475, 0.025, 's'), pp));
      const notch = W(T(d, 0, 0.47, -0.075));
      return { sh, notch };
    });
    const reach = (d.upper + d.fore + d.grip) * 0.993;
    const zTop = ends[0].sh.z - 0.07;
    const dx = d.gripHalf - ends[0].sh.x, dz = zTop - ends[0].sh.z;
    const yTop = ends[0].sh.y + Math.sqrt(Math.max(0.01, reach * reach - dx * dx - dz * dz));
    const top = V(0, yTop, zTop);
    const bottom = V(0, ends[1].notch.y - 0.035, ends[1].notch.z - 0.075);
    barCache.set(b.id, { top, bottom });
  }
  const { top, bottom } = barCache.get(b.id);
  return vlerp(top, bottom, p);
}

// IK a due segmenti con vettore polo (direzione verso cui punta il gomito)
function solveIK(S, Tg, a, b, pole) {
  const dir = Tg.clone().sub(S);
  let dist = dir.length();
  dist = Math.min(dist, (a + b) * 0.9995);
  dir.normalize();
  const cosA = THREE.MathUtils.clamp((a * a + dist * dist - b * b) / (2 * a * dist), -1, 1);
  const sinA = Math.sqrt(1 - cosA * cosA);
  const perp = pole.clone().sub(dir.clone().multiplyScalar(pole.dot(dir))).normalize();
  return S.clone().add(dir.multiplyScalar(a * cosA)).add(perp.multiplyScalar(a * sinA));
}

// ---------------------------------------------------------------- macchina
export function machineDims(b) {
  const d = dims(b);
  const top = barPosition(b, 0);
  return {
    seatY: d.seatY, padY: d.hipY + 0.075 * d.s + 0.045, padZ: d.hipZ - d.thigh + 0.10,
    pulleyF: V(0, 2.32, top.z), pulleyR: V(0, 2.32, -0.86), r: 0.055,
    stackZ: -0.86, stackBaseY: 0.12, plate: 0.034, plates: 14, pin: 6,
  };
}

export function machineState(b, p) {
  const m = machineDims(b);
  const bar = barPosition(b, p);
  const bar0 = barPosition(b, 0);
  const attach = V(0, m.pulleyF.y - m.r, m.pulleyF.z);
  const len = bar.clone().add(V(0, 0.07, 0)).distanceTo(attach);
  const len0 = bar0.clone().add(V(0, 0.07, 0)).distanceTo(attach);
  const rise = len - len0;                      // il pacco sale quanto si allunga il cavo (rapporto 1:1)
  return { m, bar, attach, rise, pulleyAngle: rise / m.r };
}

// ---------------------------------------------------------------- materiali di base (sostituiti nel visualizzatore)
const MAT = {
  bone: new THREE.MeshStandardMaterial({ name: 'bone', color: 0xe6dccb, roughness: 0.7 }),
  muscle: new THREE.MeshStandardMaterial({ name: 'muscle', color: 0x8a3b32, roughness: 0.6 }),
  skin: new THREE.MeshStandardMaterial({ name: 'skin', color: 0xc8b39d, roughness: 0.8, transparent: true, opacity: 0.25 }),
  joint: new THREE.MeshStandardMaterial({ name: 'joint', color: GOLD, roughness: 0.4, metalness: 0.3 }),
  frame: new THREE.MeshStandardMaterial({ name: 'frame', color: 0x26262a, roughness: 0.5, metalness: 0.6 }),
  gold: new THREE.MeshStandardMaterial({ name: 'gold', color: GOLD, roughness: 0.35, metalness: 0.8 }),
  pad: new THREE.MeshStandardMaterial({ name: 'pad', color: 0x141414, roughness: 0.9 }),
  steel: new THREE.MeshStandardMaterial({ name: 'steel', color: 0x9a9a9e, roughness: 0.3, metalness: 0.9 }),
  cable: new THREE.MeshStandardMaterial({ name: 'cable', color: 0x3a3a3a, roughness: 0.6 }),
  plate: new THREE.MeshStandardMaterial({ name: 'plate', color: 0x1d1d20, roughness: 0.6, metalness: 0.4 }),
};

function mesh(geo, mat, name, ud = {}) {
  const m = new THREE.Mesh(geo, mat);
  m.name = name; m.userData = { ...ud };
  return m;
}

// geometria fusiforme lungo +Y da 0 a 1 (muscolo), larghezza w, appiattita sullo spessore
function spindle(w, flat = 1, seg = 10) {
  const pts = [];
  for (let i = 0; i <= 12; i++) {
    const y = i / 12;
    pts.push(new THREE.Vector2(0.004 + w * Math.pow(Math.sin(Math.PI * y), 0.75), y));
  }
  const g = new THREE.LatheGeometry(pts, seg);
  g.scale(1, 1, flat);
  return g;
}
// segmento cilindrico con estremità arrotondate di lunghezza L lungo +Y
function capsule(r1, r2, L, seg = 12) {
  const g = new THREE.CylinderGeometry(r2, r1, L, seg, 1, false);
  g.translate(0, L / 2, 0);
  return g;
}

// orienta un nodo da A a B: asse Y lungo il segmento, asse Z verso zHint
const _m = new THREE.Matrix4();
export function orient(node, A, B, zHint, stretch = false, L0 = 1) {
  const y = B.clone().sub(A); const L = y.length(); y.normalize();
  let z = zHint.clone().sub(y.clone().multiplyScalar(zHint.dot(y)));
  if (z.lengthSq() < 1e-8) z = Math.abs(y.x) < 0.9 ? V(1, 0, 0) : V(0, 0, 1);
  z.normalize();
  const x = y.clone().cross(z).normalize();
  z = x.clone().cross(y).normalize();
  _m.makeBasis(x, y, z);
  node.quaternion.setFromRotationMatrix(_m);
  node.position.copy(A);
  if (stretch) {
    const k = Math.sqrt(L0 / L);               // volume circa costante: si accorcia e si ispessisce
    node.scale.set(k, L, k);
  }
  return L;
}

// ---------------------------------------------------------------- muscoli
// Ogni muscolo è una polilinea origine → (punti di passaggio) → inserzione;
// ogni tratto è un nodo animato. I ruoli NON sono qui: vengono dal database comune.
function armFrame(P, side) {
  const S = P.sides[side];
  const u = S.elbow.clone().sub(S.shoulder).normalize();
  const pole = V(1.0 * side, -0.8, 0.3).normalize();
  const f = pole.clone().sub(u.clone().multiplyScalar(pole.dot(u))).normalize().negate(); // lato flessore
  const toBody = V(0, S.shoulder.y - 0.15, P.hipC.z).sub(S.shoulder);
  const m = toBody.sub(u.clone().multiplyScalar(toBody.dot(u))).sub(f.clone().multiplyScalar(toBody.dot(f))).normalize();
  const v = S.wrist.clone().sub(S.elbow).normalize();
  const f2 = f.clone().sub(u).sub(v.clone().multiplyScalar(f.clone().sub(u).dot(v))).normalize();
  const m2 = m.clone().sub(v.clone().multiplyScalar(m.dot(v))).normalize();
  const H = (t, df, dm) => S.shoulder.clone().add(u.clone().multiplyScalar(t)).add(f.clone().multiplyScalar(df)).add(m.clone().multiplyScalar(dm));
  const F = (t, df, dm) => S.elbow.clone().add(v.clone().multiplyScalar(t)).add(f2.clone().multiplyScalar(df)).add(m2.clone().multiplyScalar(dm));
  return { u, f, m, v, f2, m2, H, F };
}

export function muscleDefs() {
  const back = P => V(0, 0, 1).applyQuaternion(P.trunkQ);
  const front = P => V(0, 0, -1).applyQuaternion(P.trunkQ);
  const out = (side) => P => V(side, 0, 0);
  const list = [];
  const add = (group, side, width, flat, pts, normal) => list.push({ group, side, width, flat, pts, normal });
  for (const side of [1, -1]) {
    const sd = side === 1 ? 'dx' : 'sx';
    const A = P => armFrame(P, side);
    const sideOf = P => P.sides[side];
    // grande dorsale: 4 fasci a ventaglio che avvolgono la parete posteriore del torace
    const latIns = P => A(P).H(0.085 * P.d.s, 0.012, 0.012);
    const latStrands = [
      [0, 0.40, 0.125, 0.11, 0.37, 0.10],
      [0, 0.30, 0.12, 0.15, 0.30, 0.075],
      [0, 0.18, 0.11, 0.155, 0.22, 0.05],
      [0.09, 0.12, 0.085, 0.16, 0.17, 0.03],
    ];
    latStrands.forEach(([ox, oy, oz, vx, vy, vz], i) => add('grande_dorsale', sd, 0.027, 0.26, [
      P => P.L(ox * side, oy, oz), P => P.L(vx * side, vy, vz), latIns], back));
    add('grande_rotondo', sd, 0.024, 0.6, [P => sideOf(P).infAng, P => A(P).H(0.10 * P.d.s, 0.004, 0.018)], back);
    add('grande_pettorale_sternocostale', sd, 0.032, 0.35, [P => P.L(0.01 * side, 0.38, -0.115), P => P.L(0.10 * side, 0.42, -0.125), P => A(P).H(0.075 * P.d.s, 0.02, -0.004)], front);
    add('grande_pettorale_sternocostale', sd, 0.026, 0.35, [P => P.L(0.015 * side, 0.32, -0.12), P => P.L(0.10 * side, 0.36, -0.12), P => A(P).H(0.08 * P.d.s, 0.02, -0.004)], front);
    add('grande_pettorale_clavicolare', sd, 0.024, 0.4, [P => P.L(0.05 * side, 0.475, -0.07), P => A(P).H(0.07 * P.d.s, 0.022, -0.006)], front);
    add('bicipite_brachiale', sd, 0.021, 0.85, [P => A(P).H(-0.005, 0.02, 0), P => A(P).H(P.d.upper * 0.5, 0.034, 0), P => A(P).F(0.035, 0.012, 0)], P => A(P).f);
    add('brachiale', sd, 0.019, 0.7, [P => A(P).H(P.d.upper * 0.5, 0.02, 0.004), P => A(P).F(0.03, 0.008, 0.002)], P => A(P).f);
    add('brachioradiale', sd, 0.016, 0.7, [P => A(P).H(P.d.upper * 0.72, 0.012, -0.018), P => A(P).F(0.07, 0.022, -0.012), P => A(P).F(P.d.fore * 0.95, 0.008, -0.008)], P => A(P).f);
    add('flessori_avambraccio', sd, 0.017, 0.7, [P => A(P).H(P.d.upper * 0.97, 0.0, 0.025), P => A(P).F(P.d.fore * 0.5, 0.012, 0.012), P => A(P).F(P.d.fore * 0.97, 0.006, 0.006)], P => A(P).f2);
    add('tricipite_brachiale', sd, 0.024, 0.8, [P => A(P).H(0.02, -0.02, 0.008), P => A(P).H(P.d.upper * 0.5, -0.036, 0), P => A(P).H(P.d.upper * 1.02, -0.022, 0)], P => A(P).f.clone().negate());
    add('deltoide_anteriore', sd, 0.024, 0.55, [P => sideOf(P).acrom.clone().add(front(P).multiplyScalar(0.03)), P => sideOf(P).shoulder.clone().add(front(P).multiplyScalar(0.035)).add(V(0.01 * side, 0.01, 0)), P => A(P).H(0.15 * P.d.s, 0.008, -0.02)], front);
    add('deltoide_medio', sd, 0.024, 0.55, [P => sideOf(P).acrom, P => sideOf(P).shoulder.clone().add(V(0.04 * side, 0.01, 0)), P => A(P).H(0.15 * P.d.s, 0, -0.022)], out(side));
    add('deltoide_posteriore', sd, 0.024, 0.55, [P => sideOf(P).acrom.clone().add(back(P).multiplyScalar(0.035)).add(V(-0.02 * side, 0, 0)), P => sideOf(P).shoulder.clone().add(back(P).multiplyScalar(0.04)).add(V(0.01 * side, 0, 0)), P => A(P).H(0.15 * P.d.s, -0.008, -0.02)], back);
    add('infraspinato', sd, 0.03, 0.35, [P => vlerp(sideOf(P).supAng, sideOf(P).infAng, 0.6).add(back(P).multiplyScalar(0.006)), P => sideOf(P).shoulder.clone().add(back(P).multiplyScalar(0.03))], back);
    add('romboidi', sd, 0.026, 0.35, [P => P.L(0, 0.50, 0.122), P => vlerp(sideOf(P).supAng, sideOf(P).infAng, 0.25).add(back(P).multiplyScalar(0.006))], back);
    add('romboidi', sd, 0.026, 0.35, [P => P.L(0, 0.44, 0.128), P => vlerp(sideOf(P).supAng, sideOf(P).infAng, 0.7).add(back(P).multiplyScalar(0.006))], back);
    add('trapezio_superiore', sd, 0.026, 0.4, [P => P.L(0, 0.63, 0.06), P => P.L(0.06 * side, 0.55, 0.07), P => sideOf(P).acrom.clone().add(back(P).multiplyScalar(0.01))], back);
    add('trapezio_medio_inferiore', sd, 0.026, 0.3, [P => P.L(0, 0.49, 0.13), P => sideOf(P).acrom.clone().add(back(P).multiplyScalar(0.02)).add(V(-0.03 * side, -0.01, 0))], back);
    add('trapezio_medio_inferiore', sd, 0.028, 0.3, [P => P.L(0, 0.30, 0.125), P => P.L(0.05 * side, 0.38, 0.13), P => vlerp(sideOf(P).supAng, sideOf(P).acrom, 0.3).add(back(P).multiplyScalar(0.012))], back);
    add('erettori_spinali', sd, 0.02, 0.7, [P => P.L(0.03 * side, 0.07, 0.10), P => P.L(0.035 * side, 0.22, 0.10), P => P.L(0.03 * side, 0.42, 0.122)], back);
    add('retto_addome', sd, 0.024, 0.4, [P => P.L(0.025 * side, 0.0, -0.10), P => P.L(0.04 * side, 0.16, -0.14), P => P.L(0.05 * side, 0.32, -0.125)], front);
    add('obliqui', sd, 0.03, 0.35, [P => P.L(0.13 * side, 0.11, 0.0), P => P.L(0.14 * side, 0.22, -0.06), P => P.L(0.12 * side, 0.33, -0.1)], out(side));
    // arti inferiori (non coinvolti, solo contesto)
    const leg = P => P.sides[side];
    add('gluteo_massimo', sd, 0.05, 0.45, [P => P.L(0.05 * side, 0.09, 0.10, 'h'), P => leg(P).hip.clone().add(V(0.05 * side, -0.06, 0.06))], back);
    add('quadricipite', sd, 0.045, 0.75, [P => leg(P).hip.clone().add(V(0.01 * side, 0.03, -0.04)), P => vlerp(leg(P).hip, leg(P).knee, 0.5).add(V(0, 0.05, 0)), P => leg(P).knee.clone().add(V(0, 0.035, 0.0))], () => V(0, 1, 0));
    add('femorali', sd, 0.04, 0.75, [P => leg(P).hip.clone().add(V(0, -0.05, 0.0)), P => vlerp(leg(P).hip, leg(P).knee, 0.5).add(V(0, -0.045, 0)), P => leg(P).knee.clone().add(V(0, -0.04, 0.03))], () => V(0, -1, 0));
    add('gastrocnemio', sd, 0.035, 0.75, [P => leg(P).knee.clone().add(V(0, -0.02, 0.04)), P => vlerp(leg(P).knee, leg(P).ankle, 0.35).add(V(0, 0, 0.05)), P => leg(P).ankle.clone().add(V(0, 0.02, 0.04))], () => V(0, 0, 1));
    add('tibiale_anteriore', sd, 0.018, 0.8, [P => leg(P).knee.clone().add(V(0.012 * side, -0.05, -0.03)), P => leg(P).ankle.clone().add(V(0, 0.02, -0.03))], () => V(0, 0, -1));
  }
  return list;
}

// ---------------------------------------------------------------- costruzione scena
export function buildScene(bodyId) {
  const b = BODIES[bodyId];
  const P0 = computePose(b, 0);
  const d = P0.d;
  const root = new THREE.Group();
  root.name = `kore_lat_machine_${bodyId}`;
  root.userData = { kore: { exercise_id: 'lat_machine', variant_id: 'lat_machine.presa_larga_prona', avatar: bodyId, asset_version: '0.1.0-prototipo', license: 'Originale KORE, tutti i diritti riservati', units: 'm', up: '+Y', forward: '-Z' } };
  const animated = [];   // { node, update(P, ms) }

  // --- tronco rigido (bacino + colonna + gabbia toracica + cranio): ruota attorno alle anche
  const trunk = new THREE.Group(); trunk.name = 'bone_trunk_rig'; trunk.userData = { kind: 'rig' };
  root.add(trunk);
  animated.push({ node: trunk, update: P => { trunk.position.copy(P.hipC); trunk.quaternion.copy(P.trunkQ); } });
  const TL = (x, y, z, k) => T(d, x, y, z, k);
  const boneUD = { kind: 'bone' };
  // colonna: corpi vertebrali lungo una curva fisiologica
  const spineCurve = new THREE.CatmullRomCurve3([
    TL(0, 0.06, 0.06), TL(0, 0.12, 0.045), TL(0, 0.20, 0.035), TL(0, 0.27, 0.045), TL(0, 0.34, 0.06),
    TL(0, 0.41, 0.075), TL(0, 0.47, 0.065), TL(0, 0.53, 0.04), TL(0, 0.60, 0.03), TL(0, 0.635, 0.025)]);
  const nV = 24;
  for (let i = 0; i < nV; i++) {
    const t = i / (nV - 1), c = spineCurve.getPoint(t);
    const r = lerp(0.024, 0.012, t) * d.s;
    const v = mesh(new THREE.CylinderGeometry(r, r, 0.016 * d.s, 10), MAT.bone, `bone_vertebra_${i}`, { ...boneUD, structure: 'colonna_vertebrale' });
    v.position.copy(c); trunk.add(v);
    const sp = mesh(new THREE.BoxGeometry(0.008 * d.s, 0.012 * d.s, 0.03 * d.s), MAT.bone, `bone_spinous_${i}`, { ...boneUD, structure: 'colonna_vertebrale' });
    sp.position.copy(c).add(V(0, -0.006 * d.s, 0.025 * d.s)); sp.rotation.x = -0.5; trunk.add(sp);
  }
  // gabbia toracica: 10 coste ellittiche, inclinate in avanti verso il basso
  for (let i = 0; i < 10; i++) {
    const y = 0.455 - i * 0.021;
    const w = (b.chestW / 2) * (0.5 + 0.5 * Math.sin(Math.PI * Math.min(1, (i + 2) / 11))) * 0.98;
    const dp = (b.chestD / 2) * (0.72 + 0.28 * Math.sin(Math.PI * Math.min(1, (i + 2) / 11)));
    const g = new THREE.TorusGeometry(1, 0.007 / Math.max(w, 0.05), 5, 28, Math.PI * 1.72);
    g.rotateZ(Math.PI / 2 + Math.PI * 0.14); g.rotateX(Math.PI / 2);
    g.scale(w, 1, dp);
    g.rotateX(-0.32);
    const rib = mesh(g, MAT.bone, `bone_rib_${i}`, { ...boneUD, structure: 'gabbia_toracica' });
    rib.position.copy(TL(0, y, 0.01)); trunk.add(rib);
  }
  const sternum = mesh(capsule(0.016 * d.s, 0.02 * d.s, 0.15 * d.s, 8), MAT.bone, 'bone_sternum', { ...boneUD, structure: 'gabbia_toracica' });
  sternum.position.copy(TL(0, 0.32, -0.112)); sternum.rotation.x = -0.25; trunk.add(sternum);
  // bacino stilizzato
  for (const side of [1, -1]) {
    const il = mesh(new THREE.SphereGeometry(1, 16, 10), MAT.bone, `bone_ilium_${side > 0 ? 'dx' : 'sx'}`, { ...boneUD, structure: 'bacino' });
    il.scale.set(0.055 * d.xh, 0.07 * d.s, 0.022 * d.s); il.position.copy(TL(0.085 * side, 0.08, 0.01, 'h'));
    il.rotation.set(0, side * 0.55, side * 0.25); trunk.add(il);
  }
  const sac = mesh(new THREE.ConeGeometry(0.045 * d.s, 0.11 * d.s, 8), MAT.bone, 'bone_sacrum', { ...boneUD, structure: 'bacino' });
  sac.position.copy(TL(0, 0.05, 0.075)); sac.rotation.x = Math.PI + 0.4; trunk.add(sac);
  const pub = mesh(new THREE.TorusGeometry(0.06 * d.xh, 0.011, 6, 18, Math.PI), MAT.bone, 'bone_pubis', { ...boneUD, structure: 'bacino' });
  pub.position.copy(TL(0, 0.03, -0.035)); pub.rotation.set(-Math.PI / 2 - 0.5, 0, 0); trunk.add(pub);
  // cranio e mandibola
  const skull = mesh(new THREE.SphereGeometry(1, 24, 18), MAT.bone, 'bone_skull', { ...boneUD, structure: 'cranio' });
  skull.scale.set(0.074 * d.s, 0.092 * d.s, 0.094 * d.s); skull.position.copy(TL(0, 0.71, -0.005)); trunk.add(skull);
  const jaw = mesh(new THREE.SphereGeometry(1, 16, 10), MAT.bone, 'bone_jaw', { ...boneUD, structure: 'cranio' });
  jaw.scale.set(0.05 * d.s, 0.03 * d.s, 0.05 * d.s); jaw.position.copy(TL(0, 0.645, -0.05)); trunk.add(jaw);

  // --- pelle (involucro traslucido), parte del tronco
  const skinUD = { kind: 'skin' };
  const prof = [];
  const sec = [[-0.06, b.hipW * 0.5 + 0.01], [0.0, b.hipW * 0.55 + 0.012], [0.08, b.hipW * 0.52], [0.16, b.waistW * 0.5 + 0.01], [0.24, b.waistW * 0.5 + 0.006],
    [0.32, b.chestW * 0.5 + 0.02], [0.40, b.chestW * 0.5 + 0.03], [0.47, b.biac * 0.5 - 0.005], [0.52, b.biac * 0.42], [0.56, 0.06 * d.s], [0.6, 0.055 * d.s]];
  for (const [y, r] of sec) prof.push(new THREE.Vector2(r, y * d.s));
  const tg = new THREE.LatheGeometry(prof, 32); tg.scale(1, 1, (b.chestD / b.chestW) * 0.95);
  const torsoSkin = mesh(tg, MAT.skin, 'skin_torso', skinUD); torsoSkin.position.copy(TL(0, 0, 0.0)); trunk.add(torsoSkin);
  if (b.breast) {
    for (const side of [1, -1]) {
      const br = mesh(new THREE.SphereGeometry(1, 16, 12), MAT.skin, `skin_chest_${side > 0 ? 'dx' : 'sx'}`, skinUD);
      br.scale.set(0.058 * d.s, 0.05 * d.s, 0.04 * d.s); br.position.copy(TL(0.055 * side, 0.375, -0.1)); trunk.add(br);
    }
  }
  const head = mesh(new THREE.SphereGeometry(1, 24, 18), MAT.skin, 'skin_head', skinUD);
  head.scale.set(0.082 * d.s, 0.112 * d.s, 0.1 * d.s); head.position.copy(TL(0, 0.70, -0.012)); trunk.add(head);
  const neck = mesh(capsule(0.05 * d.s, 0.045 * d.s, 0.1 * d.s, 16), MAT.skin, 'skin_neck', skinUD);
  neck.position.copy(TL(0, 0.55, 0.01)); trunk.add(neck);
  // tratti del viso essenziali (naso, orecchie) per orientamento, senza idealizzazione
  const nose = mesh(new THREE.ConeGeometry(0.012 * d.s, 0.03 * d.s, 8), MAT.skin, 'skin_nose', skinUD);
  nose.position.copy(TL(0, 0.69, -0.11)); nose.rotation.x = -Math.PI / 2 + 0.3; trunk.add(nose);
  for (const side of [1, -1]) {
    const ear = mesh(new THREE.SphereGeometry(1, 10, 8), MAT.skin, `skin_ear_${side > 0 ? 'dx' : 'sx'}`, skinUD);
    ear.scale.set(0.01 * d.s, 0.03 * d.s, 0.02 * d.s); ear.position.copy(TL(0.08 * side, 0.70, 0.0)); trunk.add(ear);
  }

  // --- segmenti degli arti (animati in coordinate mondo)
  const seg = (name, geo, mat, ud, getA, getB, getZ) => {
    const n = mesh(geo, mat, name, ud); root.add(n);
    animated.push({ node: n, update: P => orient(n, getA(P), getB(P), getZ(P)) });
    return n;
  };
  for (const side of [1, -1]) {
    const sd = side === 1 ? 'dx' : 'sx';
    const S = P => P.sides[side];
    const fwd = P => V(0, 0, -1).applyQuaternion(P.trunkQ);
    const fr = P => armFrame(P, side);
    // ossa
    {
      const clav = mesh(capsule(0.008 * d.s, 0.007 * d.s, 1, 8), MAT.bone, `bone_clavicle_${sd}`, { ...boneUD, structure: 'clavicola' });
      root.add(clav);
      animated.push({ node: clav, update: P => { const L = orient(clav, S(P).scR, S(P).acrom, fwd(P)); clav.scale.set(1, L, 1); } });
    }
    // scapola: triangolo rigido definito da angolo superiore, angolo inferiore e acromion
    const scap = new THREE.Group(); scap.name = `bone_scapula_${sd}`; scap.userData = { ...boneUD, structure: 'scapola' }; root.add(scap);
    {
      const S0 = P0.sides[side];
      const yv = S0.infAng.clone().sub(S0.supAng); const Ly = yv.length();
      const ac = S0.acrom.clone().sub(S0.supAng);
      // coordinate locali: origine = angolo superiore, asse Y verso l'angolo inferiore
      const shape = new THREE.Shape();
      const yn = yv.clone().normalize();
      const acY = ac.dot(yn); const acX = Math.sqrt(Math.max(0, ac.lengthSq() - acY * acY));
      shape.moveTo(0, 0); shape.lineTo(acX * 0.82, acY + 0.01); shape.lineTo(acX * 0.55, Ly * 0.55); shape.lineTo(0.004, Ly); shape.lineTo(0, 0);
      const g = new THREE.ExtrudeGeometry(shape, { depth: 0.006 * d.s, bevelEnabled: false });
      if (side < 0) g.scale(-1, 1, 1);
      const sm = mesh(g, MAT.bone, `bone_scapula_blade_${sd}`, { ...boneUD, structure: 'scapola' }); scap.add(sm);
      const spine = mesh(capsule(0.006, 0.009, 1, 6), MAT.bone, `bone_scapula_spine_${sd}`, { ...boneUD, structure: 'scapola' });
      spine.scale.set(1, acX * 1.05, 1); spine.position.set(0, Ly * 0.22, 0.006); spine.rotation.z = -side * (Math.PI / 2 - Math.atan2(acY - Ly * 0.22, acX));
      scap.add(spine);
      animated.push({ node: scap, update: P => {
        const s = P.sides[side];
        const y = s.supAng.clone().sub(s.infAng).negate().normalize();
        let x = s.acrom.clone().sub(s.supAng); x.sub(y.clone().multiplyScalar(x.dot(y))).normalize(); if (side < 0) x.negate();
        const z = x.clone().cross(y).normalize();
        // Y locale della forma = verso l'angolo inferiore, quindi la forma è costruita lungo +Y: usiamo y come +Y
        _m.makeBasis(x, y, z); scap.quaternion.setFromRotationMatrix(_m); scap.position.copy(s.supAng);
      } });
    }
    seg(`bone_humerus_${sd}`, capsule(0.013 * d.s, 0.011 * d.s, d.upper, 10), MAT.bone, { ...boneUD, structure: 'omero' }, P => S(P).shoulder, P => S(P).elbow, P => fr(P).f);
    const hh = mesh(new THREE.SphereGeometry(0.024 * d.s, 14, 10), MAT.bone, `bone_humeral_head_${sd}`, { ...boneUD, structure: 'omero' });
    root.getObjectByName(`bone_humerus_${sd}`).add(hh);
    const cond = mesh(new THREE.SphereGeometry(1, 12, 8), MAT.bone, `bone_humeral_condyles_${sd}`, { ...boneUD, structure: 'omero' });
    cond.scale.set(0.03 * d.s, 0.014 * d.s, 0.018 * d.s); cond.position.y = d.upper; root.getObjectByName(`bone_humerus_${sd}`).add(cond);
    seg(`bone_ulna_${sd}`, capsule(0.011 * d.s, 0.006 * d.s, d.fore, 8), MAT.bone, { ...boneUD, structure: 'ulna' },
      P => S(P).elbow.clone().add(fr(P).m2.clone().multiplyScalar(0.008)), P => S(P).wrist.clone().add(fr(P).m2.clone().multiplyScalar(0.01)), P => fr(P).f2);
    seg(`bone_radius_${sd}`, capsule(0.007 * d.s, 0.011 * d.s, d.fore, 8), MAT.bone, { ...boneUD, structure: 'radio' },
      P => S(P).elbow.clone().add(fr(P).m2.clone().multiplyScalar(-0.01)), P => S(P).wrist.clone().add(fr(P).m2.clone().multiplyScalar(-0.012)), P => fr(P).f2);
    seg(`bone_hand_${sd}`, new THREE.BoxGeometry(0.06 * d.s, d.grip, 0.018 * d.s).translate(0, d.grip / 2, 0), MAT.bone, { ...boneUD, structure: 'mano' }, P => S(P).wrist, P => S(P).grip, P => fr(P).f2);
    seg(`bone_femur_${sd}`, capsule(0.016 * d.s, 0.014 * d.s, d.thigh, 10), MAT.bone, { ...boneUD, structure: 'femore' }, P => S(P).hip, P => S(P).knee, () => V(0, 1, 0));
    seg(`bone_tibia_${sd}`, capsule(0.016 * d.s, 0.011 * d.s, d.shank, 10), MAT.bone, { ...boneUD, structure: 'tibia' }, P => S(P).knee, P => S(P).ankle, () => V(0, 0, -1));
    seg(`bone_fibula_${sd}`, capsule(0.006 * d.s, 0.006 * d.s, d.shank * 0.95, 6), MAT.bone, { ...boneUD, structure: 'fibula' },
      P => S(P).knee.clone().add(V(0.022 * side, -0.02, 0.01)), P => S(P).ankle.clone().add(V(0.02 * side, 0.0, 0.01)), () => V(0, 0, -1));
    const pat = mesh(new THREE.SphereGeometry(0.02 * d.s, 10, 8), MAT.bone, `bone_patella_${sd}`, { ...boneUD, structure: 'rotula' });
    pat.position.copy(P0.sides[side].knee).add(V(0, 0.01, -0.03)); root.add(pat);
    const footB = mesh(new THREE.BoxGeometry(0.06 * d.s, 0.035 * d.s, d.foot).translate(0, 0, 0), MAT.bone, `bone_foot_${sd}`, { ...boneUD, structure: 'piede' });
    footB.position.copy(vlerp(P0.sides[side].heel, P0.sides[side].toe, 0.5)).add(V(0, 0.012, 0)); root.add(footB);
    // pelle degli arti
    const r = b.limb;
    seg(`skin_upperarm_${sd}`, capsule(0.047 * d.s * r, 0.038 * d.s * r, d.upper + 0.02, 14), MAT.skin, skinUD, P => S(P).shoulder.clone().add(V(0, 0.01, 0)), P => S(P).elbow, P => fr(P).f);
    seg(`skin_forearm_${sd}`, capsule(0.038 * d.s * r, 0.026 * d.s * r, d.fore, 14), MAT.skin, skinUD, P => S(P).elbow, P => S(P).wrist, P => fr(P).f2);
    seg(`skin_hand_${sd}`, new THREE.BoxGeometry(0.08 * d.s, d.grip + 0.02, 0.03 * d.s).translate(0, (d.grip + 0.02) / 2, 0), MAT.skin, skinUD, P => S(P).wrist, P => S(P).grip, P => fr(P).f2);
    seg(`skin_deltoid_${sd}`, new THREE.SphereGeometry(1, 16, 12).scale(0.052 * d.s * r, 0.06 * d.s, 0.05 * d.s * r).translate(0, 0.02, 0), MAT.skin, skinUD, P => S(P).shoulder, P => S(P).elbow, P => fr(P).f);
    seg(`skin_thigh_${sd}`, capsule((b.breast ? 0.085 : 0.078) * d.s, 0.055 * d.s, d.thigh + 0.04, 16), MAT.skin, skinUD, P => S(P).hip.clone().add(V(0, 0, 0.04)), P => S(P).knee, () => V(0, 1, 0));
    seg(`skin_shank_${sd}`, capsule(0.052 * d.s, 0.032 * d.s, d.shank, 14), MAT.skin, skinUD, P => S(P).knee, P => S(P).ankle, () => V(0, 0, -1));
    const fs = mesh(new THREE.BoxGeometry(0.09 * d.s, 0.06 * d.s, d.foot + 0.02), MAT.skin, `skin_foot_${sd}`, skinUD);
    fs.position.copy(footB.position).add(V(0, 0.01, 0)); root.add(fs);
  }

  // --- articolazioni (marcatori) con nome anatomico
  const joint = (name, label, get) => {
    const n = mesh(new THREE.SphereGeometry(0.016, 14, 10), MAT.joint, `joint_${name}`, { kind: 'joint', label });
    root.add(n); animated.push({ node: n, update: P => n.position.copy(get(P)) });
  };
  for (const side of [1, -1]) {
    const sd = side === 1 ? 'dx' : 'sx';
    joint(`glenomerale_${sd}`, 'Gleno-omerale', P => P.sides[side].shoulder);
    joint(`gomito_${sd}`, 'Gomito', P => P.sides[side].elbow);
    joint(`polso_${sd}`, 'Polso', P => P.sides[side].wrist);
    joint(`scapolotoracica_${sd}`, 'Scapolo-toracica', P => vlerp(P.sides[side].supAng, P.sides[side].infAng, 0.5).add(V(0, 0, 0.012)));
    joint(`sternoclavicolare_${sd}`, 'Sterno-clavicolare', P => P.sides[side].scR);
    joint(`anca_${sd}`, 'Anca', P => P.sides[side].hip);
    joint(`ginocchio_${sd}`, 'Ginocchio', P => P.sides[side].knee);
    joint(`caviglia_${sd}`, 'Caviglia', P => P.sides[side].ankle);
  }

  // --- muscoli
  const defs = muscleDefs();
  const counter = {};
  for (const def of defs) {
    const key = `${def.group}_${def.side}`; counter[key] = (counter[key] || 0);
    for (let i = 0; i < def.pts.length - 1; i++) {
      const name = `muscle_${def.group}_${def.side}_${counter[key]++}`;
      const A0 = def.pts[i](P0), B0 = def.pts[i + 1](P0);
      const L0 = A0.distanceTo(B0);
      const n = mesh(spindle(def.width * d.s, def.flat), MAT.muscle, name, { kind: 'muscle', group: def.group, side: def.side });
      root.add(n);
      const ai = i, bi = i + 1;
      animated.push({ node: n, update: P => orient(n, def.pts[ai](P), def.pts[bi](P), def.normal(P), true, L0) });
    }
  }

  // --- traiettoria illustrativa della barra (linea statica)
  {
    const pts = []; for (let i = 0; i <= 24; i++) pts.push(barPosition(b, i / 24));
    const tube = mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts), 24, 0.004, 6), MAT.gold, 'path_bar', { kind: 'path', label: 'Traiettoria indicativa della barra' });
    root.add(tube);
  }

  buildMachine(b, root, animated, d);
  return { root, animated, body: b };
}

function buildMachine(b, root, animated, d) {
  const m = machineDims(b);
  const ud = { kind: 'machine' };
  const frame = new THREE.Group(); frame.name = 'machine_frame'; frame.userData = ud; root.add(frame);
  const box = (name, w, h, dd, x, y, z, mat = MAT.frame) => { const n = mesh(new THREE.BoxGeometry(w, h, dd), mat, name, ud); n.position.set(x, y, z); frame.add(n); return n; };
  const tube = (name, A, B, r, mat = MAT.frame) => { const n = mesh(capsule(r, r, A.distanceTo(B), 12), mat, name, ud); orient(n, A, B, V(0, 0, 1)); frame.add(n); return n; };
  // basamento
  box('machine_base_long', 0.09, 0.06, 1.35, 0, 0.03, -0.35);
  box('machine_base_cross_f', 0.75, 0.06, 0.09, 0, 0.03, -0.98);
  box('machine_base_cross_r', 0.6, 0.06, 0.09, 0, 0.03, 0.28);
  // colonna con guide del pacco pesi
  box('machine_column_l', 0.08, 2.36, 0.08, -0.2, 1.18, -0.98);
  box('machine_column_r', 0.08, 2.36, 0.08, 0.2, 1.18, -0.98);
  box('machine_top_cross', 0.48, 0.08, 0.08, 0, 2.36, -0.98);
  for (const x of [-0.11, 0.11]) tube(`machine_guide_${x > 0 ? 'r' : 'l'}`, V(x, 0.06, m.stackZ), V(x, 2.2, m.stackZ), 0.011, MAT.steel);
  // trave superiore verso la carrucola anteriore
  box('machine_top_beam', 0.08, 0.09, Math.abs(m.pulleyF.z + 0.98) + 0.08, 0, 2.43, (m.pulleyF.z - 0.98) / 2);
  // supporto sedile e cuscino cosce
  tube('machine_seat_post', V(0, 0.06, 0.05), V(0, m.seatY - 0.05, 0.05), 0.03);
  box('machine_seat', 0.38, 0.07, 0.36, 0, m.seatY - 0.035, 0.05, MAT.pad);
  box('machine_seat_trim', 0.39, 0.012, 0.37, 0, m.seatY - 0.075, 0.05, MAT.gold);
  tube('machine_pad_post', V(0, 0.06, m.padZ - 0.12), V(0, m.padY, m.padZ - 0.12), 0.028);
  tube('machine_pad_arm', V(0, m.padY, m.padZ - 0.12), V(0, m.padY, m.padZ), 0.022);
  for (const side of [1, -1]) {
    const pad = mesh(capsule(0.045, 0.045, 0.2, 18), MAT.pad, `machine_thigh_pad_${side > 0 ? 'r' : 'l'}`, ud);
    orient(pad, V(0.02 * side, m.padY, m.padZ), V(0.22 * side, m.padY, m.padZ), V(0, 1, 0)); frame.add(pad);
  }
  tube('machine_pad_support', V(-0.02, m.padY, m.padZ), V(0.02, m.padY, m.padZ), 0.03);
  // pacco pesi: piastre sotto il perno ferme, sopra il perno in movimento
  const plates = m.plates, pin = m.pin;
  for (let i = 0; i < plates - pin; i++) box(`machine_plate_fixed_${i}`, 0.34, m.plate - 0.004, 0.16, 0, m.stackBaseY + m.plate * (i + 0.5), m.stackZ, MAT.plate);
  const moving = new THREE.Group(); moving.name = 'machine_stack_moving'; moving.userData = ud; root.add(moving);
  const baseMoving = m.stackBaseY + m.plate * (plates - pin);
  for (let i = 0; i < pin; i++) {
    const pl = mesh(new THREE.BoxGeometry(0.34, m.plate - 0.004, 0.16), MAT.plate, `machine_plate_${i}`, ud);
    pl.position.set(0, m.plate * (i + 0.5), 0); moving.add(pl);
    const edge = mesh(new THREE.BoxGeometry(0.342, 0.003, 0.162), MAT.gold, `machine_plate_edge_${i}`, ud);
    edge.position.set(0, m.plate * i + 0.002, 0); moving.add(edge);
  }
  const topPlate = mesh(new THREE.BoxGeometry(0.36, 0.03, 0.17), MAT.steel, 'machine_top_plate', ud); topPlate.position.set(0, m.plate * pin + 0.015, 0); moving.add(topPlate);
  const pinN = mesh(new THREE.CylinderGeometry(0.008, 0.008, 0.22, 8).rotateZ(Math.PI / 2), MAT.gold, 'machine_selector_pin', ud); pinN.position.set(0.05, m.plate * 0.5, 0.0); moving.add(pinN);
  const stackTopRest = baseMoving + m.plate * pin + 0.03;
  animated.push({ node: moving, update: (P, ms) => moving.position.set(0, baseMoving + ms.rise, m.stackZ) });
  // carrucole
  for (const [name, c] of [['machine_pulley_front', m.pulleyF], ['machine_pulley_rear', m.pulleyR]]) {
    const pu = new THREE.Group(); pu.name = name; pu.userData = ud; root.add(pu);
    const wheel = mesh(new THREE.CylinderGeometry(m.r, m.r, 0.03, 24).rotateZ(Math.PI / 2), MAT.steel, `${name}_wheel`, ud); pu.add(wheel);
    const spoke = mesh(new THREE.BoxGeometry(0.034, 0.012, m.r * 1.7), MAT.gold, `${name}_mark`, ud); pu.add(spoke);
    const housing = mesh(new THREE.BoxGeometry(0.07, 0.03, 0.1), MAT.frame, `${name}_housing`, ud); housing.position.set(0, m.r + 0.02, 0); frame.add(housing); housing.position.add(c);
    animated.push({ node: pu, update: (P, ms) => { pu.position.copy(c); pu.rotation.set(ms.pulleyAngle * (name.endsWith('front') ? -1 : 1), 0, 0); } });
  }
  // cavi
  tube('machine_cable_top', V(0, m.pulleyF.y + m.r, m.pulleyF.z), V(0, m.pulleyR.y + m.r, m.pulleyR.z), 0.0045, MAT.cable);
  const cBar = mesh(capsule(0.0045, 0.0045, 1, 6), MAT.cable, 'machine_cable_bar', ud); root.add(cBar);
  animated.push({ node: cBar, update: (P, ms) => { const A = ms.bar.clone().add(V(0, 0.07, 0)); const L = orient(cBar, A, ms.attach, V(0, 0, 1)); cBar.scale.set(1, L, 1); } });
  const cStack = mesh(capsule(0.0045, 0.0045, 1, 6), MAT.cable, 'machine_cable_stack', ud); root.add(cStack);
  animated.push({ node: cStack, update: (P, ms) => { const A = V(0, stackTopRest + ms.rise, m.stackZ); const B = V(0, m.pulleyR.y, m.pulleyR.z - m.r * 0); const L = orient(cStack, A, B, V(0, 0, 1)); cStack.scale.set(1, L, 1); } });
  // barra con estremità inclinate e impugnature
  const bar = new THREE.Group(); bar.name = 'machine_bar'; bar.userData = ud; root.add(bar);
  const mid = mesh(capsule(0.014, 0.014, 0.9, 12), MAT.steel, 'machine_bar_center', ud); orient(mid, V(-0.45, 0, 0), V(0.45, 0, 0), V(0, 0, 1)); bar.add(mid);
  for (const side of [1, -1]) {
    const end = mesh(capsule(0.014, 0.014, 0.2, 12), MAT.steel, `machine_bar_end_${side > 0 ? 'r' : 'l'}`, ud);
    orient(end, V(0.45 * side, 0, 0), V(0.64 * side, -0.07, 0), V(0, 0, 1)); bar.add(end);
    const grip = mesh(capsule(0.017, 0.017, 0.13, 12), MAT.gold, `machine_grip_${side > 0 ? 'r' : 'l'}`, ud);
    orient(grip, V((d.gripHalf - 0.065) * side, 0, 0), V((d.gripHalf + 0.065) * side, 0, 0), V(0, 0, 1)); bar.add(grip);
    // dita avvolte sull'impugnatura (contatto mano-barra)
    const fing = mesh(new THREE.TorusGeometry(0.024, 0.011, 6, 14, Math.PI * 1.4).rotateY(Math.PI / 2).rotateX(-Math.PI * 0.2), MAT.skin, `skin_fingers_${side > 0 ? 'dx' : 'sx'}`, { kind: 'skin' });
    fing.position.set(d.gripHalf * side, 0, 0); bar.add(fing);
  }
  const hook = mesh(new THREE.TorusGeometry(0.02, 0.005, 6, 12), MAT.steel, 'machine_bar_hook', ud); hook.position.set(0, 0.05, 0); bar.add(hook);
  const hookRod = mesh(capsule(0.004, 0.004, 0.035, 6), MAT.steel, 'machine_bar_hook_rod', ud); hookRod.position.set(0, 0.012, 0); bar.add(hookRod);
  animated.push({ node: bar, update: (P, ms) => bar.position.copy(ms.bar) });
}

// Applica la posa al tempo t (secondi) — usato sia per la generazione della clip sia per i test
export function applyAt(scene, time) {
  const p = phaseAt(time);
  const P = computePose(scene.body, p);
  const ms = machineState(scene.body, p);
  for (const a of scene.animated) a.update(P, ms);
  return { p, P, ms };
}
