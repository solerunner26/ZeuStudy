"""Opens each lesson from Learn -> subject, then checks every language x explanation on the phone.
usage: python matrix.py <pkg-dir>"""
import sys, json, time, subprocess
import ui, verify

LESSONS = [('lessons/q-026/lesson.json', ['Quant', 'गणित', 'क्वांट']), ('lessons/cpu-cache/lesson.json', ['Computer Awareness', 'कंप्यूटर जागरूकता'])]

def tap(text, nth=0, desc=False):
    hits = [n for n in ui.nodes() if text in (n['desc'] if desc else ui.label(n))]
    if len(hits) <= nth: raise SystemExit(f'NOT FOUND: {text}')
    ui.adb('shell', 'input', 'tap', str(hits[nth]['cx']), str(hits[nth]['cy'])); time.sleep(1.3)

def scroll_to(texts, tries=12):
    texts = [texts] if isinstance(texts, str) else texts
    for _ in range(tries):
        for n in ui.nodes():
            for t in texts:
                if ui.label(n) == t or (len(t) > 12 and t in ui.label(n)): return t
        ui.adb('shell', 'input', 'swipe', '540', '1800', '540', '1000', '400'); time.sleep(0.8)
    raise SystemExit(f'NOT FOUND after scrolling: {texts}')

def top():
    for _ in range(5): ui.adb('shell', 'input', 'swipe', '540', '700', '540', '2000', '200'); time.sleep(0.3)
    time.sleep(0.6)

def open_lesson(titles, subject):
    ui.adb('shell', 'am', 'start', '-n', 'org.zeustudy.app.dev/org.zeustudy.app.MainActivity'); time.sleep(2)
    for _ in range(4): ui.adb('shell', 'input', 'keyevent', '4'); time.sleep(0.5)   # back to the home tab
    ui.adb('shell', 'am', 'start', '-n', 'org.zeustudy.app.dev/org.zeustudy.app.MainActivity'); time.sleep(2)
    tap(scroll_to(['Learn', 'सीखें'])); tap(scroll_to(subject)); tap(scroll_to(titles))

if __name__ == '__main__':
    root = sys.argv[1]
    only = sys.argv[2] if len(sys.argv) > 2 else None
    fails = 0
    for path, subject in LESSONS:
        pkg = json.load(open(f'{root}/{path}', encoding='utf-8'))
        if only and pkg['concept_id'] != only: continue
        open_lesson([pkg['title']['en'], pkg['title']['hi']], subject)
        for lang in ('en', 'hi'):
            for v in pkg['variants']:
                top()
                tap('EN' if lang == 'en' else 'हिं')
                tap(v['label'][lang])
                r = subprocess.run([sys.executable, 'verify.py', f'{root}/{path}', v['id'], lang], capture_output=True, text=True, encoding='utf-8')
                print(r.stdout.strip()); fails += r.returncode != 0
    print(f'\nmatrix: {fails} failing combination(s)')
    sys.exit(1 if fails else 0)
