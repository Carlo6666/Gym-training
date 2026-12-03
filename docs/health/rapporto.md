# KORE Health & Activity: rapporto di consegna (1 dicembre 2026)

Branch: `feature/kore-health-wearable-integration` (da `main` d732b08). Nessun merge su `main`, nessuna pubblicazione, nessun servizio a pagamento.
Il lavoro su manichini, avatar, 3D e animazioni è sospeso e intatto sui suoi branch (`claude/project-thread-ar6oas`, `kore3d/lat-machine-prototipo`).

## 1. Funzionalità implementate (Android, Kotlin + Jetpack Compose)

- **Sezione "KORE Health & Activity"** (Home → scheda dedicata, Strumenti → prima voce): riepilogo di oggi (passi, distanza,
  durata attività, piani oppure dispendio stimato solo in modalità adulta facoltativa), valori in tempo reale da Bluetooth,
  cuore (FC media, a riposo, HRV), ossigenazione e respirazione, sonno con fasi, attività di oggi, grafici giorno/settimana/mese/anno,
  dispositivi e fonti, ora dell'ultimo aggiornamento, fonte e provenienza di ogni valore. Nessun obiettivo, anello o confronto.
- **Health Connect** in sola lettura: verifica di disponibilità, installazione/aggiornamento, permessi granulari, revoca,
  aggregazione nativa (deduplica telefono + orologio), cronologia oltre 30 giorni facoltativa.
- **Senza smartwatch**: registrazione di attività con contapassi del telefono e GPS facoltativo (distanza, velocità, ritmo,
  dislivello), sensori attivi solo durante la registrazione.
- **Bluetooth Low Energy**: ricerca filtrata, associazione esplicita, connessione, riconnessione automatica con attesa crescente,
  stato del collegamento, batteria, frequenza cardiaca, SpO2 (profilo standard), gestione disconnessioni, scollegamento,
  rimozione, fonte preferita per la frequenza cardiaca. Collegati solo con KORE visibile o con un allenamento in corso.
- **Allenamenti**: durante la seduta, striscia con FC e stato del sensore (durata e timer esistenti invariati);
  a fine seduta, riepilogo FC (media, minima, massima, copertura, fonte) nel dettaglio seduta, con recupero da Health Connect
  se l'orologio sincronizza in ritardo. Solo descrittivo.
- **Privacy**: file separato escluso dal backup automatico e dal backup JSON, cancellazione completa con revoca dei permessi
  Health Connect, informativa mostrata da Health Connect, controllo in CI che blocca la build se compare il permesso INTERNET.
- **Minori**: fascia d'età facoltativa con default protettivo; niente calorie né obiettivi senza scelta esplicita da adulto.
- **iOS**: scheletro del contenitore nativo Swift (WKWebView con l'interfaccia esistente, HealthKit in sola lettura,
  CoreBluetooth, ponte JavaScript che fuori dall'app nativa risponde "non disponibile"). Vedi `ios-native/README.md`.

## 2. Funzionalità effettivamente testate

| Verifica | Esito |
|---|---|
| 15 test unitari del nucleo con dati sintetici (unità, valori non validi, deduplica, parser GATT, ora legale, FC, GPS, minori) | Superati in locale (JVM) e in GitHub Actions |
| Compilazione dell'APK di debug in GitHub Actions dal branch | Riuscita (dopo 2 correzioni: versione AGP/compileSdk richiesta da Health Connect, tipo di ritorno di un callback Bluetooth) |
| Assenza del permesso INTERNET nel manifest finale | Controllo automatico in CI |
| Installazione e uso su Android 16 reale, permessi negati/revocati, assenza dispositivi, perdita di connessione, sincronizzazione differita, offline, batteria | **Non eseguiti**: nessun telefono disponibile in questo ambiente |
| Fasce cardio, pulsossimetri, orologi dei singoli produttori | **Non provati** |
| Codice Swift iOS | **Non compilato** (serve un Mac) |
| Regressioni sulle funzioni esistenti | Verificate solo per lettura del codice e compilazione: le modifiche a file esistenti sono aggiunte isolate (vedi `README.md`). Non esistono test automatici dell'app preesistente |

## 3. Matrice di compatibilità

Vedi `compatibilita.md`. In sintesi: Health Connect e profili Bluetooth standard sono le vie dirette; Samsung, Garmin, Mi Fitness,
Zepp/Amazfit, Withings, Oura, WHOOP e Strava risultano collegabili a Health Connect secondo la guida Google; Fitbit/Pixel Watch probabile;
Huawei, Polar e Suunto non risultano dalla guida Google (Polar e Suunto parzialmente via Bluetooth standard). **Nulla è verificato su dispositivo.**

## 4. Limitazioni tecniche

- Health Connect non è in tempo reale: i dati degli orologi arrivano quando l'app del produttore sincronizza.
- Punteggi di recupero proprietari (readiness, Body Battery…) non sono disponibili tramite Health Connect.
- Temperatura cutanea: non inclusa in questa versione (in Health Connect 1.1 è un dato con disponibilità variabile per dispositivo).
- Senza Health Connect, i passi del telefono si contano solo durante un'attività registrata in KORE (il contapassi non viene tenuto attivo in background, per batteria e privacy).
- GPS: registra solo con KORE aperta (nessun servizio in primo piano in questa versione).
- Lettura oltre 30 giorni: richiede l'autorizzazione "cronologia" di Health Connect, non sempre disponibile.
- Pulsossimetri: solo con profilo Bluetooth standard; molti modelli economici usano protocolli proprietari.
- iPhone: la PWA non può leggere HealthKit né usare Bluetooth; serve l'app nativa.
- La protezione per età riguarda solo la nuova sezione; le funzioni esistenti (calorie e macro, massimali) non sono state toccate.

## 5. Dipendenze e costi

- `androidx.health.connect:connect-client:1.1.0` (gratuita, stabile), `androidx.lifecycle:lifecycle-runtime-compose:2.8.7`, JUnit 4 (solo test).
- Android Gradle Plugin 8.7.3 → 8.9.1 e compileSdk 35 → 36: richiesti da Health Connect 1.1.0. targetSdk resta 35, minSdk 26.
- GitHub Actions: gratuito per repository pubblico.
- iOS nativo: Mac con Xcode; Apple Developer Program 99 USD/anno per TestFlight e App Store (**non attivato**).

## 6. Attività ancora da completare

1. Collaudo su telefono reale con Android 16 (Carlo): APK dalla pagina Actions del branch.
2. Prova con almeno una fascia cardio Bluetooth e con lo smartwatch che Carlo usa davvero.
3. Decisioni di Carlo: app iOS nativa e account Apple; estensione della protezione per età all'intera app; esclusione del backup automatico anche per i dati di allenamento.
4. Eventuale servizio in primo piano per GPS a schermo spento; temperatura cutanea; schermata Health nella PWA collegata al ponte nativo.
5. Revisione privacy formale (informativa pubblica) prima di una distribuzione su Play Store.
