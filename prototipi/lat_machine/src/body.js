// KORE – corpo anatomico continuo (originale, generato da codice).
// Il corpo è scolpito come campo di distanza: un nucleo (tronco, arti, testa) a cui si fondono
// i ventri muscolari con solchi morbidi. La superficie è estratta con marching cubes nella posa
// iniziale, poi è "pelle" collegata a 8 ossa (skinning glTF) e segue la stessa clip dell'avatar.
// Ogni vertice porta l'indice del muscolo più vicino: il visualizzatore lo colora secondo il ruolo.
import * as THREE from 'three';
import { MarchingCubes } from 'three/examples/jsm/objects/MarchingCubes.js';
import { mergeVertices } from 'three/examples/jsm/utils/BufferGeometryUtils.js';

const V = (x = 0, y = 0, z = 0) => new THREE.Vector3(x, y, z);
const _m = new THREE.Matrix4();

// gruppi non muscolari della superficie
export const SURFACE_GROUPS = ['corpo', 'testa', 'pantaloncini', 'top', 'scarpe'];

function capsuleSDF(a, b, r1, r2) {
  const ab = b.clone().sub(a), l2 = ab.lengthSq();
  return (x, y, z) => {
    const px = x - a.x, py = y - a.y, pz = z - a.z;
    let t = (px * ab.x + py * ab.y + pz * ab.z) / l2; t = t < 0 ? 0 : t > 1 ? 1 : t;
    const dx = px - ab.x * t, dy = py - ab.y * t, dz = pz - ab.z * t;
    return Math.sqrt(dx * dx + dy * dy + dz * dz) - (r1 + (r2 - r1) * t);
  };
}
// ellissoide orientato: asse Y lungo "dir", Z verso "zHint"
function ellipsoidSDF(c, r, dir = V(0, 1, 0), zHint = V(0, 0, 1)) {
  const y = dir.clone().normalize();
  let z = zHint.clone().sub(y.clone().multiplyScalar(zHint.dot(y)));
  if (z.lengthSq() < 1e-8) z = Math.abs(y.x) < 0.9 ? V(1, 0, 0) : V(0, 0, 1);
  z.normalize(); const x = y.clone().cross(z).normalize();
  const rm = Math.min(r[0], r[1], r[2]);
  return (px, py, pz) => {
    const dx = px - c.x, dy = py - c.y, dz = pz - c.z;
    const lx = (dx * x.x + dy * x.y + dz * x.z) / r[0], ly = (dx * y.x + dy * y.y + dz * y.z) / r[1], lz = (dx * z.x + dy * z.y + dz * z.z) / r[2];
    return (Math.sqrt(lx * lx + ly * ly + lz * lz) - 1) * rm;
  };
}
function bboxCapsule(a, b, r) { return new THREE.Box3().setFromPoints([a, b]).expandByScalar(r); }
function bboxEll(c, r) { const m = Math.max(...r); return new THREE.Box3(c.clone().subScalar(m), c.clone().addScalar(m)); }

// polinomio smooth-min / smooth-max
const smin = (a, b, k) => { const h = Math.max(k - Math.abs(a - b), 0) / k; return Math.min(a, b) - h * h * k * 0.25; };
const smax = (a, b, k) => -smin(-a, -b, k);

export function buildBodyPrimitives(b, P) {
  const d = P.d, s = d.s, prims = [];
  const L = (x, y, z, k) => P.L(x, y, z, k);
  const T = (v) => v.clone().applyQuaternion(P.trunkQ);            // direzione nel sistema del tronco
  const UP = T(V(0, 1, 0)), FWD = T(V(0, 0, -1)), BACK = T(V(0, 0, 1));
  const mus = b.breast ? 0.86 : 1;                                   // massa muscolare naturale, minore nella donna
  const add = (o) => prims.push(o);
  const cap = (a, bb, r1, r2, group, bone, k = 0.018) => add({ f: capsuleSDF(a, bb, r1, r2), box: bboxCapsule(a, bb, Math.max(r1, r2)), group, bone, k });
  const ell = (c, r, dir, zh, group, bone, k = 0.018) => add({ f: ellipsoidSDF(c, r, dir, zh), box: bboxEll(c, r), group, bone, k });
  const sub = (c, r, dir, zh, bone, k = 0.01) => add({ f: ellipsoidSDF(c, r, dir, zh), box: bboxEll(c, r), group: null, bone, k, sub: true });

  // ---------- tronco e bacino (nucleo morbido)
  ell(L(0, 0.05, 0.005), [0.165 * d.xh, 0.11 * s, 0.115 * s], UP, BACK, 'corpo', 'trunk', 0.06);
  ell(L(0, 0.2, -0.002), [0.14 * (b.waistW / 0.30), 0.125 * s, 0.1 * s], UP, BACK, 'corpo', 'trunk', 0.07);
  ell(L(0, 0.355, 0.012), [0.148 * d.xc, 0.14 * s, 0.112 * s], UP, BACK, 'corpo', 'trunk', 0.05);
  ell(L(0, 0.45, 0.02), [0.155 * d.xs, 0.075 * s, 0.09 * s], UP, BACK, 'corpo', 'trunk', 0.04);
  cap(L(0, 0.48, 0.025), L(0, 0.635, 0.012), 0.068 * s, 0.054 * s, 'corpo', 'trunk', 0.045);
  // testa nel proprio sistema (ruota sul collo rispetto al tronco)
  const LH = (x, y, z) => { const t = P.d; return V(x * t.xc, y * t.s, z * t.s).sub(P.headPivotL).applyQuaternion(P.headQ).add(P.headPivot); };
  const HU = V(0, 1, 0).applyQuaternion(P.headQ), HB = V(0, 0, 1).applyQuaternion(P.headQ);
  // testa: cranio, viso, mandibola, naso, arcate, zigomi, orecchie, orbite
  ell(LH(0, 0.722, 0.012), [0.074 * s, 0.092 * s, 0.093 * s], HU, HB, 'testa', 'trunk', 0.02);
  ell(LH(0, 0.68, -0.035), [0.066 * s, 0.072 * s, 0.07 * s], HU, HB, 'testa', 'trunk', 0.03);
  ell(LH(0, 0.642, -0.045), [0.05 * s, 0.032 * s, 0.05 * s], HU, HB, 'testa', 'trunk', 0.03);
  ell(LH(0, 0.622, -0.078), [0.022 * s, 0.017 * s, 0.018 * s], HU, HB, 'testa', 'trunk', 0.02);
  cap(LH(0, 0.703, -0.098), LH(0, 0.668, -0.112), 0.008 * s, 0.012 * s, 'testa', 'trunk', 0.012);
  cap(LH(-0.042, 0.712, -0.088), LH(0.042, 0.712, -0.088), 0.011 * s, 0.011 * s, 'testa', 'trunk', 0.014);
  for (const sd of [1, -1]) {
    ell(LH(0.042 * sd, 0.676, -0.08), [0.013 * s, 0.01 * s, 0.012 * s], HU, HB, 'testa', 'trunk', 0.02);
    ell(LH(0.077 * sd, 0.69, 0.0), [0.011 * s, 0.03 * s, 0.02 * s], HU, HB, 'testa', 'trunk', 0.008);
  }
  // collo: sternocleidomastoidei
  for (const sd of [1, -1]) cap(L(0.05 * sd, 0.65, -0.005), L(0.018 * sd, 0.49, -0.06), 0.014 * s, 0.011 * s, 'collo', 'trunk', 0.025);

  ell(L(0, 0.43, 0.088), [0.08 * s, 0.13 * s, 0.02 * s], UP, BACK, 'trapezio_medio_inferiore', 'trunk', 0.04);

  for (const side of [1, -1]) {
    const S = P.sides[side], first = prims.length;
    // cornice del braccio (stessa dell'IK)
    const u = S.elbow.clone().sub(S.shoulder).normalize();
    const pole = V(1.0 * side, -0.8, 0.3).normalize();
    const f = pole.clone().sub(u.clone().multiplyScalar(pole.dot(u))).normalize().negate();
    const m = u.clone().cross(f).multiplyScalar(-side).normalize();      // mediale approssimato
    const v = S.wrist.clone().sub(S.elbow).normalize();
    const f2 = f.clone().sub(u).sub(v.clone().multiplyScalar(f.clone().sub(u).dot(v))).normalize();
    const H = (t, df, dm) => S.shoulder.clone().addScaledVector(u, t).addScaledVector(f, df).addScaledVector(m, dm);
    const F = (t, df, dm) => S.elbow.clone().addScaledVector(v, t).addScaledVector(f2, df).addScaledVector(m, dm);
    const up = d.upper, fo = d.fore;

    // ---------- muscoli del tronco
    // pettorale: tre fasci a ventaglio dallo sterno all'omero
    const pecIns = H(0.07 * s, 0.018, 0.0);
    // pettorale: lamina larga sul torace che converge verso l'omero
    ell(L(0.065 * side, 0.4, -0.088), [0.06 * s, 0.06 * s, 0.022 * s * mus], T(V(0.5 * side, 1, 0)), FWD, 'grande_pettorale_sternocostale', 'trunk', 0.03);
    cap(L(0.07 * side, 0.4, -0.09), pecIns, 0.02 * s * mus, 0.013 * s, 'grande_pettorale_sternocostale', 'trunk', 0.03);
    if (b.breast) ell(L(0.06 * side, 0.36, -0.12), [0.055 * s, 0.05 * s, 0.04 * s], UP, FWD, 'top', 'trunk', 0.03);
    cap(L(0.06 * side, 0.465, -0.07), pecIns, 0.016 * s * mus, 0.012 * s, 'grande_pettorale_clavicolare', 'trunk', 0.025);
    // grande dorsale: fasci a ventaglio che avvolgono il torace verso l'ascella
    const latIns = H(0.085 * s, 0.01, 0.012);
    for (const [ox, oy, oz, vx, vy, vz, r] of [[0.02, 0.40, 0.115, 0.11, 0.37, 0.10, 0.022], [0.02, 0.30, 0.11, 0.145, 0.30, 0.07, 0.026], [0.03, 0.19, 0.10, 0.15, 0.22, 0.045, 0.024], [0.09, 0.12, 0.08, 0.155, 0.17, 0.02, 0.02]]) {
      const via = L(vx * side, vy, vz);
      cap(L(ox * side, oy, oz - 0.008), via, 0.6 * r * s * mus, 0.6 * r * s * mus, 'grande_dorsale', 'trunk', 0.03);
      cap(via, latIns, 0.6 * r * s * mus, 0.014 * s, 'grande_dorsale', 'trunk', 0.03);
    }
    // lamina del dorsale: dà al muscolo una superficie unica e larga (a "V") invece di fasci separati
    ell(L(0.095 * side, 0.27, 0.078), [0.075 * s, 0.14 * s, 0.032 * s], UP, V(0.55 * side, 0, 1).applyQuaternion(P.trunkQ), 'grande_dorsale', 'trunk', 0.04);
    cap(vlerp(S.supAng, S.infAng, 0.95), H(0.1 * s, 0.004, 0.018), 0.022 * s * mus, 0.014 * s, 'grande_rotondo', 'scap', 0.012);
    ell(vlerp(S.supAng, S.infAng, 0.55).addScaledVector(BACK, 0.012), [0.04 * s, 0.05 * s, 0.014 * s], S.infAng.clone().sub(S.supAng), BACK, 'infraspinato', 'scap', 0.016);
    cap(L(0.0, 0.5, 0.115), vlerp(S.supAng, S.infAng, 0.5).addScaledVector(BACK, 0.004), 0.012 * s, 0.011 * s, 'romboidi', 'trunk', 0.025);
    // trapezio
    cap(L(0.025 * side, 0.64, 0.03), S.acrom.clone().addScaledVector(BACK, 0.005), 0.034 * s * mus, 0.016 * s, 'trapezio_superiore', 'trunk', 0.035);
    cap(L(0.0, 0.48, 0.12), S.acrom.clone().addScaledVector(BACK, 0.015), 0.014 * s, 0.011 * s, 'trapezio_medio_inferiore', 'trunk', 0.024);
    cap(L(0.0, 0.31, 0.115), vlerp(S.supAng, S.acrom, 0.25).addScaledVector(BACK, 0.01), 0.013 * s, 0.01 * s, 'trapezio_medio_inferiore', 'trunk', 0.024);
    // erettori spinali, retto dell'addome con intersezioni tendinee leggere, obliqui
    cap(L(0.03 * side, 0.05, 0.1), L(0.03 * side, 0.42, 0.112), 0.022 * s, 0.016 * s, 'erettori_spinali', 'trunk', 0.016);
    cap(L(0.033 * side, 0.04, -0.085), L(0.046 * side, 0.31, -0.098), 0.02 * s * mus, 0.022 * s * mus, 'retto_addome', 'trunk', 0.03);
    for (const y of [0.13, 0.21, 0.28]) sub(L(0.042 * side, y, -0.15), [0.03 * s, 0.004 * s, 0.012 * s], UP, FWD, 'trunk', 0.006);
    ell(L(0.125 * side, 0.18, -0.03), [0.035 * s, 0.085 * s, 0.06 * s], UP, V(side, 0, 0), 'obliqui', 'trunk', 0.045);
    // gluteo (sotto i pantaloncini)
    ell(L(0.085 * side, 0.03, 0.08, 'h'), [0.08 * d.xh, 0.075 * s, 0.065 * s], UP, BACK, 'gluteo_massimo', 'trunk', 0.03);

    // ---------- spalla e braccio
    ell(S.shoulder.clone().addScaledVector(u, 0.02).addScaledVector(m, -0.012), [0.045 * s * mus, 0.06 * s, 0.045 * s * mus], u, f, 'deltoide_medio', 'upperarm', 0.014);
    cap(S.acrom.clone().addScaledVector(FWD, 0.03), H(0.15 * s, 0.01, -0.016), 0.026 * s * mus, 0.012 * s, 'deltoide_anteriore', 'upperarm', 0.012);
    cap(S.acrom.clone().addScaledVector(V(side, 0, 0), 0.01), H(0.15 * s, 0, -0.02), 0.028 * s * mus, 0.012 * s, 'deltoide_medio', 'upperarm', 0.012);
    cap(S.acrom.clone().addScaledVector(BACK, 0.035), H(0.15 * s, -0.012, -0.016), 0.026 * s * mus, 0.012 * s, 'deltoide_posteriore', 'upperarm', 0.012);
    cap(H(0.02, 0, 0), H(up * 0.98, 0, 0), 0.036 * s, 0.03 * s, 'corpo', 'upperarm', 0.03);
    ell(H(up * 0.52, 0.026, 0.002), [0.022 * s * mus, 0.075 * s, 0.024 * s * mus], u, f, 'bicipite_brachiale', 'upperarm', 0.012);
    ell(H(up * 0.7, 0.016, 0.012), [0.02 * s, 0.05 * s, 0.018 * s], u, f, 'brachiale', 'upperarm', 0.012);
    ell(H(up * 0.45, -0.027, 0.0), [0.027 * s * mus, 0.095 * s, 0.025 * s * mus], u, f, 'tricipite_brachiale', 'upperarm', 0.012);
    // avambraccio
    cap(F(0.0, 0, 0), F(fo, 0, 0), 0.034 * s, 0.021 * s, 'corpo', 'forearm', 0.025);
    ell(F(0.06 * s, 0.012, -0.018), [0.02 * s, 0.07 * s, 0.018 * s], v, f2, 'brachioradiale', 'forearm', 0.012);
    ell(F(0.08 * s, 0.01, 0.018), [0.022 * s, 0.075 * s, 0.018 * s], v, f2, 'flessori_avambraccio', 'forearm', 0.012);
    // mano
    const handDir = S.grip.clone().sub(S.wrist);
    ell(S.wrist.clone().addScaledVector(handDir, 0.55), [0.042 * s, d.grip * 0.62, 0.016 * s], handDir, f2, 'corpo', 'hand', 0.015);

    // ---------- gamba (coscia orizzontale sotto il cuscino, tibia verticale)
    const th = S.knee.clone().sub(S.hip).normalize(), sh = S.ankle.clone().sub(S.knee).normalize();
    const Th = (t, up_, out) => S.hip.clone().addScaledVector(th, t).add(V(out * side, up_, 0));
    cap(S.hip.clone().add(V(0, 0, 0.03)), S.knee, (b.breast ? 0.08 : 0.074) * s, 0.048 * s, 'corpo', 'thigh', 0.04);
    ell(Th(d.thigh * 0.5, 0.045, 0.0), [0.04 * s * mus, d.thigh * 0.42, 0.034 * s], th, V(0, 1, 0), 'quadricipite', 'thigh', 0.016);
    ell(Th(d.thigh * 0.48, 0.015, 0.05), [0.04 * s * mus, d.thigh * 0.4, 0.034 * s], th, V(side, 0, 0), 'quadricipite', 'thigh', 0.016);
    ell(Th(d.thigh * 0.78, 0.022, -0.04), [0.036 * s, d.thigh * 0.2, 0.03 * s], th, V(-side, 0, 0), 'quadricipite', 'thigh', 0.016);
    ell(Th(d.thigh * 0.5, -0.035, 0.0), [0.042 * s, d.thigh * 0.4, 0.03 * s], th, V(0, -1, 0), 'femorali', 'thigh', 0.02);
    ell(S.knee.clone().add(V(0, 0.022, -0.035)), [0.024 * s, 0.022 * s, 0.014 * s], V(0, 1, 0), V(0, 0, -1), 'corpo', 'shank', 0.01);
    cap(S.knee, S.ankle.clone().add(V(0, 0.03, 0)), 0.046 * s, 0.026 * s, 'corpo', 'shank', 0.03);
    ell(S.knee.clone().addScaledVector(sh, d.shank * 0.3).add(V(0.018 * side, 0, 0.03)), [0.03 * s, d.shank * 0.22, 0.026 * s], sh, V(0, 0, 1), 'gastrocnemio', 'shank', 0.014);
    ell(S.knee.clone().addScaledVector(sh, d.shank * 0.28).add(V(-0.016 * side, 0, 0.03)), [0.028 * s, d.shank * 0.24, 0.026 * s], sh, V(0, 0, 1), 'gastrocnemio', 'shank', 0.014);
    ell(S.knee.clone().addScaledVector(sh, d.shank * 0.4).add(V(0.016 * side, 0, -0.03)), [0.016 * s, d.shank * 0.3, 0.014 * s], sh, V(0, 0, -1), 'tibiale_anteriore', 'shank', 0.012);
    // scarpa
    const heel = S.heel, toe = S.toe;
    cap(heel.clone().add(V(0, 0.035, 0.0)), toe.clone().add(V(0, 0.025, 0)), 0.042 * s, 0.035 * s, 'scarpe', 'foot', 0.03);
    cap(S.ankle.clone().add(V(0, -0.015, 0.01)), heel.clone().add(V(0, 0.04, 0)), 0.04 * s, 0.04 * s, 'scarpe', 'foot', 0.03);
    const sfx = side === 1 ? '_dx' : '_sx';
    for (let i = first; i < prims.length; i++) if (prims[i].bone !== 'trunk') prims[i].bone += sfx;
  }
  for (const p of prims) if (p.group === 'testa') p.bone = 'head';
  return prims;
}
const vlerp = (a, b, t) => a.clone().lerp(b, t);

// Estrae la superficie. res = celle per lato del cubo che contiene il corpo
export function polygonizeBody(prims, res = 200) {
  const box = new THREE.Box3(); for (const p of prims) if (!p.sub) box.union(p.box);
  box.expandByScalar(0.03);
  const center = box.getCenter(V()), size = box.getSize(V());
  const half = Math.max(size.x, size.y, size.z) / 2;
  const mc = new MarchingCubes(res, new THREE.MeshBasicMaterial(), false, false, 600000);
  mc.isolation = 0;
  const N = res, field = mc.field, cell = (2 * half) / N;
  // campo: distanza con segno (negativa dentro). Il marching cubes usa "valore alto = dentro".
  const sdf = new Float32Array(N * N * N).fill(0.08);
  const toIdx = (w, axis) => Math.round(((w - center.getComponent(axis)) / half) * (N / 2) + N / 2);
  const order = prims.filter(p => !p.sub).concat(prims.filter(p => p.sub));
  for (const p of order) {
    const b = p.box.clone().expandByScalar(p.k + 0.02);
    const x0 = Math.max(1, toIdx(b.min.x, 0)), x1 = Math.min(N - 2, toIdx(b.max.x, 0));
    const y0 = Math.max(1, toIdx(b.min.y, 1)), y1 = Math.min(N - 2, toIdx(b.max.y, 1));
    const z0 = Math.max(1, toIdx(b.min.z, 2)), z1 = Math.min(N - 2, toIdx(b.max.z, 2));
    for (let z = z0; z <= z1; z++) {
      const wz = center.z + ((z - N / 2) / (N / 2)) * half;
      for (let y = y0; y <= y1; y++) {
        const wy = center.y + ((y - N / 2) / (N / 2)) * half;
        let q = z * N * N + y * N + x0;
        for (let x = x0; x <= x1; x++, q++) {
          const wx = center.x + ((x - N / 2) / (N / 2)) * half;
          const dd = p.f(wx, wy, wz);
          sdf[q] = p.sub ? smax(sdf[q], -dd, p.k) : smin(sdf[q], dd, p.k);
        }
      }
    }
  }
  for (let i = 0; i < field.length; i++) field[i] = -sdf[i];
  mc.update();
  const count = mc.count;
  let g = new THREE.BufferGeometry();
  const pos = new Float32Array(count * 3);
  for (let i = 0; i < count; i++) {
    pos[i * 3] = center.x + mc.positionArray[i * 3] * half;
    pos[i * 3 + 1] = center.y + mc.positionArray[i * 3 + 1] * half;
    pos[i * 3 + 2] = center.z + mc.positionArray[i * 3 + 2] * half;
  }
  g.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  g = mergeVertices(g, 1e-5);
  g.computeVertexNormals();
  return { geometry: g, cell };
}

// gruppo (muscolo) e pesi di skinning per ogni vertice
export function annotate(geometry, prims, boneNames, groupNames, clothing, smoothIt = 10) {
  const pos = geometry.getAttribute('position'), n = pos.count;
  const grp = new Uint8Array(n), idx = new Uint8Array(n * 4), wts = new Uint8Array(n * 4);
  const boneIndex = Object.fromEntries(boneNames.map((b, i) => [b, i]));
  const gIndex = Object.fromEntries(groupNames.map((g, i) => [g, i]));
  const add = prims.filter(p => !p.sub);
  const sigma = 0.02, B = boneNames.length, W = new Float32Array(B * n);
  for (let i = 0; i < n; i++) {
    const x = pos.getX(i), y = pos.getY(i), z = pos.getZ(i);
    let best = Infinity, bestG = 'corpo';
    const perBone = new Float64Array(boneNames.length).fill(Infinity);
    for (const p of add) {
      if (x < p.box.min.x - 0.06 || x > p.box.max.x + 0.06 || y < p.box.min.y - 0.06 || y > p.box.max.y + 0.06 || z < p.box.min.z - 0.06 || z > p.box.max.z + 0.06) continue;
      const dd = p.f(x, y, z);
      // i muscoli vincono sul nucleo a parità di distanza, così restano leggibili
      const score = p.group === 'corpo' ? dd + 0.012 : dd;
      if (score < best) { best = score; bestG = p.group; }
      const bi = boneIndex[p.bone]; if (dd < perBone[bi]) perBone[bi] = dd;
    }
    const cl = clothing(x, y, z, bestG);
    grp[i] = gIndex[cl || bestG] ?? 0;
    const mn = Math.min(...perBone); let sum = 0;
    for (let bi = 0; bi < B; bi++) { const w = perBone[bi] === Infinity ? 0 : Math.exp(-Math.max(0, perBone[bi] - mn) / sigma); W[bi * n + i] = w; sum += w; }
    for (let bi = 0; bi < B; bi++) W[bi * n + i] = sum > 0 ? W[bi * n + i] / sum : 0;
  }
  // pesi ammorbiditi lungo la superficie: le articolazioni si piegano senza pieghe nette
  const ix = geometry.index.array, deg = new Uint32Array(n + 1);
  for (let t = 0; t < ix.length; t++) deg[ix[t] + 1] += 2;
  for (let i = 0; i < n; i++) deg[i + 1] += deg[i];
  const nb = new Uint32Array(deg[n]), fill = deg.slice(0, n);
  for (let t = 0; t < ix.length; t += 3) for (let e = 0; e < 3; e++) { const a = ix[t + e], c = ix[t + (e + 1) % 3]; nb[fill[a]++] = c; nb[fill[c]++] = a; }
  const tmp = new Float32Array(n);
  for (let bi = 0; bi < B; bi++) {
    const off = bi * n;
    for (let it = 0; it < smoothIt; it++) {
      for (let i = 0; i < n; i++) { let acc = 0; const c = deg[i + 1] - deg[i]; for (let j = deg[i]; j < deg[i + 1]; j++) acc += W[off + nb[j]]; tmp[i] = c ? 0.4 * W[off + i] + 0.6 * acc / c : W[off + i]; }
      W.set(tmp, off);
    }
  }
  const order = new Array(B);
  for (let i = 0; i < n; i++) {
    for (let bi = 0; bi < B; bi++) order[bi] = bi;
    order.sort((a, c) => W[c * n + i] - W[a * n + i]);
    let sum = 0; for (let k = 0; k < 4; k++) sum += W[order[k] * n + i];
    // pesi a 8 bit normalizzati (somma esatta 255)
    let left = 255;
    for (let k = 1; k < 4; k++) { const q = sum > 0 ? Math.round(255 * W[order[k] * n + i] / sum) : 0; wts[i * 4 + k] = q; left -= q; }
    wts[i * 4] = Math.max(0, left);
    for (let k = 0; k < 4; k++) idx[i * 4 + k] = wts[i * 4 + k] > 0 ? order[k] : 0;
  }
  geometry.setAttribute('_muscle', new THREE.Uint8BufferAttribute(grp, 1));
  geometry.setAttribute('skinIndex', new THREE.Uint8BufferAttribute(idx, 4));
  geometry.setAttribute('skinWeight', new THREE.Uint8BufferAttribute(wts, 4, true));
  geometry.deleteAttribute('normal');   // ricalcolate dal visualizzatore: file più leggero
}

// matrice mondo di un osso: origine nel giunto prossimale, asse Y lungo il segmento
export function boneWorld(name, P) {
  const q = new THREE.Quaternion(); let p = V();
  const frame = (A, B, zHint) => {
    const y = B.clone().sub(A).normalize();
    let z = zHint.clone().sub(y.clone().multiplyScalar(zHint.dot(y)));
    if (z.lengthSq() < 1e-8) z = V(1, 0, 0); z.normalize();
    const x = y.clone().cross(z).normalize(); z = x.clone().cross(y).normalize();
    _m.makeBasis(x, y, z); q.setFromRotationMatrix(_m); p = A.clone();
  };
  const [part, sd] = name.split('_'); const side = sd === 'dx' ? 1 : -1; const S = P.sides[side];
  const armF = () => {
    const u = S.elbow.clone().sub(S.shoulder).normalize();
    const pole = V(1.0 * side, -0.8, 0.3).normalize();
    const f = pole.clone().sub(u.clone().multiplyScalar(pole.dot(u))).normalize().negate();
    const v = S.wrist.clone().sub(S.elbow).normalize();
    const f2 = f.clone().sub(u).sub(v.clone().multiplyScalar(f.clone().sub(u).dot(v))).normalize();
    return { f, f2 };
  };
  if (part === 'trunk') { q.copy(P.trunkQ); p = P.hipC.clone(); }
  else if (part === 'head') { q.copy(P.headQ); p = P.headPivot.clone(); }
  else if (part === 'upperarm') frame(S.shoulder, S.elbow, armF().f);
  else if (part === 'forearm') frame(S.elbow, S.wrist, armF().f2);
  else if (part === 'hand') frame(S.wrist, S.grip, armF().f2);
  else if (part === 'thigh') frame(S.hip, S.knee, V(0, 1, 0));
  else if (part === 'shank') frame(S.knee, S.ankle, V(0, 0, -1));
  else if (part === 'foot') { p = S.ankle.clone(); }
  else if (part === 'scap') frame(S.supAng, S.infAng, V(0, 0, 1).applyQuaternion(P.trunkQ));
  return { p, q };
}
