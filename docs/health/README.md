# KORE Health & Activity: documentazione tecnica

Stato: **implementazione Android su branch `feature/kore-health-wearable-integration`, da collaudare su telefono reale.**
Data: 1 dicembre 2026.

## Principi

- I dati restano sul telefono. L'app Android **non ha il permesso INTERNET**: nessun invio a server (Secret Luxury compreso), nessuna telemetria, pubblicità o profilazione.
- Tutto è facoltativo e revocabile. KORE funziona senza alcuna autorizzazione salute.
- Health Connect (Android) e HealthKit (iOS) sono gli intermediari preferiti: un'app del produttore che vi scrive i dati diventa leggibile da KORE senza integrazioni dedicate.
- Sola lettura: KORE non scrive mai in Health Connect o in Apple Salute.
- Nessuna interpretazione clinica, nessuna soglia, nessun punteggio di rischio. I dati fisiologici **non** modificano carichi o intensità del programma.
- Dati mancanti = "non disponibile", mai zero. Nessuna simulazione di frequenza cardiaca, SpO2 o altri valori non misurabili.
- Ogni valore mostra **fonte** (app/dispositivo) e **provenienza** (misurato, stimato dal dispositivo, calcolato da KORE).

## Struttura del codice (Android)

```
app/src/main/java/it/kore/training/health/
├── core/                          Kotlin puro, testato su JVM (app/src/test/.../HealthCoreTest.kt)
│   ├── HealthModels.kt            tipi di dato, unità canoniche, provenienza, fasce d'età, store
│   ├── HealthDataNormalizer.kt    unità (m, kcal, °C, %), plausibilità, formattazione italiana
│   ├── HealthDataDeduplicator.kt  una sola fonte per periodo; letture istantanee duplicate scartate
│   ├── HealthAggregations.kt      bucket giorno/settimana/mese/anno (fusi e ora legale), statistiche FC, GPS
│   └── GattParsers.kt             profili Bluetooth SIG standard: Heart Rate, Battery, Pulse Oximeter
├── HealthDataProvider.kt          contratto comune dei provider, etichette delle app di origine
├── HealthConnectProvider.kt       Health Connect: disponibilità, permessi, aggregati, letture recenti, sonno, attività
├── BluetoothDeviceProvider.kt     BLE: ricerca filtrata, connessione, coda GATT, notifiche, batteria, riconnessione
├── PhoneSensorProvider.kt         contapassi (o rilevatore passi) e GPS facoltativo durante un'attività
├── DeviceManager.kt               dispositivi associati: associa, collega, scollega, rimuovi, riconnessione automatica
├── HealthPermissionManager.kt     elenco centrale dei permessi (Health Connect, attività fisica, posizione, Bluetooth)
├── HealthDataRepository.kt        file locale separato kore_health.json
├── HealthHub.kt                   composizione del modulo, FC in tempo reale, riepiloghi allenamento, dati dashboard
└── HealthPermissionsRationaleActivity.kt  informativa mostrata da Health Connect
app/src/main/java/it/kore/training/ui/screens/HealthScreens.kt
    HealthDashboardScreen ("KORE Health & Activity"), HealthSettingsScreen, HealthDevicesScreen,
    ActivityRecordScreen, WorkoutHealthStrip, SessionHealthCard
```

I nomi richiesti (HealthDataProvider, HealthConnectProvider, BluetoothDeviceProvider, PhoneSensorProvider, DeviceManager,
HealthDataRepository, HealthDataNormalizer, HealthDataDeduplicator, HealthPermissionManager, HealthDashboard) sono stati
mantenuti; HealthKitProvider è in Swift (`ios-native/KoreHost/HealthKitBridge.swift`), perché la PWA non può accedere a HealthKit.
Il progetto ha un solo modulo Gradle (`:app`): i moduli sono pacchetti separati, non moduli Gradle, per non stravolgere la build esistente.

## Modifiche a codice esistente (minime)

| File | Modifica |
|---|---|
| `MainActivity.kt` | 4 nuove rotte (`health`, `health/settings`, `health/devices`, `health/activity`); osservatore del ciclo di vita che collega i sensori Bluetooth solo con l'app visibile o con un allenamento in corso |
| `AppViewModel.finishSession` | una chiamata protetta da try/catch che crea il riepilogo FC della seduta; nessun effetto sul programma |
| `WorkoutScreen` | striscia con FC e stato del sensore sotto la barra di avanzamento (visibile solo con il modulo attivo) |
| Dettaglio seduta | scheda "Dati attività" (solo con il modulo attivo) |
| Home e Strumenti | una scheda e una riga che aprono la nuova sezione |
| `AndroidManifest.xml` | permessi facoltativi, attività dell'informativa, regole di backup che **escludono solo** `kore_health.json` |
| `build.gradle.kts` | AGP 8.9.1, compileSdk 36 (richiesto da Health Connect 1.1.0), `connect-client:1.1.0`, `lifecycle-runtime-compose`, JUnit; **targetSdk resta 35** e minSdk resta 26 |
| `.github/workflows/build.yml` | i test unitari girano prima della build dell'APK |

Nessun dato esistente cambia formato: il modulo salute ha un file proprio e il backup JSON di KORE resta identico.

## Flusso dei dati

1. **Health Connect**: query solo in primo piano. Passi, distanza, piani, dislivello, durata attività, sonno, FC media e a riposo
   usano le API di **aggregazione** della piattaforma, che deduplicano tra telefono e orologio secondo le priorità scelte
   dall'utente in Health Connect. SpO2, HRV (RMSSD) e frequenza respiratoria: ultima lettura degli ultimi 7 giorni.
2. **Bluetooth**: ricerca filtrata solo su servizi standard (0x180D, 0x1822), massimo 15 s. Notifiche FC e SpO2, lettura batteria.
   Una fascia senza contatto con la pelle mostra "nessun contatto", non un valore.
3. **Telefono**: sensori attivi solo durante un'attività registrata dall'utente; contapassi con batching a 10 s;
   GPS solo se scelto, filtri su precisione (> 25 m scartati), jitter (< 3 m) e salti (> 54 km/h). La posizione non viene salvata.
4. **Deduplica**: per le metriche cumulative KORE usa una sola fonte per periodo, nell'ordine Health Connect → Bluetooth → telefono;
   i valori di fonti diverse non vengono mai sommati.

## Minori e fascia d'età

Fascia facoltativa e autodichiarata (adulto, minore, preferisco non dirlo); non è una verifica dell'età.
Default protettivo. Il dispendio energetico compare solo per adulti che lo attivano esplicitamente; il permesso Health Connect
per le calorie non viene nemmeno chiesto negli altri casi. Nessun obiettivo, classifica, confronto fisico o sfida.
Nota: le funzioni esistenti di KORE (calorie e macro, massimali) **non** sono state modificate: la protezione per età
dell'intera app resta una decisione aperta (vedi resoconto checkpoint 1, sezione 5).

## Test

- `app/src/test/java/it/kore/training/health/core/HealthCoreTest.kt`: 15 test con dati **sintetici** (normalizzazione, unità,
  valori non validi, deduplica di intervalli sovrapposti e letture istantanee, parser GATT con pacchetti troncati e valori speciali,
  bucket con cambio dell'ora legale, statistiche FC, filtri GPS, regole per minori). Eseguiti in CI prima della build.
- Da eseguire su dispositivo: vedi `rapporto.md`.
