"""Profili temporali dimostrativi (non prescrizioni di allenamento).

Ogni profilo restituisce q(t) in [0, 1]: 0 = posizione iniziale, 1 = fine della fase concentrica.
Le transizioni usano smootherstep (C2): velocita' e accelerazione nulle agli estremi di ogni fase,
quindi nessuno scatto ai cambi di fase e ciclo continuo senza interruzioni.
"""
from .util import smootherstep


def profilo_fasi(fasi):
    """fasi: lista di (nome, durata_s, q_inizio, q_fine)."""
    totale = sum(f[1] for f in fasi)

    def q(t):
        t = t % totale
        acc = 0.0
        for nome, dur, a, b in fasi:
            if t < acc + dur or nome == fasi[-1][0]:
                x = (t - acc) / dur
                return a + (b - a) * smootherstep(x), nome
            acc += dur
        return fasi[-1][3], fasi[-1][0]
    return q, totale


def da_spec(spec):
    fasi = [(f['nome'], float(f['durata_s']), float(f['da']), float(f['a'])) for f in spec['tempi']['fasi']]
    return profilo_fasi(fasi)
