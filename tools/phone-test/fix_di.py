"""Fix DI questions whose chart data is also typed into the question text.
Removes the 'Label: value' lines that repeat the chart, and turns 'A · min' labels into 'A (min)'.
Usage: python fix_di.py <in di.json> <out units.json>   (writes the corrected units, prints a summary)"""
import json, sys, re

src, out = sys.argv[1], sys.argv[2]
d = json.load(open(src, encoding='utf-8'))
nums = lambda s: sorted(re.findall(r'\d+(?:\.\d+)?', s))
changed = 0
for u in d['units']:
    for q in u['questions']:
        v = q.get('visual')
        if not v: continue
        for lang in ('en', 'hi'):
            stem = q[lang]['stem']
            data_lines = {f"{label}: {value:g}" if isinstance(value, float) else f"{label}: {value}" for label, value in zip(v[lang], v['values'])}
            data_lines |= {f"{label}: {value}" for label, value in zip(v[lang], v['values'])}
            kept = [ln for ln in stem.split('\n') if ln.strip() not in data_lines]
            assert kept, f"{q['id']} {lang}: nothing left"
            q[lang]['stem'] = '\n'.join(kept).strip()
        for lang in ('en', 'hi'):
            v[lang] = [re.sub(r'^(.*?) · (.*)$', r'\1 (\2)', l) for l in v[lang]]
        assert nums(q['en']['stem']) == nums(q['hi']['stem']), q['id']
        changed += 1
json.dump(d['units'], open(out, 'w', encoding='utf-8'), ensure_ascii=False)
q = d['units'][0]['questions'][0]
print(f'{changed} questions fixed; example {q["id"]}: stem={q["en"]["stem"]!r}; labels={q["visual"]["en"]}')
