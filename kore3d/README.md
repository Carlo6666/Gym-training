# KORE 3D: animazioni anatomiche degli esercizi

Pipeline Blender per le animazioni degli esercizi KORE. Il primo prototipo è la **lat machine**.

> Stato: **prototipo da approvare**. Le rappresentazioni anatomiche e biomeccaniche vanno validate
> da un professionista qualificato prima di estendere il sistema agli altri 45 esercizi.
> Non pubblicare.

## Cosa contiene

| Percorso | Contenuto |
|---|---|
| `kore3d/mh_avatar.py` | Avatar KORE sulla base umana MakeHuman CC0: target morfologici, scheletro a 163 ossa, pesi di skinning, pelle procedurale, pantaloncini e scarpe nero/oro, evidenziazione oro dei muscoli |
| `kore3d/rig.py` | Funzioni di rig universali: posa seduta, inclinazione del busto, scapole, IK delle braccia, presa delle mani |
| `kore3d/lat_machine.py` | Lat machine originale con catena meccanica vincolata: barra, cavo, pulegge, asta selettrice, perno e pacco pesi |
| `kore3d/motion.py` | Profili temporali per fasi con transizioni C2 (smootherstep): niente scatti e loop continuo |
| `kore3d/scene.py` | Set nero cinematografico: pavimento lucido, luci da studio, camere, impostazioni di render |
| `esercizi/lat_machine.json` | Specifica dell'esercizio: tempi, cinematica, macchina, muscoli, fonti |
| `build_lat_machine.py` | Costruisce la scena animata e salva `.blend` e `stato_meccanico.json` |
| `export.py` | Esporta GLB (Draco, per app e web), FBX e il rig riutilizzabile |
| `render.py` | Render PNG a 60 FPS e montaggio MP4 H.264 |
| `test/collaudo.py` | Collaudo automatico: standard tecnico, tempi, vincoli, IK, fluidità, deformazioni, contatti, MP4, GLB |
| `assets/makehuman/` | Asset MakeHuman CC0 usati (mesh base, scheletro, pesi, sottoinsieme dei target) con licenza e SHA256 |

## Requisiti

- Python 3.13 con `pip install bpy==5.3.0 numpy` (Blender come modulo Python), oppure Blender 5.3
- `ffmpeg` per l'MP4
- Linux senza GPU: `EGL_PLATFORM=surfaceless`; il render usa Cycles su CPU

## Uso

```bash
cd kore3d
python build_lat_machine.py --out output
python export.py --blend output/KORE_lat_machine.blend --out output
python render.py --blend output/KORE_lat_machine.blend --all --samples 16 \
       --out output/fotogrammi --mp4 output/KORE_lat_machine_60fps.mp4
python test/collaudo.py --blend output/KORE_lat_machine.blend --out output \
       --mp4 output/KORE_lat_machine_60fps.mp4 --glb output/KORE_lat_machine.glb
```

Con Blender installato si può usare `blender -b -P build_lat_machine.py -- --out output`.

## Stile del manichino

Dal 30/11/2026 lo stile predefinito (`avatar.stile` in `esercizi/lat_machine.json`) è **`scultura`**, ripreso dal
riferimento fornito da Carlo:
- manichino grigio opaco senza volto, con corporatura da culturista (target MakeHuman CC0 spinti);
- rilievi muscolari scolpiti in modo procedurale sulla mesh: trapezi, sottospinato, grande rotondo, dorsali, erettori,
  deltoidi, bicipiti, tricipiti e avambracci (`mh_avatar.muscle_relief`);
- bagliore arancio-oro morbido solo sui dorsali, i muscoli primari;
- camera posteriore con la macchina a destra (`camera` nella specifica).

La pelle realistica resta disponibile con `--stile realistico`.

## Come funziona il movimento

- **Tempi:** 1,5 s discesa, 1,5 s fermo, 3 s risalita, cioè 360 fotogrammi a 60 FPS. Il fotogramma `f`
  corrisponde all'istante `(f-1)/60` s e il fotogramma 361 coincide con il fotogramma 1, quindi il loop
  non ha fotogrammi doppi. Le durate sono dimostrative, non una prescrizione di allenamento.
- **Una sola variabile** `q(t)` (0 = barra in alto, 1 = barra al petto) guida tutta la scena: barra, cavo,
  pulegge, piastre, busto e scapole. Le braccia seguono la barra con l'IK, quindi le mani non possono
  staccarsi dall'impugnatura.
- **Vincoli meccanici:** la lunghezza del cavo è costante. Ogni millimetro di discesa della barra solleva di
  un millimetro l'asta selettrice e le piastre sopra il perno (5 su 12); le altre 7 restano ferme.
  Le pulegge ruotano di `discesa / raggio`.
- **Adattamento all'avatar:** altezza del sedile, fermacosce, posizione e corsa della barra sono calcolati
  dalle misure dell'avatar seduto (glutei sul cuscino, cosce sotto i fermacosce, barra a 2 cm dal petto).

## Limiti noti del prototipo

- La pelle è procedurale (pori, tono, subsurface), non un materiale scansionato: il realismo è inferiore
  a quello dell'anteprima generata con ChatGPT, soprattutto nella definizione muscolare.
- Con le braccia sopra la testa la pelle dell'ascella si stira localmente fino a 4 volte su pochi lati
  (99,9° percentile 2,0x). Visivamente resta liscia, ma il collaudo lo segnala: va corretto con shape key
  correttive prima della produzione.
- L'evidenziazione oro usa un attributo di vertice e un materiale Blender: nel GLB la maschera arriva come
  colore di vertice `COLOR_0` (0..1), ma l'effetto oro va ricostruito nello shader dell'app.
- L'avatar femminile si genera (`sesso='femminile'`, con top sportivo) ma non è ancora stato animato né
  collaudato.
