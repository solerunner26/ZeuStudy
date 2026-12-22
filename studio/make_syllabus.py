"""python studio/make_syllabus.py
Links the master concept list to the app's chapters and writes cloud/public/admin/syllabus.json for the Create page.
A concept without a chapter in the app is reported here and left out. Edit MAP when chapters change."""
import csv
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ALL = range(1, 100)
# family -> {chapter: concept numbers inside that family}
MAP = {
    "Number foundations": {"number_system": [1, 2, 4, 5, 6, 8, 9, 13], "lcm_hcf": [4, 5, 7], "simplification": [3, 10, 11, 12, 14, 15, 16, 17, 18]},
    "Arithmetic extensions": {"number_system": [1], "mensuration": [2], "ratio": [3]},
    "Proportional arithmetic": {"ratio": [1, 2, 3, 15], "percentage": range(4, 11), "average": [11, 12, 13], "ages": [14], "mixtures": [16, 17, 18]},
    "Commercial arithmetic": {"profit_loss": range(1, 5), "interest": range(5, 10)},
    "Work and motion": {"time_work": range(1, 5), "time_distance": range(5, 11)},
    "Algebra": {"algebra": [1, 2, 3, 4, 5, 8], "quadratic": [6, 7], "number_series": [9, 10]},
    "Geometry": {"geometry": ALL}, "Mensuration": {"mensuration": ALL}, "Trigonometry": {"trigonometry": ALL},
    "Elementary statistics and probability": {"di_stats": [1, 2], "probability": range(3, 10)},
    "Reading representations": {"di_tables": [1, 11], "di_bars": [2, 3, 5, 6, 7, 8], "di_pie": [4], "di_caselet": [9, 10]},
    "Drawing quantitative conclusions": {"di_bars": [1, 4, 9, 11], "di_tables": [2, 6, 8], "di_pie": [3], "di_stats": [5, 7], "di_caselet": [10]},
    "Classification and patterns": {"analogy": range(1, 7), "series": range(7, 11), "coding": range(11, 15)},
    "Additional reasoning patterns": {"series": [1], "coding": [2], "puzzles": [3]},
    "Relationships and constraints": {"direction": [1, 2], "blood_relation": [3], "ranking": [4], "puzzles": range(5, 12), "input_output": [12], "calendar": [13]},
    "Deduction and judgment": {"venn": [1], "syllogism": [2], "inequality": [3]},
    "Grammar": {"sentence": [1, 8, 14, 16, 17, 18, 21], "articles_nouns": [2, 4], "pronouns": [3], "comparison": [5, 6], "prepositions": [7], "tenses": [9, 10],
                "agreement": [11], "modals_voice": [12, 19, 20], "verbals": [13], "conditionals": [15]},
    "Vocabulary and usage": {"vocabulary": [1, 2, 3, 4, 5, 6, 7, 10, 12, 13], "idioms": [8, 11], "prepositions": [9]},
    "Reading and editing": {"sentence": [1, 2, 3, 5], "reading": [4, *range(6, 15)]},
    "Ancient and medieval India": {"history_culture": ALL}, "Modern India": {"history_culture": ALL}, "Art and culture": {"history_culture": ALL},
    "Geography": {"geography": ALL}, "Polity and governance": {"polity": ALL}, "Economics foundations": {"economy": ALL},
    "Physics and chemistry": {"physics_units": range(1, 10), "chemistry": range(10, 17)}, "Biology and environment": {"biology": ALL},
    "Static reference literacy": {"current_affairs": ALL}, "Additional static reference": {"geography": [1, 6, 7], "space": [4], "current_affairs": [2, 3, 5]},
    "Banking foundations": {"banking_awareness": ALL}, "Financial and payments literacy": {"banking_awareness": range(1, 13), "economy": [13, 14]},
    "Dated awareness feeds": {"schemes": [2], "current_affairs": [1, *range(3, 14)]},
}

rows = list(csv.DictReader(open(ROOT / "ZeuStudy-Master-Concept-Catalog-v0.1/MASTER-CONCEPTS.csv", encoding="utf-8-sig")))
chapters = {c["id"] for c in json.loads((ROOT / "app/src/main/assets/content/catalog.json").read_text(encoding="utf8"))["chapters"]}
out, seen, left = {}, {}, {}
for r in rows:
    fam = r["topic_family"]
    n = seen[fam] = seen.get(fam, 0) + 1
    homes = [c for c, nums in MAP.get(fam, {}).items() if n in nums]
    for c in homes:
        if c not in chapters:
            raise SystemExit(f"{c} is not a chapter in the app")
        out.setdefault(c, []).append(r["concept"])
    if not homes:
        left.setdefault(f"{r['subject']}: {fam}", []).append(r["concept"])
(ROOT / "cloud/public/admin/syllabus.json").write_text(json.dumps(out, ensure_ascii=False, indent=1), encoding="utf8", newline="\n")
print(f"{len(rows) - sum(map(len, left.values()))} of {len(rows)} concepts linked to {len(out)} chapters")
for k, v in left.items():
    print(f"  no chapter in the app: {k} ({len(v)})")
print("  chapters without concepts:", ", ".join(sorted(chapters - set(out))))
