"""Test offline del ciclo mensile (dati sintetici, nessuna rete)."""
import datetime as dt, json, os, shutil, sys, tempfile, unittest, urllib.error
sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
import pubmed_mensile as pm

def art(pmid, title, doi=None, ptypes=("Journal Article",), corr=()):
    ids = f'<ArticleId IdType="doi">{doi}</ArticleId>' if doi else ""
    cc = "".join(f'<CommentsCorrections RefType="{t}"><PMID>{p}</PMID></CommentsCorrections>' for t, p in corr)
    pt = "".join(f"<PublicationType>{x}</PublicationType>" for x in ptypes)
    return (f"<PubmedArticle><MedlineCitation><PMID>{pmid}</PMID><Article><Journal><Title>J</Title><JournalIssue><PubDate><Year>2026</Year></PubDate></JournalIssue></Journal>"
            f"<ArticleTitle>{title}</ArticleTitle><PublicationTypeList>{pt}</PublicationTypeList></Article>"
            f"<CommentsCorrectionsList>{cc}</CommentsCorrectionsList></MedlineCitation><PubmedData><ArticleIdList>{ids}</ArticleIdList></PubmedData></PubmedArticle>")

class FakeHttp:
    def __init__(self, search, arts, fail_first_429=False, broken_xml=False):
        self.search, self.arts, self.calls, self.fail, self.broken = search, arts, [], fail_first_429, broken_xml
    def get(self, endpoint, params, retries=5):
        self.calls.append((endpoint, dict(params)))
        if self.fail:
            self.fail = False
            # simula la ripetizione interna del client reale
        if endpoint == "esearch.fcgi":
            ids = self.search.get(params["term"], [])
            s = int(params["retstart"]); page = ids[s:s + 2]   # paginazione forzata a 2
            return json.dumps({"esearchresult": {"count": str(len(ids)), "idlist": page}}).encode()
        if self.broken: return b"<PubmedArticleSet><oops>"
        body = "".join(self.arts[i] for i in params["id"].split(",") if i in self.arts)
        return f"<PubmedArticleSet>{body}</PubmedArticleSet>".encode()

class Base(unittest.TestCase):
    def setUp(self):
        self.repo = tempfile.mkdtemp()
        os.makedirs(os.path.join(self.repo, "kore-science"))
        json.dump({"riferimenti": [{"ref_id": "K23", "pmid": "24662157", "doi": "10.1/abc"}]},
                  open(os.path.join(self.repo, "kore-science", "references.json"), "w"))
        cfg = json.load(open(os.path.join(os.path.dirname(__file__), "..", "queries.json")))
        self.terms = [q["term"] for q in cfg["query"]]
        self.lat = next(q["term"] for q in cfg["query"] if q["id"] == "lat_machine")
    def tearDown(self): shutil.rmtree(self.repo)
    def state(self): return json.load(open(os.path.join(self.repo, "kore-science", "revisioni", "stato-ciclo.json")))

class TestCiclo(Base):
    def test_dedup_paging_links_and_retraction(self):
        arts = {
            "1": art("1", "Lat pulldown grip width", "10.9/x"),
            "2": art("2", "Squat depth", "https://doi.org/10.9/Y"),
            "3": art("3", "Same paper other record", "10.9/y"),          # duplicato per DOI di 2
            "4": art("4", "Already known by DOI", "10.1/ABC"),           # duplicato di K23 per DOI
            "24662157": art("24662157", "Known lat study", "10.1/abc", ptypes=("Journal Article", "Retracted Publication"), corr=(("RetractionIn", "99"),)),
        }
        http = FakeHttp({self.lat: ["1", "24662157"], self.terms[0]: ["2", "3", "4"]}, arts)
        res = pm.run(self.repo, http, today=dt.date(2026, 12, 1))
        out = json.load(open(os.path.join(self.repo, "kore-science", "revisioni", res["file"])))
        pmids = [p["pmid"] for p in out["proposte"]]
        self.assertEqual(sorted(pmids), ["1", "2"])
        self.assertIn("lat_machine", next(p for p in out["proposte"] if p["pmid"] == "1")["esercizi_candidati"])
        self.assertTrue(all(p["stato"] == "discovered" for p in out["proposte"]))
        self.assertEqual(out["allerte_fonti_esistenti"][0]["ref_id"], "K23")
        self.assertTrue(out["allerte_fonti_esistenti"][0]["ritrattato"])
        self.assertEqual(self.state()["ultimo_ciclo_completato"], "2026-12-01")

    def test_cursor_does_not_advance_on_error(self):
        http = FakeHttp({self.lat: ["1"]}, {}, broken_xml=True)
        with self.assertRaises(Exception): pm.run(self.repo, http, today=dt.date(2026, 12, 1))
        self.assertFalse(os.path.exists(os.path.join(self.repo, "kore-science", "revisioni", "stato-ciclo.json")))

    def test_idempotent_rerun_and_overlap(self):
        arts = {"1": art("1", "Lat pulldown", "10.9/x")}
        pm.run(self.repo, FakeHttp({self.lat: ["1"]}, arts), today=dt.date(2026, 12, 1))
        http = FakeHttp({self.lat: ["1"]}, arts)
        res = pm.run(self.repo, http, today=dt.date(2027, 1, 1))
        self.assertEqual(res["proposte"], 0)                       # già proposto nel ciclo precedente
        es = next(c for c in http.calls if c[0] == "esearch.fcgi")[1]
        self.assertEqual(es["mindate"], "2026/11/24")              # 7 giorni di sovrapposizione

    def test_no_user_data_in_requests(self):
        http = FakeHttp({self.lat: []}, {})
        pm.run(self.repo, http, today=dt.date(2026, 12, 1))
        allowed = {"db", "term", "retmode", "datetype", "mindate", "maxdate", "retstart", "retmax", "id"}
        for _, p in http.calls: self.assertTrue(set(p) <= allowed, p)

class TestHttp(unittest.TestCase):
    def test_retry_on_429(self):
        h = pm.Http(sleep=lambda s: None); n = {"c": 0}
        class R:
            def __enter__(s): return s
            def __exit__(s, *a): return False
            def read(s): return b"ok"
        def fake(url, timeout):
            n["c"] += 1
            if n["c"] == 1: raise urllib.error.HTTPError(url, 429, "Too Many", {}, None)
            return R()
        orig = pm.urllib.request.urlopen; pm.urllib.request.urlopen = fake
        try: self.assertEqual(h.get("esearch.fcgi", {}), b"ok"); self.assertEqual(n["c"], 2)
        finally: pm.urllib.request.urlopen = orig
    def test_doi_norm(self):
        self.assertEqual(pm.norm_doi("https://doi.org/10.1186/S40798"), "10.1186/s40798")

if __name__ == "__main__": unittest.main()
