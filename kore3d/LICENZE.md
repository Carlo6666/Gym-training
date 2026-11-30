# Licenze degli elementi usati

| Elemento | Origine | Licenza | Verifica |
|---|---|---|---|
| Mesh base umana `assets/makehuman/base.obj` | Repository MakeHuman (`makehumancommunity/makehuman`, `makehuman/data/3dobjs/base.obj`) | CC0 1.0 | Intestazione del file: "explicitly released as CC0 in september 2020"; testo in `assets/makehuman/LICENSE.ASSETS.md` |
| Scheletro `default.mhskel` (163 ossa) | Repository MakeHuman, `makehuman/data/rigs/` | CC0 1.0 | Campo `"license": "CC0"` nel file |
| Pesi di skinning `default_weights.mhw` | Repository MakeHuman, `makehuman/data/rigs/` | CC0 1.0 | Campo `"license": "CC0"` nel file |
| Target morfologici `targets_kore.npz` (144 target) | Pacchetto PyPI `makehuman==1.3.2`, `makehuman/data/targets.npz` (sottoinsieme estratto) | CC0 1.0 | Asset MakeHuman rilasciati in CC0 (LICENSE.ASSETS.md del repository) |
| Codice MakeHuman | Non incluso e non usato | AGPL 3.0 | Usiamo solo gli asset (dati), nessuna riga di codice MakeHuman |
| Lat machine, materiali, luci, animazione, shader pelle e oro, scarpe, abbigliamento | Creati per KORE in questo repository | Proprietà KORE | Nessun asset esterno |
| Blender / `bpy` | blender.org, PyPI `bpy==5.3.0` | GPL 2.0+ (strumento) | I file prodotti con Blender appartengono a chi li crea; la GPL non si estende agli output |
| Video RepChief (benchmark) | Fornito dall'utente | Terzi | Usato solo come riferimento qualitativo: nessun fotogramma, modello o texture copiato |
| Anteprima KORE generata con ChatGPT | Fornita dall'utente | KORE | Usata come riferimento visivo (inquadratura, luce, colori) |

Le impronte SHA256 dei file MakeHuman sono in `assets/makehuman/SHA256SUMS`.

CC0 non richiede attribuzione; la citiamo comunque per la tracciabilità.
