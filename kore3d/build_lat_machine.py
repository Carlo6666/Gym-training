"""Costruisce la scena KORE lat machine: avatar MakeHuman CC0 + rig + IK + macchina vincolata + animazione.

Uso:  python build_lat_machine.py --spec esercizi/lat_machine.json --out output/
Produce: KORE_lat_machine.blend, KORE_lat_machine.glb, KORE_lat_machine.fbx, KORE_rig_maschile.blend,
         stato_meccanico.json (valori per il collaudo).
"""
import argparse
import json
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Vector  # noqa: E402
from kore3d import util, mh_avatar, rig as R, lat_machine, motion, scene as SC  # noqa: E402


def evaluated_verts(obj):
    """Vertici deformati senza suddivisione e maschera: stessa misura usata dal collaudo."""
    off = [m for m in obj.modifiers if m.type in ('SUBSURF', 'MASK') and m.show_viewport]
    for m in off:
        m.show_viewport = False
    try:
        return _evaluated_verts(obj)
    finally:
        for m in off:
            m.show_viewport = True


def _evaluated_verts(obj):
    dg = bpy.context.evaluated_depsgraph_get()
    ev = obj.evaluated_get(dg)
    me = ev.to_mesh()
    co = np.empty(len(me.vertices) * 3)
    me.vertices.foreach_get('co', co)
    co = co.reshape(-1, 3)
    mw = np.array(obj.matrix_world)
    co = co @ mw[:3, :3].T + mw[:3, 3]
    ev.to_mesh_clear()
    return co


def bone_world(rig, name, tail=False):
    pb = rig.pose.bones[name]
    return rig.matrix_world @ (pb.tail if tail else pb.head)


def arm_length(rig, sd):
    B = rig.data.bones
    return sum(B[f'{n}.{sd}'].length for n in ('upperarm01', 'upperarm02', 'lowerarm01', 'lowerarm02'))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--spec', default=os.path.join(HERE, 'esercizi', 'lat_machine.json'))
    ap.add_argument('--out', default=os.path.join(HERE, 'output'))
    ap.add_argument('--stile', choices=('scultura', 'realistico'), default=None,
                    help="aspetto dell'avatar; predefinito dal campo avatar.stile della specifica")
    args = ap.parse_args([a for a in sys.argv[1:] if a != '--'])
    spec = json.load(open(args.spec))
    os.makedirs(args.out, exist_ok=True)
    K = spec['cinematica']

    sc = util.reset_scene()
    col_av = util.new_collection('KORE_avatar')
    col_mc = util.new_collection('KORE_lat_machine')
    col_set = util.new_collection('KORE_set')

    stile = args.stile or spec['avatar'].get('stile', 'realistico')
    A = mh_avatar.build_avatar(sesso=spec['avatar']['sesso'], preset='lat_machine', col=col_av, stile=stile)
    rig, body = A['rig'], A['body']

    # ---- posa seduta e appoggio a terra
    R.seated(rig)
    R.hands_grip(rig)
    bpy.context.view_layer.update()
    shoes = np.concatenate([evaluated_verts(o) for o in A['shoes']])
    rig.location.z -= shoes[:, 2].min() - 0.002
    bpy.context.view_layer.update()
    hipL, hipR = bone_world(rig, 'upperleg01.L'), bone_world(rig, 'upperleg01.R')
    hip = (hipL + hipR) / 2
    knee = bone_world(rig, 'lowerleg01.L')
    rig.location.y -= hip.y  # anche sopra l'origine
    bpy.context.view_layer.update()
    hip = (bone_world(rig, 'upperleg01.L') + bone_world(rig, 'upperleg01.R')) / 2
    knee = bone_world(rig, 'lowerleg01.L')
    V = evaluated_verts(body)
    m = (np.abs(V[:, 0]) < 0.2) & (V[:, 1] < hip.y + 0.06) & (V[:, 2] < hip.z)
    seat_top = float(V[m, 2].min()) + 0.012          # lieve compressione dei glutei sul cuscino
    pad_y = hip.y + (knee.y - hip.y) * 0.68
    m = (np.abs(V[:, 0]) < 0.26) & (np.abs(V[:, 1] - pad_y) < 0.03)
    thigh_top = float(V[m, 2].max())
    pad_bottom = thigh_top - 0.006                    # fermacosce a contatto con le cosce

    # ---- geometria della barra dalle misure dell'avatar
    shR = bone_world(rig, 'upperarm01.R')
    L = arm_length(rig, 'R')
    grip_half = K['presa_semilarghezza_m']
    m = (np.abs(V[:, 0]) < 0.1) & (np.abs(V[:, 2] - (shR.z - 0.10)) < 0.03)
    chest_front = float(V[m, 1].max())
    lean = K['inclinazione_busto_max_gradi']
    spine_base = bone_world(rig, 'spine04')
    back_shift = (shR.z - spine_base.z) * math.sin(math.radians(lean))
    elev = K['elevazione_scapole_in_alto_gradi']
    bar_bottom = shR.z - 0.12
    # misura del torace nella posa finale (busto inclinato, scapole depresse): la barra arriva a 2 cm dal petto
    R.trunk(rig, lean)
    R.scapulae(rig, -0.5 * elev)
    bpy.context.view_layer.update()
    Vb = evaluated_verts(body)
    m = (np.abs(Vb[:, 0]) < 0.14) & (np.abs(Vb[:, 2] - bar_bottom) < 0.05)
    chest_bottom = float(Vb[m, 1].max())
    bar_y = chest_bottom + 0.0135 + 0.02
    R.trunk(rig, 0)
    R.scapulae(rig, 0)
    bpy.context.view_layer.update()
    sh_top_z = shR.z + 0.045 * math.sin(math.radians(elev * 3))
    wrist_off = 0.07
    dx, dy = grip_half - 0.02 - shR.x, bar_y - shR.y
    reach = 0.965 * L
    bar_top = sh_top_z + math.sqrt(max(0.0, reach ** 2 - dx ** 2 - dy ** 2)) + wrist_off + 0.03

    LM = lat_machine.LatMachine(col_mc, seat_top=seat_top, seat_y=hip.y - 0.02, pad_bottom=pad_bottom, pad_y=pad_y,
                                bar_y=bar_y, bar_top=bar_top, bar_bottom=bar_bottom, grip_half=grip_half,
                                plates=spec['macchina']['piastre_totali'], selected=spec['macchina']['piastre_selezionate'],
                                plate_t=spec['macchina']['spessore_piastra_m'])

    # ---- IK: bersagli solidali con la barra, poli dei gomiti
    targets, poles, grips = {}, {}, {}
    for sd, gl in (('L', LM.grip_local[0]), ('R', LM.grip_local[1])):
        t = bpy.data.objects.new(f'IK_mano.{sd}', None)
        util.link(t, col_mc)
        t.empty_display_size = 0.04
        t.parent = LM.bar_root
        t.location = gl + Vector((0, 0, -wrist_off))
        targets[sd] = t
        g = bpy.data.objects.new(f'presa.{sd}', None)
        util.link(g, col_mc)
        g.empty_display_size = 0.02
        g.parent = LM.bar_root
        g.location = gl
        grips[sd] = g
        p = bpy.data.objects.new(f'IK_polo_gomito.{sd}', None)
        util.link(p, col_av)
        x = R.X_SIGN[sd]
        p.location = (x * 0.75, hip.y - 0.6, shR.z - 0.35)
        poles[sd] = p
    R.arm_ik(rig, targets, poles, pole_angle_deg=float(K.get('angolo_polo_gradi', -90)))
    R.hands_on(rig, grips)

    # ---- animazione campionata a ogni fotogramma (60 FPS)
    q_of, dur = motion.da_spec(spec)
    fps = spec['video']['fps']
    n = int(round(dur * fps))
    SC.render_settings(sc, fps=fps, res=tuple(spec['video']['risoluzione']), frames=n)
    log = []
    P = rig.pose.bones
    for f in range(1, n + 1):
        t = (f - 1) / fps
        q, fase = q_of(t)
        S = LM.apply(q, frame=f)
        R.trunk(rig, lean * q)
        R.scapulae(rig, elev * (1 - q) - 0.5 * elev * q)
        for name in ('spine04', 'spine03', 'spine02', 'spine01', 'neck01', 'neck02',
                     'clavicle.L', 'clavicle.R', 'shoulder01.L', 'shoulder01.R'):
            P[name].keyframe_insert('rotation_quaternion', frame=f)
        log.append(dict(frame=f, t=round(t, 5), fase=fase, **{k: round(v, 6) for k, v in S.items()}))
    for o in [rig] + LM.animated_objects():
        ad = o.animation_data
        if ad and ad.action:
            for fc in util.fcurves(ad.action):
                for kp in fc.keyframe_points:
                    kp.interpolation = 'LINEAR'
    sc.frame_set(1)

    # ---- set e camera
    SC.world_black()
    _, _, luci = SC.studio(col_set)
    if stile == 'scultura':
        # luce radente sulla schiena (dall'alto a sinistra) e riempimento ridotto: piu' contrasto sui volumi muscolari
        for o in luci:
            if o.name == 'riempimento_camera':
                o.data.energy = 6
            elif o.name == 'controluce_fredda_sx':
                o.data.energy = 120
            elif o.name == 'luce_chiave_alto_sx':
                o.location = (-1.9, -1.4, 2.9)
                o.data.energy = 650
                o.data.size = 0.8
                d = o.location.__class__((0.05, 0.0, 1.0)) - o.location
                o.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()
    C = spec.get('camera', {})
    cam_post = SC.camera(col_set, tuple(C.get('posizione', (1.3, -3.5, 1.08))), tuple(C.get('bersaglio', (0.15, 0.2, 1.0))),
                         lens=C.get('focale', 50), name='KORE_camera_posteriore')
    cam_34 = SC.camera(col_set, (1.95, -2.75, 1.85), (-0.1, 0.16, 1.16), lens=28)
    sc.camera = cam_post if C.get('vista', 'posteriore') == 'posteriore' else cam_34
    SC.camera(col_set, (1.9, 2.3, 1.35), (0.0, 0.2, 1.05), lens=40, name='KORE_camera_frontale')

    meta = dict(seat_top=seat_top, pad_bottom=pad_bottom, pad_y=pad_y, bar_y=bar_y, bar_top=bar_top,
                bar_bottom=bar_bottom, chest_front=chest_front, shoulder_R=list(shR), arm_length=L,
                hip=list(hip), knee=list(knee), sel_index0=LM.sel_index0, n_plates=LM.n_plates,
                targets_used=A['targets'], frames=n, fps=fps)
    json.dump(dict(meta=meta, frames=log), open(os.path.join(args.out, 'stato_meccanico.json'), 'w'), indent=1)

    blend = os.path.join(args.out, 'KORE_lat_machine.blend')
    bpy.ops.wm.save_as_mainfile(filepath=blend, compress=True)
    print('BLEND', blend)
    return blend


if __name__ == '__main__':
    main()
