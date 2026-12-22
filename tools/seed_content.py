"""Build the seed syllabus (content/catalog.json) and seed lesson units (content/seed/units.json).

The syllabus is only a seed: once the cloud CMS is running, the owner edits exams, subjects and
chapters there and every published manifest carries the current catalog to the app.

Usage:  python -I tools/seed_content.py --pilot-pack <path to pilot pack.json>
"""
import argparse
import collections
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
B, S, C, I = "banking", "ssc", "ssc_cgl", "icar_pg"
ALL_GOV = [B, S, C]

EXAMS = [
    {"id": B, "en": "Banking", "hi": "बैंकिंग", "detail_en": "SBI and IBPS PO and Clerk",
     "detail_hi": "SBI और IBPS PO व क्लर्क",
     "mock": {"questions": 25, "minutes": 15, "plus": 1, "minus": 0.25}},
    {"id": S, "en": "SSC", "hi": "SSC", "detail_en": "CHSL, MTS, GD and Selection Posts",
     "detail_hi": "CHSL, MTS, GD और सिलेक्शन पोस्ट",
     "mock": {"questions": 25, "minutes": 15, "plus": 2, "minus": 0.5}},
    {"id": C, "en": "SSC CGL", "hi": "SSC CGL", "detail_en": "Combined Graduate Level, Tier 1 and 2",
     "detail_hi": "कंबाइंड ग्रेजुएट लेवल, टियर 1 और 2",
     "mock": {"questions": 25, "minutes": 15, "plus": 2, "minus": 0.5}},
    {"id": I, "en": "ICAR (PG)", "hi": "ICAR (PG)", "detail_en": "AIEEA PG agricultural sciences",
     "detail_hi": "AIEEA PG कृषि विज्ञान",
     "mock": {"questions": 25, "minutes": 25, "plus": 4, "minus": 1}},
]

SUBJECTS = [
    ("english", "English", "अंग्रेज़ी", "Aa", "pink"),
    ("quant", "Quant", "गणित", "%", "teal"),
    ("di", "Data Interpretation", "डेटा विश्लेषण", "▥", "teal"),
    ("reasoning", "Reasoning", "तर्कशक्ति", "⇄", "amber"),
    ("ga", "General Awareness", "सामान्य जागरूकता", "◎", "blue"),
    ("gk", "General Knowledge", "सामान्य ज्ञान", "✦", "blue"),
    ("icar_crop", "Crop Science", "फसल विज्ञान", "❀", "green"),
    ("icar_protect", "Plant Protection", "पौध संरक्षण", "✚", "green"),
    ("icar_soil", "Soil Science", "मृदा विज्ञान", "◒", "amber"),
    ("icar_hort", "Horticulture", "बागवानी", "✿", "pink"),
    ("icar_social", "Agri Economics & Extension", "कृषि अर्थशास्त्र व प्रसार", "₹", "blue"),
    ("icar_basic", "Basic Sciences", "मूल विज्ञान", "⚗", "teal"),
]

# (chapter id, subject, English, Hindi, exams, [pilot topics mapped into this chapter])
CHAPTERS = [
    ("number_system", "quant", "Number system", "संख्या पद्धति", ALL_GOV, []),
    ("simplification", "quant", "Simplification and approximation", "सरलीकरण और सन्निकटन", ALL_GOV, []),
    ("percentage", "quant", "Percentage", "प्रतिशत", ALL_GOV, ["Percentage growth"]),
    ("profit_loss", "quant", "Profit, loss and discount", "लाभ, हानि और छूट", ALL_GOV,
     ["Discount", "Cost and profit", "Fixed and variable cost"]),
    ("ratio", "quant", "Ratio and proportion", "अनुपात और समानुपात", ALL_GOV, ["Ratio shares"]),
    ("average", "quant", "Average", "औसत", ALL_GOV, ["Missing average term"]),
    ("interest", "quant", "Simple and compound interest", "साधारण और चक्रवृद्धि ब्याज", ALL_GOV,
     ["Simple interest", "Compound growth"]),
    ("time_distance", "quant", "Speed, time and distance", "चाल, समय और दूरी", ALL_GOV, ["Distance and time"]),
    ("time_work", "quant", "Time and work", "समय और कार्य", ALL_GOV, ["Combined work"]),
    ("mixtures", "quant", "Mixtures and alligation", "मिश्रण और एलिगेशन", ALL_GOV, ["Dilution"]),
    ("mensuration", "quant", "Mensuration", "क्षेत्रमिति", ALL_GOV, ["Rectangle dimensions"]),
    ("lcm_hcf", "quant", "LCM and HCF", "लघुत्तम और महत्तम", ALL_GOV, ["Common multiples"]),
    ("partnership", "quant", "Partnership", "साझेदारी", ALL_GOV, []),
    ("permutation", "quant", "Permutation and combination", "क्रमचय और संचय", [B, C], []),
    ("probability", "quant", "Probability", "प्रायिकता", [B, C], ["Simple probability"]),
    ("ages", "quant", "Problems on ages", "आयु संबंधी प्रश्न", ALL_GOV, ["Age difference"]),
    ("quadratic", "quant", "Quadratic equations", "द्विघात समीकरण", [B], []),
    ("number_series", "quant", "Number series", "संख्या श्रृंखला", [B], []),
    ("algebra", "quant", "Algebra", "बीजगणित", [S, C], []),
    ("geometry", "quant", "Geometry", "ज्यामिति", [S, C], []),
    ("trigonometry", "quant", "Trigonometry", "त्रिकोणमिति", [S, C], []),
    ("di_tables", "di", "Tables", "तालिका", [B, C],
     ["Select relevant rows", "Range of values", "Mean per day", "Part of a total", "Residual category",
      "Pooled success rate", "Revenue from units", "Net flow", "Weighted totals"]),
    ("di_bars", "di", "Bar and line graphs", "बार और रेखा ग्राफ़", [B, C],
     ["Growth from a base", "Ratios across rows", "Chart scale"]),
    ("di_pie", "di", "Pie charts", "पाई चार्ट", [B, C], ["Pie sector angle"]),
    ("di_stats", "di", "Statistics", "सांख्यिकी", [C], ["Frequency intervals", "Median"]),
    ("di_caselet", "di", "Caselets", "केसलेट", [B], []),
    ("data_sufficiency", "di", "Data sufficiency", "डेटा पर्याप्तता", [B], []),
    ("agreement", "english", "Subject-verb agreement", "कर्ता-क्रिया सामंजस्य", ALL_GOV,
     ["Subject agreement", "Each and every", "Agreement after alternatives"]),
    ("articles_nouns", "english", "Articles and nouns", "आर्टिकल और संज्ञा", ALL_GOV,
     ["Sound before spelling", "Mass nouns"]),
    ("tenses", "english", "Tenses", "काल", ALL_GOV, ["Simple past", "Since and for", "Past perfect"]),
    ("modals_voice", "english", "Modals and voice", "मोडल और वाच्य", ALL_GOV, ["Modal verbs", "Passive voice"]),
    ("pronouns", "english", "Pronouns", "सर्वनाम", ALL_GOV, ["Pronoun case", "Relative possession"]),
    ("comparison", "english", "Adjectives, adverbs and comparison", "विशेषण, क्रियाविशेषण और तुलना", ALL_GOV,
     ["Comparative forms", "Equality", "Frequency adverbs"]),
    ("verbals", "english", "Gerunds and infinitives", "गेरुन्ड और इनफिनिटिव", ALL_GOV, ["Gerunds", "Infinitives"]),
    ("prepositions", "english", "Prepositions and phrasal verbs", "प्रीपोज़िशन और फ्रेज़ल वर्ब", ALL_GOV,
     ["Time prepositions", "Phrasal verbs"]),
    ("conditionals", "english", "Conditionals", "शर्तवाचक वाक्य", ALL_GOV, ["Real conditions", "Impossible past"]),
    ("vocabulary", "english", "Vocabulary in context", "संदर्भ में शब्दावली", ALL_GOV,
     ["Contrast clues", "Context clues", "Common confusions"]),
    ("sentence", "english", "Sentence structure", "वाक्य संरचना", ALL_GOV,
     ["Cause and effect", "Parallel structure", "Embedded questions"]),
    ("reading", "english", "Reading comprehension", "अपठित गद्यांश", ALL_GOV,
     ["Reference in context", "Reading for detail", "Evidence and inference"]),
    ("idioms", "english", "Idioms and one-word substitution", "मुहावरे और एक शब्द", [S, C], []),
    ("series", "reasoning", "Series", "श्रृंखला", ALL_GOV, ["Number gaps", "Letter steps", "Number properties"]),
    ("ranking", "reasoning", "Order and ranking", "क्रम और रैंकिंग", ALL_GOV, ["Queue rank", "Score order"]),
    ("direction", "reasoning", "Direction sense", "दिशा ज्ञान", ALL_GOV, ["Turns"]),
    ("calendar", "reasoning", "Calendar and clock", "कैलेंडर और घड़ी", [S, C], ["Calendar"]),
    ("coding", "reasoning", "Coding-decoding", "कोडिंग-डिकोडिंग", ALL_GOV, ["Letter code"]),
    ("venn", "reasoning", "Venn diagrams and sets", "वेन आरेख", ALL_GOV, ["Overlapping groups"]),
    ("input_output", "reasoning", "Input-output", "इनपुट-आउटपुट", [B], ["Input output"]),
    ("puzzles", "reasoning", "Puzzles and seating", "पहेली और बैठक व्यवस्था", [B], []),
    ("syllogism", "reasoning", "Syllogism", "न्याय निगमन", ALL_GOV, []),
    ("inequality", "reasoning", "Inequality", "असमानता", [B], []),
    ("blood_relation", "reasoning", "Blood relations", "रक्त संबंध", ALL_GOV, []),
    ("analogy", "reasoning", "Analogy and classification", "सादृश्य और वर्गीकरण", [S, C], []),
    ("polity", "ga", "Indian polity", "भारतीय राजव्यवस्था", ALL_GOV,
     ["Equality", "Liberty", "Education and exploitation", "Religious freedom", "Constitutional remedies",
      "Public responsibility", "The two Houses", "Presiding officers", "Legislative powers", "Local governance",
      "Independent institutions", "Audit and law"]),
    ("economy", "ga", "Economy and budget", "अर्थव्यवस्था और बजट", ALL_GOV,
     ["Public funds", "Budget procedure", "Income labels", "Government receipts", "Government expenditure",
      "Tax incidence", "Budget balances", "Deficit measures", "Non-tax revenue"]),
    ("banking_awareness", "ga", "Banking and financial awareness", "बैंकिंग और वित्तीय जागरूकता", [B],
     ["Central banking", "Institutional customers", "Payment processing", "Reserve rules", "Deposit protection",
      "Eligible deposits", "Securities markets", "Ownership or lending", "Interest adjustment"]),
    ("current_affairs", "ga", "Current affairs", "समसामयिकी", ALL_GOV, []),
    ("schemes", "ga", "Government schemes", "सरकारी योजनाएँ", ALL_GOV, []),
    ("geography", "gk", "Geography of India", "भारत का भूगोल", ALL_GOV,
     ["Himalayan belts", "Foothill drainage", "Floodplain soil", "Edges of the plateau", "Coastal plains",
      "Indian islands"]),
    ("history_culture", "gk", "History, art and culture", "इतिहास, कला और संस्कृति", [S, C],
     ["Monuments of Agra", "Rock-cut heritage", "Sculpted chariots", "Buddhist sites", "Reading structures"]),
    ("space", "gk", "Solar system and space", "सौरमंडल और अंतरिक्ष", [S, C],
     ["Heat and distance", "Rocky neighbours", "Gas giants", "Ice giants", "Small bodies"]),
    ("chemistry", "gk", "Everyday chemistry", "दैनिक रसायन", [S, C],
     ["Alkali metals", "Precious metals", "Everyday metals", "Less obvious symbols"]),
    ("physics_units", "gk", "Physics and SI units", "भौतिकी और SI मात्रक", [S, C],
     ["Base measurements", "Time and cycles", "Mechanical load", "Energy and rate", "Current and charge",
      "Circuit readings", "Light on a desk", "Temperature and substance", "Magnetic measurements",
      "Radiation quantities"]),
    ("biology", "gk", "Biology", "जीव विज्ञान", [S, C], []),
    # ICAR (PG): seed chapters. Check them against the current NTA notification in the CMS.
    ("agronomy", "icar_crop", "Agronomy", "सस्य विज्ञान", [I], []),
    ("genetics_breeding", "icar_crop", "Genetics and plant breeding", "आनुवंशिकी और पादप प्रजनन", [I], []),
    ("crop_physiology", "icar_crop", "Crop physiology", "फसल शरीर क्रिया विज्ञान", [I], []),
    ("seed_science", "icar_crop", "Seed science and technology", "बीज विज्ञान", [I], []),
    ("entomology", "icar_protect", "Entomology", "कीट विज्ञान", [I], []),
    ("plant_pathology", "icar_protect", "Plant pathology", "पादप रोग विज्ञान", [I], []),
    ("nematology", "icar_protect", "Nematology", "सूत्रकृमि विज्ञान", [I], []),
    ("soil_fertility", "icar_soil", "Soil fertility and nutrient management", "मृदा उर्वरता", [I], []),
    ("soil_physics_chem", "icar_soil", "Soil physics and chemistry", "मृदा भौतिकी व रसायन", [I], []),
    ("water_management", "icar_soil", "Irrigation and water management", "सिंचाई और जल प्रबंधन", [I], []),
    ("fruit_science", "icar_hort", "Fruit science", "फल विज्ञान", [I], []),
    ("vegetable_science", "icar_hort", "Vegetable science", "सब्ज़ी विज्ञान", [I], []),
    ("floriculture", "icar_hort", "Floriculture and landscaping", "पुष्प विज्ञान", [I], []),
    ("agri_economics", "icar_social", "Agricultural economics", "कृषि अर्थशास्त्र", [I], []),
    ("agri_extension", "icar_social", "Agricultural extension", "कृषि प्रसार", [I], []),
    ("agri_statistics", "icar_social", "Agricultural statistics", "कृषि सांख्यिकी", [I], []),
    ("biochemistry", "icar_basic", "Biochemistry", "जैव रसायन", [I], []),
    ("microbiology", "icar_basic", "Agricultural microbiology", "कृषि सूक्ष्मजीव विज्ञान", [I], []),
    ("plant_biotech", "icar_basic", "Plant biotechnology", "पादप जैव प्रौद्योगिकी", [I], []),
]

PILOT_SUBJECT = {"Maths": "quant", "DI": "di", "English": "english", "Reasoning": "reasoning",
                 "GA": "ga", "GK": "gk"}


def slug(s):
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")


def catalog():
    exam_subjects = collections.defaultdict(list)
    chapters = []
    for order, (cid, subject, en, hi, exams, _) in enumerate(CHAPTERS, 1):
        chapters.append({"id": cid, "subject": subject, "en": en, "hi": hi, "exams": exams, "order": order})
        for e in exams:
            if subject not in exam_subjects[e]:
                exam_subjects[e].append(subject)
    exams = [dict(e, order=n, subjects=exam_subjects[e["id"]]) for n, e in enumerate(EXAMS, 1)]
    subjects = [{"id": i, "en": en, "hi": hi, "glyph": g, "tone": t, "order": n}
                for n, (i, en, hi, g, t) in enumerate(SUBJECTS, 1)]
    return {"format": 2, "version": 1, "exams": exams, "subjects": subjects, "chapters": chapters}


def lines(text):
    return [x.strip() for x in text.split("\n") if x.strip()]


def units_from_pilot(pack_path):
    items = json.loads(Path(pack_path).read_text(encoding="utf8"))["items"]
    chapter_of = {(subj, t): cid for cid, subj, _, _, _, topics in CHAPTERS for t in topics}
    groups = collections.defaultdict(list)
    for item in items:
        groups[(item["subject"], item["topic"])].append(item)
    units = []
    order = collections.Counter()
    for (psubj, topic), variants in sorted(groups.items(), key=lambda kv: min(i["day"] for i in kv[1])):
        subject = PILOT_SUBJECT[psubj]
        chapter = chapter_of[(subject, topic)]
        variants.sort(key=lambda i: (i["day"], i["id"]))
        lead = variants[0]
        order[subject] += 1

        def text(lang):
            w = lead[lang]
            return {"title": w["title"], "idea": w["lesson"], "example": lines(w["example"])}

        questions = []
        for v in variants:
            q = {"id": v["id"], "answer": v["answer"]}
            for lang in ("en", "hi"):
                w = v[lang]
                q[lang] = {"stem": w["question"], "options": w["options"], "why": w["why"],
                           "alternate": w["alternate"], "hint": w["lesson"]}
            if "visual" in v:
                vis = v["visual"]
                # The chart carries the data: drop "Label: value" lines that would repeat it in the question text,
                # and write labels as "A (min)" rather than "A · min".
                for lang in ("en", "hi"):
                    repeated = {f"{label}: {value}" for label, value in zip(vis[lang], vis["values"])}
                    q[lang]["stem"] = "\n".join(l for l in q[lang]["stem"].split("\n") if l.strip() not in repeated).strip()
                label = lambda s: re.sub(r"^(.*?) · (.*)$", r"\1 (\2)", s)
                q["visual"] = {"type": "bar", "values": vis["values"], "en": [label(s) for s in vis["en"]], "hi": [label(s) for s in vis["hi"]]}
            questions.append(q)
        units.append({"id": f"u-{subject}-{slug(topic)}", "version": 1, "subject": subject, "chapter": chapter,
                      "order": order[subject], "en": text("en"), "hi": text("hi"), "questions": questions,
                      "source": {"label": "ZeuStudy verified bank 1", "rights": "own"}})
    return units


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--pilot-pack", required=True)
    args = ap.parse_args()
    cat = catalog()
    units = units_from_pilot(args.pilot_pack)
    known = {c["id"] for c in cat["chapters"]}
    assert all(u["chapter"] in known for u in units)
    out = ROOT / "content"
    (out / "seed").mkdir(parents=True, exist_ok=True)
    (out / "catalog.json").write_text(json.dumps(cat, ensure_ascii=False, indent=1), encoding="utf8")
    (out / "seed" / "units.json").write_text(json.dumps(units, ensure_ascii=False, indent=1), encoding="utf8")
    per = collections.Counter(u["subject"] for u in units)
    print(f"catalog: {len(cat['exams'])} exams, {len(cat['subjects'])} subjects, {len(cat['chapters'])} chapters")
    print(f"units: {len(units)} {dict(per)}; questions: {sum(len(u['questions']) for u in units)}")


if __name__ == "__main__":
    main()
