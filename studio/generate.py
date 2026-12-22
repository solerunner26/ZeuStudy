"""Local-model agents (Ollama) that draft lesson units. Drafts are never trusted: checks.py decides.

Roles and default models (override in studio/.studio.env):
  planner    ZEUSTUDY_PLAN_MODEL    splits a chapter's pages into teachable concepts
  teacher    ZEUSTUDY_MODEL         writes one concept in English: idea, tricks, example, questions, cards, games, summary
  translator ZEUSTUDY_HI_MODEL      writes the same unit in Hindi, numbers and order unchanged
  solver     ZEUSTUDY_CHECK_MODEL   answers every question blind; a different model catches the teacher's blind spots
"""
import json
import re
import urllib.request

from client import load_env

ENV = load_env()
OLLAMA = ENV.get("ZEUSTUDY_OLLAMA", "http://127.0.0.1:11434")
MODEL = ENV.get("ZEUSTUDY_MODEL", "gemma4:12b")
PLAN_MODEL = ENV.get("ZEUSTUDY_PLAN_MODEL", MODEL)
HI_MODEL = ENV.get("ZEUSTUDY_HI_MODEL", MODEL)
CHECK_MODEL = ENV.get("ZEUSTUDY_CHECK_MODEL", "hf.co/unsloth/Qwen3.5-9B-GGUF:Q4_K_M")

S = {"type": "string"}
SA = {"type": "array", "items": S}


def obj(props, required=None):
    return {"type": "object", "properties": props, "required": required or list(props)}


def arr(item, lo, hi):
    return {"type": "array", "items": item, "minItems": lo, "maxItems": hi}


PLAN_SCHEMA = obj({"concepts": arr(obj({"title": S, "keywords": SA, "why": S}), 1, 6)})

EN_SCHEMA = obj({
    "title": S, "idea": S, "example": arr(S, 3, 7),
    "tricks": arr(obj({"name": S, "steps": S, "why": S, "fails": S}), 1, 3),
    "questions": arr(obj({"stem": S, "options": arr(S, 4, 4), "answer": {"type": "integer", "minimum": 0, "maximum": 3},
                          "calc": S, "why": S, "alternate": S, "hint": S}), 6, 6),
    "cards": arr(obj({"front": S, "back": S}), 4, 8),
    "pairs": arr(obj({"left": S, "right": S}), 4, 5),
    "truths": arr(obj({"statement": S, "answer": {"type": "boolean"}, "why": S}), 4, 6),
    "summary": arr(S, 3, 5),
})


def hi_schema(en):
    """The Hindi reply must have exactly the same shape and counts as the English draft."""
    return obj({
        "title": S, "idea": S, "example": arr(S, len(en["example"]), len(en["example"])),
        "tricks": arr(obj({"name": S, "steps": S, "why": S, "fails": S}), len(en["tricks"]), len(en["tricks"])),
        "questions": arr(obj({"stem": S, "options": arr(S, 4, 4), "why": S, "alternate": S, "hint": S}), 6, 6),
        "cards": arr(obj({"front": S, "back": S}), len(en["cards"]), len(en["cards"])),
        "pairs": arr(obj({"left": S, "right": S}), len(en["pairs"]), len(en["pairs"])),
        "truths": arr(obj({"statement": S, "why": S}), len(en["truths"]), len(en["truths"])),
        "summary": arr(S, len(en["summary"]), len(en["summary"])),
    })


PLANNER = """You plan lessons for ZeuStudy, a study app for Indian government exams ({exam}).
Read the chapter "{chapter}" pages below and list the separate concepts a student must learn, in teaching order,
from basic to advanced. Each concept must be small enough to teach in 5-8 minutes with one idea and a few tricks.
Give 2-5 search keywords per concept (words that appear on the relevant pages). Do not list exercises or page numbers."""

TEACHER = """You are India's best teacher for {exam} exams, writing ONE lesson for ZeuStudy. Students are graduates from any
stream with uneven basics. Teach the concept "{concept}" (chapter: {chapter}) so a weak student understands it in one go.

The source pages are a COPYRIGHTED reference for facts and coverage only. Never copy their sentences, questions, examples
or numbers. Invent new numbers and everyday Indian contexts (shop, train, cricket, salary, mobile data).

Write:
- title: short concept name.
- idea: 2-3 plain sentences: the one idea, why it is true, in everyday words.
- tricks: 1-3 exam shortcuts. steps = how to do it with a tiny example. why = why it works. fails = when it does NOT work.
- example: a worked example, one short step per line, last line gives the answer.
- questions: 6 multiple-choice questions on this concept, easy to exam level, 4 options, one correct.
  Wrong options must be the answers students get from typical mistakes. why = step-by-step solution.
  alternate = the same solution explained a simpler second way. hint = a nudge that does not give the answer.
  calc = plain arithmetic (digits + - * / and brackets) whose value is EXACTLY the number printed in the correct option
  (for an option "10%" the calc must give 10, not 0.1; for "1% decrease" it must give 1, not 99); "" if not numeric.
- cards: flashcards (front: a cue or formula name, back: the fact or formula).
- pairs: a match-the-pair game (left: a term or quick question, right: its short match). All rights must be different.
- truths: quick true/false statements about the concept, with why.
- summary: 3-5 short points to remember.
Return only JSON."""

TRANSLATOR = """Translate this ZeuStudy lesson into natural, simple Hindi (Devanagari) that a Hindi-medium student understands.
Rules: keep every number, symbol, formula, unit and option order EXACTLY the same. Keep the same number of items in every list.
Use common Hindi exam words (प्रतिशत, लाभ, हानि, औसत, अनुपात) and keep English technical terms in brackets when students use
them, e.g. "लागत मूल्य (CP)". If a sentence tests English grammar itself, keep that English sentence unchanged.
Return only JSON with the same structure."""


def _chat(model, system, user, schema, temperature=0.4, timeout=1800, ctx=16384):
    body = {"model": model, "stream": False, "format": schema,
            "options": {"temperature": temperature, "num_ctx": ctx},
            "messages": [{"role": "system", "content": system}, {"role": "user", "content": user}]}
    # Hidden reasoning roughly doubles generation time at ~7 tokens/s on this laptop; the JSON schema plus
    # the blind solver check catch the mistakes thinking would have prevented.
    if ENV.get("ZEUSTUDY_THINK", "0") != "1":
        body["think"] = False
    req = urllib.request.Request(OLLAMA + "/api/chat", data=json.dumps(body).encode("utf8"),
                                 headers={"content-type": "application/json"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        content = json.loads(r.read().decode("utf8"))["message"]["content"]
    return json.loads(content)


def model_ready():
    try:
        with urllib.request.urlopen(OLLAMA + "/api/tags", timeout=5) as r:
            names = {m["name"] for m in json.loads(r.read().decode("utf8")).get("models", [])}
    except Exception:
        return False, f"Ollama is not running at {OLLAMA}. Open Ollama; the queue continues by itself."
    missing = [m for m in {MODEL, PLAN_MODEL, HI_MODEL, CHECK_MODEL} if m not in names and f"{m}:latest" not in names]
    if missing:
        return False, "Missing model(s): " + ", ".join(missing) + ". Run: " + " ; ".join(f"ollama pull {m}" for m in missing)
    return True, f"teacher {MODEL} · solver {CHECK_MODEL}"


LOCATOR = """You sort study videos for ZeuStudy, an app for Indian government exams. Read the video title and transcript
(often Hindi written in Devanagari, sometimes auto-captioned with errors) and decide:
- study: true only if the video teaches something from the syllabus list below. false for vlogs, news without study value,
  music, motivation-only talks or unrelated topics.
- chapter: the ONE chapter id from the list that the video mainly teaches ("none" if study is false).
- concept: the specific concept taught, as a short English lesson title (e.g. "Successive percentage change"). Prefer one of
  the existing lesson titles for that chapter if the video teaches the same thing; copy it exactly in that case.
- keywords: 2-5 English words for the concept.
SYLLABUS (id: name):
{chapters}
EXISTING LESSONS (chapter: title):
{lessons}"""


def locate(title, text, chapters, lessons):
    """Video transcript -> {study, chapter, concept, keywords}. chapter is constrained to known ids."""
    ids = [c["id"] for c in chapters] + ["none"]
    schema = obj({"study": {"type": "boolean"}, "chapter": {"type": "string", "enum": ids}, "concept": S, "keywords": SA})
    system = LOCATOR.format(chapters="\n".join(f"{c['id']}: {c['en']}" for c in chapters),
                            lessons="\n".join(f"{ch}: {t}" for ch, t in lessons) or "(none yet)")
    return _chat(PLAN_MODEL, system, f"TITLE: {title}\nTRANSCRIPT:\n{text[:9000]}", schema, 0.1)


def plan(chapter_text, chapter, exam):
    out = _chat(PLAN_MODEL, PLANNER.format(chapter=chapter, exam=exam), f"CHAPTER PAGES:\n{chapter_text}", PLAN_SCHEMA, 0.2)
    seen, concepts = set(), []
    for c in out["concepts"]:
        key = re.sub(r"\W+", " ", c["title"].lower()).strip()
        if key and key not in seen:
            seen.add(key)
            concepts.append({"title": c["title"].strip(), "keywords": [k for k in c.get("keywords", []) if k.strip()][:5]})
    return concepts


def teach(source_text, concept, chapter, exam):
    user = f"SOURCE PAGES (reference only, do not copy):\n{source_text}\n\nWrite the lesson for: {concept}"
    return _chat(MODEL, TEACHER.format(concept=concept, chapter=chapter, exam=exam), user, EN_SCHEMA, 0.5)


def translate(en):
    payload = {k: en[k] for k in ("title", "idea", "example", "summary")}
    payload["tricks"] = en["tricks"]
    payload["questions"] = [{k: q[k] for k in ("stem", "options", "why", "alternate", "hint")} for q in en["questions"]]
    payload["cards"] = en["cards"]
    payload["pairs"] = en["pairs"]
    payload["truths"] = [{"statement": t["statement"], "why": t["why"]} for t in en["truths"]]
    return _chat(HI_MODEL, TRANSLATOR, json.dumps(payload, ensure_ascii=False), hi_schema(en), 0.2)


def assemble(unit_id, subject, chapter, en, hi, source):
    """Combine the English and Hindi drafts into the app's lesson-unit format."""
    def both(items_en, items_hi, keys):
        return [{"en": {k: a[k] for k in keys}, "hi": {k: b[k] for k in keys}} for a, b in zip(items_en, items_hi)]

    questions = []
    for n, (qe, qh) in enumerate(zip(en["questions"], hi["questions"]), 1):
        q = {"id": f"{unit_id[2:44]}-q{n}", "answer": qe["answer"],
             "en": {k: qe[k] for k in ("stem", "options", "why", "alternate", "hint")},
             "hi": {k: qh[k] for k in ("stem", "options", "why", "alternate", "hint")}}
        if qe.get("calc", "").strip():
            q["calc"] = qe["calc"].strip()
        questions.append(q)
    truths = [{"answer": a["answer"], "en": {"statement": a["statement"], "why": a["why"]},
               "hi": {"statement": b["statement"], "why": b["why"]}} for a, b in zip(en["truths"], hi["truths"])]
    return {
        "id": unit_id, "subject": subject, "chapter": chapter,
        "en": {"title": en["title"], "idea": en["idea"], "example": en["example"]},
        "hi": {"title": hi["title"], "idea": hi["idea"], "example": hi["example"]},
        "tricks": both(en["tricks"], hi["tricks"], ("name", "steps", "why", "fails")),
        "summary": {"en": en["summary"], "hi": hi["summary"]},
        "cards": both(en["cards"], hi["cards"], ("front", "back")),
        "pairs": both(en["pairs"], hi["pairs"], ("left", "right")),
        "truths": truths,
        "questions": questions,
        "source": source,
    }


def blind_answer(question_en):
    """A second model answers without the key. Returns the option index or None."""
    opts = "\n".join(f"{i}. {o}" for i, o in enumerate(question_en["options"]))
    out = _chat(CHECK_MODEL, "Solve the exam question step by step in your head. Reply only with JSON {\"answer\": <option index 0-3>}.",
                f"{question_en['stem']}\n\nOptions:\n{opts}", obj({"answer": {"type": "integer"}}), 0.0, 900, 4096)
    try:
        return int(out["answer"])
    except (KeyError, TypeError, ValueError):
        return None
