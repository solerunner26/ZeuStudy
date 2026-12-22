"""Exercises the interactive parts of both lessons on the phone (English UI inside the lesson).
usage: python interact.py"""
import sys, re, time
import ui
from matrix import open_lesson, top, tap

results = []
def rec(name, ok, ev=''): results.append(ok); print(f"{'PASS' if ok else 'FAIL'}  {name}" + (f"\n      evidence: {ev}" if ev else ''))
def texts(): return [ui.label(n) for n in ui.nodes() if ui.label(n)]
def has(s): return any(s in t for t in texts())
def find_scroll(s, tries=14, down=True):
    for _ in range(tries):
        if has(s): return True
        ui.adb('shell', 'input', 'swipe', '540', '1800' if down else '900', '540', '1000' if down else '1700', '400'); time.sleep(0.8)
    return False
def within(container_desc, label):
    ns = ui.nodes()
    box = next((n for n in ns if n['desc'] == container_desc), None)
    if not box: return None
    return next((n for n in ns if label in ui.label(n) and box['y1'] <= n['cy'] <= box['y2']), None)
def press(n): ui.adb('shell', 'input', 'tap', str(n['cx']), str(n['cy'])); time.sleep(1.0)
def log_entries(container_desc):
    ns = ui.nodes(); box = next((n for n in ns if n['desc'] == container_desc), None)
    if not box: return []
    return [ui.label(n) for n in ns if re.match(r'^\d+\. ', ui.label(n)) and box['y1'] <= n['cy'] <= box['y2']]

# ---------------- Q-026 ----------------
open_lesson(['Successive percentage change', 'क्रमिक प्रतिशत बदलाव'], ['Quant', 'गणित', 'क्वांट'])
top(); tap('EN'); tap('Step by step: watch the base')
find_scroll('Less than ₹100'); tap('Less than ₹100')
rec('prediction: tap a guess → reveal (ungraded)', has('Your guess: Less than ₹100'), next((t for t in texts() if t.startswith('Your guess')), ''))

find_scroll('Open recap'); tap('Open recap')
opened = find_scroll('250 × 20 ÷ 100 = 50')
find_scroll('Back to the lesson'); tap('Back to the lesson'); time.sleep(1)
offer_visible = has('Want a quick reminder') and has('Open recap')
recap_gone = not has('250 × 20 ÷ 100 = 50')
rec('recap: opens inline, Back closes it and returns to the offer on screen', opened and offer_visible and recap_gone,
    f'recap calc shown {opened}; offer on screen after Back {offer_visible}; recap closed {recap_gone}')

find_scroll('Starting price'); find_scroll('−20% then +20%')
tap('₹250'); tap('−20% then +20%'); time.sleep(0.8)
find_scroll('Step 2:')
a = [t for t in texts() if t.startswith('Step ') or t.startswith('Ends at')]
ok = 'Step 1: 20% of ₹250 = ₹50 → ₹200' in a and 'Step 2: 20% of ₹200 = ₹40 → ₹240' in a
rec('explorer: tap ₹250 + "−20% then +20%" updates the chain from JSON data', ok, ' | '.join(a))
find_scroll('this pair only')
rec('explorer: 96% conclusion limited to the ±20% pair', has('The 96% belongs to this pair only'))

find_scroll('Check: static only'); tap('Check: static only'); time.sleep(0.8); top()
note = find_scroll('Interactive part not shown')
table = find_scroll('All the choices in one table')
explorer_gone = not has('Starting price')
rec('static only: explorer replaced by note; static table still shown', note and table and explorer_gone,
    f'note {note}; table {table}; explorer hidden {explorer_gone}')
find_scroll('Check: static only'); tap('Check: static only')

# ---------------- CPU cache ----------------
open_lesson(['CPU cache: hits and misses', 'CPU कैश मेमोरी: हिट और मिस'], ['Computer Awareness', 'कंप्यूटर जागरूकता'])
top(); tap('EN'); tap('Follow the request')
find_scroll('Request Data X (X)')
core_buttons = [t for t in texts() if re.match(r'^Request Data \w \(\w\)$', t)]
x = within('sim c-sim', 'Request Data X'); press(x)
s1 = next((t for t in texts() if t.startswith('The CPU checks the cache first.')), '')
x = within('sim c-sim', 'Request Data X'); press(x)
s2 = next((t for t in texts() if t.startswith('The CPU checks the cache first.')), '')
find_scroll('2. Data X')
log = log_entries('sim c-sim')
rec('core sim: only Data X offered; tap X twice → miss then hit, status text from JSON',
    core_buttons == ['Request Data X (X)'] and 'Cache miss' in s1 and 'Cache hit' in s2 and len(log) == 2 and 'Miss' in log[0] and 'Hit' in log[1],
    f'buttons {core_buttons}; log {log}')
find_scroll('Reset (R)', down=False); r = within('sim c-sim', 'Reset (R)'); press(r)
rec('core sim: Reset clears the log', log_entries('sim c-sim') == [])

# keyboard path: move focus into the simulator with TAB, then press X
ui.adb('shell', 'input', 'keyevent', 'KEYCODE_TAB'); time.sleep(0.5)
for _ in range(25):
    before = len(log_entries('sim c-sim'))
    ui.adb('shell', 'input', 'keyevent', 'KEYCODE_X'); time.sleep(0.6)
    if len(log_entries('sim c-sim')) > before: break
    ui.adb('shell', 'input', 'keyevent', 'KEYCODE_TAB'); time.sleep(0.4)
klog = log_entries('sim c-sim')
rec('core sim: hardware-keyboard path (TAB into the simulator, press X) adds a request', len(klog) >= 1, f'log {klog}')
ui.adb('shell', 'input', 'keyevent', 'KEYCODE_R'); time.sleep(0.6)

find_scroll('Go deeper:'); tap('Go deeper:')
find_scroll('Request Data Z (Z)')
seq = ['X', 'X', 'Y', 'Z', 'X']
for k in seq:
    b = within('sim g-sim', f'Request Data {k} ({k})')
    if b is None: find_scroll(f'Request Data {k} ({k})', down=False); b = within('sim g-sim', f'Request Data {k} ({k})')
    press(b)
find_scroll('5. Data X')
dlog = log_entries('sim g-sim')
outcomes = ['Miss' if 'Miss' in e else 'Hit' for e in dlog]
evict = [re.search(r'−Data (\w)', e).group(1) if '−Data' in e else '-' for e in dlog]
rec('go deeper sim: X,X,Y,Z,X → Miss,Hit,Miss,Miss(evict X),Miss(evict Y)',
    outcomes == ['Miss', 'Hit', 'Miss', 'Miss', 'Miss'] and evict == ['-', '-', '-', 'X', 'Y'], f'{outcomes} evicted {evict}')
core_after = log_entries('sim c-sim')
find_scroll('Back to the lesson'); tap('Back to the lesson'); time.sleep(1)
rec('go deeper: Back closes the section and returns to its offer', has('Want to see what happens when the cache is full') and not has('5. Data X'))

find_scroll('Check: static only'); tap('Check: static only'); time.sleep(0.8); top()
n = find_scroll('Interactive part not shown'); st = find_scroll('The same thing, step by step')
rec('static only (cache): simulator replaced by note; diagram and steps shown', n and st and not has('Request Data X (X)'))
find_scroll('Check: static only'); tap('Check: static only')

ok = sum(results); print(f'\n{ok} passed, {len(results) - ok} failed')
sys.exit(0 if ok == len(results) else 1)
