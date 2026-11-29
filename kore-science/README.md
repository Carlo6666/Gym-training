# kore-science · database scientifico comune Android + iPhone

Fonte unica per schede anatomiche, fonti e stato di revisione dei 46 esercizi.
**Tutto è preliminare e non pubblicabile** finché un professionista qualificato non approva.

- `exercises.json` – 46 schede con gli stessi ID dell'app (non cambiarli mai). Solo `lat_machine` ha una bozza tecnica.
- `references.json` – 41 fonti candidate K01–K41 importate dai registri su Drive, tutte in stato `screened`.
- `anatomy.json` – vocabolario dei muscoli e delle ossa usato da schede e modelli 3D.
- `schema/exercise.schema.json` – schema della scheda.
- `changelog.json` – storico delle modifiche e approvazioni.
- `revisioni/` – proposte del ciclo mensile PubMed (`tools/aggiornamento-scientifico/`), mai applicate in automatico.
- `tools/validate.mjs` – controlli: `node kore-science/tools/validate.mjs`.

Regole: ruoli muscolari solo qualitativi (principale, assistenza, stabilizzazione); EMG, forza, cinematica,
stime modellistiche ed esiti a lungo termine restano tipi di evidenza separati; nessuna percentuale di attivazione;
nessun dato degli utenti in questa cartella.
