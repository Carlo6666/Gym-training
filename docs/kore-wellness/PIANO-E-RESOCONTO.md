# KORE – Secret Luxury Wellness · Piano operativo e resoconto del primo checkpoint

Data: 29 novembre 2026 · Branch: `claude/project-thread-ar6oas` (il master v0.2 proponeva `feature/kore-science-anatomy`; il nome cambia, la regola no: nessun merge, nessuna pubblicazione).
Commit di partenza: `d732b084d6d70d468af825ad6a527ad4f7101c84` (stesso albero citato nella mappatura v0.2).

## 1. Accessi verificati

| Risorsa | Esito |
|---|---|
| Cartella Drive "Kore-welness" (account secretluxuryprive) | Inizialmente non accessibile; leggibile dopo la condivisione di Carlo con il suo Gmail personale (29-11-2026). |
| Master Prompt consolidato v0.2 | Letto |
| Bibliografia iniziale v0.1 (K01–K20) | Letto |
| Estensione bibliografica v0.3 (K27–K41) | Letto |
| Mappatura catalogo v0.2 (K21–K26) | Letto |
| Schede scientifiche pilota v0.1 (P01–P05) | Letto |
| Specifiche libreria anatomica 3D v0.1 | Letto |
| Protocollo di aggiornamento scientifico v0.1 | Letto |
| Specifiche smartwatch e privacy v0.1 | Letto |
| Addendum tecnico v0.1 | Letto |
| Repository GitHub Carlo6666/Gym-training | Letto integralmente |
| PubMed E-utilities e Crossref dall'ambiente di sviluppo | **Bloccati** dalla rete dell'ambiente cloud (HTTP 403): fonti non riverificate da qui, nessuna citazione inventata. |
| Profili Instagram e siti Muscle & Motion / Visible Body | Non consultati: servono solo come riferimento visivo e non sono stati usati per geometria o animazioni. |

Il "master precedente" citato dai documenti non è stato trovato né su Drive né nel repository: come chiede l'addendum, si usa la v0.2 come base e non si inventano specifiche mancanti.

## 2. Inventario del repository

- **Android**: Kotlin + Jetpack Compose, `it.kore.training`, minSdk 26, targetSdk 35, versione 1.1 (versionCode 2). Dati in JSON locale; nessun permesso INTERNET (solo VIBRATE e POST_NOTIFICATIONS).
- **iPhone**: PWA in `ios/` (vanilla JS, `localStorage` chiave `kore_data`, backup JSON compatibile con Android), service worker offline.
- **Sito pubblico**: `ios/wellness/` (pagina Wellness e guide in 5 lingue) pubblicato con GitHub Pages. Non modificato.
- **CI**: `build.yml` compila l'APK su push a `main` e pubblica la release solo da `main`; `pages.yml` pubblica `ios/` su push a `main`.
- **46 esercizi** con ID identici in `Exercises.kt` e `ios/data.js` (verificato automaticamente: id, nome, gruppo, categoria, attrezzatura e ordine).
- **Test**: non esistono test automatici dell'app (né Android né PWA). È una lacuna da colmare prima di modificare le funzioni esistenti.

## 3. Incompatibilità e rischi trovati

| # | Problema | Dove | Gravità | Proposta |
|---|---|---|---|---|
| 1 | Un ID sconosciuto mostra il **primo esercizio** (panca piana) invece di uno stato "non disponibile" | `Exercises.get()` in Kotlin, `Ex.get()` in `ios/logic.js` | Media | Stato esplicito "esercizio non disponibile"; richiede test di regressione su backup vecchi. |
| 2 | `pages.yml` poteva pubblicare il sito anche se avviato a mano da un altro branch | `.github/workflows/pages.yml` | Media | **Corretto** su questo branch: pubblica solo da `main`. |
| 3 | `android:allowBackup="true"`: il backup automatico di Android può copiare nel cloud di Google i dati locali (peso, massa grassa, allenamenti) | `AndroidManifest.xml` | Alta per la privacy | Escludere i dati KORE dal backup automatico; backup solo manuale. Da decidere (cambia il comportamento attuale). |
| 4 | Release firmata con la chiave **debug** pubblica nel repository | `app/build.gradle.kts` | Alta prima della vendita | Piano di migrazione a chiave privata (non ruotata ora, come richiesto). |
| 5 | Programma, guida e consigli derivano dai manuali V-Athlete | `Program.kt`, `data.js` | Alta (diritti) | Sostituzione con contenuti originali di Carlo prima della vendita (già concordato). |
| 6 | Nessuna gestione dell'età: età libera con default 30; obiettivi di massa/definizione, surplus calorico, massimali e tecniche d'intensità sempre visibili | Onboarding, `Calc.nutrition`, strumenti, programma | Alta | Modello di protezione per fasce d'età (sezione 5). |
| 7 | Il link "Guarda video su YouTube" apre una ricerca esterna | Libreria esercizi | Bassa | Accettabile (azione volontaria); sostituire con "Mostra movimento" quando le schede saranno approvate. |
| 8 | Nessun test automatico | Tutto | Media | Aggiungere test di logica (PWA con Node, Android con JUnit) prima di toccare le funzioni esistenti. |
| 9 | La build Android non si può compilare nell'ambiente cloud (dominio Google Maven bloccato) | Ambiente | Media | Compilare con GitHub Actions avviato a mano sul branch: la release resta riservata a `main`. |

## 4. Piano per fasi

| Fase | Contenuto | Stato |
|---|---|---|
| 0 | Accessi, inventario, branch, protezione CI | **Fatto** (questo checkpoint) |
| 1 | Database scientifico comune `kore-science/` (schema, 46 esercizi, 41 fonti candidate, vocabolario anatomico, validatore) | **Struttura fatta**; solo `lat_machine` ha una bozza tecnica. Mancano adattatori generati per Kotlin/JS e le altre 45 schede. |
| 2 | Ciclo mensile PubMed con gate editoriale | **Script e test fatti** (`tools/aggiornamento-scientifico/`); **non attivato**: serve decidere dove farlo girare. |
| 3 | Prototipo 3D `lat_machine` | **Fatto, da approvare** (`prototipi/lat_machine/`). |
| 4 | Smartwatch (Health Connect) | Progetto tecnico (sezione 6); nessun codice. Dopo l'approvazione del prototipo. |
| 5 | Sicurezza per età e audit dell'esistente | Audit fatto (sezione 5); modifiche da approvare. |
| 6 | Integrazione nell'app ("Mostra movimento"), test, consegna | Dopo le approvazioni. Lora resta invariata fino al collaudo. |

## 5. Audit privacy ed età delle funzioni esistenti

Cose già in regola: nessun account, nessuna telemetria, nessuna libreria di analisi o pubblicità, dati solo sul dispositivo, app Android senza permesso Internet, PWA senza richieste di rete con dati utente.

Da cambiare (proposta, non ancora applicata):
1. **Fascia d'età facoltativa** al primo avvio: "adulto", "minore di 18 anni", "preferisco non dirlo". Nessuna data di nascita. Default protettivo per "minore" e "non dichiarato". Si dichiara che non è una verifica dell'età.
2. In modalità protetta si nascondono e diventano irraggiungibili (anche da link interni e da backup importati): calorie e macro con surplus/deficit, consigli di massa/definizione, test e tabelle dei massimali, percentuali di carico, tecniche di intensità (rest-pause, stripping, back-off), record di carico e grafici di 1RM, programma annuale di ipertrofia. Restano: libreria esercizi con tecnica e sicurezza, timer di recupero, diario delle sedute senza carichi, contenuti su movimento, recupero e sonno, e l'invito alla supervisione qualificata.
3. **Backup**: escludere i dati KORE dal backup automatico Android; backup solo manuale, con eventuali dati salute in un file separato e facoltativo.
4. Il campo età attuale serve solo al calcolo calorico: in modalità protetta non viene richiesto.

Queste modifiche cambiano funzioni esistenti: vanno approvate e accompagnate da test di regressione.

## 6. Smartwatch: progetto tecnico (non implementato)

- **Android**: libreria Health Connect (`androidx.health.connect:connect-client`) con controllo di disponibilità a runtime; minSdk resta 26 (sui telefoni senza Health Connect il modulo si nasconde). Solo permessi di **lettura** scelti dall'utente (passi, attività, frequenza cardiaca, sonno), nessuna scrittura né lettura in background al primo rilascio. Aggregazione della piattaforma per passi e sonno (evita il doppio conteggio telefono + orologio), origine del dato mostrata, dati mancanti come "non disponibile" e mai zero, revoca con cancellazione della cache KORE. Nessun dato salute nel backup generico.
- **iPhone**: la PWA non può leggere HealthKit. Si mostra una scheda "non disponibile su questa versione". Un modulo nativo HealthKit richiede app iOS nativa, Mac, account Apple Developer (99 USD/anno) e revisione App Store: decisione separata di Carlo, non avviata.
- Nessun server, nessuna diagnosi, nessun punteggio clinico; per minori niente obiettivi calorici o sfide di intensità.

## 7. Ciclo scientifico mensile

`tools/aggiornamento-scientifico/pubmed_mensile.py` (solo Python standard): query del protocollo più query lat_machine, ESearch con `datetype=edat` e 7 giorni di sovrapposizione, EFetch XML a lotti, deduplica PMID/DOI, ricontrollo di ritrattazioni, correzioni ed espressioni di preoccupazione anche sulle 41 fonti registrate, collegamento proposto agli esercizi, scrittura atomica delle proposte in `kore-science/revisioni/` in stato `discovered`. Il cursore avanza solo dopo il salvataggio. Non modifica mai `exercises.json` né `references.json`. Le contraddizioni scientifiche non vengono giudicate dallo script: le proposte vanno confrontate dal revisore.

Dove farlo girare (da decidere): GitHub Actions mensile che apre una pull request con le proposte (gratuito nei limiti del piano GitHub, repository pubblico), oppure a mano. Una chiave NCBI è facoltativa e va solo nei segreti del repository.

## 8. Test eseguiti

| Test | Esito | Prova |
|---|---|---|
| Validatore database (`node kore-science/tools/validate.mjs`): 46 ID unici, Android = PWA, riferimenti esistenti, ruoli e tipi di evidenza ammessi, nessuna percentuale, nessuna approvazione senza revisore | Superato | output nel resoconto |
| Modello 3D (`node prototipi/lat_machine/tools/test-model.mjs`): contatto mano-barra 0 mm, lunghezze ossa costanti, barra/pacco sincronizzati, flessione gomito 14–141°, loop continuo, nomi unici, per entrambi gli avatar | Superato | idem |
| Khronos glTF Validator 2.0.0-dev.3.10 sui due GLB | 0 errori, 0 avvisi (solo informazioni "oggetto non usato") | idem |
| Dimensione asset | 2,3 MB per GLB non compresso (obiettivo 5 MB) | `models/` |
| Visualizzatore in Chromium headless desktop e emulazione iPhone 13 | Carica, anima, cambia viste e livelli; **nessuna richiesta di rete esterna** | screenshot |
| Ciclo PubMed con dati sintetici (6 test): deduplica, paginazione, ritrattazione, errore 429, XML non valido senza avanzamento del cursore, idempotenza, nessun dato utente nelle richieste | Superato | `python3 -m unittest` |
| Safari reale su iPhone, Android reale, compilazione APK | **Non eseguiti** | da fare sul dispositivo di Carlo |
| Revisione anatomica e meccanica professionale | **Non eseguita** | richiesta |

## 9. Decisioni aperte per Carlo

1. Approvazione grafica, funzionale e anatomica del prototipo (o correzioni).
2. Avatar più realistici (volto e corpo): modellatore 3D o base con licenza commerciale → spesa da approvare.
3. Revisore qualificato per anatomia, meccanica e fonti.
4. Dove far girare il ciclo PubMed mensile.
5. Modifiche di sicurezza per età e backup (sezione 5), e migrazione della firma Android.
6. Eventuale app iOS nativa per HealthKit.
