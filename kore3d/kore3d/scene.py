"""Set cinematografico nero KORE: pavimento lucido, luci da studio, camera, impostazioni di render."""
import math
import bpy
from mathutils import Vector
from . import util


def world_black(strength=1.0):
    w = bpy.data.worlds.new('KORE_mondo')
    w.use_nodes = True
    bg = w.node_tree.nodes['Background']
    bg.inputs['Color'].default_value = (0.0025, 0.0027, 0.003, 1)
    bg.inputs['Strength'].default_value = strength
    bpy.context.scene.world = w
    return w


def studio(col, focus=Vector((0, 0.35, 1.0))):
    floor_mat = util.principled('KORE_pavimento', (0.006, 0.006, 0.007), roughness=0.22, coat=0.4)
    floor = util.box('pavimento', (14, 14, 0.02), floor_mat, col, bevel=0)
    floor.location = (0, 0, -0.01)
    # fondale curvo scuro
    wall_mat = util.principled('KORE_fondale', (0.01, 0.0105, 0.012), roughness=0.9)
    wall = util.cylinder('fondale', 6.5, 8, wall_mat, col, 96)
    for p in wall.data.polygons:
        p.use_smooth = True
    wall.location = (0, 1.2, 4)
    wall.data.flip_normals()
    lights = []

    def area(name, loc, energy, size, color, target=focus, shape='RECTANGLE', sy=None):
        L = bpy.data.lights.new(name, 'AREA')
        L.energy, L.color = energy, color
        L.shape = shape
        L.size = size
        if sy:
            L.size_y = sy
        o = bpy.data.objects.new(name, L)
        util.link(o, col)
        o.location = loc
        d = Vector(target) - Vector(loc)
        o.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()
        lights.append(o)
        return o
    area('luce_chiave_alto_sx', (-1.6, -0.9, 3.4), 520, 1.2, (1.0, 0.96, 0.9))
    area('controluce_oro_dx', (2.2, 1.6, 2.2), 420, 0.4, (1.0, 0.78, 0.45), sy=2.0, shape='RECTANGLE')
    area('controluce_fredda_sx', (-2.4, 1.5, 1.8), 260, 0.4, (0.7, 0.8, 1.0), sy=2.0)
    area('riempimento_camera', (-1.2, -3.5, 1.4), 60, 2.5, (0.9, 0.92, 1.0))
    area('luce_torre', (0.0, 1.8, 3.0), 160, 1.0, (1.0, 0.95, 0.9), target=Vector((0, 0.9, 1.0)))
    return floor, wall, lights


def camera(col, loc, target, lens=38, name='KORE_camera'):
    cam = bpy.data.cameras.new(name)
    cam.lens = lens
    cam.sensor_width = 36
    cam.dof.use_dof = True
    cam.dof.aperture_fstop = 4.0
    o = bpy.data.objects.new(name, cam)
    util.link(o, col)
    o.location = loc
    d = Vector(target) - Vector(loc)
    o.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()
    cam.dof.focus_distance = d.length
    return o


def render_settings(scene, fps=60, res=(1920, 1080), frames=360, engine='CYCLES', samples=48):
    scene.render.fps = fps
    scene.render.fps_base = 1.0
    scene.frame_start, scene.frame_end = 1, frames
    scene.render.resolution_x, scene.render.resolution_y = res
    scene.render.resolution_percentage = 100
    scene.render.engine = engine
    scene.view_settings.view_transform = 'AgX'
    scene.view_settings.look = 'AgX - Punchy'
    if engine == 'CYCLES':
        scene.cycles.device = 'CPU'
        scene.cycles.samples = samples
        scene.cycles.use_adaptive_sampling = True
        scene.cycles.adaptive_threshold = 0.02
        scene.cycles.use_denoising = True
        scene.cycles.denoiser = 'OPENIMAGEDENOISE'
        scene.cycles.max_bounces = 6
        scene.cycles.transparent_max_bounces = 4
        scene.cycles.seed = 7
        scene.cycles.use_animated_seed = False  # rumore stabile tra fotogrammi
    scene.render.use_motion_blur = False
    scene.render.image_settings.file_format = 'PNG'
