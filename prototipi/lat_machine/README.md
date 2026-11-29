# KORE · prototipo `lat_machine` (in attesa di approvazione)

Prototipo dimostrativo della **lat machine avanti** (ID `lat_machine`, variante `lat_machine.presa_larga_prona`).
È interno: non è collegato all'app, non è sotto `ios/` e quindi non viene pubblicato da GitHub Pages.
Le altre 45 animazioni **non** vanno prodotte prima dell'approvazione grafica, funzionale e anatomica.

## Cosa contiene
- Due avatar anatomici originali KORE, adulta donna (1,63 m) e adulto uomo (1,76 m), con proporzioni
  ricavate da frazioni antropometriche generali dell'altezza, senza idealizzazione.
- Scheletro stilizzato (colonna, coste, bacino, scapole, clavicole, ossa degli arti), 24 gruppi muscolari
  per lato come fasci origine → inserzione che si accorciano e si ispessiscono, pelle traslucida, 16 articolazioni.
- Lat machine originale generica: basamento, colonne, guide, pacco da 14 piastre con perno, carrucole,
  cavo, barra con estremità inclinate, sedile e cuscino regolati per ciascun avatar.
- Un'unica timeline (`lat_machine`, 4,4 s, 30 fps) per avatar e macchina: la barra scende, il cavo si allunga,
  le carrucole ruotano e il pacco sale della stessa distanza (ipotesi di rapporto 1:1).
- Visualizzatore: vista muscoli / scheletro / combinata, trasparenza per livello e per singolo muscolo,
  evidenziazione qualitativa (principale, assistenza, stabilizzazione) letta dal database comune
  `kore-science/`, articolazioni, traiettoria indicativa, rotazione, zoom, viste frontale/laterale/posteriore/3/4,
  pausa, 0,25× e 0,5×, modalità leggera, movimento ridotto (parte in pausa), alternativa con immagini e testo
  se WebGL non c'è. Preferenza dell'avatar facoltativa e salvata solo sul dispositivo.

## Come provarlo
```
cd Gym-training            # radice del repository
python3 -m http.server 8000
# apri http://localhost:8000/prototipi/lat_machine/
```
Serve un server locale perché il visualizzatore legge i GLB e i JSON di `kore-science/`.

## Rigenerare i modelli
```
cd prototipi/lat_machine
npm install                # solo three.js 0.169.0 (MIT)
npm run build              # models/*.glb + vendor/
node tools/test-model.mjs  # contatti, lunghezze, sincronizzazione, angoli, loop
```

## Convenzioni (da riusare per tutto il catalogo)
- Unità metri, asse Y in alto, l'avatar guarda verso −Z, il suo lato destro è +X, origine sul pavimento sotto il sedile.
- Nomi dei nodi: `skin_*`, `bone_*`, `muscle_<id>_<dx|sx>_<n>`, `joint_<nome>_<dx|sx>`, `machine_*`, `path_*`.
- Gli ID dei muscoli coincidono con `kore-science/anatomy.json`; i ruoli **non** sono nel modello ma nel database.
- Metadati della scena negli `extras` del nodo radice: exercise_id, variant_id, avatar, asset_version, licenza.

## Licenze
- Modelli, macchina e animazione: originali KORE, generati da `src/model.js`; nessun asset di terzi.
- `vendor/`: three.js 0.169.0, licenza MIT (`vendor/LICENSE-three.txt`).
- Riferimenti visivi (demicstory, v_athlete_official, repchief, Muscle & Motion, Visible Body) **non** usati come fonte di geometria o animazioni.

## Limiti dichiarati
- Avatar **stilizzati**: volto essenziale e forme semplificate. Un volto e un corpo realistici richiedono un
  modellatore 3D o una base con licenza commerciale (decisione e spesa da approvare).
- Lo scheletro è un rig procedurale, non un'armatura con pesi su una mesh continua (pipeline Blender da definire).
- La meccanica della macchina è generica: geometria e rapporto del cavo non verificati su un modello reale del produttore.
- I ruoli muscolari sono qualitativi (anatomia funzionale); nessuna percentuale o forza è simulata.
- Contenuti in stato **bozza tecnica**: serve la verifica di un professionista qualificato.

## Versione 0.2 – corpo continuo (29-11-2026)
- `src/body.js`: il corpo è scolpito come campo di distanza (nucleo + ventri muscolari fusi con raccordi morbidi),
  estratto con marching cubes nella posa a metà movimento e collegato a 17 ossa (skinning glTF, pesi ammorbiditi lungo la superficie).
- Ogni vertice porta l'attributo `_muscle` (indice in `userData.groups` del nodo `skin_body`): il visualizzatore colora
  in grigio il corpo e accende in rosso-arancio i muscoli con ruolo principale, in arancio quelli di assistenza.
- La testa ha un osso proprio e compensa in parte l'inclinazione del busto.
- Pesi di skinning a 8 bit e normali ricalcolate nel browser: circa 6,5 MB per avatar.
- Limiti: forme originali stilizzate, non derivate da scansioni; le pieghe di spalla e ascella sono approssimate.
