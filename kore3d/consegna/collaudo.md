# Collaudo prototipo KORE lat machine

Esito complessivo: **NON SUPERATO** (26/27)

| Verifica | Esito | Misura | Soglia |
|---|---|---|---|
| Frequenza 60 FPS | OK | 60 | 60 |
| 360 fotogrammi effettivi (6,00 s) | OK | 360 | 360 |
| Risoluzione Full HD | OK | 1920x1080 | 1920x1080 |
| Barra in alto a 0,00 s (f1) | OK | 0.0 | 0 |
| Fine discesa a 1,50 s (f91) | OK | 1.0 | 1 |
| Fermo 1,50-3,00 s (f91-f181) | OK | q=1 su 91 fotogrammi | q=1 |
| Risalita 3,00-6,00 s, ritorno a q=0 a 6,00 s | OK | 2e-06 | < 1e-4 a f360, 0 a f361=f1 |
| Lunghezza cavo costante (tratti A+C) | OK | 0.0001 mm | < 0,01 mm |
| Piastre selezionate seguono la barra 1:1 | OK | 0.0001 mm | < 0,01 mm |
| Piastre non selezionate immobili | OK | 0.000000 mm | 0 mm |
| Corsa della barra | OK | 0.714 m | 0,45-0,80 m |
| Mani agganciate alla barra (errore IK) | OK | 0.00 mm | < 3 mm |
| Velocita continua al punto di loop | OK | 0.0001 / -0.0006 m/s | < 0,02 m/s |
| Nessun salto di accelerazione (jerk massimo) | OK | 11.46 m/s^3 | < 60 m/s^3 |
| Nessun vertice salta (spostamento max per fotogramma) | OK | 15.39 mm | < 30 mm |
| Nessuna deformazione improvvisa (accelerazione vertici) | OK | 0.621 mm/fotogramma^2 | < 4 mm |
| Allungamento pelle visibile (massimo) | NON SUPERATO | 4.00x (99,9 percentile 2.01x) | < 2,5x |
| Allungamento sotto gli abiti (informativo) | OK | 3.89x | coperto da pantaloncini/scarpe |
| Glutei appoggiati al sedile in ogni fotogramma | OK | -9.4..-9.4 mm dal piano | compressione 6-18 mm |
| Cosce sotto i fermacosce in ogni fotogramma | OK | 5.5..5.5 mm | +-10 mm (contatto) |
| Barra davanti al torace senza compenetrazione (f91) | OK | 27.9 mm | > 0 mm |
| MP4: 60 FPS | OK | 60/1 | 60/1 |
| MP4: 360 fotogrammi | OK | 360 | 360 |
| MP4: 1920x1080 | OK | 1920x1080 | 1920x1080 |
| MP4: durata 6,00 s | OK | 6.000000 | 6.0 |
| GLB: armatura e animazioni presenti | OK | 1 armature, 14 azioni | 1 armatura, >=1 azione |
| GLB: rig completo | OK | 163 | >= 160 ossa |
