"""One seven-day pack on a Colab GPU, written the same way the live portal writes it.

Same prompt (job.json carries the server's exact system text and first message), same order (plan, then Day 1-7),
same checks (check.mjs is the portal's own check code), same repair: up to 2 fix requests per day.
The days are saved after each step, so a session that stops can run again and continue.

  python colab_generate.py --job job.json --out out [--model Qwen/Qwen3-14B-AWQ]
  python colab_generate.py --job job.json --out out --fake      no model: tests the plumbing only

Output: out/plan.txt, out/day1.json ... out/day7.json, out/report.json. Load the day files into the portal's
Content > Create ("Day files from the AI tool") together with the same PDF, and press Check.
"""
import argparse
import json
import subprocess
import sys
import time
from pathlib import Path

TRIES = 3
DAYS = 7


def objects_in(text):
    """Every complete top-level {...} in a reply, like the portal's objectsIn()."""
    out, depth, start, quoted, skip = [], 0, 0, False, False
    for i, c in enumerate(text):
        if skip:
            skip = False
            continue
        if quoted:
            if c == "\\":
                skip = True
            elif c == '"':
                quoted = False
            continue
        if c == '"' and depth:
            quoted = True
        elif c == "{":
            if depth == 0:
                start = i
            depth += 1
        elif c == "}" and depth:
            depth -= 1
            if depth == 0:
                out.append(text[start:i + 1])
    return out


def read_day(text, n):
    days = []
    for raw in objects_in(text):
        try:
            v = json.loads(raw)
        except json.JSONDecodeError:
            continue
        for d in v.get("days", [v]) if isinstance(v, dict) else []:
            if isinstance(d, dict) and d.get("questions") is not None:
                days.append(d)
    hit = next((d for d in days if d.get("day") == n), None)
    if hit is None and len(days) == 1:
        hit = {**days[0], "day": n}  # right content, wrong number: the portal accepts it too
    return hit


def check(job_file, day, earlier, work):
    (work / "_day.json").write_text(json.dumps(day, ensure_ascii=False), encoding="utf8")
    (work / "_earlier.json").write_text(json.dumps(earlier, ensure_ascii=False), encoding="utf8")
    r = subprocess.run(["node", str(Path(__file__).with_name("check.mjs")), str(job_file), str(work / "_day.json"), str(work / "_earlier.json")],
                       capture_output=True, text=True, encoding="utf8")
    if r.returncode != 0:
        raise SystemExit("check.mjs failed: " + r.stderr[-800:])
    return json.loads(r.stdout)


def fix_request(n, problems):
    return f"Day {n} has these problems:\n" + "\n".join("- " + p for p in problems) + \
        f"\nFix only these, using only the PDF, and send the complete Day {n} JSON again."


def load_model(name, max_len):
    from vllm import LLM, SamplingParams
    llm = LLM(model=name, max_model_len=max_len, gpu_memory_utilization=0.92, enforce_eager=False)
    tok = llm.get_tokenizer()

    def ask(messages, max_tokens):
        # Count from the text: newer tokenizers return a dict from tokenize=True, and len() of that is wrong.
        text = tok.apply_chat_template(messages, tokenize=False, add_generation_prompt=True, **({"enable_thinking": False} if "qwen3" in name.lower() else {}))
        prompt_len = len(tok.encode(text, add_special_tokens=False))
        room = max_len - prompt_len - 64
        if room < 3000:
            raise RuntimeError(f"prompt too long for this model ({prompt_len} tokens); use fewer pages")
        params = SamplingParams(temperature=0.4, top_p=0.9, max_tokens=min(max_tokens, room))
        kwargs = {"chat_template_kwargs": {"enable_thinking": False}} if "qwen3" in name.lower() else {}
        out = llm.chat(messages, params, use_tqdm=False, **kwargs)[0].outputs[0]
        return out.text, out.finish_reason
    return ask


def fake_ask(sample):
    def ask(messages, max_tokens):
        if len(messages) == 2:
            return "Day 1 ... Day 7 plan.", "stop"
        n = int(messages[3]["content"].split()[1])
        d = json.loads(Path(sample).read_text(encoding="utf8"))
        d["day"] = n
        return "```json\n" + json.dumps(d, ensure_ascii=False) + "\n```", "stop"
    return ask


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--job", default="job.json")
    ap.add_argument("--out", default="out")
    ap.add_argument("--model", default="Qwen/Qwen3-14B-AWQ")
    ap.add_argument("--max-len", type=int, default=32768)
    ap.add_argument("--fake", help="a sample day file: no model, tests the plumbing")
    a = ap.parse_args()
    job_file = Path(a.job)
    job = json.loads(job_file.read_text(encoding="utf8"))
    out = Path(a.out)
    out.mkdir(parents=True, exist_ok=True)
    report_file = out / "report.json"
    report = json.loads(report_file.read_text(encoding="utf8")) if report_file.exists() else {"model": a.model, "days": {}}
    ask = fake_ask(a.fake) if a.fake else load_model(a.model, a.max_len)
    system = {"role": "system", "content": job["system"]}
    first = {"role": "user", "content": job["opening"]}

    plan_file = out / "plan.txt"
    if not plan_file.exists():
        t = time.time()
        text, _ = ask([system, first], 4000)
        plan_file.write_text(text.strip(), encoding="utf8")
        print(f"plan written in {time.time() - t:.0f} s")
    plan = plan_file.read_text(encoding="utf8")

    for n in range(1, DAYS + 1):
        day_file = out / f"day{n}.json"
        if str(n) in report["days"]:
            print(f"day {n}: done before, skipped")
            continue
        earlier = [json.loads((out / f"day{k}.json").read_text(encoding="utf8")) for k in range(1, n) if (out / f"day{k}.json").exists()]
        used = [q["q"][0] for d in earlier for q in (d.get("questions") or []) if isinstance(q, dict) and isinstance(q.get("q"), list) and q["q"]]
        ask_day = f"Day {n}" + ("\n\nThese questions were used on earlier days. Do not repeat any of them:\n" + "\n".join("- " + s for s in used) if used else "")
        messages = [system, first, {"role": "assistant", "content": plan}, {"role": "user", "content": ask_day}]
        base, best, t = messages, None, time.time()
        for attempt in range(1, TRIES + 1):
            try:
                text, finish = ask(messages, 14000)
            except Exception as e:  # one failed try must not lose the day: keep the best so far and go on
                print(f"day {n} try {attempt}: the model failed ({str(e)[:160]})")
                if best is None:
                    continue
                messages = base + [{"role": "assistant", "content": best_text}, {"role": "user", "content": fix_request(n, best["problems"][:40]) if best["day"] else f"Send Day {n} again as ONE complete JSON object and nothing else."}]
                continue
            d = read_day(text, n)
            c = check(job_file, d, earlier, out) if d else {"problems": [f"no usable Day {n} JSON" + (" (stopped at the length limit)" if finish == "length" else "")], "look": [], "minutes": 0}
            if best is None or (d and not best["day"]) or (bool(d) == bool(best["day"]) and len(c["problems"]) < len(best["problems"])):
                best, best_text = {"day": d, **c, "tries": attempt}, text
                if d:  # saved at once, so a stop later keeps this day
                    day_file.write_text(json.dumps(d, ensure_ascii=False, indent=1), encoding="utf8")
            print(f"day {n} try {attempt}: {len(c['problems'])} problems")
            if d and not c["problems"]:
                break
            if attempt < TRIES:
                # Only the latest answer and its problems go back, so the request stays inside the model's length.
                messages = base + [{"role": "assistant", "content": text},
                             {"role": "user", "content": fix_request(n, c["problems"][:40]) if d else f"Send Day {n} again as ONE complete JSON object and nothing else."}]
        if best is None:
            best = {"day": None, "problems": ["the model failed on every try"], "look": [], "minutes": 0, "tries": TRIES}
        report["days"][str(n)] = {"problems": best["problems"], "look": best["look"], "minutes": best["minutes"], "tries": best["tries"], "seconds": round(time.time() - t)}
        report_file.write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf8")
    clean = sum(1 for v in report["days"].values() if not v["problems"])
    print(f"\n{clean} of {DAYS} days pass every check. Details: {report_file}")


if __name__ == "__main__":
    sys.exit(main())
