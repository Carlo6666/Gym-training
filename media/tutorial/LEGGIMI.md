# Video tutorial dei coach

Metti qui i video esportati da HeyGen, uno per esercizio e per coach:

    media/tutorial/lora/<id-esercizio>.mp4
    media/tutorial/carlo/<id-esercizio>.mp4

L'id è quello dell'esercizio in `app/src/main/java/it/kore/training/data/Exercises.kt` (es. `panca_piana.mp4`,
`lat_machine.mp4`). I testi da far dire ai coach sono in `docs/video-tutorial-copioni.md` (e `.csv`).

- Formato: MP4 H.264 + AAC, verticale 9:16 (720×1280 basta), 30-60 secondi. Tienili sotto ~6 MB l'uno:
  finiscono dentro l'APK.
- Basta fare commit su main: l'APK li include da solo e il workflow di GitHub Pages li pubblica per la
  versione iPhone (aggiorna da solo l'elenco in `ios/tutorials.js`).
- 92 video da ~5 MB fanno ~450 MB di APK: per l'intero catalogo conviene comprimere a 540×960 o valutare
  un pacchetto video separato.
- Se per un esercizio manca il file, l'app scrive che il video è in preparazione.
