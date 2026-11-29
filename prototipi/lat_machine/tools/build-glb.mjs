// Genera i GLB del prototipo lat_machine con la clip "lat_machine" campionata a 30 fps.
// Uso: node tools/build-glb.mjs
import * as THREE from 'three';
import { GLTFExporter } from 'three/examples/jsm/exporters/GLTFExporter.js';
import { writeFileSync, mkdirSync } from 'node:fs';
import { buildScene, applyAt, CYCLE, FPS } from '../src/model.js';

// FileReader minimo per GLTFExporter in Node
globalThis.FileReader = class {
  readAsArrayBuffer(blob) { blob.arrayBuffer().then(b => { this.result = b; this.onloadend && this.onloadend(); }); }
  readAsDataURL(blob) { blob.arrayBuffer().then(b => { this.result = 'data:application/octet-stream;base64,' + Buffer.from(b).toString('base64'); this.onloadend && this.onloadend(); }); }
};

function bake(scene) {
  const n = Math.round(CYCLE * FPS);
  const times = []; const tracks = new Map();
  for (const a of scene.animated) tracks.set(a.node, { p: [], q: [], s: [] });
  for (let i = 0; i <= n; i++) {
    const t = i / FPS; times.push(t);
    applyAt(scene, t);
    for (const [node, tr] of tracks) {
      tr.p.push(...node.position.toArray()); tr.q.push(...node.quaternion.toArray()); tr.s.push(...node.scale.toArray());
    }
  }
  const out = [];
  const near = (arr, k) => { for (let i = k; i < arr.length; i += k) for (let j = 0; j < k; j++) if (Math.abs(arr[i + j] - arr[j]) > 1e-6) return false; return true; };
  for (const [node, tr] of tracks) {
    if (!near(tr.p, 3)) out.push(new THREE.VectorKeyframeTrack(`${node.name}.position`, times, tr.p));
    if (!near(tr.q, 4)) out.push(new THREE.QuaternionKeyframeTrack(`${node.name}.quaternion`, times, tr.q));
    if (!near(tr.s, 3)) out.push(new THREE.VectorKeyframeTrack(`${node.name}.scale`, times, tr.s));
  }
  applyAt(scene, 0);
  return new THREE.AnimationClip('lat_machine', CYCLE, out);
}

mkdirSync(new URL('../models/', import.meta.url), { recursive: true });
for (const id of ['m', 'f']) {
  const scene = buildScene(id);
  const names = new Set(); scene.root.traverse(o => { if (names.has(o.name)) throw new Error('Nome duplicato: ' + o.name); names.add(o.name); });
  const clip = bake(scene);
  const glb = await new GLTFExporter().parseAsync(scene.root, { binary: true, animations: [clip] });
  const file = new URL(`../models/kore_lat_machine_${id}.glb`, import.meta.url);
  writeFileSync(file, Buffer.from(glb));
  console.log(`kore_lat_machine_${id}.glb  ${(glb.byteLength / 1024).toFixed(0)} KB  nodi=${names.size}  tracce=${clip.tracks.length}`);
}
