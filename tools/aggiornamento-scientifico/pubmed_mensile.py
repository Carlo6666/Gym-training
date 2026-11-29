#!/usr/bin/env python3
"""KORE – ciclo mensile di ricerca bibliografica su PubMed (protocollo v0.1).

Cosa fa: cerca nuove pubblicazioni (ESearch, datetype=edat, 7 giorni di sovrapposizione),
scarica i metadati (EFetch XML a lotti), elimina i duplicati per PMID e DOI normalizzato,
ricontrolla correzioni e ritrattazioni anche sulle fonti già nel registro, propone collegamenti
agli esercizi e scrive un file di PROPOSTE in stato "discovered".

Cosa NON fa: non modifica exercises.json né references.json, non approva e non pubblica nulla.
Ogni proposta richiede un revisore qualificato. Non invia né legge dati degli utenti.

Uso:  python3 pubmed_mensile.py --repo ../..          (richiede accesso di rete a eutils.ncbi.nlm.nih.gov)
      KORE_NCBI_EMAIL e KORE_NCBI_API_KEY facoltativi, solo come variabili d'ambiente (mai nel repository).
"""
import argparse, datetime as dt, json, os, re, sys, tempfile, time, urllib.parse, urllib.request, urllib.error
import xml.etree.ElementTree as ET

EUTILS = "https://eutils.ncbi.nlm.nih.gov/entrez/eutils/"
TOOL = "kore-science-monthly"
OVERLAP_DAYS = 7
BATCH = 200


class Http:
    """Client minimale con limite di frequenza, timeout e ripetizione su 429/5xx."""
    def __init__(self, api_key=None, email=None, sleep=time.sleep):
        self.api_key, self.email, self.sleep = api_key, email, sleep
        self.min_gap = 0.11 if api_key else 0.34   # 10 o 3 richieste al secondo
        self._last = 0.0

    def get(self, endpoint, params, retries=5):
        params = dict(params, tool=TOOL)
        if self.email: params["email"] = self.email
        if self.api_key: params["api_key"] = self.api_key
        url = EUTILS + endpoint + "?" + urllib.parse.urlencode(params)
        for attempt in range(retries):
            wait = self.min_gap - (time.monotonic() - self._last)
            if wait > 0: self.sleep(wait)
            self._last = time.monotonic()
            try:
                with urllib.request.urlopen(url, timeout=30) as r:
                    return r.read()
            except urllib.error.HTTPError as e:
                if e.code in (429, 500, 502, 503, 504) and attempt < retries - 1:
                    self.sleep(2 ** attempt); continue
                raise
            except (urllib.error.URLError, TimeoutError):
                if attempt < retries - 1: self.sleep(2 ** attempt); continue
                raise
        raise RuntimeError("tentativi esauriti")


def norm_doi(doi):
    if not doi: return None
    d = doi.strip().lower()
    d = re.sub(r"^(https?://(dx\.)?doi\.org/|doi:)", "", d)
    return d or None


def esearch_all(http, term, mindate, maxdate):
    ids, start = [], 0
    while True:
        raw = http.get("esearch.fcgi", {"db": "pubmed", "term": term, "retmode": "json", "datetype": "edat",
                                        "mindate": mindate, "maxdate": maxdate, "retstart": start, "retmax": 500})
        res = json.loads(raw)["esearchresult"]
        page = res.get("idlist", [])
        ids += page
        start += len(page)
        if not page or start >= int(res.get("count", 0)): return ids


def parse_articles(xml_bytes):
    out = []
    root = ET.fromstring(xml_bytes)          # XML non valido → eccezione: il ciclo si ferma senza avanzare il cursore
    for art in root.findall(".//PubmedArticle"):
        pmid = art.findtext(".//MedlineCitation/PMID")
        doi = None
        for aid in art.findall(".//PubmedData/ArticleIdList/ArticleId"):
            if aid.get("IdType") == "doi": doi = aid.text
        ptypes = [p.text for p in art.findall(".//PublicationTypeList/PublicationType")]
        corr = [{"tipo": c.get("RefType"), "pmid": c.findtext("PMID")} for c in art.findall(".//CommentsCorrectionsList/CommentsCorrections")]
        year = art.findtext(".//Article/Journal/JournalIssue/PubDate/Year") or (art.findtext(".//Article/Journal/JournalIssue/PubDate/MedlineDate") or "")[:4]
        out.append({
            "pmid": pmid, "doi": norm_doi(doi), "titolo": "".join(art.find(".//ArticleTitle").itertext()).strip() if art.find(".//ArticleTitle") is not None else "",
            "rivista": art.findtext(".//Article/Journal/Title"), "anno": year or None,
            "tipi_pubblicazione": ptypes,
            "ritrattato": "Retracted Publication" in ptypes or any(c["tipo"] == "RetractionIn" for c in corr),
            "corretto": any(c["tipo"] in ("ErratumIn", "CorrectedandRepublishedIn") for c in corr),
            "preoccupazione": any(c["tipo"] == "ExpressionOfConcernIn" for c in corr),
            "e_ritrattazione": "Retraction of Publication" in ptypes,
        })
    return out


def efetch(http, pmids):
    recs = []
    for i in range(0, len(pmids), BATCH):
        recs += parse_articles(http.get("efetch.fcgi", {"db": "pubmed", "id": ",".join(pmids[i:i + BATCH]), "retmode": "xml"}))
    return recs


def link_exercises(rec, query, keywords):
    found = set(query.get("esercizi", []))
    t = (rec.get("titolo") or "").lower()
    for ex, kws in keywords.items():
        if any(k in t for k in kws): found.add(ex)
    return sorted(found)


def atomic_write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    fd, tmp = tempfile.mkstemp(dir=os.path.dirname(path), suffix=".tmp")
    with os.fdopen(fd, "w", encoding="utf-8") as f: json.dump(data, f, ensure_ascii=False, indent=2)
    os.replace(tmp, path)


def run(repo, http, today=None):
    today = today or dt.date.today()
    sci = os.path.join(repo, "kore-science")
    here = os.path.dirname(os.path.abspath(__file__))
    cfg = json.load(open(os.path.join(here, "queries.json"), encoding="utf-8"))
    state_path = os.path.join(sci, "revisioni", "stato-ciclo.json")
    state = json.load(open(state_path, encoding="utf-8")) if os.path.exists(state_path) else {"ultimo_ciclo_completato": None, "cicli": []}
    refs = json.load(open(os.path.join(sci, "references.json"), encoding="utf-8"))["riferimenti"]
    known_pmid = {r["pmid"] for r in refs if r.get("pmid")}
    known_doi = {norm_doi(r.get("doi")) for r in refs if r.get("doi")}
    # proposte già fatte nei cicli precedenti (idempotenza)
    prev = set()
    for c in state["cicli"]:
        p = os.path.join(sci, "revisioni", c["file"])
        if os.path.exists(p):
            for x in json.load(open(p, encoding="utf-8"))["proposte"]: prev.add(x["pmid"])

    last = state["ultimo_ciclo_completato"]
    start = (dt.date.fromisoformat(last) - dt.timedelta(days=OVERLAP_DAYS)) if last else today - dt.timedelta(days=31)
    mindate, maxdate = start.strftime("%Y/%m/%d"), today.strftime("%Y/%m/%d")

    hits = {}
    for q in cfg["query"]:
        for pmid in esearch_all(http, q["term"], mindate, maxdate):
            hits.setdefault(pmid, []).append(q["id"])
    new_ids = [p for p in hits if p not in known_pmid and p not in prev]
    records = efetch(http, new_ids) if new_ids else []
    proposals, seen_doi = [], set(known_doi)
    qmap = {q["id"]: q for q in cfg["query"]}
    for r in records:
        if r["doi"] and r["doi"] in seen_doi: continue           # duplicato per DOI
        if r["doi"]: seen_doi.add(r["doi"])
        ex = sorted({e for qid in hits.get(r["pmid"], []) for e in link_exercises(r, qmap[qid], cfg["collegamenti_parole_chiave"])})
        proposals.append({**r, "query": hits.get(r["pmid"], []), "esercizi_candidati": ex, "stato": "discovered",
                          "nota": "Proposta automatica: richiede screening e revisione professionale. Nessuna conclusione inferita."})
    # ricontrollo delle fonti già registrate
    alerts = []
    known_list = sorted(known_pmid)
    for r in (efetch(http, known_list) if known_list else []):
        if r["ritrattato"] or r["corretto"] or r["preoccupazione"]:
            ref = next(x for x in refs if x.get("pmid") == r["pmid"])
            alerts.append({"ref_id": ref["ref_id"], "pmid": r["pmid"], "ritrattato": r["ritrattato"], "corretto": r["corretto"],
                           "preoccupazione": r["preoccupazione"], "azione": "SOSPENDERE i contenuti collegati e rivalutare" if r["ritrattato"] else "verificare la correzione"})

    month = today.strftime("%Y-%m")
    out_file = f"proposte-{month}.json"
    atomic_write(os.path.join(sci, "revisioni", out_file), {
        "ciclo": month, "intervallo_edat": [mindate, maxdate], "generato": today.isoformat(),
        "query": cfg["query"], "proposte": proposals, "allerte_fonti_esistenti": alerts,
        "regola": "Nessuna modifica pubblicata automaticamente. Transizioni di stato solo con revisore identificato, motivazione e data."})
    # il cursore avanza solo dopo che le proposte sono state scritte
    state["cicli"] = [c for c in state["cicli"] if c["ciclo"] != month] + [{"ciclo": month, "file": out_file, "proposte": len(proposals), "allerte": len(alerts)}]
    state["ultimo_ciclo_completato"] = today.isoformat()
    atomic_write(state_path, state)
    return {"proposte": len(proposals), "allerte": len(alerts), "file": out_file}


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default=os.path.join(os.path.dirname(__file__), "..", ".."))
    a = ap.parse_args()
    res = run(os.path.abspath(a.repo), Http(os.environ.get("KORE_NCBI_API_KEY"), os.environ.get("KORE_NCBI_EMAIL")))
    print(json.dumps(res, ensure_ascii=False))
