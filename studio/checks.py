"""Automated content gates run on the laptop before anything is uploaded.

Mirrors the server gate (structure, bilingual parity) and adds checks that need the source or a model:
exact arithmetic, an independent solver, and a copy check against the source pages.
"""
import ast
import re
import unicodedata
from fractions import Fraction

PLACEHOLDER = re.compile(r"\b(todo|tbd|placeholder|lorem ipsum|coming soon|insufficient source)\b", re.I)
DEVANAGARI = re.compile(r"[ऀ-ॿ]")


def numbers(s):
    s = unicodedata.normalize("NFKC", str(s)).translate(str.maketrans("०१२३४५६७८९", "0123456789"))
    s = re.sub(r"(?<=\d),(?=\d)", "", s)
    return sorted(re.findall(r"[0-9]+(?:\.[0-9]+)?", s))


def evaluate(expr):
    """Exact rational arithmetic on a bounded expression. Never executes code."""
    if not isinstance(expr, str) or not 0 < len(expr) <= 300 or not re.fullmatch(r"[0-9.+*/() \-]+", expr):
        raise ValueError("expression syntax")
    root = ast.parse(expr.strip(), mode="eval").body
    if sum(1 for _ in ast.walk(root)) > 120:
        raise ValueError("expression too complex")

    def calc(n):
        if isinstance(n, ast.Constant) and type(n.value) in (int, float):
            return Fraction(str(n.value))
        if isinstance(n, ast.UnaryOp) and isinstance(n.op, (ast.UAdd, ast.USub)):
            return calc(n.operand) * (-1 if isinstance(n.op, ast.USub) else 1)
        if isinstance(n, ast.BinOp) and isinstance(n.op, (ast.Add, ast.Sub, ast.Mult, ast.Div)):
            a, b = calc(n.left), calc(n.right)
            if isinstance(n.op, ast.Add):
                return a + b
            if isinstance(n.op, ast.Sub):
                return a - b
            if isinstance(n.op, ast.Mult):
                return a * b
            return a / b
        raise ValueError("unsafe expression")
    return calc(root)


def option_value(s):
    vals = numbers(s)
    if len(vals) != 1:
        return None
    neg = re.search(r"[-−]\s*" + re.escape(vals[0]), s.replace(",", ""))
    v = Fraction(vals[0])
    return -v if neg else v


def same_value(option, value):
    """Does the calculated value equal this option? A percent option also matches its fraction (0.1 for 10%)."""
    v = option_value(option)
    if v is None:
        return False
    tol = max(0.006, abs(float(value)) * 0.0005)
    if abs(float(v) - float(value)) <= tol:
        return True
    return "%" in option and abs(float(v) - float(value) * 100) <= max(0.006, abs(float(value) * 100) * 0.0005)


def shingles(text, n=8):
    words = re.findall(r"\w+", text.lower())
    return {" ".join(words[i:i + n]) for i in range(max(0, len(words) - n + 1))}


def structure(unit):
    p = []
    for lang in ("en", "hi"):
        w = unit.get(lang) or {}
        for k in ("title", "idea"):
            v = w.get(k)
            if not isinstance(v, str) or not v.strip() or PLACEHOLDER.search(v):
                p.append(f"{lang}.{k} missing or placeholder")
        if not w.get("example"):
            p.append(f"{lang}.example missing")
    if not DEVANAGARI.search((unit.get("hi") or {}).get("idea", "")):
        p.append("Hindi idea is not in Devanagari")
    if numbers(" ".join(unit["en"].get("example", []))) != numbers(" ".join(unit["hi"].get("example", []))):
        p.append("example numbers differ between English and Hindi")
    for i, q in enumerate(unit.get("questions", []), 1):
        en, hi = q.get("en", {}), q.get("hi", {})
        size = len(en.get("options", []))
        if size < 2 or len(hi.get("options", [])) != size:
            p.append(f"Q{i}: option counts differ")
            continue
        if not 0 <= q.get("answer", -1) < size:
            p.append(f"Q{i}: answer index out of range")
        if len({o.strip().lower() for o in en["options"]}) != size:
            p.append(f"Q{i}: repeated options")
        for a, b in zip(en["options"], hi["options"]):
            if numbers(a) != numbers(b):
                p.append(f"Q{i}: option numbers differ ({a} / {b})")
        if numbers(en.get("stem", "")) != numbers(hi.get("stem", "")):
            p.append(f"Q{i}: question numbers differ between languages")
        for lang in ("en", "hi"):
            for k in ("stem", "why", "alternate", "hint"):
                v = q.get(lang, {}).get(k)
                if not isinstance(v, str) or not v.strip() or PLACEHOLDER.search(v):
                    p.append(f"Q{i}: {lang}.{k} missing")
    return p


def arithmetic(unit):
    p = []
    for i, q in enumerate(unit.get("questions", []), 1):
        if not q.get("calc"):
            continue
        try:
            value = evaluate(q["calc"])
        except (ValueError, ZeroDivisionError, SyntaxError) as e:
            p.append(f"Q{i}: calculation cannot be checked ({e})")
            continue
        key = q["en"]["options"][q["answer"]]
        if option_value(key) is None:
            p.append(f"Q{i}: correct option is not a single number")
        elif not same_value(key, value):
            p.append(f"Q{i}: answer key says {key} but the calculation gives {float(value):g}")
        if any(same_value(o, value) for j, o in enumerate(q["en"]["options"]) if j != q["answer"]):
            p.append(f"Q{i}: another option also equals the correct value")
    return p


def repair_keys(unit):
    """Local models often do the arithmetic right but point the answer index at the wrong option. When the
    calculation equals exactly one option, that option is the key. The blind solver still checks it afterwards.
    Returns the question numbers that were changed."""
    fixed = []
    for i, q in enumerate(unit.get("questions", []), 1):
        if not q.get("calc"):
            continue
        try:
            value = float(evaluate(q["calc"]))
        except (ValueError, ZeroDivisionError, SyntaxError, TypeError):
            continue
        hits = [j for j, o in enumerate(q["en"]["options"]) if same_value(o, value)]
        if len(hits) == 1 and hits[0] != q["answer"]:
            q["answer"] = hits[0]
            fixed.append(i)
    return fixed


def copying(unit, source_text):
    src = shingles(source_text)
    if not src:
        return []
    produced = " ".join([unit["en"]["idea"], *unit["en"]["example"]] +
                        [q["en"]["stem"] + " " + q["en"]["why"] for q in unit.get("questions", [])] +
                        [t["en"]["steps"] + " " + t["en"]["why"] for t in unit.get("tricks", [])] +
                        [c["en"]["back"] for c in unit.get("cards", [])])
    hits = shingles(produced) & src
    return ["copies source wording: " + "; ".join(sorted(hits)[:2])] if len(hits) > 2 else []


def solver(unit, blind_answer):
    p = []
    for i, q in enumerate(unit.get("questions", []), 1):
        try:
            got = blind_answer(q["en"])
        except Exception as e:  # model errors hold the unit rather than pass it
            p.append(f"Q{i}: independent check failed to run ({e.__class__.__name__})")
            continue
        if got != q["answer"]:
            p.append(f"Q{i}: an independent solver chose option {0 if got is None else got + 1}, key says {q['answer'] + 1}")
    return p
