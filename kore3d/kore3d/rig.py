"""Funzioni di rig universali per lo scheletro KORE (scheletro default MakeHuman, 163 ossa).

- rotazioni espresse su assi anatomici dello spazio armatura (indipendenti dal rollio delle ossa);
- catene IK braccia/gambe a 2 segmenti efficaci (le ossa di torsione 02 sono bloccate nell'IK);
- posa seduta, inclinazione del busto, elevazione/depressione delle scapole.
"""
import math
import bpy
from mathutils import Quaternion, Vector

SIDES = ('L', 'R')
X_SIGN = {'R': 1, 'L': -1}  # lato destro del soggetto = +X


def rot_axis(pb, axis, deg):
    """Imposta la rotazione dell'osso come rotazione attorno a un asse dello spazio armatura (a riposo)."""
    rest = pb.bone.matrix_local.to_quaternion()
    q = Quaternion(Vector(axis).normalized(), math.radians(deg))
    pb.rotation_mode = 'QUATERNION'
    pb.rotation_quaternion = rest.inverted() @ q @ rest


def compose(pb, rotations):
    """Composizione di piu' rotazioni (asse, gradi) in spazio armatura, applicate in ordine."""
    rest = pb.bone.matrix_local.to_quaternion()
    q = Quaternion()
    for axis, deg in rotations:
        q = Quaternion(Vector(axis).normalized(), math.radians(deg)) @ q
    pb.rotation_mode = 'QUATERNION'
    pb.rotation_quaternion = rest.inverted() @ q @ rest


def seated(rig, hip_flex=88.0, knee_flex=90.0, hip_abd=7.0):
    """Posa seduta: cosce in avanti, tibie verticali, piedi appoggiati."""
    P = rig.pose.bones
    for sd in SIDES:
        x = X_SIGN[sd]
        compose(P[f'upperleg01.{sd}'], [((1, 0, 0), hip_flex), ((0, 0, 1), hip_abd * x)])
        rot_axis(P[f'lowerleg01.{sd}'], (1, 0, 0), -knee_flex)


def trunk(rig, lean_back_deg, neck_comp=0.6):
    """Inclinazione all'indietro del busto distribuita sulle vertebre; il collo compensa lo sguardo."""
    P = rig.pose.bones
    parts = {'spine04': 0.2, 'spine03': 0.3, 'spine02': 0.3, 'spine01': 0.2}
    for n, f in parts.items():
        rot_axis(P[n], (1, 0, 0), lean_back_deg * f)
    rot_axis(P['neck01'], (1, 0, 0), -lean_back_deg * neck_comp * 0.5)
    rot_axis(P['neck02'], (1, 0, 0), -lean_back_deg * neck_comp * 0.5)


def scapulae(rig, elevation_deg):
    """Elevazione (+) o depressione (-) delle clavicole/scapole."""
    P = rig.pose.bones
    for sd in SIDES:
        rot_axis(P[f'clavicle.{sd}'], (0, 1, 0), -elevation_deg * X_SIGN[sd])
        rot_axis(P[f'shoulder01.{sd}'], (0, 1, 0), -elevation_deg * 0.4 * X_SIGN[sd])


def arm_ik(rig, targets, poles, pole_angle_deg=0.0):
    """IK braccio: catena upperarm01 -> lowerarm02, ossa di torsione bloccate."""
    P = rig.pose.bones
    for sd in SIDES:
        for n in ('upperarm02', 'lowerarm02'):
            pb = P[f'{n}.{sd}']
            pb.lock_ik_x = pb.lock_ik_z = True
        c = P[f'lowerarm02.{sd}'].constraints.new('IK')
        c.target = targets[sd]
        c.pole_target = poles[sd]
        c.pole_angle = math.radians(pole_angle_deg)
        c.chain_count = 4
        c.use_stretch = False
        c.iterations = 500
        w = P[f'wrist.{sd}'].constraints.new('COPY_ROTATION')
        w.target = targets[sd]
        w.influence = 0.0
    return True


def hands_grip(rig, curl_deg=62.0):
    """Dita flesse attorno all'impugnatura (presa prona)."""
    P = rig.pose.bones
    for sd in SIDES:
        for f in range(1, 6):
            for k in range(1, 4):
                n = f'finger{f}-{k}.{sd}'
                if n not in P:
                    continue
                ang = curl_deg * (0.55 if f == 1 else 1.0) * (1.0 if k > 1 else 0.8)
                pb = P[n]
                pb.rotation_mode = 'XYZ'
                pb.rotation_euler = (math.radians(ang), 0, 0)


def hands_on(rig, grips):
    """La mano punta sempre verso il centro dell'impugnatura (polso orientato sulla barra)."""
    P = rig.pose.bones
    for sd in SIDES:
        c = P[f'wrist.{sd}'].constraints.new('DAMPED_TRACK')
        c.target = grips[sd]
        c.track_axis = 'TRACK_Y'
