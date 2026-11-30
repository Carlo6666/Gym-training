# Estensione ai 46 esercizi KORE

Da usare **solo dopo** l'approvazione del prototipo lat machine e la validazione professionale.

## 1. Due avatar, un solo rig

- `mh_avatar.build_avatar(sesso='maschile' | 'femminile')` produce i due avatar dalla stessa base CC0.
  Lo scheletro è identico (163 ossa, stessi nomi), quindi ogni animazione vale per entrambi; le
  macchine si adattano alle misure dell'avatar seduto o in piedi.
- Per l'app basta un rig: le animazioni esportate nel GLB usano gli stessi nomi di osso.

## 2. Un file di specifica per esercizio

Ogni esercizio ha un JSON in `esercizi/` con la stessa struttura di `lat_machine.json`:

- `tempi.fasi`: fasi con durata e valore di `q` iniziale e finale (eccentrica, fermo, concentrica);
- `cinematica`: parametri dell'esercizio (presa, corsa, inclinazioni), espressi rispetto all'avatar;
- `macchina`: piastre, rapporto del cavo (1:1, 2:1 con pulegge mobili), tipo di attrezzo;
- `muscoli_evidenziati`: primari e sinergici per l'evidenziazione oro;
- `fonti`: riferimenti scientifici;
- `stato_validazione`: chi ha validato e quando.

## 3. Moduli per famiglia di attrezzi

| Famiglia | Esempi | Modulo da creare |
|---|---|---|
| Cavi e pacco pesi | lat machine, pulley basso, croci ai cavi, push down | `lat_machine.py` generalizzato: percorso del cavo come lista di pulegge, rapporto 1:1 o 2:1 |
| Leve guidate | chest press, leg extension, leg curl, shoulder press | leva con perno, braccio e pacco pesi; vincolo angolare segmento-leva |
| Bilanciere e manubri | squat, panca, curl, rematore | attrezzo attaccato alle mani (IK) e appoggi dei piedi |
| Corpo libero | piegamenti, plank, trazioni | solo contatti con il suolo o la sbarra |

Ogni esercizio esegue gli stessi passi: build, export, render e collaudo. Il collaudo comune verifica
tempi, loop, IK, deformazioni e contatti; ogni macchina aggiunge le sue verifiche di vincolo.

## 4. Sicurezza e fasce d'età

- I tempi delle animazioni sono dimostrativi e vanno dichiarati come tali nell'app.
- Ogni specifica deve indicare il range di movimento sicuro e le controindicazioni principali. Le varianti
  per fasce d'età (giovani, adulti, over 65) vanno definite e validate dal professionista e salvate come
  specifiche separate, ad esempio con corsa ridotta o tempi più lenti.
- Nessuna animazione va pubblicata senza il campo `stato_validazione` firmato.

## 5. Validazione professionale

Per ogni esercizio il professionista riceve il video, le immagini di inizio, metà e fine e il JSON, e
verifica:

1. traiettoria e range articolare;
2. allineamento delle articolazioni (polsi, gomiti, spalle, colonna);
3. muscoli evidenziati e loro ruolo (primari o sinergici);
4. tempi e messaggi di sicurezza.

L'esito va registrato nel JSON. Il collaudo automatico non sostituisce questa revisione.

## 6. Ottimizzazione per Android, iPhone e web

- GLB con compressione Draco (lat machine: circa 2,2 MB con macchina e animazione).
- Per mobile si può ridurre ulteriormente: decimare la mesh dell'avatar, eliminare le ossa del volto non
  animate e campionare l'animazione a 30 FPS lasciando il video a 60.
- Lo shader oro va riprodotto nell'app usando il colore di vertice `COLOR_0` del GLB (attributo `kore_muscolo` in Blender, 0..1) come maschera di emissione.
