"""Lat machine originale KORE con catena meccanica vincolata.

Percorso del cavo (tutto nel piano X = 0):
  barra -> tratto verticale A -> puleggia anteriore -> tratto orizzontale B -> puleggia posteriore
  -> tratto verticale C -> asta selettrice -> piastre selezionate.
Vincolo: lunghezza cavo costante, quindi ogni metro di discesa della barra solleva di un metro
l'asta selettrice e le piastre sopra il perno (rapporto 1:1). Le piastre sotto il perno restano ferme.
Le dimensioni si adattano all'avatar seduto (altezza sedile, fermacosce, presa).
"""
import math
from mathutils import Vector
from . import util


class LatMachine:
    def __init__(self, col, seat_top, seat_y, pad_bottom, pad_y, bar_y, bar_top, bar_bottom,
                 grip_half=0.48, plates=12, selected=5, plate_t=0.045):
        self.col = col
        self.seat_top, self.seat_y = seat_top, seat_y
        self.pad_bottom, self.pad_y = pad_bottom, pad_y
        self.bar_y, self.bar_top, self.bar_bottom = bar_y, bar_top, bar_bottom
        self.grip_half = grip_half
        self.n_plates, self.n_sel, self.plate_t = plates, selected, plate_t
        self.r_pulley = 0.065
        self.z_pulley = 2.36
        self.stack_y = 0.92
        self.parts = {}
        self.mat = dict(
            telaio=util.principled('KORE_telaio_nero', (0.018, 0.018, 0.02), roughness=0.32, metallic=0.85, coat=0.6),
            cromo=util.principled('KORE_cromo', (0.9, 0.9, 0.92), roughness=0.08, metallic=1.0),
            imbottitura=util.principled('KORE_imbottitura', (0.012, 0.012, 0.013), roughness=0.45, coat=0.25),
            piastra=util.principled('KORE_piastre', (0.03, 0.03, 0.033), roughness=0.4, metallic=0.6),
            oro=util.principled('KORE_oro', (0.83, 0.6, 0.25), roughness=0.22, metallic=1.0),
            cavo=util.principled('KORE_cavo', (0.55, 0.56, 0.58), roughness=0.3, metallic=0.9),
            gomma=util.principled('KORE_gomma_impugnature', (0.02, 0.02, 0.022), roughness=0.75),
        )
        self.build()

    # -------------------------------------------------------------- costruzione
    def box(self, n, size, loc, mat='telaio', bevel=0.008):
        o = util.box(n, size, self.mat[mat], self.col, bevel)
        o.location = loc
        return o

    def rod(self, n, a, b, r, mat='telaio'):
        return util.rod_between(n, a, b, r, self.mat[mat], self.col)

    def build(self):
        M = self.mat
        ys, zp, r = self.stack_y, self.z_pulley, self.r_pulley
        # base e montanti
        self.box('base_longitudinale', (0.09, ys + 0.75, 0.06), (0, (ys - 0.55) / 2, 0.03))
        self.box('base_trasversale_torre', (0.75, 0.10, 0.06), (0, ys, 0.03))
        self.box('base_trasversale_sedile', (0.60, 0.09, 0.06), (0, self.seat_y - 0.05, 0.03))
        for x in (-0.24, 0.24):
            self.box(f'montante_{x:+.2f}', (0.075, 0.11, zp + 0.15), (x, ys, (zp + 0.15) / 2))
            self.box(f'piede_{x:+.2f}', (0.12, 0.30, 0.02), (x, ys, 0.01), 'gomma', 0.004)
        self.box('traversa_alta_torre', (0.555, 0.11, 0.08), (0, ys, zp + 0.18))
        # braccio superiore che porta la puleggia anteriore sopra la barra
        self.box('braccio_superiore', (0.085, ys - self.bar_y + 0.22, 0.095), (0, (ys + self.bar_y) / 2, zp + 0.18))
        for y in (self.bar_y + r, ys - r):
            for x in (-0.03, 0.03):
                self.box(f'staffa_{y:.2f}_{x:+.2f}', (0.008, 0.06, 0.16), (x, y, zp + 0.07), bevel=0.002)
        # pulegge (asse X)
        self.pulleys = []
        for name, y in (('puleggia_anteriore', self.bar_y + r), ('puleggia_posteriore', ys - r)):
            p = util.cylinder(name, r, 0.032, M['telaio'], self.col, 48, bevel=0.004)
            p.rotation_mode = 'ZYX'  # prima rotazione attorno all'asse locale (perno), poi orientamento
            p.rotation_euler = (0, math.pi / 2, 0)
            p.location = (0, y, zp)
            gr = util.torus(name + '_gola', r - 0.004, 0.006, M['cromo'], self.col)
            gr.rotation_euler = (0, math.pi / 2, 0)
            gr.location = p.location
            hub = util.cylinder(name + '_mozzo', 0.018, 0.05, M['oro'], self.col, 24, bevel=0.002)
            hub.rotation_euler = (0, math.pi / 2, 0)
            hub.location = p.location
            # razze visibili per leggere la rotazione
            for k in range(4):
                sp = self.box(f'{name}_razza{k}', (r * 1.7, 0.01, 0.036), (0, 0, 0), 'cromo', 0.002)
                sp.parent = p
                sp.rotation_euler = (0, 0, math.pi / 4 * k)
            self.pulleys.append(p)
        # pacco pesi
        z0 = 0.11
        self.box('base_pacco', (0.34, 0.20, 0.03), (0, ys, z0 - 0.02))
        for x in (-0.12, 0.12):
            self.rod(f'guida_{x:+.2f}', (x, ys, z0 - 0.02), (x, ys, zp - 0.1), 0.011, 'cromo')
        self.plates = []
        step = self.plate_t + 0.003
        for i in range(self.n_plates):
            pl = self.box(f'piastra_{i + 1:02d}', (0.30, 0.17, self.plate_t), (0, ys, z0 + self.plate_t / 2 + i * step), 'piastra', 0.004)
            self.plates.append(pl)
        # piastre selezionate: le ultime `n_sel` dall'alto; il perno va nella piu' bassa di esse
        self.sel_index0 = self.n_plates - self.n_sel
        self.plate_rest_z = [p.location.z for p in self.plates]
        self.top_plate_z = self.plate_rest_z[-1] + self.plate_t / 2
        self.stem = self.rod('asta_selettrice', (0, ys, self.plate_rest_z[self.sel_index0] - 0.02), (0, ys, self.top_plate_z + 0.06), 0.012, 'cromo')
        self.pin = util.cylinder('perno_selettore', 0.008, 0.14, self.mat['cromo'], self.col, 16)
        self.pin.rotation_euler = (math.pi / 2, 0, 0)
        self.pin.location = (0, ys - 0.07, self.plate_rest_z[self.sel_index0])
        knob = util.cylinder('pomello_perno', 0.016, 0.025, self.mat['oro'], self.col, 24, bevel=0.003)
        knob.rotation_euler = (math.pi / 2, 0, 0)
        knob.location = (0, ys - 0.15, self.plate_rest_z[self.sel_index0])
        self.pin_parts = [self.pin, knob]
        self.stem_rest_z = self.stem.location.z
        # sedile
        self.box('montante_sedile', (0.07, 0.07, self.seat_top - 0.1), (0, self.seat_y - 0.05, (self.seat_top - 0.1) / 2 + 0.03))
        self.box('sedile', (0.40, 0.36, 0.075), (0, self.seat_y, self.seat_top - 0.0375), 'imbottitura', 0.025)
        self.box('telaio_sedile', (0.30, 0.28, 0.025), (0, self.seat_y, self.seat_top - 0.09))
        # fermacosce: due rulli sopra le cosce, supportati da un montante anteriore
        rr = 0.055
        zc = self.pad_bottom + rr
        self.pad_center_z = zc
        for x in (-1, 1):
            roll = util.cylinder(f'fermacosce_{x:+d}', rr, 0.2, self.mat['imbottitura'], self.col, 40, bevel=0.012)
            roll.rotation_euler = (0, math.pi / 2, 0)
            roll.location = (x * 0.135, self.pad_y, zc)
            cap = util.cylinder(f'fermacosce_tappo_{x:+d}', 0.03, 0.006, self.mat['oro'], self.col, 24, bevel=0.002)
            cap.rotation_euler = (0, math.pi / 2, 0)
            cap.location = (x * 0.238, self.pad_y, zc)
        self.rod('asse_fermacosce', (-0.04, self.pad_y, zc), (0.04, self.pad_y, zc), 0.02, 'telaio')
        self.box('montante_fermacosce', (0.06, 0.06, zc - 0.03), (0, self.pad_y + 0.05, (zc - 0.03) / 2 + 0.03))
        self.box('raccordo_fermacosce', (0.06, 0.07, 0.06), (0, self.pad_y + 0.03, zc))
        # barra lat (centro dritto + estremita' piegate) con impugnature
        self.bar = util.rod_between('barra_lat_centro', (-0.40, 0, 0), (0.40, 0, 0), 0.0135, self.mat['cromo'], self.col)
        self.bar.name = 'KORE_barra_lat'
        bar_parts = []
        for x in (-1, 1):
            a = Vector((0.40 * x, 0, 0))
            b = Vector((0.64 * x, 0, -0.075))
            bar_parts.append(util.rod_between(f'barra_estremita_{x:+d}', a, b, 0.0135, self.mat['cromo'], self.col))
            g = util.rod_between(f'impugnatura_{x:+d}', a.lerp(b, 0.22), a.lerp(b, 0.95), 0.019, self.mat['gomma'], self.col)
            bar_parts.append(g)
            ring = util.rod_between(f'anello_oro_{x:+d}', a.lerp(b, 0.2), a.lerp(b, 0.22), 0.021, self.mat['oro'], self.col)
            bar_parts.append(ring)
        hook = util.torus('moschettone', 0.018, 0.0045, self.mat['cromo'], self.col)
        hook.rotation_euler = (math.pi / 2, 0, math.pi / 2)
        hook.location = (0, 0, 0.035)
        bar_parts.append(hook)
        clamp = util.cylinder('manicotto_centrale', 0.02, 0.05, self.mat['telaio'], self.col, 24, bevel=0.003)
        clamp.rotation_euler = (0, math.pi / 2, 0)
        bar_parts.append(clamp)
        self.bar_root = util.link(__import__('bpy').data.objects.new('KORE_barra', None), self.col)
        for p in [self.bar] + bar_parts:
            p.parent = self.bar_root
        # il grip della mano: punto sulle impugnature
        self.grip_local = []
        for x in (-1, 1):
            a = Vector((0.40 * x, 0, 0))
            b = Vector((0.64 * x, 0, -0.075))
            t = (self.grip_half - 0.40) / 0.24
            self.grip_local.append(a.lerp(b, t))
        # cavi (cilindri unitari lungo Z, scalati ogni fotogramma)
        self.cable_A = util.rod_between('cavo_A_barra_puleggia', (0, self.bar_y, 1.0), (0, self.bar_y, 2.0), 0.0035, self.mat['cavo'], self.col)
        self.cable_B = util.rod_between('cavo_B_orizzontale', (0, self.bar_y + r, zp + r), (0, ys - r, zp + r), 0.0035, self.mat['cavo'], self.col)
        self.cable_C = util.rod_between('cavo_C_pacco', (0, ys, 1.0), (0, ys, 2.0), 0.0035, self.mat['cavo'], self.col)
        self.cable_total = None

    # -------------------------------------------------------------- stato
    def state(self, q):
        """Stato meccanico per q in [0,1] (0 barra in alto). Restituisce dizionario misurabile."""
        r, zp, ys = self.r_pulley, self.z_pulley, self.stack_y
        z_bar = self.bar_top + (self.bar_bottom - self.bar_top) * q
        delta = self.bar_top - z_bar                 # discesa barra = salita piastre (1:1)
        hook_z = z_bar + 0.052
        LA = zp - hook_z                              # tratto A: dal moschettone alla tangente puleggia
        stem_top = self.top_plate_z + 0.06 + delta
        LC = zp - stem_top
        LB = (ys - r) - (self.bar_y + r)
        arc = math.pi / 2 * r * 2                     # due quarti di circonferenza
        return dict(q=q, z_bar=z_bar, delta=delta, LA=LA, LB=LB, LC=LC,
                    L_tot=LA + LB + LC + arc, angle=delta / r, hook_z=hook_z, stem_top=stem_top)

    def apply(self, q, frame=None):
        S = self.state(q)
        ys, zp = self.stack_y, self.z_pulley
        self.bar_root.location = (0, self.bar_y, S['z_bar'])
        self.cable_A.location = (0, self.bar_y, S['hook_z'])
        self.cable_A.scale = (1, 1, S['LA'])
        self.cable_C.location = (0, ys, S['stem_top'])
        self.cable_C.scale = (1, 1, S['LC'])
        for p in self.pulleys:
            p.rotation_euler = (0, math.pi / 2, S['angle'])
        for i, p in enumerate(self.plates):
            p.location.z = self.plate_rest_z[i] + (S['delta'] if i >= self.sel_index0 else 0.0)
        self.stem.location.z = self.stem_rest_z + S['delta']
        for p in self.pin_parts:
            p.location.z = self.plate_rest_z[self.sel_index0] + S['delta']
        if frame is not None:
            objs = [self.bar_root, self.cable_A, self.cable_C, self.stem] + self.pulleys + self.plates[self.sel_index0:] + self.pin_parts
            for o in objs:
                o.keyframe_insert('location', frame=frame)
            for o in (self.cable_A, self.cable_C):
                o.keyframe_insert('scale', frame=frame)
            for p in self.pulleys:
                p.keyframe_insert('rotation_euler', frame=frame)
        return S

    def animated_objects(self):
        return [self.bar_root, self.cable_A, self.cable_C, self.stem] + self.pulleys + self.plates + self.pin_parts
