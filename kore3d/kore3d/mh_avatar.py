"""Avatar KORE costruito sulla base umana MakeHuman (asset CC0, vedi assets/makehuman/LICENSE.ASSETS.md).

Passi:
1. legge la mesh base MakeHuman (base.obj, decimetri, Y in alto) e tiene solo il gruppo `body`;
2. applica i target morfologici (sesso, eta', muscolatura, peso, altezza, proporzioni, forma a V);
3. calcola le articolazioni dello scheletro `default` MakeHuman (163 ossa) sulla mesh modificata;
4. crea l'armatura e assegna i pesi di skinning ufficiali (default_weights.mhw);
5. aggiunge materiali KORE: pelle procedurale ad alta definizione, pantaloncini neri con
   bordo oro, scarpe nere con dettagli oro, evidenziazioni oro opzionali dei muscoli.

Coordinate Blender: X lato destro del soggetto, Y avanti, Z alto. Unita': metri.
"""
import json
import math
import os
import numpy as np
import bpy
from mathutils import Vector, Matrix
from . import util

ASSETS = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'assets', 'makehuman')

PRESET = {
    'maschile': dict(gender=1.0, muscle=0.95, weight=0.38, height=0.55, proportions=1.0,
                     extra={'targets/torso/torso-vshape-incr': 0.45,
                            'targets/torso/torso-muscle-dorsi-incr': 0.6,
                            'targets/torso/torso-muscle-pectoral-incr': 0.35}),
    # manichino scolpito (stile del riferimento approvato da Carlo il 2026-11-30): corporatura da culturista
    'maschile_scultura': dict(gender=1.0, muscle=1.0, weight=0.62, height=0.55, proportions=1.0,
                              extra={'targets/torso/torso-vshape-incr': 1.3,
                                     'targets/torso/torso-muscle-dorsi-incr': 1.5,
                                     'targets/torso/torso-muscle-pectoral-incr': 0.8,
                                     'targets/torso/torso-scale-horiz-incr': 0.35,
                                     'targets/stomach/stomach-tone-incr': 0.8,
                                     'targets/stomach/stomach-pregnant-decr': 0.5,
                                     'targets/buttocks/buttocks-volume-incr': 0.3,
                                     **{f'targets/armslegs/{sd}-{m}-muscle-incr': v
                                        for sd in ('l', 'r')
                                        for m, v in (('upperarm', 1.6), ('upperarm-shoulder', 1.6), ('lowerarm', 1.1),
                                                     ('upperleg', 0.9), ('lowerleg', 0.7))}}),
    'femminile': dict(gender=0.0, muscle=0.7, weight=0.4, height=0.5, proportions=1.0,
                      extra={'targets/torso/torso-muscle-dorsi-incr': 0.35}),
}


def _mh_to_blender(v):
    # MakeHuman: dm, Y su, Z avanti, +X sinistra del soggetto -> Blender: m, Z su, Y avanti, +X destra
    return np.stack([-v[:, 0], v[:, 2], v[:, 1]], axis=1) * 0.1


def read_obj(path):
    verts, uvs, faces, groups = [], [], [], []
    g = None
    with open(path) as f:
        for line in f:
            if line.startswith('v '):
                verts.append([float(x) for x in line.split()[1:4]])
            elif line.startswith('vt '):
                uvs.append([float(x) for x in line.split()[1:3]])
            elif line.startswith('g '):
                g = line.split()[1]
            elif line.startswith('f '):
                vi, ti = [], []
                for tok in line.split()[1:]:
                    p = tok.split('/')
                    vi.append(int(p[0]) - 1)
                    ti.append(int(p[1]) - 1 if len(p) > 1 and p[1] else -1)
                faces.append((vi, ti))
                groups.append(g)
    return np.array(verts, dtype=np.float64), np.array(uvs), faces, groups


def macro_weights(p):
    """Pesi dei target macro come nel sistema MakeHuman (interpolazione tra min/medio/max)."""
    def tri(v):  # restituisce pesi (min, average, max)
        if v < 0.5:
            return 1 - v * 2, v * 2, 0.0
        return 0.0, 2 - v * 2, v * 2 - 1
    gender = {'male': p['gender'], 'female': 1 - p['gender']}
    mus = dict(zip(('minmuscle', 'averagemuscle', 'maxmuscle'), tri(p['muscle'])))
    wei = dict(zip(('minweight', 'averageweight', 'maxweight'), tri(p['weight'])))
    W = {}
    races = {'african': 1 / 3, 'asian': 1 / 3, 'caucasian': 1 / 3}  # identita' originale, nessuna etnia specifica
    for gname, gw in gender.items():
        if gw <= 0:
            continue
        for r, rw in races.items():
            W[f'targets/macrodetails/{r}-{gname}-young'] = gw * rw
        for mn, mw in mus.items():
            for wn, ww in wei.items():
                if mw * ww > 0:
                    W[f'targets/macrodetails/universal-{gname}-young-{mn}-{wn}'] = gw * mw * ww
                    h = p['height']
                    if mn != 'minmuscle' and wn == 'averageweight' or True:
                        key = f'targets/macrodetails/height/{gname}-young-{mn}-{wn}-'
                        if h > 0.5:
                            W[key + 'maxheight'] = gw * mw * ww * (h - 0.5) * 2
                        elif h < 0.5:
                            W[key + 'minheight'] = gw * mw * ww * (0.5 - h) * 2
                        W[f'targets/macrodetails/proportions/{gname}-young-{mn}-{wn}-idealproportions'] = gw * mw * ww * p['proportions']
    W.update(p.get('extra', {}))
    return W


def apply_targets(verts, weights, npz_path):
    z = np.load(npz_path)
    keys = set(k[:-6] for k in z.files if k.endswith('.index'))
    used = {}
    out = verts.copy()
    for name, w in weights.items():
        if w == 0 or name not in keys:
            continue
        idx = z[name + '.index'].astype(np.int64)
        vec = z[name + '.vector'].astype(np.float64) * 1e-3
        out[idx] += vec * w
        used[name] = round(float(w), 4)
    return out, used


def build_mesh(name, verts_b, uvs, faces, keep, col):
    """Crea la mesh Blender con le sole facce del corpo; restituisce oggetto e mappa indici."""
    used = sorted({i for k, (vi, ti) in enumerate(faces) if keep[k] for i in vi})
    remap = {old: new for new, old in enumerate(used)}
    me = bpy.data.meshes.new(name)
    fl = [[remap[i] for i in faces[k][0]] for k in range(len(faces)) if keep[k]]
    me.from_pydata([tuple(verts_b[i]) for i in used], [], fl)
    uvl = me.uv_layers.new(name='UVMap')
    li = 0
    for k in range(len(faces)):
        if not keep[k]:
            continue
        for t in faces[k][1]:
            uvl.data[li].uv = uvs[t] if t >= 0 else (0, 0)
            li += 1
    me.update()
    me.shade_smooth()
    obj = bpy.data.objects.new(name, me)
    util.link(obj, col)
    return obj, remap


def joint_positions(skel, verts_b):
    return {j: Vector(verts_b[idx].mean(axis=0)) for j, idx in ((k, np.array(v)) for k, v in skel['joints'].items())}


def build_armature(skel, J, name, col):
    arm = bpy.data.armatures.new(name)
    obj = bpy.data.objects.new(name, arm)
    util.link(obj, col)
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.mode_set(mode='EDIT')
    eb = arm.edit_bones
    bones = skel['bones']
    for bname, b in bones.items():
        e = eb.new(bname)
        e.head, e.tail = J[b['head']], J[b['tail']]
        if (e.tail - e.head).length < 1e-4:
            e.tail = e.head + Vector((0, 0, 0.01))
    for bname, b in bones.items():
        if b['parent']:
            eb[bname].parent = eb[b['parent']]
    # rollio dal piano di rotazione MakeHuman: l'asse X dell'osso e' la normale del piano
    for bname, b in bones.items():
        pl = skel['planes'].get(b.get('rotation_plane') or '', None)
        if pl:
            p1, p2, p3 = (J[n] for n in pl)
            n = (p2 - p1).cross(p3 - p2)
            if n.length > 1e-6:
                e = eb[bname]
                y = (e.tail - e.head).normalized()
                n = n.normalized()
                zax = y.cross(n)
                if zax.length > 1e-6:
                    e.align_roll(zax)
    bpy.ops.object.mode_set(mode='OBJECT')
    arm.display_type = 'STICK'
    return obj


def apply_weights(body, wfile, remap):
    W = json.load(open(wfile))['weights']
    for bname, pairs in W.items():
        vg = body.vertex_groups.new(name=bname)
        by_w = {}
        for vi, w in pairs:
            if vi in remap:
                by_w.setdefault(w, []).append(remap[vi])
        for w, idx in by_w.items():
            vg.add(idx, w, 'REPLACE')


# ------------------------------------------------------------------ materiali KORE

def sculpt_material(name='KORE_scultura', attr='kore_muscolo'):
    """Manichino anatomico grigio opaco (scultura in resina) con muscoli target che brillano in arancio-oro.

    Il bagliore e' morbido: emissione proporzionale alla maschera (curva smootherstep), senza motivi a fibre.
    """
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()
    N = nt.nodes.new
    L = nt.links.new
    out = N('ShaderNodeOutputMaterial')
    coord = N('ShaderNodeTexCoord')
    fine = N('ShaderNodeTexNoise'); fine.inputs['Scale'].default_value = 140.0; fine.inputs['Detail'].default_value = 4.0
    L(coord.outputs['Object'], fine.inputs['Vector'])
    bump = N('ShaderNodeBump'); bump.inputs['Strength'].default_value = 0.03; bump.inputs['Distance'].default_value = 0.0005
    L(fine.outputs['Fac'], bump.inputs['Height'])
    a = N('ShaderNodeAttribute'); a.attribute_name = attr
    strength = N('ShaderNodeValue'); strength.name = 'KORE_intensita_oro'; strength.label = 'Intensita evidenziazione oro (0 = off)'
    strength.outputs[0].default_value = 1.0
    mul = N('ShaderNodeMath'); mul.operation = 'MULTIPLY'
    L(a.outputs['Fac'], mul.inputs[0]); L(strength.outputs[0], mul.inputs[1])
    soft = N('ShaderNodeMapRange'); soft.interpolation_type = 'SMOOTHERSTEP'
    soft.inputs['From Min'].default_value = 0.0; soft.inputs['From Max'].default_value = 1.0
    L(mul.outputs['Value'], soft.inputs['Value'])
    base = N('ShaderNodeMix'); base.data_type = 'RGBA'
    base.inputs['A'].default_value = (0.17, 0.17, 0.175, 1)
    base.inputs['B'].default_value = (0.85, 0.33, 0.04, 1)
    L(soft.outputs['Result'], base.inputs['Factor'])
    em = N('ShaderNodeMath'); em.operation = 'MULTIPLY'; em.inputs[1].default_value = 5.0
    L(soft.outputs['Result'], em.inputs[0])
    sh = N('ShaderNodeBsdfPrincipled')
    L(base.outputs['Result'], sh.inputs['Base Color'])
    sh.inputs['Roughness'].default_value = 0.38
    sh.inputs['Subsurface Weight'].default_value = 0.08
    sh.inputs['Subsurface Radius'].default_value = (0.6, 0.5, 0.45)
    sh.inputs['Subsurface Scale'].default_value = 0.01
    sh.inputs['Coat Weight'].default_value = 0.12
    sh.inputs['Coat Roughness'].default_value = 0.35
    sh.inputs['Emission Color'].default_value = (1.0, 0.3, 0.0, 1)
    L(em.outputs['Value'], sh.inputs['Emission Strength'])
    L(bump.outputs['Normal'], sh.inputs['Normal'])
    L(sh.outputs['BSDF'], out.inputs['Surface'])
    return mat


def skin_material(name='KORE_pelle', attr='kore_muscolo', tono=(0.58, 0.43, 0.35)):
    """Pelle procedurale: SSS, micro-rilievo dei pori, variazione di tono; muscoli target in oro."""
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()
    N = nt.nodes.new
    L = nt.links.new
    out = N('ShaderNodeOutputMaterial')
    coord = N('ShaderNodeTexCoord')
    # variazione di tono a bassa frequenza
    n1 = N('ShaderNodeTexNoise'); n1.inputs['Scale'].default_value = 6.0; n1.inputs['Detail'].default_value = 3.0
    L(coord.outputs['Object'], n1.inputs['Vector'])
    tone = N('ShaderNodeMix'); tone.data_type = 'RGBA'
    tone.inputs['A'].default_value = (*tono, 1)
    tone.inputs['B'].default_value = (tono[0] * 0.85, tono[1] * 0.8, tono[2] * 0.82, 1)
    L(n1.outputs['Fac'], tone.inputs['Factor'])
    # pori e micro-dettaglio
    pores = N('ShaderNodeTexVoronoi'); pores.inputs['Scale'].default_value = 900.0
    L(coord.outputs['Object'], pores.inputs['Vector'])
    fine = N('ShaderNodeTexNoise'); fine.inputs['Scale'].default_value = 260.0; fine.inputs['Detail'].default_value = 6.0
    L(coord.outputs['Object'], fine.inputs['Vector'])
    hmix = N('ShaderNodeMath'); hmix.operation = 'ADD'
    L(pores.outputs['Distance'], hmix.inputs[0]); L(fine.outputs['Fac'], hmix.inputs[1])
    bump = N('ShaderNodeBump'); bump.inputs['Strength'].default_value = 0.08; bump.inputs['Distance'].default_value = 0.0006
    L(hmix.outputs['Value'], bump.inputs['Height'])
    rough = N('ShaderNodeMapRange')
    rough.inputs['To Min'].default_value = 0.38; rough.inputs['To Max'].default_value = 0.55
    L(fine.outputs['Fac'], rough.inputs['Value'])
    skin = N('ShaderNodeBsdfPrincipled')
    L(tone.outputs['Result'], skin.inputs['Base Color'])
    skin.inputs['Subsurface Weight'].default_value = 0.25
    skin.inputs['Subsurface Radius'].default_value = (1.0, 0.35, 0.2)
    skin.inputs['Subsurface Scale'].default_value = 0.012
    skin.inputs['Coat Weight'].default_value = 0.08
    skin.inputs['Sheen Weight'].default_value = 0.15
    L(rough.outputs['Result'], skin.inputs['Roughness'])
    L(bump.outputs['Normal'], skin.inputs['Normal'])
    # oro: fibre muscolari emissive
    absx = N('ShaderNodeVectorMath'); absx.operation = 'ABSOLUTE'
    L(coord.outputs['Object'], absx.inputs[0])
    wave = N('ShaderNodeTexWave'); wave.wave_type = 'BANDS'; wave.bands_direction = 'DIAGONAL'
    wave.inputs['Scale'].default_value = 38.0; wave.inputs['Distortion'].default_value = 2.0; wave.inputs['Detail'].default_value = 1.0
    L(absx.outputs['Vector'], wave.inputs['Vector'])
    em = N('ShaderNodeMapRange'); em.inputs['To Min'].default_value = 1.7; em.inputs['To Max'].default_value = 3.4
    L(wave.outputs['Fac'], em.inputs['Value'])
    gold = N('ShaderNodeBsdfPrincipled')
    gold.inputs['Base Color'].default_value = (0.75, 0.36, 0.03, 1)
    gold.inputs['Roughness'].default_value = 0.32
    gold.inputs['Emission Color'].default_value = (1.0, 0.42, 0.04, 1)
    L(em.outputs['Result'], gold.inputs['Emission Strength'])
    L(bump.outputs['Normal'], gold.inputs['Normal'])
    a = N('ShaderNodeAttribute'); a.attribute_name = attr
    strength = N('ShaderNodeValue'); strength.name = 'KORE_intensita_oro'; strength.label = 'Intensita evidenziazione oro (0 = off)'
    strength.outputs[0].default_value = 1.0
    mul = N('ShaderNodeMath'); mul.operation = 'MULTIPLY'
    L(a.outputs['Fac'], mul.inputs[0]); L(strength.outputs[0], mul.inputs[1])
    mix = N('ShaderNodeMixShader')
    L(mul.outputs['Value'], mix.inputs['Fac'])
    L(skin.outputs['BSDF'], mix.inputs[1]); L(gold.outputs['BSDF'], mix.inputs[2])
    L(mix.outputs['Shader'], out.inputs['Surface'])
    return mat


def fabric_material(name, base=(0.005, 0.005, 0.0055), gold_attr=None):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    N, L = nt.nodes.new, nt.links.new
    bsdf = nt.nodes.get('Principled BSDF')
    bsdf.inputs['Base Color'].default_value = (*base, 1)
    bsdf.inputs['Roughness'].default_value = 0.78
    bsdf.inputs['Sheen Weight'].default_value = 0.04
    coord = N('ShaderNodeTexCoord')
    weave = N('ShaderNodeTexWave'); weave.inputs['Scale'].default_value = 900.0
    L(coord.outputs['Object'], weave.inputs['Vector'])
    bump = N('ShaderNodeBump'); bump.inputs['Strength'].default_value = 0.15
    L(weave.outputs['Fac'], bump.inputs['Height']); L(bump.outputs['Normal'], bsdf.inputs['Normal'])
    if gold_attr:
        a = N('ShaderNodeAttribute'); a.attribute_name = gold_attr
        goldb = N('ShaderNodeBsdfPrincipled')
        goldb.inputs['Base Color'].default_value = (0.83, 0.60, 0.25, 1)
        goldb.inputs['Metallic'].default_value = 1.0
        goldb.inputs['Roughness'].default_value = 0.28
        mix = N('ShaderNodeMixShader')
        out = nt.nodes.get('Material Output')
        L(a.outputs['Fac'], mix.inputs['Fac']); L(bsdf.outputs['BSDF'], mix.inputs[1]); L(goldb.outputs['BSDF'], mix.inputs[2])
        L(mix.outputs['Shader'], out.inputs['Surface'])
    return mat


# ------------------------------------------------------------------ evidenziazioni e abbigliamento

def _ell_weight(co, c, semi):
    d = math.sqrt(sum(((co[i] - c[i]) / semi[i]) ** 2 for i in range(3)))
    return util.smootherstep((1.0 - d) / 0.5) if d < 1 else 0.0


RILIEVO = 1.8   # intensita' globale dei rilievi muscolari


def _ss(x):
    x = np.clip(x, 0.0, 1.0)
    return x * x * x * (x * (6 * x - 15) + 10)


def _seg_dist(P, a, b):
    """Distanza di ogni punto P (n,k) dal segmento a-b e parametro t (0..1) lungo il segmento."""
    a, b = np.asarray(a, float), np.asarray(b, float)
    ab = b - a
    t = np.clip(((P - a) @ ab) / max(ab @ ab, 1e-12), 0.0, 1.0)
    return np.linalg.norm(P - (a + t[:, None] * ab), axis=1), t


def muscle_relief(body, J):
    """Rilievi muscolari scolpiti sulla mesh a riposo (spostamento lungo la normale, in metri).

    Ogni muscolo e' una capsula (segmento + raggio) posizionata rispetto alle articolazioni dello scheletro;
    il profilo (1-(d/r)^2)^2 va a zero sul bordo, cosi' tra muscoli vicini restano i solchi di separazione.
    Lo spostamento e' applicato prima dello skinning, quindi i rilievi seguono il rig.
    Proporzioni indicative per il manichino dimostrativo, non un atlante anatomico.
    """
    me = body.data
    n = len(me.vertices)
    P = np.empty(n * 3); me.vertices.foreach_get('co', P); P = P.reshape(-1, 3)
    Nm = np.empty(n * 3); me.vertices.foreach_get('normal', Nm); Nm = Nm.reshape(-1, 3)
    def j(name):
        return np.array(J[name + '____head'], float)
    sh, ua2, el, wr = j('upperarm01.R'), j('upperarm02.R'), j('lowerarm01.R'), j('wrist.R')
    neck, sp1, sp4 = j('neck01'), j('spine01'), j('spine04')
    disp = np.zeros(n)

    def prof(d, r):
        u = np.clip(d / r, 0.0, 1.0)
        return (1.0 - u * u) ** 2

    sides = (('R', 1.0), ('L', -1.0))
    back = _ss((-Nm[:, 1] + 0.05) / 0.45) * (P[:, 1] < 0.03)
    # muscoli della schiena: capsule nel piano x-z (vista posteriore), quote relative alla colonna
    zN, zS, z1, z4 = neck[2], sh[2], sp1[2], sp4[2]
    xs = sh[0]
    back_muscles = [  # (x0, z0, x1, z1, raggio, ampiezza)
        (0.035, zN - 0.005, xs * 0.72, zS + 0.035, 0.055, 0.009),            # trapezio superiore
        (0.03, z1 + 0.02, xs * 0.42, zS - 0.03, 0.04, 0.005),                 # trapezio medio-inferiore
        (xs * 0.45, zS - 0.10, xs * 0.72, zS - 0.04, 0.048, 0.008),          # sottospinato
        (xs * 0.55, zS - 0.15, xs * 0.88, zS - 0.08, 0.032, 0.008),          # grande rotondo
        (xs * 0.38, z4 + 0.03, xs * 0.80, zS - 0.13, 0.065, 0.009),          # gran dorsale (massa laterale)
        (0.038, z4 - 0.07, 0.034, z1 + 0.04, 0.03, 0.009),                    # erettori spinali
    ]
    for sd, sx in sides:
        Q = np.stack([P[:, 0] * sx, P[:, 2]], axis=1)
        side = (P[:, 0] * sx) > -0.01
        for x0, z0, x1, z1_, r, A in back_muscles:
            d, _ = _seg_dist(Q, (x0, z0), (x1, z1_))
            disp += A * prof(d, r) * back * side
    # solco della colonna
    d, _ = _seg_dist(np.stack([P[:, 0], P[:, 2]], 1), (0.0, z4 - 0.08), (0.0, zN - 0.04))
    disp -= 0.004 * prof(d, 0.016) * back
    # braccia (capsule 3D lungo le ossa, divise per faccia)
    for sd, sx in sides:
        m = np.array([sx, 1.0, 1.0])
        S, U, E, W = sh * m, ua2 * m, el * m, wr * m
        axis = (E - S) / np.linalg.norm(E - S)
        lateral = np.array([sx, 0.0, 0.0])
        lateral -= axis * (lateral @ axis); lateral /= np.linalg.norm(lateral)
        post = np.cross(axis, lateral) * (-1 if sx > 0 else 1)
        if post[1] > 0:
            post = -post
        face = lambda direction, k=0.2: _ss((Nm @ direction + k) / (0.5 + k))
        d, _ = _seg_dist(P, S + 0.04 * lateral + 0.01 * post, S + 0.30 * (E - S) + 0.02 * lateral)
        disp += 0.010 * prof(d, 0.065)                                                # deltoide
        d, _ = _seg_dist(P, S + 0.10 * post, S + 0.02 * post - 0.04 * lateral)
        disp += 0.008 * prof(d, 0.04) * back                                          # deltoide posteriore
        d, _ = _seg_dist(P, S + 0.30 * (E - S), S + 0.85 * (E - S))
        disp += 0.009 * prof(d, 0.05) * face(post)                                    # tricipite
        disp += 0.008 * prof(d, 0.05) * face(-post)                                   # bicipite
        d, _ = _seg_dist(P, S + 0.42 * (E - S), S + 0.80 * (E - S))
        disp -= 0.003 * prof(d, 0.02) * face(lateral, 0.0)                            # solco laterale del braccio
        d, _ = _seg_dist(P, E + 0.02 * lateral, E + 0.45 * (W - E))
        disp += 0.007 * prof(d, 0.045)                                                # avambraccio
    disp *= RILIEVO
    P += Nm * disp[:, None]
    me.vertices.foreach_set('co', P.ravel())
    me.update()
    return disp


def highlight_weights(body, J, preset, solo_primari=False):
    """Peso 0..1 dell'evidenziazione oro per vertice, in posa di riposo.

    Le regioni sono definite da riferimenti anatomici dello scheletro (vertebre, spalle) e dalla
    direzione della normale (faccia posteriore del tronco, faccia anteriore del braccio), cosi' si
    adattano a qualunque corporatura generata.
    """
    me = body.data
    n = len(me.vertices)
    w = np.zeros(n)
    if preset != 'lat_machine':
        return w
    ss = util.smootherstep
    shx = abs(J['upperarm01.R____head'].x)
    shz = J['upperarm01.R____head'].z
    z_lo = J['spine04____head'].z - 0.02
    z_hi = shz - 0.03
    arm_groups = {body.vertex_groups[g].index for g in ('upperarm01.L', 'upperarm01.R', 'upperarm02.L', 'upperarm02.R') if g in body.vertex_groups}
    for v in me.vertices:
        x, y, z = abs(v.co.x), v.co.y, v.co.z
        ny = v.normal.y
        back = ss((-ny + 0.15) / 0.5)
        val = 0.0
        if z_lo < z < z_hi + 0.04 and x < shx + 0.04:
            h = min(1.0, max(0.0, (z - z_lo) / (z_hi - z_lo)))
            x_out = 0.07 + (shx - 0.01 - 0.07) * h ** 0.8
            x_in = 0.03 + 0.085 * h ** 1.6          # il dorsale sale dalla colonna lombare verso l'ascella
            edge = ss((x_out - x) / 0.03) * ss((x - x_in) / 0.03) * ss((z - z_lo) / 0.06) * ss((z_hi + 0.04 - z) / 0.05)
            if solo_primari:   # come nel riferimento: bagliore piu' intenso sulla parte bassa e laterale del dorsale
                soft = ss((x_out + 0.02 - x) / 0.06) * ss((x - 0.6 * x_in) / 0.07) * ss((z - z_lo + 0.03) / 0.1) \
                    * ss((z_hi - 0.02 - z) / 0.12)
                lat = (0.35 + 0.65 * ss((x - x_in) / 0.09)) * (1.0 - 0.4 * h)
                val = max(val, soft * back * lat)
                w[v.index] = val
                continue
            val = max(val, 1.0 * edge * back)                                           # gran dorsale + grande rotondo
            rh = ss((0.11 - x) / 0.03) * ss((z - (shz - 0.17)) / 0.04) * ss((shz + 0.05 - z) / 0.03)
            val = max(val, 0.45 * rh * ss((-ny - 0.2) / 0.4))                           # romboidi / trapezio medio
        if solo_primari:
            w[v.index] = val
            continue
        d = math.sqrt((x - shx - 0.02) ** 2 + ((z - shz - 0.01) / 1.2) ** 2)
        val = max(val, 0.6 * ss((0.075 - d) / 0.03) * ss((-ny - 0.1) / 0.4))           # deltoide posteriore
        arm = sum(g.weight for g in v.groups if g.group in arm_groups)
        if arm > 0.3 and x > shx + 0.04:
            val = max(val, 0.7 * ss((arm - 0.3) / 0.4) * ss((ny - 0.1) / 0.5))       # bicipite (faccia anteriore)
        w[v.index] = val
    return w


def paint_attr(obj, name, fn):
    me = obj.data
    ca = me.color_attributes.new(name, 'FLOAT_COLOR', 'POINT')
    for v in me.vertices:
        w = fn(v.co)
        ca.data[v.index].color = (w, w, w, 1)
    return ca


def make_garment(body, name, face_filter, offset, mat, col, gold_fn=None, smooth_iter=0):
    """Duplica le facce selezionate del corpo e le gonfia lungo le normali (vestito aderente)."""
    me = body.data
    sel = [p for p in me.polygons if face_filter(p)]
    vids = sorted({v for p in sel for v in p.vertices})
    remap = {o: n for n, o in enumerate(vids)}
    verts = [tuple(me.vertices[i].co + me.vertices[i].normal * offset) for i in vids]
    faces = [[remap[v] for v in p.vertices] for p in sel]
    gm = bpy.data.meshes.new(name)
    gm.from_pydata(verts, [], faces)
    gm.update()
    gm.shade_smooth()
    g = bpy.data.objects.new(name, gm)
    util.link(g, col)
    gm.materials.append(mat)
    # copia dei pesi di skinning
    for vg in body.vertex_groups:
        g.vertex_groups.new(name=vg.name)
    for o, n in remap.items():
        for ge in me.vertices[o].groups:
            g.vertex_groups[body.vertex_groups[ge.group].name].add([n], ge.weight, 'REPLACE')
    if gold_fn:
        paint_attr(g, 'kore_oro', gold_fn)
    if smooth_iter:
        sm = g.modifiers.new('Arrotonda', 'SMOOTH')
        sm.factor = 1.0
        sm.iterations = smooth_iter
    sol = g.modifiers.new('Spessore', 'SOLIDIFY')
    sol.thickness = 0.004
    sol.offset = 1.0
    return g, remap


def build_avatar(sesso='maschile', preset='lat_machine', col=None, tono=(0.30, 0.19, 0.14), stile='realistico'):
    """stile: 'realistico' (pelle procedurale) o 'scultura' (manichino grigio con bagliore arancio-oro)."""
    scultura = stile == 'scultura'
    verts, uvs, faces, groups = read_obj(os.path.join(ASSETS, 'base.obj'))
    W = macro_weights(PRESET.get(f'{sesso}_scultura', PRESET[sesso]) if scultura else PRESET[sesso])
    verts, used_targets = apply_targets(verts, W, os.path.join(ASSETS, 'targets_kore.npz'))
    vb = _mh_to_blender(verts)
    vb[:, 2] -= vb[:, 2].min()  # piedi a terra (posa di riposo in piedi)
    skel = json.load(open(os.path.join(ASSETS, 'default.mhskel')))
    J = joint_positions(skel, vb)
    keep = [g == 'body' for g in groups]
    body, remap = build_mesh('KORE_avatar_' + sesso, vb, uvs, faces, keep, col)
    rig = build_armature(skel, J, 'KORE_rig_' + sesso, col)
    apply_weights(body, os.path.join(ASSETS, 'default_weights.mhw'), remap)
    if scultura:
        muscle_relief(body, J)
    hw = highlight_weights(body, J, preset, solo_primari=scultura)
    ca = body.data.color_attributes.new('kore_muscolo', 'FLOAT_COLOR', 'POINT')
    for i, val in enumerate(hw):
        ca.data[i].color = (val, val, val, 1)

    skin = sculpt_material() if scultura else skin_material(tono=tono)
    body.data.materials.append(skin)

    # pantaloncini: bacino e cosce fino a meta' (in base ai pesi delle ossa)
    gidx = {vg.name: vg.index for vg in body.vertex_groups}
    hip_z = J['upperleg01.L____head'].z
    knee_z = J['lowerleg01.L____head'].z
    waist_z = hip_z + 0.13
    short_z = hip_z - (hip_z - knee_z) * 0.42
    vz = [v.co.z for v in body.data.vertices]

    def in_shorts(p):
        z = sum(vz[i] for i in p.vertices) / len(p.vertices)
        if not (short_z < z < waist_z):
            return False
        c = p.center
        return abs(c.x) < 0.24  # esclude mani/avambracci che pendono nella stessa fascia
    cloth = fabric_material('KORE_pantaloncini_nero_oro', gold_attr='kore_oro')

    def gold_trim(co):
        band = util.smootherstep(1 - abs(co.z - (waist_z - 0.012)) / 0.012)       # elastico in vita
        side = util.smootherstep(1 - abs(abs(co.x) - abs(J['upperleg01.L____head'].x) - 0.075) / 0.008) \
            if co.z < waist_z - 0.03 and co.z > short_z + 0.01 else 0.0          # banda laterale
        hem = util.smootherstep(1 - abs(co.z - short_z - 0.008) / 0.006)         # orlo
        return max(band, side, hem)
    shorts, _ = make_garment(body, 'KORE_pantaloncini', in_shorts, 0.009, cloth, col, gold_trim, smooth_iter=3)
    covered = body.vertex_groups.new(name='KORE_coperto_da_abiti')
    covered.add(sorted({i for p in body.data.polygons if in_shorts(p) for i in p.vertices}), 1.0, 'REPLACE')

    garments = [shorts]
    if sesso == 'femminile':
        # top sportivo nero con bordo oro
        bz = J['breast.L____head'].z if 'breast.L____head' in J else J['spine02____head'].z
        top_lo, top_hi = bz - 0.10, J['upperarm01.R____head'].z + 0.01
        arm_idx = {body.vertex_groups[g].index for g in ('upperarm01.L', 'upperarm01.R', 'upperarm02.L', 'upperarm02.R', 'shoulder01.L', 'shoulder01.R')}
        armw = [sum(g.weight for g in v.groups if g.group in arm_idx) for v in body.data.vertices]

        def in_top(p):
            z = sum(vz[i] for i in p.vertices) / len(p.vertices)
            a = sum(armw[i] for i in p.vertices) / len(p.vertices)
            return top_lo < z < top_hi and a < 0.35

        def top_gold(co):
            return util.smootherstep(1 - abs(co.z - top_lo - 0.008) / 0.007)
        top, _ = make_garment(body, 'KORE_top_sportivo', in_top, 0.007, cloth, col, top_gold, smooth_iter=3)
        body.vertex_groups['KORE_coperto_da_abiti'].add(sorted({i for p in body.data.polygons if in_top(p) for i in p.vertices}), 1.0, 'REPLACE')
        garments.append(top)

    # scarpe: forma modellata con metaball sul piede (punta, pianta, tallone), suola e filetto oro
    ank_z = J['foot.L____head'].z + 0.02
    shoe_mat = fabric_material('KORE_scarpe_nero_oro', base=(0.006, 0.006, 0.007))
    shoe_mat.node_tree.nodes['Principled BSDF'].inputs['Coat Weight'].default_value = 0.15
    sole_mat = util.principled('KORE_suola', (0.62, 0.62, 0.6), roughness=0.55)
    gold_mat = util.principled('KORE_oro_scarpe', (0.83, 0.6, 0.25), roughness=0.25, metallic=1.0)
    shoes = []
    for sd in ('L', 'R'):
        an = J[f'foot.{sd}____head']
        t1, t5 = J[f'toe1-1.{sd}____head'], J[f'toe5-1.{sd}____head']
        toe = (t1 + t5) / 2
        fwd = Vector((toe.x - an.x, toe.y - an.y, 0)).normalized()
        heel = Vector((an.x, an.y, 0)) - fwd * 0.07
        tip = Vector((toe.x, toe.y, 0)) + fwd * 0.07
        width = (t1 - t5).length * 0.5 + 0.022
        mb = bpy.data.metaballs.new(f'scarpa_{sd}')
        mb.resolution = mb.render_resolution = 0.005
        o = bpy.data.objects.new(f'scarpa_{sd}', mb)
        util.link(o, col)
        q = fwd.to_track_quat('Y', 'Z')

        def ell(c, semi):
            e = mb.elements.new(type='ELLIPSOID')
            e.co, e.radius = c, 1.74
            e.size_x, e.size_y, e.size_z = semi
            e.rotation = q
        L_ = (tip - heel).length
        ell(heel.lerp(tip, 0.18) + Vector((0, 0, 0.055)), (width * 0.92, 0.075, 0.05))      # tallone e collarino
        ell(heel.lerp(tip, 0.5) + Vector((0, 0, 0.045)), (width, L_ * 0.3, 0.042))          # pianta
        ell(heel.lerp(tip, 0.8) + Vector((0, 0, 0.033)), (width * 0.95, L_ * 0.2, 0.03))   # puntale
        ell(an + Vector((0, 0, -0.01)) - fwd * 0.005, (0.045, 0.05, 0.05))                 # caviglia
        dg = bpy.context.evaluated_depsgraph_get()
        me = bpy.data.meshes.new_from_object(o.evaluated_get(dg))
        bpy.data.objects.remove(o)
        sh = bpy.data.objects.new(f'KORE_scarpa.{sd}', me)
        util.link(sh, col)
        me.materials.append(shoe_mat)
        me.shade_smooth()
        sole = util.box(f'KORE_suola.{sd}', (width * 2 + 0.012, L_ + 0.02, 0.026), sole_mat, col, bevel=0.01)
        sole.location = heel.lerp(tip, 0.5) + Vector((0, 0, 0.013))
        sole.rotation_euler = (0, 0, math.atan2(-fwd.x, fwd.y))
        strip = util.box(f'KORE_filetto_oro.{sd}', (width * 2 + 0.016, L_ + 0.024, 0.004), gold_mat, col, bevel=0.002)
        strip.location = sole.location + Vector((0, 0, 0.015))
        strip.rotation_euler = sole.rotation_euler
        shoes.append((sd, [sh, sole, strip]))

    # occhi
    eye_mat = util.principled('KORE_occhi', (0.025, 0.022, 0.02), roughness=0.08, coat=1.0)
    eyes = []
    for sd in ('L', 'R'):
        c = (J[f'eye.{sd}____head'] + J[f'eye.{sd}____tail']) / 2 if f'eye.{sd}____head' in J else None
        if c is None or scultura:   # manichino senza volto
            continue
        bpy.ops.mesh.primitive_uv_sphere_add(radius=0.0118, location=c, segments=24, ring_count=16)
        e = bpy.context.active_object
        e.name = f'KORE_occhio.{sd}'
        e.data.materials.append(eye_mat)
        e.data.shade_smooth()
        for c0 in e.users_collection:
            c0.objects.unlink(e)
        util.link(e, col)
        eyes.append((e, f'eye.{sd}'))

    for o in [body] + garments:
        o.parent = rig
        m = o.modifiers.new('Armatura', 'ARMATURE')
        m.object = rig
        m.use_deform_preserve_volume = True  # skinning a quaternioni doppi: meno svuotamenti a spalle e anche
        bpy.context.view_layer.objects.active = o
        bpy.ops.object.modifier_move_to_index(modifier=m.name, index=0)
        if o is body:
            cs = o.modifiers.new('SmussaturaCorrettiva', 'CORRECTIVE_SMOOTH')  # attenua stiramenti a ascelle e inguine
            cs.iterations = 12
            cs.factor = 0.5
            cs.smooth_type = 'LENGTH_WEIGHTED'
            cs.rest_source = 'ORCO'
        sub = o.modifiers.new('Suddivisione', 'SUBSURF')
        sub.levels = 1
        sub.render_levels = 2
    bpy.context.view_layer.update()
    for sd, parts in shoes:
        for p in parts:
            mw = p.matrix_world.copy()
            p.parent = rig
            p.parent_type = 'BONE'
            p.parent_bone = f'foot.{sd}'
            bpy.context.view_layer.update()
            p.matrix_world = mw
    for e, bone in eyes:
        mw = e.matrix_world.copy()
        e.parent = rig
        e.parent_type = 'BONE'
        e.parent_bone = 'head'
        bpy.context.view_layer.update()
        e.matrix_world = mw
    # nasconde la pelle sotto scarpe (evita compenetrazioni)
    mask = body.vertex_groups.new(name='KORE_nascosto')
    mask.add([v.index for v in body.data.vertices if v.co.z < ank_z - 0.01], 1.0, 'REPLACE')
    mm = body.modifiers.new('NascondiPiedi', 'MASK')
    mm.vertex_group = 'KORE_nascosto'
    mm.invert_vertex_group = True
    bpy.context.view_layer.objects.active = body
    bpy.ops.object.modifier_move_to_index(modifier=mm.name, index=0)
    return dict(body=body, rig=rig, shorts=shorts, shoes=[p for _, ps in shoes for p in ps], joints=J, targets=used_targets,
                eyes=[e for e, _ in eyes])
