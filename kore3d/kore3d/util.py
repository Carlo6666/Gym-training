"""Utility condivise: reset scena, materiali, primitive e matematica vettoriale."""
import math
import bpy
from mathutils import Vector, Quaternion


def reset_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.unit_settings.system = 'METRIC'
    return scene


def link(obj, collection=None):
    (collection or bpy.context.scene.collection).objects.link(obj)
    return obj


def new_collection(name):
    col = bpy.data.collections.new(name)
    bpy.context.scene.collection.children.link(col)
    return col


def quat_x_to(direction):
    """Quaternione che porta l'asse X locale sulla direzione data."""
    d = Vector(direction).normalized()
    return Vector((1, 0, 0)).rotation_difference(d)


def quat_z_to(direction):
    d = Vector(direction).normalized()
    return Vector((0, 0, 1)).rotation_difference(d)


# ---------------------------------------------------------------- materiali

def principled(name, color, roughness=0.5, metallic=0.0, coat=0.0, emission=None, strength=0.0):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes.get('Principled BSDF')
    bsdf.inputs['Base Color'].default_value = (*color, 1)
    bsdf.inputs['Roughness'].default_value = roughness
    bsdf.inputs['Metallic'].default_value = metallic
    bsdf.inputs['Coat Weight'].default_value = coat
    if emission:
        bsdf.inputs['Emission Color'].default_value = (*emission, 1)
        bsdf.inputs['Emission Strength'].default_value = strength
    return mat


def skin_material(name='KORE_pelle_anatomica', attr='kore_muscolo'):
    """Pelle grigia scolpita con muscoli target in oro emissivo, pilotati da un attributo colore."""
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new('ShaderNodeOutputMaterial')
    skin = nt.nodes.new('ShaderNodeBsdfPrincipled')
    skin.inputs['Base Color'].default_value = (0.42, 0.43, 0.45, 1)
    skin.inputs['Roughness'].default_value = 0.42
    skin.inputs['Coat Weight'].default_value = 0.25
    skin.inputs['Coat Roughness'].default_value = 0.35
    skin.inputs['Sheen Weight'].default_value = 0.3
    gold = nt.nodes.new('ShaderNodeBsdfPrincipled')
    gold.inputs['Base Color'].default_value = (0.80, 0.50, 0.14, 1)
    gold.inputs['Roughness'].default_value = 0.3
    gold.inputs['Coat Weight'].default_value = 0.5
    gold.inputs['Emission Color'].default_value = (1.0, 0.55, 0.12, 1)
    # fibre muscolari: onde lungo l'asse verticale modulano l'emissione
    coord = nt.nodes.new('ShaderNodeTexCoord')
    wave = nt.nodes.new('ShaderNodeTexWave')
    wave.wave_type = 'BANDS'
    wave.bands_direction = 'X'
    wave.inputs['Scale'].default_value = 38.0
    wave.inputs['Distortion'].default_value = 4.0
    wave.inputs['Detail'].default_value = 2.0
    nt.links.new(coord.outputs['Object'], wave.inputs['Vector'])
    ramp = nt.nodes.new('ShaderNodeMapRange')
    ramp.inputs['From Min'].default_value = 0.0
    ramp.inputs['From Max'].default_value = 1.0
    ramp.inputs['To Min'].default_value = 0.9
    ramp.inputs['To Max'].default_value = 2.6
    nt.links.new(wave.outputs['Fac'], ramp.inputs['Value'])
    nt.links.new(ramp.outputs['Result'], gold.inputs['Emission Strength'])
    a = nt.nodes.new('ShaderNodeAttribute')
    a.attribute_name = attr
    mix = nt.nodes.new('ShaderNodeMixShader')
    nt.links.new(a.outputs['Fac'], mix.inputs['Fac'])
    nt.links.new(skin.outputs['BSDF'], mix.inputs[1])
    nt.links.new(gold.outputs['BSDF'], mix.inputs[2])
    nt.links.new(mix.outputs['Shader'], out.inputs['Surface'])
    return mat


# ---------------------------------------------------------------- primitive

def _apply_mesh(name, verts, faces, mat=None, col=None, smooth=True):
    me = bpy.data.meshes.new(name)
    me.from_pydata(verts, [], faces)
    me.update()
    if smooth:
        me.shade_smooth()
    obj = bpy.data.objects.new(name, me)
    if mat:
        me.materials.append(mat)
    link(obj, col)
    return obj


def cylinder(name, radius, depth, mat=None, col=None, segments=32, bevel=0.0):
    """Cilindro lungo Z, centrato nell'origine."""
    verts, faces = [], []
    for z in (-depth / 2, depth / 2):
        for i in range(segments):
            a = 2 * math.pi * i / segments
            verts.append((radius * math.cos(a), radius * math.sin(a), z))
    for i in range(segments):
        j = (i + 1) % segments
        faces.append((i, j, segments + j, segments + i))
    faces.append(tuple(range(segments))[::-1])
    faces.append(tuple(range(segments, 2 * segments)))
    obj = _apply_mesh(name, verts, faces, mat, col, smooth=False)
    for p in obj.data.polygons[:segments]:
        p.use_smooth = True
    if bevel > 0:
        add_bevel(obj, bevel)
    return obj


def box(name, size, mat=None, col=None, bevel=0.006):
    sx, sy, sz = (s / 2 for s in size)
    verts = [(x, y, z) for x in (-sx, sx) for y in (-sy, sy) for z in (-sz, sz)]
    faces = [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)]
    obj = _apply_mesh(name, verts, faces, mat, col, smooth=False)
    if bevel > 0:
        add_bevel(obj, bevel)
    return obj


def add_bevel(obj, width, segments=3):
    m = obj.modifiers.new('Bevel', 'BEVEL')
    m.width = width
    m.segments = segments
    m.limit_method = 'ANGLE'
    m.harden_normals = False
    return m


def rod_between(name, a, b, radius, mat=None, col=None, segments=24):
    """Cilindro dal punto a al punto b (origine in a, asse Z locale verso b)."""
    a, b = Vector(a), Vector(b)
    length = (b - a).length
    obj = cylinder(name, radius, 1.0, mat, col, segments)
    for v in obj.data.vertices:
        v.co.z += 0.5
    obj.location = a
    obj.rotation_mode = 'QUATERNION'
    obj.rotation_quaternion = quat_z_to(b - a)
    obj.scale = (1, 1, length)
    return obj


def torus(name, major, minor, mat=None, col=None, seg=48, ring=16):
    verts, faces = [], []
    for i in range(seg):
        u = 2 * math.pi * i / seg
        for j in range(ring):
            v = 2 * math.pi * j / ring
            r = major + minor * math.cos(v)
            verts.append((r * math.cos(u), r * math.sin(u), minor * math.sin(v)))
    for i in range(seg):
        for j in range(ring):
            a = i * ring + j
            b = ((i + 1) % seg) * ring + j
            c = ((i + 1) % seg) * ring + (j + 1) % ring
            d = i * ring + (j + 1) % ring
            faces.append((a, b, c, d))
    return _apply_mesh(name, verts, faces, mat, col, smooth=True)


def smootherstep(x):
    x = min(1.0, max(0.0, x))
    return x * x * x * (x * (6 * x - 15) + 10)


def fcurves(action):
    """F-curve di un'azione (API a livelli di Blender 4.4+ con ripiego su quella classica)."""
    out = []
    if hasattr(action, 'layers') and len(action.layers):
        for layer in action.layers:
            for strip in layer.strips:
                for cb in getattr(strip, 'channelbags', []):
                    out.extend(cb.fcurves)
    elif hasattr(action, 'fcurves'):
        out.extend(action.fcurves)
    return out
