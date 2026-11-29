// KORE – visualizzatore del prototipo lat_machine (nessuna rete esterna, nessun dato utente)
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js';
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js';
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js';
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js';

const EXERCISE_ID = 'lat_machine';
// database comune: nel repository è due cartelle sopra; nelle copie di anteprima è accanto alla pagina
const DB_BASES = [new URL('../../kore-science/', import.meta.url), new URL('./kore-science/', import.meta.url)];
const PREF_KEY = 'kore_avatar_pref';
const $ = s => document.querySelector(s);
const ROLE = {
  motore_principale: { label: 'Principale', color: 0xff4a26, css: 'var(--prim)' },
  sinergico: { label: 'Assistenza', color: 0xff9a4d, css: 'var(--syn)' },
  stabilizzatore: { label: 'Stabilizzazione', color: 0x5fd4ee, css: 'var(--stab)' },
  altro: { label: 'Non evidenziato', color: 0x6b4440, css: 'var(--neutral)' },
};

const state = {
  playing: !matchMedia('(prefers-reduced-motion: reduce)').matches,
  speed: 1, time: 0, duration: 4.4, mode: 'studio', avatar: 'both',
  highlight: true, joints: true, path: true, low: false,
  op: { skin: 0.14, muscle: 0.62, bone: 1, machine: 1 },
  group: {},         // id → 'visible' | 'transparent' | 'hidden'
  roles: {}, anatomy: null, exercise: null, refs: null,
};
try { const p = localStorage.getItem(PREF_KEY); if (p) state.avatar = p; } catch (e) { /* preferenza solo locale */ }
if (navigator.hardwareConcurrency && navigator.hardwareConcurrency <= 4) state.low = true;
if (new URLSearchParams(location.search).has('hq')) state.low = false;

// ------------------------------------------------------------ dati scientifici comuni
async function loadData() {
  const get = async f => {
    for (const base of DB_BASES) { try { const r = await fetch(new URL(f, base)); if (r.ok) return await r.json(); } catch (e) { /* prova il percorso successivo */ } }
    throw new Error('database non trovato');
  };
  try {
    const [ex, an, rf] = await Promise.all([get('exercises.json'), get('anatomy.json'), get('references.json')]);
    state.exercise = ex.esercizi.find(e => e.id === EXERCISE_ID) || null;
    state.anatomy = an; state.refs = rf;
    if (state.exercise) for (const g of state.exercise.anatomia.gruppi_muscolari) state.roles[g.id] = g.ruolo;
  } catch (e) {
    state.exercise = null;
  }
}

// ------------------------------------------------------------ WebGL o alternativa
function hasWebGL() {
  try { const c = document.createElement('canvas'); return !!(c.getContext('webgl2') || c.getContext('webgl')); } catch (e) { return false; }
}

const canvas = $('#c');
let renderer, scene, camera, controls, composer;
const loaded = {};   // id → { root, mixer, action, mats, groups }
const loader = new GLTFLoader();

function initGL() {
  renderer = new THREE.WebGLRenderer({ canvas, antialias: !state.low, alpha: true, powerPreference: 'low-power' });
  renderer.setPixelRatio(state.low ? 1 : Math.min(devicePixelRatio, 2));
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.toneMapping = THREE.ACESFilmicToneMapping; renderer.toneMappingExposure = 1.05;
  scene = new THREE.Scene();
  scene.background = new THREE.Color(0x050506);
  scene.fog = new THREE.Fog(0x050506, 5, 11);
  camera = new THREE.PerspectiveCamera(38, 1, 0.05, 30);
  controls = new OrbitControls(camera, canvas);
  controls.enableDamping = true; controls.minDistance = 0.6; controls.maxDistance = 8;
  controls.listenToKeyEvents(canvas);
  // luce da studio: occhio di bue dall'alto, riempimento morbido, controluce freddo
  scene.add(new THREE.HemisphereLight(0xe8ecf2, 0x060606, 0.7));
  const fill = new THREE.DirectionalLight(0xfff4e8, 0.5); fill.position.set(-1.5, 2.6, -3.6); scene.add(fill);
  const spot = new THREE.SpotLight(0xffffff, 32, 12, Math.PI / 5.5, 0.55, 1.6); spot.position.set(0.6, 5.2, 1.8); spot.target.position.set(0, 1, -0.3);
  scene.add(spot, spot.target);
  const key = new THREE.DirectionalLight(0xffffff, 1.1); key.position.set(2.5, 3, 3.5); scene.add(key);
  const rim = new THREE.DirectionalLight(0xbfd8ff, 1.4); rim.position.set(-3, 2.8, -2.5); scene.add(rim);
  const floor = new THREE.Mesh(new THREE.CircleGeometry(6, 64), new THREE.MeshStandardMaterial({ color: 0x0b0b0c, roughness: 0.22, metalness: 0.65 }));
  floor.rotation.x = -Math.PI / 2; scene.add(floor);
  const ring = new THREE.Mesh(new THREE.RingGeometry(1.95, 1.962, 96), new THREE.MeshBasicMaterial({ color: 0xd4af63, transparent: true, opacity: 0.22 }));
  ring.rotation.x = -Math.PI / 2; ring.position.y = 0.002; scene.add(ring);
  if (!state.low) {
    composer = new EffectComposer(renderer);
    composer.addPass(new RenderPass(scene, camera));
    composer.addPass(new UnrealBloomPass(new THREE.Vector2(512, 512), 0.55, 0.5, 0.78));
    composer.addPass(new OutputPass());
  }
  addEventListener('resize', resize); resize();
  setView('three');
}

function resize() {
  const r = canvas.getBoundingClientRect();
  renderer.setSize(r.width, r.height, false);
  if (composer) composer.setSize(r.width, r.height);
  camera.aspect = r.width / Math.max(1, r.height); camera.updateProjectionMatrix();
}

function setView(v) {
  const wide = state.avatar === 'both' ? 1.35 : 1;
  const tgt = new THREE.Vector3(0, 1.15, -0.25);
  const pos = {
    front: [-2.5 * wide, 1.5, -2.7 * wide], side: [3.3 * wide, 1.4, -0.2], back: [0, 1.6, 3.2 * wide], three: [2.4 * wide, 1.75, 2.6 * wide],
  }[v];
  camera.position.set(...pos); controls.target.copy(tgt); controls.update();
  document.querySelectorAll('[data-view]').forEach(b => b.classList.toggle('on', b.dataset.view === v));
}

// ------------------------------------------------------------ materiali per livello e ruolo
function makeMats() {
  const std = (c, { roughness, ...rest } = {}) => (state.low ? new THREE.MeshLambertMaterial({ color: c, ...rest }) : new THREE.MeshStandardMaterial({ color: c, roughness: roughness ?? 0.55, ...rest }));
  const mats = {
    skin: std(0xd6d7da, { transparent: true, depthWrite: false, roughness: 0.62 }),
    bone: std(0xe8dfcf), joint: new THREE.MeshBasicMaterial({ color: 0xd4af63 }), path: new THREE.MeshBasicMaterial({ color: 0xd4af63, transparent: true, opacity: 0.8 }),
    muscle: {},
  };
  for (const [k, r] of Object.entries(ROLE)) mats.muscle[k] = std(r.color, { transparent: true, emissive: k === 'motore_principale' ? 0x3a2a08 : 0x000000 });
  mats.muscleFaded = std(0x8a4a40, { transparent: true });
  // vista studio: i muscoli coinvolti "accesi" attraverso la pelle, come una radiografia luminosa
  mats.glow = {};
  for (const [k, r] of Object.entries(ROLE)) mats.glow[k] = new THREE.MeshBasicMaterial({ color: r.color, transparent: true, opacity: 0.5, blending: THREE.AdditiveBlending, depthTest: false, depthWrite: false });
  mats.pathStudio = new THREE.MeshBasicMaterial({ color: 0x5fd4ee, transparent: true, opacity: 0.9 });
  return mats;
}

// ------------------------------------------------------------ corpo continuo: colori per vertice secondo il ruolo
function makeBodyMat() {
  const opts = { vertexColors: true };
  const m = state.low ? new THREE.MeshLambertMaterial(opts) : new THREE.MeshStandardMaterial({ ...opts, roughness: 0.5, metalness: 0.04 });
  m.userData.glow = { value: 1.6 };
  m.onBeforeCompile = sh => {
    sh.uniforms.uGlow = m.userData.glow;
    sh.vertexShader = sh.vertexShader.replace('#include <common>', '#include <common>\nattribute float glow;\nvarying float vGlow;')
      .replace('#include <begin_vertex>', '#include <begin_vertex>\nvGlow = glow;');
    sh.fragmentShader = sh.fragmentShader.replace('#include <common>', '#include <common>\nuniform float uGlow;\nvarying float vGlow;')
      .replace('#include <emissivemap_fragment>', '#include <emissivemap_fragment>\ntotalEmissiveRadiance += vColor.rgb * vGlow * uGlow;');
  };
  return m;
}
function prepBody(o) {
  const g = o.geometry, n = g.attributes.position.count;
  if (!g.attributes.normal) g.computeVertexNormals();
  o.userData.mus = g.getAttribute('_muscle') || g.getAttribute('__muscle');
  g.setAttribute('color', new THREE.BufferAttribute(new Float32Array(n * 3), 3));
  g.setAttribute('glow', new THREE.BufferAttribute(new Float32Array(n), 1));
  // vicini di ogni vertice (per sfumare i confini tra muscoli)
  const idx = g.index.array, deg = new Uint32Array(n + 1);
  for (let i = 0; i < idx.length; i++) deg[idx[i] + 1] += 2;
  for (let i = 0; i < n; i++) deg[i + 1] += deg[i];
  const nb = new Uint32Array(deg[n]), fill = deg.slice(0, n);
  for (let t = 0; t < idx.length; t += 3) for (let e = 0; e < 3; e++) {
    const a = idx[t + e], b = idx[t + (e + 1) % 3]; nb[fill[a]++] = b; nb[fill[b]++] = a;
  }
  o.userData.adj = { deg, nb };
}
const tmpC = new THREE.Color();
function paintBody(L) {
  const o = L.body; if (!o) return;
  const studio = state.mode === 'studio';
  const groups = o.userData.groups, mus = o.userData.mus, n = mus.count;
  const per = groups.map(g => {
    if (g === 'pantaloncini' || g === 'top') return [0x2a2a2f, 0];
    if (g === 'scarpe') return [0x222226, 0];
    const role = state.roles[g], st = state.group[g] || 'visible';
    const base = g === 'corpo' || g === 'testa' || g === 'collo' ? 0x8e9197 : 0x9a9da3;
    if (!studio) return [g === 'corpo' || g === 'testa' ? 0xcbb7a2 : 0xc4ae98, 0];
    if (!state.highlight || st === 'hidden' || !role) return [base, 0];
    const k = st === 'transparent' ? 0.3 : 1;
    if (role === 'motore_principale') return [0xff4a22, 0.55 * k];
    if (role === 'sinergico') return [0xff8f45, 0.2 * k];
    return [base, 0];
  });
  const col = o.geometry.attributes.color.array, glow = o.geometry.attributes.glow.array;
  for (let i = 0; i < n; i++) {
    const [hex, gl] = per[mus.getX(i)]; tmpC.setHex(hex);
    col[i * 3] = tmpC.r; col[i * 3 + 1] = tmpC.g; col[i * 3 + 2] = tmpC.b; glow[i] = gl;
  }
  // due passaggi di media sui vicini: bordi morbidi, come un muscolo che "si accende"
  const { deg, nb } = o.userData.adj; const c2 = new Float32Array(col.length), g2 = new Float32Array(n);
  for (let it = 0; it < 2; it++) {
    for (let i = 0; i < n; i++) {
      let r = col[i * 3], gg = col[i * 3 + 1], b = col[i * 3 + 2], w = glow[i], c = 1;
      for (let j = deg[i]; j < deg[i + 1]; j++) { const v = nb[j]; r += col[v * 3]; gg += col[v * 3 + 1]; b += col[v * 3 + 2]; w += glow[v]; c++; }
      c2[i * 3] = r / c; c2[i * 3 + 1] = gg / c; c2[i * 3 + 2] = b / c; g2[i] = w / c;
    }
    col.set(c2); glow.set(g2);
  }
  o.geometry.attributes.color.needsUpdate = true; o.geometry.attributes.glow.needsUpdate = true;
  const m = o.material;
  const op = studio ? 1 : Math.min(1, state.op.skin * 1.6);
  m.opacity = op; m.transparent = op < 0.99; m.depthWrite = !m.transparent; m.visible = op > 0.01;
  m.userData.glow.value = state.low ? 0.9 : 0.7;
}

function prepare(gltf, id) {
  const root = gltf.scene;
  const mats = makeMats();
  const groups = {};
  const machineMats = new Map();
  let body = null;
  root.traverse(o => {
    if (!o.isMesh) return;
    const k = o.userData.kind || (o.name.startsWith('machine') ? 'machine' : '');
    o.userData.kind = k;
    if (k === 'body') { body = o; o.material = makeBodyMat(); o.frustumCulled = false; }
    else if (k === 'muscle') {
      const g = o.userData.group; (groups[g] = groups[g] || []).push(o);
    } else if (k === 'skin') o.material = mats.skin;
    else if (k === 'bone') o.material = mats.bone;
    else if (k === 'joint') o.material = mats.joint;
    else if (k === 'path') o.material = mats.path;
    else if (k === 'machine') {
      const src = o.material;
      if (!machineMats.has(src)) {
        const m = src.clone(); m.transparent = true;
        const look = { frame: [0x0e0e10, 0.32, 0.55], steel: [0xd9dde2, 0.12, 1.0], pad: [0x09090a, 0.55, 0.05], plate: [0x141416, 0.35, 0.5], cable: [0x2b2b2e, 0.4, 0.6] }[src.name];
        if (look && m.color) { m.color.setHex(look[0]); m.roughness = look[1]; m.metalness = look[2]; }
        machineMats.set(src, m);
      }
      o.material = machineMats.get(src);
    }
  });
  const mixer = new THREE.AnimationMixer(root);
  const clip = gltf.animations.find(a => a.name === 'lat_machine');
  const action = mixer.clipAction(clip); action.play();
  state.duration = clip.duration;
  const bar = root.getObjectByName('machine_bar'), stack = root.getObjectByName('machine_stack_moving');
  mixer.setTime(0);
  const ref = { bar: bar.position.y, stack: stack.position.y };
  if (body) prepBody(body);
  return { root, mixer, action, mats, groups, machineMats: [...machineMats.values()], bar, stack, ref, id, body };
}

async function ensure(id) {
  if (loaded[id]) return loaded[id];
  let gltf;
  const r = await fetch(`models/kore_lat_machine_${id}.glb`).catch(() => null);
  if (r && r.ok) gltf = await loader.parseAsync(await r.arrayBuffer(), '');
  else {
    // copia di anteprima: il glTF arriva come JSON con il buffer in base64; lo ricompongo in GLB in memoria
    // (così il caricatore non deve aprire URL data:, spesso bloccati dalle pagine protette)
    const res = await fetch(`models/kore_lat_machine_${id}.gltf.json`);
    if (!res.ok) throw new Error('modello non trovato (' + res.status + ')');
    const json = await res.json();
    const b64 = json.buffers[0].uri.split(',')[1]; delete json.buffers[0].uri;
    const bin = Uint8Array.from(atob(b64), c => c.charCodeAt(0));
    const enc = new TextEncoder().encode(JSON.stringify(json));
    const jl = (enc.length + 3) & ~3, bl = (bin.length + 3) & ~3;
    const glb = new Uint8Array(12 + 8 + jl + 8 + bl); const dv = new DataView(glb.buffer);
    dv.setUint32(0, 0x46546C67, true); dv.setUint32(4, 2, true); dv.setUint32(8, glb.length, true);
    dv.setUint32(12, jl, true); dv.setUint32(16, 0x4E4F534A, true); glb.fill(0x20, 20, 20 + jl); glb.set(enc, 20);
    dv.setUint32(20 + jl, bl, true); dv.setUint32(24 + jl, 0x004E4942, true); glb.set(bin, 28 + jl);
    gltf = await loader.parseAsync(glb.buffer, '');
  }
  loaded[id] = prepare(gltf, id);
  return loaded[id];
}

async function showAvatars() {
  $('#loading').hidden = false;
  const ids = state.avatar === 'both' ? ['f', 'm'] : [state.avatar];
  for (const id of ids) await ensure(id);
  for (const [id, L] of Object.entries(loaded)) {
    const on = ids.includes(id);
    if (on && !L.root.parent) scene.add(L.root);
    if (!on && L.root.parent) scene.remove(L.root);
    L.root.position.x = ids.length === 2 ? (id === 'f' ? -0.85 : 0.85) : 0;
  }
  $('#loading').hidden = true;
  applyLook();
  document.querySelectorAll('[data-avatar]').forEach(b => b.classList.toggle('on', b.dataset.avatar === state.avatar));
}

function applyLook() {
  const m = state.mode;
  const studio = m === 'studio';
  const lay = {
    studio: { skin: 1 / Math.max(0.01, state.op.skin), muscle: 1, bone: 0 },
    muscles: { skin: 1, muscle: 1, bone: 0.25 },
    bones: { skin: 0.6, muscle: 0, bone: 1 },
    combined: { skin: 1, muscle: 1, bone: 1 },
  }[m];
  for (const L of Object.values(loaded)) {
    L.mats.skin.opacity = Math.min(1, state.op.skin * lay.skin); L.mats.skin.visible = L.mats.skin.opacity > 0.01;
    L.mats.skin.transparent = L.mats.skin.opacity < 0.99; L.mats.skin.depthWrite = !L.mats.skin.transparent;
    L.mats.skin.color.setHex(studio ? 0x9fa2a8 : 0xcbb7a2);
    const bo = state.op.bone * lay.bone;
    L.mats.bone.transparent = bo < 0.99; L.mats.bone.opacity = bo; L.mats.bone.visible = bo > 0.01;
    for (const mm of L.machineMats) { mm.opacity = state.op.machine; mm.depthWrite = state.op.machine > 0.95; mm.visible = state.op.machine > 0.01; }
    paintBody(L);
    L.root.traverse(o => {
      if (o.userData.kind === 'joint') o.visible = state.joints && !studio;
      if (o.userData.kind === 'path') { o.visible = state.path; o.material = studio ? L.mats.pathStudio : L.mats.path; }
    });
    const base = state.op.muscle * lay.muscle * (m === 'muscles' ? 1.45 : 1);
    for (const [g, list] of Object.entries(L.groups)) {
      const role = state.roles[g] || 'altro';
      const st = state.group[g] || 'visible';
      let mat;
      if (studio) {
        mat = L.mats.glow[role === 'altro' ? 'altro' : role].clone();
        mat.opacity = ['altro', 'stabilizzatore'].includes(role) || !state.highlight ? 0 : (role === 'motore_principale' ? 0.42 : 0.2) * Math.min(1, state.op.muscle / 0.62);
        if (st === 'transparent') mat.opacity *= 0.25;
        // con il corpo continuo i muscoli sono già colorati sulla superficie
        for (const o of list) { o.material = mat; o.renderOrder = 10; o.visible = !L.body && st !== 'hidden' && mat.opacity > 0.01; }
        continue;
      }
      if (state.highlight) {
        mat = L.mats.muscle[role].clone();
        const k = role === 'altro' ? 0.45 : 1;
        mat.opacity = Math.min(1, base * k);
      } else { mat = L.mats.muscleFaded.clone(); mat.opacity = Math.min(1, base); }
      if (st === 'transparent') mat.opacity *= 0.18;
      mat.depthWrite = mat.opacity > 0.9;
      for (const o of list) { if (o.material && o.material !== mat && o.material.dispose) o.material.dispose(); o.material = mat; o.renderOrder = 0; o.visible = st !== 'hidden' && mat.opacity > 0.01; }
    }
  }
  document.querySelectorAll('[data-mode]').forEach(b => b.classList.toggle('on', b.dataset.mode === m));
}

// ------------------------------------------------------------ legenda e testi
const nameOf = g => state.anatomy?.muscoli?.[g]?.nome || g.replace(/_/g, ' ');
function buildLegend() {
  const ul = $('#legend'); ul.innerHTML = '';
  const all = state.anatomy ? Object.keys(state.anatomy.muscoli) : [];
  const byRole = { motore_principale: [], sinergico: [], stabilizzatore: [], altro: [] };
  for (const g of all) byRole[state.roles[g] || 'altro'].push(g);
  const lab = { motore_principale: 'Funzione principale', sinergico: 'Assistenza', stabilizzatore: 'Stabilizzazione', altro: 'Altri muscoli (contesto)' };
  for (const [r, list] of Object.entries(byRole)) {
    if (!list.length) continue;
    const h = document.createElement('h3'); h.textContent = lab[r]; ul.appendChild(h);
    for (const g of list) {
      const li = document.createElement('li');
      const b = document.createElement('button');
      b.innerHTML = `<span class="sw" style="background:${ROLE[r].css}"></span><span>${nameOf(g)}</span><span class="role">${ROLE[r].label}</span><span class="state">visibile</span>`;
      b.setAttribute('aria-label', `${nameOf(g)}, ruolo ${ROLE[r].label}. Tocca per cambiare la visibilità`);
      b.onclick = () => {
        const cur = state.group[g] || 'visible';
        const next = { visible: 'transparent', transparent: 'hidden', hidden: 'visible' }[cur];
        state.group[g] = next; b.dataset.state = next;
        b.querySelector('.state').textContent = { visible: 'visibile', transparent: 'trasparente', hidden: 'nascosto' }[next];
        applyLook();
      };
      li.appendChild(b); ul.appendChild(li);
    }
  }
  if (!state.exercise) ul.innerHTML = '<li class="note">Scheda scientifica non disponibile: i ruoli non vengono mostrati.</li>';
}

function buildScience() {
  const ex = state.exercise, el = $('#science');
  if (!ex) { el.textContent = 'Scheda non disponibile.'; return; }
  const refs = Object.fromEntries((state.refs?.riferimenti || []).map(r => [r.ref_id, r]));
  const li = ex.riferimenti.map(r => {
    const f = refs[r.ref_id];
    return `<li><b>${r.ref_id}</b> ${f ? `<a href="${f.url}" target="_blank" rel="noopener noreferrer">${f.titolo_breve}${f.anno ? ' (' + f.anno + ')' : ''}</a>` : ''} — ${r.cosa_supporta} <span class="muted">[${r.tipo_evidenza}, ${r.directness}; stato fonte: ${f?.stato || '?'}]</span></li>`;
  }).join('');
  el.innerHTML = `<p>${ex.biomeccanica}</p>
    <p><b>Sicurezza (educativa):</b></p><ul>${ex.sicurezza_educativa.map(s => `<li>${s}</li>`).join('')}</ul>
    <p><b>Fonti candidate collegate</b> (nessuna ancora approvata):</p><ul>${li}</ul>
    <p><b>Limiti delle evidenze:</b> ${ex.limiti_evidenze}</p>
    <p class="muted">Revisione: ${ex.revisione.stato} · ${ex.revisione.data || '—'} · revisore: ${ex.revisione.revisore || 'non assegnato'}. La postura mostrata è una delle possibili: l'anatomia e il movimento variano tra le persone.</p>`;
}

function buildFallback() {
  const el = $('#fallback');
  const fig = (f, cap) => `<figure><img src="fallback/${f}" alt="${cap}" loading="lazy"><figcaption>${cap}</figcaption></figure>`;
  el.innerHTML = fig('fase-1-braccia-distese.png', 'Fase 1: seduto, cosce sotto il cuscino, braccia distese sopra la testa con presa larga.')
    + fig('fase-2-meta.png', 'Fase 2: le scapole scendono e si avvicinano, i gomiti scendono verso i fianchi.')
    + fig('fase-3-barra-al-petto.png', 'Fase 3: la barra arriva davanti alla parte alta del petto; il pacco pesi è salito della stessa distanza.')
    + `<ol><li>Regola il cuscino in modo che le cosce restino ferme.</li><li>Tira la barra verso la parte alta del petto portando i gomiti verso i fianchi.</li><li>Risali controllando fino a braccia distese.</li></ol>`;
}

// ------------------------------------------------------------ HUD: fase, angoli, sincronizzazione
const tmp = [new THREE.Vector3(), new THREE.Vector3(), new THREE.Vector3(), new THREE.Vector3()];
function angle(a, b, c) { const u = a.clone().sub(b).normalize(), v = c.clone().sub(b).normalize(); return THREE.MathUtils.radToDeg(Math.acos(THREE.MathUtils.clamp(u.dot(v), -1, 1))); }
function hud() {
  const t = state.time % state.duration;
  const ph = t < 0.4 ? 'braccia distese' : t < 1.9 ? 'trazione' : t < 2.3 ? 'barra al petto' : t < 4.3 ? 'ritorno controllato' : 'braccia distese';
  $('#phase').textContent = `Fase: ${ph}`;
  const L = loaded[state.avatar === 'both' ? 'm' : state.avatar];
  if (!L) return;
  const g = n => L.root.getObjectByName(n).getWorldPosition(new THREE.Vector3());
  const elbow = 180 - angle(g('joint_glenomerale_dx'), g('joint_gomito_dx'), g('joint_polso_dx'));
  const sh = g('joint_glenomerale_dx'), hip = g('joint_anca_dx');
  const shoulder = angle(hip, sh, g('joint_gomito_dx'));
  $('#angles').textContent = `Angoli del modello (dimostrativi): gomito flesso ${elbow.toFixed(0)}°, braccio-tronco ${shoulder.toFixed(0)}°`;
  const dBar = (L.ref.bar - L.bar.position.y) * 100, dStack = (L.stack.position.y - L.ref.stack) * 100;
  $('#sync').textContent = `Barra scesa ${dBar.toFixed(1)} cm · pacco pesi salito ${dStack.toFixed(1)} cm (cavo 1:1, ipotesi)`;
}

// ------------------------------------------------------------ selezione di una struttura
const ray = new THREE.Raycaster(); let down = null;
canvas.addEventListener('pointerdown', e => { down = [e.clientX, e.clientY]; });
canvas.addEventListener('pointerup', e => {
  if (!down || Math.hypot(e.clientX - down[0], e.clientY - down[1]) > 6) return;
  const r = canvas.getBoundingClientRect();
  ray.setFromCamera(new THREE.Vector2(((e.clientX - r.left) / r.width) * 2 - 1, -((e.clientY - r.top) / r.height) * 2 + 1), camera);
  const hits = ray.intersectObjects(Object.values(loaded).filter(L => L.root.parent).map(L => L.root), true)
    .filter(h => h.object.visible && h.object.material.visible && h.object.material.opacity > 0.05 && ['muscle', 'bone', 'joint', 'machine', 'body'].includes(h.object.userData.kind));
  const box = $('#info');
  if (!hits.length) { box.hidden = true; return; }
  const o = hits[0].object; let k = o.userData.kind, bodyG = null;
  if (k === 'body') {
    const gs = o.userData.groups, f = hits[0].face; bodyG = gs[o.userData.mus.getX(f.a)];
    k = state.anatomy?.muscoli?.[bodyG] ? 'muscle' : 'surface';
  }
  let html = '';
  if (k === 'surface') { box.hidden = true; return; }
  if (k === 'muscle') {
    const g = bodyG || o.userData.group, role = state.roles[g] || 'altro', a = state.anatomy?.muscoli?.[g];
    html = `<b>${nameOf(g)}</b> · ${ROLE[role].label}<br>${a ? a.azione : ''}<br><span class="muted">Ruolo qualitativo dall'anatomia funzionale, non misura di attivazione.</span>`;
  } else if (k === 'bone') {
    const s = o.userData.structure || ''; html = `<b>${state.anatomy?.ossa?.[s]?.nome || s}</b><br><span class="muted">Struttura scheletrica (stilizzata).</span>`;
  } else if (k === 'joint') html = `<b>Articolazione ${o.userData.label || ''}</b>`;
  else html = `<b>Lat machine</b> (modello originale KORE)<br><span class="muted">Barra, cavo, carrucole e pacco pesi si muovono sulla stessa timeline dell'avatar.</span>`;
  box.innerHTML = html; box.hidden = false;
});

// ------------------------------------------------------------ comandi
function setPlaying(p) { state.playing = p; const b = $('#play'); b.textContent = p ? 'Pausa' : 'Riproduci'; b.setAttribute('aria-pressed', String(p)); }
$('#play').onclick = () => setPlaying(!state.playing);
$('#scrub').oninput = e => { setPlaying(false); state.time = (e.target.value / 1000) * state.duration; };
document.querySelectorAll('[data-speed]').forEach(b => b.onclick = () => { state.speed = +b.dataset.speed; document.querySelectorAll('[data-speed]').forEach(x => x.classList.toggle('on', x === b)); });
document.querySelectorAll('[data-mode]').forEach(b => b.onclick = () => { state.mode = b.dataset.mode; applyLook(); });
document.querySelectorAll('[data-view]').forEach(b => b.onclick = () => setView(b.dataset.view));
document.querySelectorAll('[data-avatar]').forEach(b => b.onclick = () => {
  state.avatar = b.dataset.avatar; try { localStorage.setItem(PREF_KEY, state.avatar); } catch (e) { /* solo locale */ }
  showAvatars().then(() => setView('three'));
});
$('#tHighlight').onchange = e => { state.highlight = e.target.checked; applyLook(); };
$('#tJoints').onchange = e => { state.joints = e.target.checked; applyLook(); };
$('#tPath').onchange = e => { state.path = e.target.checked; applyLook(); };
$('#tLow').checked = state.low;
$('#tLow').onchange = e => { state.low = e.target.checked; renderer.setPixelRatio(state.low ? 1 : Math.min(devicePixelRatio, 2)); resize(); };
for (const [id, k] of [['#oSkin', 'skin'], ['#oMuscle', 'muscle'], ['#oBone', 'bone'], ['#oMachine', 'machine']])
  $(id).oninput = e => { state.op[k] = e.target.value / 100; applyLook(); };
addEventListener('keydown', e => { if (e.code === 'Space' && e.target === canvas) { e.preventDefault(); setPlaying(!state.playing); } });

// ------------------------------------------------------------ avvio
let last = performance.now(), acc = 0;
function frame(now) {
  const dt = Math.min(0.1, (now - last) / 1000); last = now;
  acc += dt;
  if (state.low && acc < 1 / 30) { requestAnimationFrame(frame); return; }
  if (state.playing) state.time = (state.time + acc * state.speed) % state.duration;
  acc = 0;
  for (const L of Object.values(loaded)) L.mixer.setTime(state.time);
  $("#scrub").value = Math.round((state.time / state.duration) * 1000);
  controls.update(); if (composer) composer.render(); else renderer.render(scene, camera); hud();
  requestAnimationFrame(frame);
}

(async function main() {
  await loadData();
  buildLegend(); buildScience(); buildFallback();
  if (!hasWebGL()) {
    $('#loading').textContent = 'La grafica 3D non è disponibile su questo dispositivo: usa l\'alternativa con immagini qui sotto.';
    document.querySelectorAll('details')[2].open = true;
    return;
  }
  initGL();
  setPlaying(state.playing);
  if (!state.playing) state.time = 1.15;   // movimento ridotto: si parte fermi a metà trazione
  try { await showAvatars(); } catch (e) { $('#loading').hidden = false; $('#loading').textContent = 'Errore nel caricamento dei modelli: ' + e.message; return; }
  setView('three');
  window.__kore = { state, loaded, setView, applyLook, setTime: t => { state.time = t; }, get camera() { return camera; }, get controls() { return controls; } };
  requestAnimationFrame(frame);
})();
