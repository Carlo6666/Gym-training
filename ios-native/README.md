# KORE per iPhone: contenitore nativo con HealthKit (scheletro)

**Stato: scheletro di codice non compilato.** Serve un Mac con Xcode. Nessun servizio a pagamento è stato attivato.

## Perché serve un'app nativa

La versione iPhone attuale è una PWA (cartella `ios/`). In Safari e nelle web app installate:

- **HealthKit non è accessibile**: Apple non offre API web per Apple Salute.
- **Web Bluetooth non è supportato** da Safari su iOS: nessun collegamento diretto a fasce cardio.
- Sensori di movimento: `DeviceMotionEvent` è disponibile solo dopo un permesso esplicito e solo con la pagina aperta; non esiste un contapassi web.

KORE non simula alcun accesso: nella PWA la sezione salute deve mostrare "non disponibile su questa versione".

## Architettura proposta

Contenitore nativo SwiftUI che carica **la stessa interfaccia web** dal bundle dell'app (nessun server, funziona offline)
e aggiunge due ponti nativi:

| File | Ruolo |
|---|---|
| `KoreHost/KoreHostApp.swift` | punto di ingresso SwiftUI |
| `KoreHost/WebContainer.swift` | WKWebView con l'interfaccia di `ios/`, canale `koreHealth` JS ↔ Swift |
| `KoreHost/HealthKitBridge.swift` | HealthKit in **sola lettura**: riepilogo giornaliero e serie giornaliere con `HKStatisticsQuery` / `HKStatisticsCollectionQuery` (deduplica tra iPhone e Watch fatta da Apple Salute) |
| `KoreHost/BLEHeartRateBridge.swift` | fascia cardio standard con CoreBluetooth, riconnessione automatica |
| `KoreHost/Info-additions.plist` | testi delle autorizzazioni (salute, Bluetooth, movimento) |
| `KoreHost/KoreHost.entitlements` | capability HealthKit |
| `www-bridge/kore-health-bridge.js` | API JavaScript `window.KoreHealth`; fuori dall'app nativa risponde "non disponibile" |

Differenza da ricordare: in HealthKit la variabilità cardiaca è **SDNN**, in Health Connect è **RMSSD**. Non sono confrontabili e
vanno mostrate con il loro nome.

## Passi per compilarla (su Mac)

1. Xcode → nuovo progetto iOS App (SwiftUI), nome `KoreHost`, bundle id da decidere.
2. Aggiungere i file di `KoreHost/`; unire le chiavi di `Info-additions.plist`; Signing & Capabilities → HealthKit.
3. Build phase "Copy web app": copiare `../ios/` nella cartella `www` del bundle e aggiungere `www-bridge/kore-health-bridge.js`.
4. Collegare `kore-health-bridge.js` all'interfaccia (nuova schermata Health nella web app): lavoro successivo, dopo l'approvazione.

## Requisiti e costi (da verificare al momento della decisione)

- **Mac con Xcode**: obbligatorio per compilare e firmare app iOS.
- **Apple Developer Program: 99 USD l'anno** per TestFlight, App Store e distribuzione. Con un account gratuito la firma vale
  7 giorni e alcune capability non sono disponibili: la disponibilità di HealthKit con account gratuito è **da verificare**.
- **Revisione App Store**: le app HealthKit devono avere un'informativa privacy e non possono usare i dati salute per pubblicità.
- Nessun costo di server: i dati restano sul telefono.

## Modulo watchOS (valutazione)

Utile solo per la frequenza cardiaca in tempo reale durante l'allenamento (`HKWorkoutSession` sull'Apple Watch con invio al
telefono tramite WatchConnectivity). Richiede un target watchOS nello stesso progetto, test su Apple Watch reale e lo stesso
account sviluppatore. Proposta: rimandarlo a dopo la prima versione iPhone, perché i dati dell'Apple Watch arrivano comunque
in Apple Salute (con qualche minuto di ritardo) e quindi in KORE.
