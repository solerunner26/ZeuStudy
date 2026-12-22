"""Exploratory driver. usage: python step.py <action> [arg]...
actions: show | tap <label> [nth] | opt <label> | swipe up|down | back | home | wait <s>
Several actions can be chained with ' ; ' in one argument string: python step.py "tap Learn ; show"."""
import sys, time, re
import ui
from state import options

def show():
    texts = []
    for n in ui.nodes():
        t = ui.label(n)
        if t and t not in texts: texts.append(t)
    btns = [(x[1], x[3]) for x in options() if x[0] == 'btn' and x[1]]
    opts = [(x[1], x[2]) for x in options() if x[0] == 'opt']
    print('TEXT:', ' | '.join(t[:70] for t in texts[:45]))
    print('BUTTONS:', ', '.join(f"{b}{'' if e else ' (disabled)'}" for b, e in btns))
    if opts: print('OPTIONS:', ', '.join(f"{o}{' [x]' if c else ''}" for o, c in opts))

def tap(label, nth=0):
    hits = [x for x in options() if x[1] == label] or [x for x in options() if label in (x[1] or '')]
    if not hits:
        hits = [dict(cx=n['cx'], cy=n['cy']) for n in ui.nodes() if ui.label(n) == label]
        if not hits: print('NOT FOUND:', label); return False
        h = hits[min(nth, len(hits) - 1)]; ui.adb('shell', 'input', 'tap', str(h['cx']), str(h['cy']))
    else:
        h = hits[min(nth, len(hits) - 1)]; ui.adb('shell', 'input', 'tap', str(h[4]), str(h[5]))
    time.sleep(1.4); return True

def run(cmd):
    parts = cmd.strip().split(' ', 1); a = parts[0]; arg = parts[1] if len(parts) > 1 else ''
    if a == 'show': show()
    elif a == 'tap':
        m = re.match(r'^(.*?)(?:\s+#(\d+))?$', arg); tap(m.group(1), int(m.group(2) or 0))
    elif a == 'swipe':
        if arg == 'up': ui.adb('shell', 'input', 'swipe', '540', '700', '540', '1900', '350')
        else: ui.adb('shell', 'input', 'swipe', '540', '1900', '540', '800', '350')
        time.sleep(1)
    elif a == 'back': ui.adb('shell', 'input', 'keyevent', '4'); time.sleep(1.2)
    elif a == 'wait': time.sleep(float(arg or 1))
    else: print('unknown', a)

if __name__ == '__main__':
    ui.guard()
    for c in ' '.join(sys.argv[1:]).split(' ; '): run(c)
