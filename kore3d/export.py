"""Esporta la scena KORE in GLB (web/Android/iOS) e FBX, e salva il rig riutilizzabile.

Uso: python export.py --blend output/KORE_lat_machine.blend --out output/
"""
import argparse
import os
import sys

import bpy


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--blend', required=True)
    ap.add_argument('--out', required=True)
    args = ap.parse_args([a for a in sys.argv[1:] if a != '--'])
    bpy.ops.wm.open_mainfile(filepath=args.blend)
    sc = bpy.context.scene
    # solo avatar e macchina (niente luci, fondale, camere) per l'uso in app
    keep = set(bpy.data.collections['KORE_avatar'].all_objects) | set(bpy.data.collections['KORE_lat_machine'].all_objects)
    for o in bpy.data.objects:
        o.select_set(o in keep and o.type in {'MESH', 'ARMATURE', 'EMPTY'})
    glb = os.path.join(args.out, 'KORE_lat_machine.glb')
    bpy.ops.export_scene.gltf(filepath=glb, export_format='GLB', use_selection=True, export_apply=False,
                              export_animations=True, export_frame_range=True, export_force_sampling=True,
                              export_anim_single_armature=True, export_skins=True, export_morph=False,
                              export_yup=True, export_draco_mesh_compression_enable=True,
                              export_draco_mesh_compression_level=6, export_image_format='AUTO',
                              export_optimize_animation_size=True)
    print('GLB', glb, os.path.getsize(glb))
    fbx = os.path.join(args.out, 'KORE_lat_machine.fbx')
    bpy.ops.export_scene.fbx(filepath=fbx, use_selection=True, bake_anim=True, bake_anim_use_all_actions=False,
                             bake_anim_use_nla_strips=False, bake_anim_step=1.0, bake_anim_simplify_factor=0.0,
                             add_leaf_bones=False, armature_nodetype='NULL', path_mode='COPY', embed_textures=True,
                             axis_forward='-Z', axis_up='Y')
    print('FBX', fbx, os.path.getsize(fbx))
    # rig riutilizzabile: avatar a riposo senza animazione ne' vincoli
    rig = [o for o in bpy.data.objects if o.type == 'ARMATURE'][0]
    for pb in rig.pose.bones:
        for c in list(pb.constraints):
            pb.constraints.remove(c)
    if rig.animation_data:
        rig.animation_data_clear()
    for pb in rig.pose.bones:
        pb.rotation_mode = 'QUATERNION'
        pb.rotation_quaternion = (1, 0, 0, 0)
        pb.location = (0, 0, 0)
    for o in list(bpy.data.objects):
        if o not in set(bpy.data.collections['KORE_avatar'].all_objects):
            bpy.data.objects.remove(o)
    rig.location = (0, 0, 0)
    rpath = os.path.join(args.out, 'KORE_rig_avatar_maschile.blend')
    bpy.ops.wm.save_as_mainfile(filepath=rpath, compress=True, copy=True)
    print('RIG', rpath, os.path.getsize(rpath))


if __name__ == '__main__':
    main()
