"""Scrolls the open lesson on the phone, collects every visible text, and checks it against the lesson JSON.
usage: python verify.py <lesson.json> <variant-id> <en|hi> [section-id ...]   (section ids: open recap/deeper sections to include)"""
import sys, json, re, time
import ui

def norm(s): return re.sub(r'\s+', ' ', s).strip()

def fmt(x):
    s = str(int(x)) if float(x).is_integer() else ('%.10g' % x)
    return s.replace('-', '−')

def expected(blocks, lang):
    out = []
    for b in blocks:
        L = lambda o: o[lang]
        if b.get('heading'): out.append((b['id'], L(b['heading'])))
        t = b['type']
        if t == 'text': out.append((b['id'], L(b['text'])))
        elif t == 'steps': out += [(b['id'], L(i)) for i in b['items']]
        elif t == 'calc':
            for ln in b['lines']: out += [(b['id'], L(ln['label'])), (b['id'], ln['expr']), (b['id'], f"= {fmt(ln['result'])}")]
        elif t == 'table': out += [(b['id'], L(c)) for row in [b['columns']] + b['rows'] for c in row]
        elif t == 'image': out += [(b['id'], L(b['caption']))] if b.get('caption') else []
        elif t == 'prediction': out += [(b['id'], L(b['prompt']))] + [(b['id'], L(c['text'])) for c in b['choices']]
        elif t in ('recap_offer', 'deeper_offer'): out.append((b['id'], L(b['text'])))
        elif t == 'interaction': out.append((b['id'], L(b['instructions'])))
    return out

def collect(max_scrolls=40):
    seen, stale = [], 0
    for _ in range(4): ui.adb('shell', 'input', 'swipe', '540', '700', '540', '2000', '200'); time.sleep(0.3)
    time.sleep(0.8)
    for _ in range(max_scrolls):
        new = 0
        for n in ui.nodes():
            t = norm(ui.label(n))
            if t and t not in seen: seen.append(t); new += 1
        # Worked examples reveal step by step: open them fully so every line can be checked.
        reveal = [n for n in ui.nodes() if ui.label(n) in ('Show all', 'सब दिखाएँ')]
        if reveal:
            ui.adb('shell', 'input', 'tap', str(reveal[0]['cx']), str(reveal[0]['cy'])); time.sleep(0.8); stale = 0; continue
        stale = stale + 1 if new == 0 else 0
        if stale >= 2: break
        ui.adb('shell', 'input', 'swipe', '540', '1900', '540', '900', '400'); time.sleep(0.9)
    return seen

if __name__ == '__main__':
    path, variant, lang, *sections = sys.argv[1:]
    pkg = json.load(open(path, encoding='utf-8'))
    blocks = next(v for v in pkg['variants'] if v['id'] == variant)['blocks']
    for s in sections:
        blocks = blocks + next(x for x in pkg.get('recaps', []) + pkg.get('deeper', []) if x['id'] == s)['blocks']
    want = expected(blocks, lang) + [('label', pkg['demo_label'][lang]), ('title', pkg['title'][lang]), ('outcome', pkg['outcome'][lang])]
    seen = collect()
    blob = ' ␞ '.join(seen)
    missing = [(bid, w) for bid, w in want if norm(w) not in blob]
    ids_seen = {t[6:] for t in seen if t.startswith('block ')}
    ids_missing = [b['id'] for b in next(v for v in pkg['variants'] if v['id'] == variant)['blocks'] if b['id'] not in ids_seen]
    print(f"{pkg['concept_id']} [{lang}] {variant}{' +' + '+'.join(sections) if sections else ''}: {len(want) - len(missing)}/{len(want)} texts shown; "
          f"block ids missing {ids_missing or 'none'}; {len(seen)} distinct screen texts")
    for bid, w in missing[:10]: print('   MISSING', bid, '|', w[:110])
    sys.exit(1 if missing or ids_missing else 0)
