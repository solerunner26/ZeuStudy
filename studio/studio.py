"""ZeuStudy Content Studio: turns PDFs on this laptop into checked bilingual lessons in the CMS.

  python studio/studio.py ingest BOOK.pdf --title "..." --subject quant --exams banking,ssc,ssc_cgl --rights reference
                                      read the PDF outline, map chapters to the syllabus and queue them
  python studio/studio.py serve       local page http://127.0.0.1:8790 to drop PDFs and watch the queue; runs the agents
  python studio/studio.py work        run the agents without the page (for Hermes or a scheduled task)
  python studio/studio.py status      queue summary (JSON)
  python studio/studio.py publish     publish live lessons to phones now
  python studio/studio.py seed        load content/catalog.json and content/seed/units.json into the CMS
  python studio/studio.py bundle      copy published packs into the app as its offline starter content
  python studio/studio.py video URL   read a YouTube video's captions and link or write its ZeuStudy pack
                                      (students' own links arrive through sync; `work` picks them up)

PDFs stay in studio/library/ on this laptop. Only finished lessons are uploaded. The queue lives in
studio/.state/studio.sqlite3, so work resumes after sleep, restart or a crash.
"""
import argparse
import hashlib
import json
import re
import shutil
import sqlite3
import sys
import threading
import time
import traceback
import urllib.parse
from difflib import SequenceMatcher
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from client import Cloud  # noqa: E402
import checks  # noqa: E402
import extract  # noqa: E402
import generate  # noqa: E402
import transcript  # noqa: E402
import youtube  # noqa: E402

ROOT = HERE.parent
STATE = HERE / ".state"
LIBRARY = HERE / "library"
STOP = threading.Event()

# Book chapter titles that do not match a syllabus chapter name word-for-word.
ALIASES = {
    "alligation": "mixtures", "mixture": "mixtures", "discount": "profit_loss", "profit and loss": "profit_loss",
    "simple interest": "interest", "compound interest": "interest", "time and distance": "time_distance",
    "speed": "time_distance", "boats": "time_distance", "trains": "time_distance", "approximate": "simplification",
    "approximation": "simplification", "permutation": "permutation", "equations and inequations": "quadratic",
    "quadratic": "quadratic", "data interpretation": "di_tables", "data sufficiency": "data_sufficiency",
    "hcf": "lcm_hcf", "lcm": "lcm_hcf", "ages": "ages", "series": "number_series", "surds": "number_system",
}


def db():
    STATE.mkdir(exist_ok=True)
    con = sqlite3.connect(STATE / "studio.sqlite3", timeout=10)
    con.row_factory = sqlite3.Row
    con.executescript("""
    CREATE TABLE IF NOT EXISTS source(id TEXT PRIMARY KEY, title TEXT, file TEXT, sha256 TEXT, exams TEXT, subject TEXT,
      rights TEXT, pages INTEGER, created INTEGER);
    CREATE TABLE IF NOT EXISTS task(id TEXT PRIMARY KEY, kind TEXT NOT NULL, source TEXT NOT NULL, chapter TEXT NOT NULL,
      first INTEGER NOT NULL, last INTEGER NOT NULL, payload TEXT NOT NULL DEFAULT '{}', state TEXT NOT NULL,
      attempts INTEGER NOT NULL DEFAULT 0, detail TEXT NOT NULL DEFAULT '', unit TEXT, created INTEGER NOT NULL, updated INTEGER NOT NULL);
    CREATE INDEX IF NOT EXISTS task_state ON task(state, kind, created);
    """)
    return con


def slug(s, n=40):
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")[:n] or "x"


def now():
    return int(time.time())


# ---------------------------------------------------------------- intake

def register(raw: bytes, title, subject, exams, rights, cloud):
    if not raw.startswith(b"%PDF"):
        raise ValueError("That file is not a PDF.")
    digest = hashlib.sha256(raw).hexdigest()
    LIBRARY.mkdir(exist_ok=True)
    path = LIBRARY / f"{digest[:16]}.pdf"
    if not path.exists():
        path.write_bytes(raw)
    pages = extract.page_count(path)
    sid = f"src-{slug(title, 30)}-{digest[:6]}"
    cloud.call("/studio/sources", {"id": sid, "title": title, "exam": exams[0] if len(exams) == 1 else None,
                                   "subject": subject, "rights": rights, "pages": pages,
                                   "note": "exams " + ",".join(exams)})
    con = db()
    with con:
        con.execute("INSERT OR REPLACE INTO source VALUES (?,?,?,?,?,?,?,?,?)",
                    (sid, title, str(path), digest, ",".join(exams), subject, rights, pages, now()))
    return sid, path, pages


def map_chapter(title, catalog, subject):
    """Book chapter title -> syllabus chapter id, or None."""
    t = re.sub(r"^[\d\s:.\-]+", "", title).strip().lower()
    if not t:
        return None
    for alias, cid in ALIASES.items():
        if alias in t and any(c["id"] == cid for c in catalog["chapters"]):
            return cid
    best, score = None, 0.0
    for c in catalog["chapters"]:
        if subject and c["subject"] != subject and not (subject == "quant" and c["subject"] == "di"):
            continue
        s = SequenceMatcher(None, t, c["en"].lower()).ratio()
        if s > score:
            best, score = c["id"], s
    return best if score >= 0.6 else None


def queue_chapter(con, sid, chapter, first, last, label):
    tid = f"{sid}-plan-{chapter}-{first}"
    con.execute("INSERT OR IGNORE INTO task(id, kind, source, chapter, first, last, payload, state, created, updated) VALUES (?,?,?,?,?,?,?,?,?,?)",
                (tid, "plan", sid, chapter, first, last, json.dumps({"label": label}), "queued", now(), now()))


def ingest(pdf, title, subject, exams, rights, only=None, cloud=None):
    cloud = cloud or Cloud()
    cat = cloud.catalog()["catalog"]
    sid, path, pages = register(Path(pdf).read_bytes(), title, subject, exams, rights, cloud)
    toc = extract.outline(path)
    con = db()
    mapped, skipped = [], []
    with con:
        for title_, first, last in toc:
            cid = map_chapter(title_, cat, subject)
            if not cid or (only and cid not in only):
                skipped.append(title_)
                continue
            queue_chapter(con, sid, cid, first, last, title_)
            mapped.append(f"{title_.strip()} → {cid} (pages {first}-{last})")
    print(f"{title}: {pages} pages, source {sid} ({rights})")
    print("Queued chapters:\n  " + "\n  ".join(mapped) if mapped else "No chapters matched the syllabus.")
    if skipped:
        print("Not queued (front matter or no syllabus match): " + "; ".join(s.strip() for s in skipped[:30]))
    return sid


# ---------------------------------------------------------------- agents

def names(cat, kind, ident):
    for x in cat[kind]:
        if x["id"] == ident:
            return x["en"]
    return ident or ""


def exam_label(cat, src):
    ids = [e for e in (src["exams"] or "").split(",") if e]
    return " / ".join(names(cat, "exams", e) for e in ids) or "Indian government"


def do_plan(con, task, src, cat, cloud):
    path = Path(src["file"])
    pages = extract.read_pages(path, task["first"], min(task["last"], task["first"] + 5))
    concepts = generate.plan(extract.as_prompt_text(pages, 9000), names(cat, "chapters", task["chapter"]), exam_label(cat, src))
    existing = {u["id"] for u in cloud.catalog()["units"]}
    subject = next((c["subject"] for c in cat["chapters"] if c["id"] == task["chapter"]), src["subject"])
    added = 0
    with con:
        for n, c in enumerate(concepts, 1):
            uid = f"u-{subject}-{slug(c['title'], 36)}"
            if uid in existing:
                continue
            con.execute("INSERT OR IGNORE INTO task(id, kind, source, chapter, first, last, payload, state, created, updated) VALUES (?,?,?,?,?,?,?,?,?,?)",
                        (f"{task['id']}-c{n}", "unit", task["source"], task["chapter"], task["first"], task["last"],
                         json.dumps({"concept": c["title"], "keywords": c["keywords"], "unit": uid, "order": n}), "queued", now() + n, now()))
            added += 1
    return "done", f"{len(concepts)} concepts planned, {added} new lessons queued"


def best_pages(path, first, last, keywords, limit=4):
    """Pick the pages in a chapter where the concept's keywords appear most."""
    words = [k.lower() for k in keywords if len(k) > 2]
    scored = []
    for start in range(first, last + 1, 20):
        for p in extract.read_pages(path, start, min(last, start + 19)):
            low = p["text"].lower()
            scored.append((sum(low.count(w) for w in words), p["page"], p))
    scored.sort(key=lambda x: (-x[0], x[1]))
    chosen = sorted((s for s in scored[:limit] if s[0] > 0), key=lambda x: x[1]) or scored[:2]
    return [p for _, _, p in chosen]


def do_unit(con, task, src, cat, cloud):
    info = json.loads(task["payload"])
    chapter = names(cat, "chapters", task["chapter"])
    subject = next((c["subject"] for c in cat["chapters"] if c["id"] == task["chapter"]), src["subject"])
    exam = exam_label(cat, src)
    pages = best_pages(Path(src["file"]), task["first"], task["last"], info["keywords"] + [info["concept"]])
    text = extract.as_prompt_text(pages, 7000)
    label = f"{chapter}: {info['concept']}"
    cloud.job(task["id"], label, "running", "Teacher is writing the lesson", src["id"])
    en = generate.teach(text, info["concept"], chapter, exam)
    cloud.job(task["id"], label, "running", "Translator is writing Hindi", src["id"])
    hi = generate.translate(en)
    page_ref = f"{pages[0]['label']}-{pages[-1]['label']}" if pages else ""
    unit = generate.assemble(info["unit"], subject, task["chapter"], en, hi,
                             {"label": src["title"], "pages": page_ref, "rights": src["rights"]})
    unit["order"] = int(task["first"]) * 10 + int(info.get("order", 1))
    video = youtube.video_for(info["concept"], chapter, exam)
    if video:
        unit["video"] = video
    cloud.job(task["id"], label, "running", "Checking answers, Hindi match and copying", src["id"])
    checks.repair_keys(unit)
    problems = checks.structure(unit) + checks.arithmetic(unit) + checks.copying(unit, text)
    if not problems:
        problems += checks.solver(unit, generate.blind_answer)
    for q in unit["questions"]:
        q.pop("calc", None)
    r = cloud.call("/studio/units", {"source": src["id"], "units": [{
        "unit": unit, "pageRef": page_ref, "checks": {"passed": not problems, "problems": problems}}]})["results"][0]
    with con:
        con.execute("UPDATE task SET unit=? WHERE id=?", (unit["id"], task["id"]))
    where = "live" if r["status"] == "live" else "waiting for review in the CMS"
    return "done", f"{unit['en']['title']} → {where}" + (f" ({len(problems) + len(r['problems'])} check(s) failed)" if problems or r["problems"] else "") + \
        ("" if video else " · no video found")


# ---------------------------------------------------------------- student videos

VIDEO_SOURCE = "src-youtube"
VIDEO_EXAMS = "banking,ssc,ssc_cgl"


def ensure_video_source(con, cloud):
    """All student-video lessons share one source. It is 'reference' and untrusted, so new packs wait for the
    owner's review in the CMS unless the owner marks the source trusted there."""
    if con.execute("SELECT 1 FROM source WHERE id=?", (VIDEO_SOURCE,)).fetchone():
        return
    cloud.call("/studio/sources", {"id": VIDEO_SOURCE, "title": "Student YouTube videos", "rights": "reference",
                                   "note": "captions read as reference; lessons are written fresh"})
    with con:
        con.execute("INSERT OR REPLACE INTO source VALUES (?,?,?,?,?,?,?,?,?)",
                    (VIDEO_SOURCE, "Student YouTube videos", "youtube", "", VIDEO_EXAMS, "", "reference", 0, now()))


def queue_video(con, cloud, url, request=None, title=None):
    vid = transcript.video_id(url)
    if not vid:
        raise ValueError("Not a YouTube video link.")
    ensure_video_source(con, cloud)
    tid = f"video-{vid}"
    with con:
        con.execute("INSERT OR IGNORE INTO task(id, kind, source, chapter, first, last, payload, state, created, updated) "
                    "VALUES (?,?,?,?,?,?,?,?,?,?)",
                    (tid, "video", VIDEO_SOURCE, "?", 0, 0,
                     json.dumps({"video": vid, "requests": [], "label": title or vid}), "queued", now(), now()))
        if request:  # every student who sends the same video joins the same task
            p = json.loads(con.execute("SELECT payload FROM task WHERE id=?", (tid,)).fetchone()["payload"])
            if request not in p["requests"]:
                p["requests"].append(request)
                con.execute("UPDATE task SET payload=? WHERE id=?", (json.dumps(p), tid))
    return vid


def pull_video_requests(con, cloud):
    """Students' links from the server -> local tasks."""
    for r in cloud.call("/studio/videos") or []:
        queue_video(con, cloud, r["video"], r["id"], r.get("title"))
        if r["state"] == "new":
            cloud.call(f"/studio/videos/{r['id']}", {"state": "working", "detail": "Agents are reading the video"})


def answer_requests(cloud, task, state, unit=None, detail=""):
    for rid in json.loads(task["payload"]).get("requests", []):
        try:
            cloud.call(f"/studio/videos/{rid}", {"state": state, "unit": unit, "detail": detail[:300]})
        except Exception:
            pass


def do_video(con, task, src, cat, cloud):
    info = json.loads(task["payload"])
    try:
        meta = transcript.fetch(info["video"], max_chars=30000)
    except ValueError as e:  # no captions, live, private: retrying will not help
        answer_requests(cloud, task, "failed", detail=str(e))
        return "failed", str(e)
    label = f"Video: {meta['title'][:80]}"
    cloud.job(task["id"], label, "running", "Locator is finding the concept", VIDEO_SOURCE)
    units = cloud.catalog()["units"]
    titles = {c["id"]: c["en"] for c in cat["chapters"]}
    lessons = [(u["chapter"], u["title"]) for u in units if u.get("title") and u["status"] == "live"][:400]
    loc = generate.locate(meta["title"], meta["text"], cat["chapters"], lessons)
    if not loc["study"] or loc["chapter"] not in titles:
        msg = "This video does not teach an exam topic we cover yet."
        answer_requests(cloud, task, "failed", detail=msg)
        return "failed", msg
    chapter_id, concept = loc["chapter"], loc["concept"].strip()
    subject = next(c["subject"] for c in cat["chapters"] if c["id"] == chapter_id)
    with con:
        con.execute("UPDATE task SET chapter=? WHERE id=?", (chapter_id, task["id"]))
    # The same concept is already taught: point the student at that reviewed pack at once.
    for u in units:
        if u["chapter"] == chapter_id and u.get("title") and u["status"] == "live" and \
                SequenceMatcher(None, u["title"].lower(), concept.lower()).ratio() >= 0.85:
            answer_requests(cloud, task, "ready", u["id"], f"Matched {u['title']}")
            return "done", f"{meta['title'][:60]} -> existing pack {u['id']}"
    uid = f"u-{subject}-{slug(concept, 36)}"
    chapter = titles[chapter_id]
    cloud.job(task["id"], label, "running", f"Teacher is writing {concept}", VIDEO_SOURCE)
    text = meta["text"][:7000]
    en = generate.teach(text, concept, chapter, exam_label(cat, src))
    cloud.job(task["id"], label, "running", "Translator is writing Hindi", VIDEO_SOURCE)
    hi = generate.translate(en)
    unit = generate.assemble(uid, subject, chapter_id, en, hi,
                             {"label": f"YouTube · {meta['channel']}"[:120], "pages": meta["id"], "rights": "reference"})
    unit["order"] = 900
    lang = "hi" if (meta["lang"] or "").startswith("hi") else "en"
    unit["video"] = {lang: {k: meta[k] for k in ("id", "title", "channel", "views", "seconds")}}
    cloud.job(task["id"], label, "running", "Checking answers, Hindi match and copying", VIDEO_SOURCE)
    checks.repair_keys(unit)
    problems = checks.structure(unit) + checks.arithmetic(unit) + checks.copying(unit, text)
    if not problems:
        problems += checks.solver(unit, generate.blind_answer)
    for q in unit["questions"]:
        q.pop("calc", None)
    r = cloud.call("/studio/units", {"source": VIDEO_SOURCE, "units": [{
        "unit": unit, "pageRef": meta["id"], "checks": {"passed": not problems, "problems": problems}}]})["results"][0]
    with con:
        con.execute("UPDATE task SET unit=? WHERE id=?", (uid, task["id"]))
    if r["status"] == "live":
        answer_requests(cloud, task, "ready", uid, f"New pack: {unit['en']['title']}")
        return "done", f"{unit['en']['title']} -> live"
    answer_requests(cloud, task, "working", uid, "Pack written; waiting for a quick teacher review")
    return "done", f"{unit['en']['title']} -> waiting for review in the CMS"


_LOCK = None


def single_worker():
    """One worker per laptop: two would fight over the GPU. A bound localhost port is released even on a crash."""
    import socket
    global _LOCK
    _LOCK = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    try:
        _LOCK.bind(("127.0.0.1", 8791))
        return True
    except OSError:
        return False


def worker(cloud, once=False):
    if not single_worker():
        print("Another worker is already running.", flush=True)
        return
    con = db()
    cat = None
    idle_since = None
    last_pull = 0.0
    while not STOP.is_set():
        # Students' video links jump the queue, so check for them between every task.
        if time.time() - last_pull > 60:
            last_pull = time.time()
            try:
                pull_video_requests(con, cloud)
            except Exception as e:
                print(f"[video requests] {e}", flush=True)
        task = con.execute("""SELECT * FROM task WHERE state IN ('queued','waiting')
                              ORDER BY CASE kind WHEN 'video' THEN 0 WHEN 'plan' THEN 1 ELSE 2 END, created LIMIT 1""").fetchone()
        if not task:
            if once:
                return
            # Publish once after a batch finishes, so phones get the new lessons without waiting for 06:00.
            if idle_since is None:
                idle_since = now()
                try:
                    if con.execute("SELECT 1 FROM task WHERE state='done' AND updated>?", (now() - 86400,)).fetchone():
                        cloud.call("/studio/publish", {}, timeout=180)
                except Exception:
                    pass
            STOP.wait(10)
            continue
        idle_since = None
        ok, why = generate.model_ready()
        if not ok:
            with con:
                con.execute("UPDATE task SET state='waiting', detail=?, updated=? WHERE id=?", (why, now(), task["id"]))
            if once:
                print(why)
                return
            STOP.wait(30)
            continue
        src = con.execute("SELECT * FROM source WHERE id=?", (task["source"],)).fetchone()
        try:
            cat = cat or cloud.catalog()["catalog"]
            state, detail = {"plan": do_plan, "video": do_video}.get(task["kind"], do_unit)(con, task, src, cat, cloud)
        except Exception as e:
            traceback.print_exc()
            attempts = task["attempts"] + 1
            state = "failed" if attempts >= 3 else "queued"
            if state == "failed" and task["kind"] == "video":
                answer_requests(cloud, task, "failed", detail="The agents could not finish this video.")
            detail = f"{e.__class__.__name__}: {e}"[:500]
            with con:
                con.execute("UPDATE task SET attempts=?, created=? WHERE id=?", (attempts, now(), task["id"]))
        with con:
            con.execute("UPDATE task SET state=?, detail=?, updated=? WHERE id=?", (state, detail, now(), task["id"]))
        print(f"[{state}] {task['kind']} {task['chapter']}: {detail}", flush=True)
        cloud.job(task["id"], f"{task['chapter']} · {json.loads(task['payload']).get('concept') or json.loads(task['payload']).get('label', '')}",
                  state, detail, task["source"])


def status():
    con = db()
    rows = con.execute("SELECT kind, state, count(*) n FROM task GROUP BY kind, state").fetchall()
    recent = con.execute("SELECT kind, chapter, state, detail FROM task ORDER BY updated DESC LIMIT 10").fetchall()
    ok, why = generate.model_ready()
    out = {"model": {"ready": ok, "detail": why}, "counts": [dict(r) for r in rows], "recent": [dict(r) for r in recent]}
    try:  # lessons on the server, by status: "held" ones wait for the owner's review in the dashboard
        units = Cloud().catalog()["units"]
        out["server"] = {k: sum(1 for u in units if u["status"] == k) for k in ("live", "held", "draft", "withdrawn")}
        out["held"] = [u.get("title") or u["id"] for u in units if u["status"] == "held"][:20]
    except Exception as e:
        out["server"] = f"unreachable: {e}"
    return out


# ---------------------------------------------------------------- local web page

PAGE = (HERE / "ui.html").read_text(encoding="utf8") if (HERE / "ui.html").is_file() else "<p>ui.html missing</p>"


class UI(BaseHTTPRequestHandler):
    server_version = "ZeuStudio"

    def log_message(self, *a):
        pass

    def send(self, code, body, kind="application/json"):
        data = body if isinstance(body, bytes) else json.dumps(body, ensure_ascii=False).encode("utf8")
        self.send_response(code)
        self.send_header("content-type", kind + "; charset=utf-8")
        self.send_header("content-length", str(len(data)))
        self.send_header("cache-control", "no-store")
        self.send_header("x-frame-options", "DENY")
        self.send_header("content-security-policy", "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'")
        self.end_headers()
        self.wfile.write(data)

    def guard(self):
        host = self.headers.get("host", "")
        origin = self.headers.get("origin")
        return host.startswith(("127.0.0.1:", "localhost:")) and (origin is None or origin == f"http://{host}")

    def do_GET(self):
        if not self.guard():
            return self.send(403, {"error": "local only"})
        if self.path == "/":
            return self.send(200, PAGE.encode("utf8"), "text/html")
        if self.path == "/api/catalog":
            try:
                return self.send(200, self.server.cloud.catalog())
            except Exception as e:
                return self.send(502, {"error": f"Cannot reach the ZeuStudy server: {e}"})
        if self.path == "/api/queue":
            con = db()
            rows = con.execute("""SELECT task.id, task.kind, task.chapter, task.first, task.last, task.state, task.detail,
                task.payload, task.updated, source.title FROM task JOIN source ON source.id=task.source ORDER BY task.updated DESC LIMIT 300""").fetchall()
            return self.send(200, {**status(), "tasks": [dict(r) for r in rows]})
        self.send(404, {"error": "not found"})

    def do_POST(self):
        if not self.guard():
            return self.send(403, {"error": "local only"})
        url = urllib.parse.urlparse(self.path)
        q = dict(urllib.parse.parse_qsl(url.query))
        length = int(self.headers.get("content-length", "0"))
        try:
            if url.path == "/api/upload":
                if not 0 < length <= 500 * 1024 * 1024:
                    raise ValueError("PDF must be under 500 MB.")
                for k in ("title", "subject", "exams", "rights"):
                    if not q.get(k):
                        raise ValueError(f"Missing {k}.")
                if q["rights"] not in ("own", "licensed", "open", "reference"):
                    raise ValueError("Choose the rights.")
                raw = self.rfile.read(length)
                exams = [e for e in q["exams"].split(",") if e]
                cloud = self.server.cloud
                if q.get("chapter"):
                    sid, path, pages = register(raw, q["title"], q["subject"], exams, q["rights"], cloud)
                    first = max(1, int(q.get("first") or 1)); last = min(pages, int(q.get("last") or pages))
                    con = db()
                    with con:
                        queue_chapter(con, sid, q["chapter"], first, last, q["title"])
                    return self.send(200, {"source": sid, "message": f"Queued pages {first}-{last} for {q['chapter']}."})
                tmp = LIBRARY / "incoming.pdf"
                LIBRARY.mkdir(exist_ok=True)
                tmp.write_bytes(raw)
                sid = ingest(tmp, q["title"], q["subject"], exams, q["rights"], cloud=cloud)
                return self.send(200, {"source": sid, "message": "Chapters read from the PDF outline and queued."})
            if url.path == "/api/video":
                vid = queue_video(db(), self.server.cloud, q.get("url", ""))
                return self.send(200, {"message": f"Video {vid} queued; the agents read its captions next."})
            if url.path == "/api/publish":
                r = self.server.cloud.call("/studio/publish", {}, timeout=180)
                return self.send(200, {"message": f"Published content version {r.get('version')}."})
            if url.path == "/api/retry":
                con = db()
                with con:
                    con.execute("UPDATE task SET state='queued', attempts=0 WHERE state='failed'")
                return self.send(200, {"ok": True})
        except Exception as e:
            return self.send(400, {"error": str(e)})
        self.send(404, {"error": "not found"})


def serve(port):
    cloud = Cloud()
    threading.Thread(target=worker, args=(cloud,), daemon=True).start()
    httpd = ThreadingHTTPServer(("127.0.0.1", port), UI)
    httpd.cloud = cloud
    print(f"ZeuStudy Content Studio: http://127.0.0.1:{port}  (Ctrl+C to stop; the queue resumes next time)")
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        STOP.set()


# ---------------------------------------------------------------- seed / publish / bundle

def seed(force=False):
    cloud = Cloud()
    cat = json.loads((ROOT / "content/catalog.json").read_text(encoding="utf8"))
    try:
        cloud.call("/studio/catalog/seed", {"exams": cat["exams"], "subjects": cat["subjects"],
                                            "chapters": cat["chapters"], "force": force})
        print("syllabus loaded")
    except RuntimeError as e:
        print(f"syllabus: {e} (kept the CMS version)")
    units = json.loads((ROOT / "content/seed/units.json").read_text(encoding="utf8"))
    problems = 0
    for i in range(0, len(units), 40):
        for r in cloud.call("/studio/units", {"seed": True, "units": [{"unit": u} for u in units[i:i + 40]]}, timeout=180)["results"]:
            if r["problems"]:
                problems += 1
                print(f"  held {r['id']}: {'; '.join(r['problems'])}")
    print(f"{len(units)} seed lessons loaded, {problems} held for review")
    print("published:", cloud.call("/studio/publish", {}, timeout=180))


def bundle():
    """Copy the currently published packs into the app as its offline starter content (byte-for-byte)."""
    import urllib.request
    cloud = Cloud()
    out = ROOT / "app/src/main/assets/content"
    out.mkdir(parents=True, exist_ok=True)

    def fetch(key):
        req = urllib.request.Request(f"{cloud.base}/studio/published/{key}", headers={"authorization": "Bearer " + cloud.key})
        with urllib.request.urlopen(req, timeout=120) as r:
            return r.read()

    manifest = json.loads(json.loads(fetch("manifest.json"))["manifest"])
    for old in out.glob("*.json"):
        old.unlink()
    cat = manifest["catalog"]
    data = fetch(f"packs/catalog/{cat['version']}.json")
    assert hashlib.sha256(data).hexdigest() == cat["sha256"]
    (out / "catalog.json").write_bytes(data)
    for s in manifest["series"]:
        data = fetch(f"packs/{s['id']}/{s['version']}.json")
        assert hashlib.sha256(data).hexdigest() == s["sha256"], s["id"]
        (out / f"{s['id']}.json").write_bytes(data)
    (out / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=1), encoding="utf8")
    print(f"bundled content v{manifest['version']}: catalog v{cat['version']}, " +
          ", ".join(f"{s['id']} v{s['version']} ({s['units']})" for s in manifest["series"]))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("command", choices=["ingest", "serve", "work", "status", "seed", "publish", "bundle", "video"])
    ap.add_argument("pdf", nargs="?")
    ap.add_argument("--title")
    ap.add_argument("--subject", default="quant")
    ap.add_argument("--exams", default="banking,ssc,ssc_cgl")
    ap.add_argument("--rights", default="reference", choices=["own", "licensed", "open", "reference"])
    ap.add_argument("--chapters", help="only these syllabus chapter ids, comma separated")
    ap.add_argument("--once", action="store_true", help="work: stop when the queue is empty")
    ap.add_argument("--port", type=int, default=8790)
    ap.add_argument("--force", action="store_true", help="seed: overwrite syllabus edits made in the CMS")
    a = ap.parse_args()
    if a.command == "ingest":
        if not a.pdf:
            ap.error("ingest needs a PDF path")
        ingest(a.pdf, a.title or Path(a.pdf).stem, a.subject, [e for e in a.exams.split(",") if e], a.rights,
               set(a.chapters.split(",")) if a.chapters else None)
    elif a.command == "serve":
        serve(a.port)
    elif a.command == "work":
        worker(Cloud(), once=a.once)
    elif a.command == "status":
        print(json.dumps(status(), ensure_ascii=False, indent=1))
    elif a.command == "seed":
        seed(a.force)
    elif a.command == "video":
        if not a.pdf:
            ap.error("video needs a YouTube link")
        print("queued video", queue_video(db(), Cloud(), a.pdf), "- run `work` to process it")
    elif a.command == "bundle":
        bundle()
    else:
        print(Cloud().call("/studio/publish", {}, timeout=180))


if __name__ == "__main__":
    main()
