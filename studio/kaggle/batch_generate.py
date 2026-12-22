"""One batch job: job.json in, results.json out. Runs on any free GPU notebook (Kaggle T4 x2, Colab T4) or any GPU PC.

It writes the seven days one by one and saves after each, so a session that stops early continues where it left off.
Nothing it writes is trusted: `weekpack.py import` + `weekpack.py build` check every quote against the PDF on the laptop.

  python batch_generate.py --job job.json --out results.json
  python batch_generate.py --job job.json --out results.json --fake    no model: proves the plumbing only
"""
import argparse
import json
import os
import re
import time
from pathlib import Path

MODEL = os.environ.get("ZEU_MODEL", "Qwen/Qwen3-8B")  # any open chat model that fits the GPU; check its licence first
TRIES = 3
LIMIT_HOURS = float(os.environ.get("ZEU_HOURS", "8"))  # stop well before the 12-hour session limit


def find(name):
    """Kaggle mounts datasets under /kaggle/input/<dataset>/."""
    for base in (Path("."), Path("/kaggle/input")):
        hit = next(iter(sorted(base.rglob(name))), None) if base.exists() else None
        if hit:
            return hit
    raise SystemExit(f"{name} not found")


def prompt(job, day):
    pages = "\n\n".join(f"[PAGE {n}]\n{job['pages'][str(n)]['text']}" for n in day["pages"])
    return (f"{job['contract']}\n\nPack: {job['title'][0]}. This is day {day['day']} of {len(job['days'])}. "
            f"Allowed pages: {day['pages']}.\n\n<pages>\n{pages}\n</pages>\n\nReturn only the JSON object for day {day['day']}.")


def parse(text):
    text = re.sub(r"<think>.*?</think>", "", text, flags=re.S)
    a, b = text.find("{"), text.rfind("}")
    if a < 0 or b <= a:
        raise ValueError("no JSON object")
    return json.loads(text[a:b + 1])


def quick_check(job, day, out):
    """Cheap checks here save a round trip. The real gate runs on the laptop."""
    squash = lambda s: re.sub(r"[\W_]+", "", str(s).lower())
    flat = {n: squash(job["pages"][str(n)]["text"]) for n in day["pages"]}
    problems = [f"missing {k}" for k in ("title", "idea", "idea_src", "example", "summary", "activity") if not out.get(k)]
    quotes = list(out.get("idea_src") or [])
    quotes += [f[2:4] for e in out.get("entities") or [] for f in e.get("facts", {}).values()]
    quotes += [x.get("src") for k in ("questions", "templates") for x in out.get(k) or []]
    for q in quotes:
        if not q or len(q) != 2 or q[0] not in flat or squash(q[1]) not in flat[q[0]]:
            problems.append(f"quote not on the page: {q}")
    return problems


def load_model():
    import torch
    from transformers import AutoModelForCausalLM, AutoTokenizer
    if not torch.cuda.is_available():
        raise SystemExit("No GPU in this session. Turn the accelerator on, or use another runner.")
    tok = AutoTokenizer.from_pretrained(MODEL)
    model = AutoModelForCausalLM.from_pretrained(MODEL, torch_dtype=torch.float16, device_map="auto")

    def ask(messages):
        ids = tok.apply_chat_template(messages, add_generation_prompt=True, return_tensors="pt").to(model.device)
        with torch.no_grad():
            out = model.generate(ids, max_new_tokens=9000, do_sample=True, temperature=0.4, top_p=0.9)
        return tok.decode(out[0][ids.shape[1]:], skip_special_tokens=True)
    return ask


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--job")
    ap.add_argument("--out", default="/kaggle/working/results.json" if Path("/kaggle/working").exists() else "results.json")
    ap.add_argument("--fake", action="store_true")
    a, _ = ap.parse_known_args()
    job = json.loads(Path(a.job or find("job.json")).read_text(encoding="utf8"))
    out = Path(a.out)
    res = json.loads(out.read_text(encoding="utf8")) if out.exists() else {"job": job["id"], "generator": "fake (no model)" if a.fake else MODEL, "days": []}
    if res["job"] != job["id"]:
        raise SystemExit("results.json belongs to another job")
    done = {d["day"] for d in res["days"]}
    started, ask = time.time(), None
    for day in job["days"]:
        if day["day"] in done:
            continue
        if time.time() - started > LIMIT_HOURS * 3600:
            print("Time limit reached. Run again to continue.")
            break
        if a.fake:
            made = {"day": day["day"], "fake": True}
        else:
            ask = ask or load_model()
            messages, made = [{"role": "user", "content": prompt(job, day)}], None
            for attempt in range(TRIES):
                text = ask(messages)
                try:
                    made = parse(text)
                    made["day"] = day["day"]
                    problems = quick_check(job, day, made)
                except (ValueError, AttributeError, TypeError) as e:
                    problems = [f"not valid: {e}"]
                if not problems:
                    break
                print(f"day {day['day']} try {attempt + 1}: {problems[:4]}")
                messages = messages[:1] + [{"role": "assistant", "content": text}, {"role": "user", "content": "Fix these and return the whole JSON again:\n" + "\n".join(problems[:20])}]
            if made is None:
                continue
        res["days"].append(made)
        out.write_text(json.dumps(res, ensure_ascii=False, indent=1), encoding="utf8")
        print(f"day {day['day']} saved ({time.time() - started:.0f} s)")
    print(f"{len(res['days'])} of {len(job['days'])} days in {out}")


if __name__ == "__main__":
    main()
