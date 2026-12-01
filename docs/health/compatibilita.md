# Matrice di compatibilità dispositivi (1 dicembre 2026)

**Nessuna compatibilità è stata verificata su un dispositivo reale.** La colonna "Fonte" indica su cosa si basa la classificazione.
Per le integrazioni indirette, quali dati arrivano dipende da cosa l'app del produttore scrive in Health Connect o in Apple Salute.

Legenda: **Diretta** = KORE parla con il dispositivo. **Indiretta** = tramite Health Connect (Android) o Apple Salute (iOS).
**Parziale** = solo alcuni dati o solo alcuni modelli. **Non disponibile** = nessuna via documentata oggi.

| Ecosistema / dispositivo | Android (KORE oggi) | iPhone | Fonte della classificazione | Stato verifica |
|---|---|---|---|---|
| Android Health Connect | Diretta (lettura) | n/a | Libreria Jetpack 1.1.0 stabile | Codice compilato in CI, non provato su telefono |
| Apple Health / HealthKit | n/a | Indiretta, solo con app nativa (scheletro in `ios-native/`) | Documentazione Apple: la PWA non accede a HealthKit | Non compilato (serve Mac) |
| Apple Watch | Non disponibile | Indiretta via Apple Salute (app nativa) | Apple Watch scrive in Apple Salute | Non verificato |
| Samsung Health / Galaxy Watch | Indiretta via Health Connect | Non disponibile | Guida Google Health: voce "Samsung Galaxy Watch" tramite Health Connect | Non verificato |
| Google Fitbit / Pixel Watch | Indiretta via Health Connect (probabile) | Non verificata | La guida Google cita i dispositivi Fitbit, ma non come voce dell'elenco di terze parti | Da verificare |
| Garmin | Indiretta via Health Connect (Garmin Connect) | Indiretta via Apple Salute | Guida Google Health: voce "Garmin Watch and trackers" | Non verificato; dati inviati da confermare |
| Xiaomi / Mi Fitness | Indiretta via Health Connect | Non verificata | Guida Google Health: voce "Mi Fitness" tramite Health Connect | Non verificato |
| Amazfit / Zepp | Indiretta via Health Connect | Non verificata | Guida Google Health: voce "Zepp (Amazfit)" | Non verificato |
| Huawei Health | Non disponibile | Non verificata | Non presente nella guida Google Health | Da verificare con Huawei |
| Polar | Parziale: diretta per fasce/sensori con profilo Heart Rate standard; Health Connect non documentato nella guida Google | Non verificata | Profilo Bluetooth standard; guida Google senza voce Polar | Da verificare |
| Suunto | Parziale: diretta se il dispositivo trasmette il profilo Heart Rate standard; Health Connect non documentato nella guida Google | Non verificata | Guida Google senza voce Suunto | Da verificare |
| Withings | Indiretta via Health Connect | Non verificata | Guida Google Health: voce "Withings" | Non verificato |
| Oura Ring | Indiretta via Health Connect | Non verificata | Guida Google Health: voce "Oura Ring" | Non verificato |
| WHOOP | Indiretta via Health Connect | Non verificata | Guida Google Health: voce "Whoop" | Non verificato |
| Strava | Indiretta via Health Connect (attività) | Non verificata | Guida Google Health: voce "Strava" | Non verificato |
| Cardiofrequenzimetri Bluetooth / fasce toraciche | Diretta (profilo Heart Rate 0x180D) | Scheletro CoreBluetooth | Specifica Bluetooth SIG | Parser testato con dati sintetici; nessuna fascia provata |
| Pulsossimetri | Diretta solo con profilo Pulse Oximeter standard (0x1822) | Non implementata | Specifica Bluetooth SIG | Molti pulsossimetri economici usano protocolli proprietari: non supportati |
| Altri BLE | Solo profili standard documentati | — | Scelta di progetto | Nessun protocollo proprietario, nessun aggiramento |

Dati che Health Connect **non** rende disponibili e che KORE quindi non mostra: punteggi di recupero o "readiness" proprietari
(Oura, WHOOP, Garmin Body Battery, ecc.). La temperatura cutanea esiste in Health Connect 1.1 come dato opzionale per alcune
piattaforme: non è inclusa in questa prima versione (vedi `rapporto.md`).

Fonte consultata: Google Health Help, "Connect third-party devices & apps" (support.google.com/googlehealth/answer/14236613), letta il 1/12/2026.
La stessa pagina segnala che dal 30 ottobre 2026 le Fitbit Web API non sono più supportate; KORE non le usa.
