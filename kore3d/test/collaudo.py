"""Collaudo automatico del prototipo KORE lat machine.

Uso: python test/collaudo.py --blend output/KORE_lat_machine.blend --out output/ [--mp4 ...] [--glb ...]
Scrive collaudo.json e collaudo.md con l'esito di ogni verifica e i valori misurati.
"""
import argparse
import json
import math
import os
import subprocess
import sys

import bpy
import numpy as np

RESULTS = []


def check(nome, ok, misura, soglia):
    RESULTS.append(dict(verifica=nome, esito='OK' if ok else 'NON SUPERATO', misura=misura, soglia=soglia))
    print(('OK  ' if ok else 'KO  ') + nome, misura, flush=True)


def ev_verts(obj, dg):
    e = obj.evaluated_get(dg)
    me = e.to_mesh()
    co = np.empty(len(me.vertices) * 3)
    me.vertices.foreach_get('co', co)
    e.to_mesh_clear()
    mw = np.array(obj.matrix_world)
    return co.reshape(-1, 3) @ mw[:3, :3].T + mw[:3, 3]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--blend', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--mp4', default=None)
    ap.add_argument('--glb', default=None)
    args = ap.parse_args([a for a in sys.argv[1:] if a != '--'])
    bpy.ops.wm.open_mainfile(filepath=args.blend)
    sc = bpy.context.scene
    st = json.load(open(os.path.join(os.path.dirname(args.blend), 'stato_meccanico.json')))
    meta, log = st['meta'], st['frames']

    # 1. standard tecnico
    check('Frequenza 60 FPS', sc.render.fps == 60 and sc.render.fps_base == 1.0, sc.render.fps, 60)
    nfr = sc.frame_end - sc.frame_start + 1
    check('360 fotogrammi effettivi (6,00 s)', nfr == 360, nfr, 360)
    check('Risoluzione Full HD', (sc.render.resolution_x, sc.render.resolution_y) == (1920, 1080),
          f'{sc.render.resolution_x}x{sc.render.resolution_y}', '1920x1080')

    # 2. temporizzazione (fotogramma f = istante (f-1)/60 s)
    q = {r['frame']: r['q'] for r in log}
    check('Barra in alto a 0,00 s (f1)', abs(q[1]) < 1e-9, q[1], 0)
    check('Fine discesa a 1,50 s (f91)', abs(q[91] - 1) < 1e-9, q[91], 1)
    check('Fermo 1,50-3,00 s (f91-f181)', all(abs(q[f] - 1) < 1e-9 for f in range(91, 182)), 'q=1 su 91 fotogrammi', 'q=1')
    check('Risalita 3,00-6,00 s, ritorno a q=0 a 6,00 s', q[360] < 1e-4 and q[182] < 1, round(q[360], 7), '< 1e-4 a f360, 0 a f361=f1')

    # 3. vincoli meccanici, misurati sugli oggetti della scena
    O = bpy.data.objects
    bar, cA, cC, stem = O['KORE_barra'], O['cavo_A_barra_puleggia'], O['cavo_C_pacco'], O['asta_selettrice']
    plates = sorted([o for o in O if o.name.startswith('piastra_')], key=lambda o: o.name)
    sel0 = meta['sel_index0']
    rig = [o for o in O if o.type == 'ARMATURE'][0]
    body = [o for o in O if o.name.startswith('KORE_avatar')][0]
    for m in body.modifiers:
        if m.type in ('SUBSURF', 'MASK'):
            m.show_viewport = False  # mesh valutata con la stessa topologia della base
    targets = {s: O[f'IK_mano.{s}'] for s in ('L', 'R')}
    z_bar, Ltot, d_plate, d_static, ik_err, verts = [], [], [], [], [], []
    plate0 = [p.matrix_world.translation.z for p in plates]
    sc.frame_set(1)
    bar0 = bar.matrix_world.translation.z
    plate0 = [p.matrix_world.translation.z for p in plates]
    dg = bpy.context.evaluated_depsgraph_get()
    for f in range(1, 361):
        sc.frame_set(f)
        dg = bpy.context.evaluated_depsgraph_get()
        zb = bar.matrix_world.translation.z
        z_bar.append(zb)
        Ltot.append(cA.scale.z + cC.scale.z)
        pz = [p.matrix_world.translation.z for p in plates]
        d_plate.append(max(abs((pz[i] - plate0[i]) - (bar0 - zb)) for i in range(sel0, len(plates))))
        d_static.append(max(abs(pz[i] - plate0[i]) for i in range(sel0)))
        for s in ('L', 'R'):
            wr = rig.matrix_world @ rig.pose.bones[f'lowerarm02.{s}'].tail
            ik_err.append((wr - targets[s].matrix_world.translation).length)
        verts.append(ev_verts(body, dg).astype(np.float32))
    Ltot = np.array(Ltot)
    check('Lunghezza cavo costante (tratti A+C)', np.ptp(Ltot) < 1e-5, f'{np.ptp(Ltot) * 1000:.4f} mm', '< 0,01 mm')
    check('Piastre selezionate seguono la barra 1:1', max(d_plate) < 1e-5, f'{max(d_plate) * 1000:.4f} mm', '< 0,01 mm')
    check('Piastre non selezionate immobili', max(d_static) < 1e-9, f'{max(d_static) * 1000:.6f} mm', '0 mm')
    corsa = max(z_bar) - min(z_bar)
    check('Corsa della barra', 0.45 < corsa < 0.8, f'{corsa:.3f} m', '0,45-0,80 m')
    check('Mani agganciate alla barra (errore IK)', max(ik_err) < 0.003, f'{max(ik_err) * 1000:.2f} mm', '< 3 mm')

    # 4. fluidita': velocita' e accelerazione della barra, anche attraverso il punto di loop
    z = np.array(z_bar + z_bar[:3])  # ciclo chiuso: dopo f360 viene f1
    v = np.diff(z) * 60
    a = np.diff(v) * 60
    jerk = np.diff(a) * 60
    check('Velocita continua al punto di loop', abs(v[359]) < 0.02 and abs(v[0]) < 0.02, f'{v[359]:.4f} / {v[0]:.4f} m/s', '< 0,02 m/s')
    check('Nessun salto di accelerazione (jerk massimo)', np.abs(jerk).max() < 60, f'{np.abs(jerk).max():.2f} m/s^3', '< 60 m/s^3')

    # 5. deformazioni dell'avatar
    V = np.stack(verts)                       # (360, n, 3)
    step = np.linalg.norm(np.diff(np.concatenate([V, V[:1]]), axis=0), axis=2)  # spostamento per fotogramma, loop incluso
    acc = np.linalg.norm(np.diff(np.concatenate([V, V[:2]]), n=2, axis=0), axis=2)
    check('Nessun vertice salta (spostamento max per fotogramma)', step.max() < 0.03, f'{step.max() * 1000:.2f} mm', '< 30 mm')
    check('Nessuna deformazione improvvisa (accelerazione vertici)', acc.max() < 0.004, f'{acc.max() * 1000:.3f} mm/fotogramma^2', '< 4 mm')
    me = body.data
    edges = np.array([e.vertices[:] for e in me.edges])
    # ricostruisce la mesh valutata senza suddivisione: stesso numero di vertici della base (meno quelli mascherati)
    n_ev = V.shape[1]
    if n_ev == len(me.vertices):
        rest = np.array([v.co[:] for v in me.vertices])
        l0 = np.linalg.norm(rest[edges[:, 0]] - rest[edges[:, 1]], axis=1)
        cov = np.zeros(len(me.vertices), bool)
        gi = body.vertex_groups.get('KORE_coperto_da_abiti')
        hid = body.vertex_groups.get('KORE_nascosto')
        for v in me.vertices:
            for g in v.groups:
                if (gi and g.group == gi.index) or (hid and g.group == hid.index):
                    cov[v.index] = True
        vis = ~(cov[edges[:, 0]] | cov[edges[:, 1]])
        r = np.stack([np.linalg.norm(V[f][edges[:, 0]] - V[f][edges[:, 1]], axis=1) / np.maximum(l0, 1e-6) for f in range(0, 360, 5)])
        sv, sh = r[:, vis].max(), r[:, ~vis].max() if (~vis).any() else 0
        p99 = np.percentile(r[:, vis], 99.9)
        check('Allungamento pelle visibile (massimo)', sv < 2.5, f'{sv:.2f}x (99,9 percentile {p99:.2f}x)', '< 2,5x')
        check('Allungamento sotto gli abiti (informativo)', True, f'{sh:.2f}x', 'coperto da pantaloncini/scarpe')
    # 6. contatti
    seat = meta['seat_top']
    hip = np.array(meta['hip'])
    m = (np.abs(V[0][:, 0]) < 0.2) & (V[0][:, 1] < hip[1] + 0.06) & (V[0][:, 2] < hip[2])
    zmin = V[:, m, 2].min(axis=1)
    check('Glutei appoggiati al sedile in ogni fotogramma', np.all(np.abs(zmin - (seat - 0.012)) < 0.006),
          f'{(zmin - seat).min() * 1000:.1f}..{(zmin - seat).max() * 1000:.1f} mm dal piano', 'compressione 6-18 mm')
    pad_b, pad_y = meta['pad_bottom'], meta['pad_y']
    mm = (np.abs(V[0][:, 0]) < 0.26) & (np.abs(V[0][:, 1] - pad_y) < 0.03)
    ztop = V[:, mm, 2].max(axis=1)
    check('Cosce sotto i fermacosce in ogni fotogramma', np.all(np.abs(ztop - pad_b) < 0.01),
          f'{(ztop - pad_b).min() * 1000:.1f}..{(ztop - pad_b).max() * 1000:.1f} mm', '+-10 mm (contatto)')
    # barra rispetto al torace nel punto basso
    f91 = V[90]
    by = meta['bar_y']
    near = f91[(np.abs(f91[:, 0]) < 0.12)]
    zb91 = z_bar[90]
    dist = np.sqrt((near[:, 1] - by) ** 2 + (near[:, 2] - zb91) ** 2).min() - 0.0135
    check('Barra davanti al torace senza compenetrazione (f91)', dist > 0.0, f'{dist * 1000:.1f} mm', '> 0 mm')

    # 7. video e GLB
    if args.mp4 and os.path.exists(args.mp4):
        p = subprocess.run(['ffprobe', '-v', 'error', '-select_streams', 'v:0', '-count_frames', '-show_entries',
                            'stream=width,height,r_frame_rate,nb_read_frames,codec_name:format=duration', '-of', 'json', args.mp4],
                           capture_output=True, text=True)
        info = json.loads(p.stdout)
        s = info['streams'][0]
        check('MP4: 60 FPS', s['r_frame_rate'] == '60/1', s['r_frame_rate'], '60/1')
        check('MP4: 360 fotogrammi', int(s['nb_read_frames']) == 360, s['nb_read_frames'], 360)
        check('MP4: 1920x1080', (s['width'], s['height']) == (1920, 1080), f"{s['width']}x{s['height']}", '1920x1080')
        check('MP4: durata 6,00 s', abs(float(info['format']['duration']) - 6.0) < 0.02, info['format']['duration'], 6.0)
    if args.glb and os.path.exists(args.glb):
        bpy.ops.wm.read_factory_settings(use_empty=True)
        bpy.ops.import_scene.gltf(filepath=args.glb)
        arms = [o for o in bpy.data.objects if o.type == 'ARMATURE']
        acts = list(bpy.data.actions)
        check('GLB: armatura e animazioni presenti', len(arms) == 1 and len(acts) >= 1, f'{len(arms)} armature, {len(acts)} azioni', '1 armatura, >=1 azione')
        nb = len(arms[0].data.bones) if arms else 0
        check('GLB: rig completo', nb >= 160, nb, '>= 160 ossa')

    ok = all(r['esito'] == 'OK' for r in RESULTS)
    json.dump(dict(superato=ok, verifiche=RESULTS), open(os.path.join(args.out, 'collaudo.json'), 'w'), indent=1)
    with open(os.path.join(args.out, 'collaudo.md'), 'w') as f:
        f.write('# Collaudo prototipo KORE lat machine\n\n')
        f.write(f"Esito complessivo: **{'SUPERATO' if ok else 'NON SUPERATO'}** ({sum(r['esito'] == 'OK' for r in RESULTS)}/{len(RESULTS)})\n\n")
        f.write('| Verifica | Esito | Misura | Soglia |\n|---|---|---|---|\n')
        for r in RESULTS:
            f.write(f"| {r['verifica']} | {r['esito']} | {r['misura']} | {r['soglia']} |\n")
    print('COLLAUDO', 'SUPERATO' if ok else 'NON SUPERATO')


if __name__ == '__main__':
    main()
