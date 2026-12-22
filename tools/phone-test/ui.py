"""Tiny adb UI driver. Refuses to act unless the lesson-test app is in front (the phone is personal).
usage: python ui.py front | dump [filter] | tap <text> [nth] | tapdesc <desc> | type <text> | key <code> | scroll [up|down] | find <text>"""
import subprocess, sys, re, time, xml.etree.ElementTree as ET
DEV = '192.168.1.5:36895'
PKG = 'org.zeustudy.app.dev'

def adb(*a, text=True):
    return subprocess.run(['adb', '-s', DEV, *a], capture_output=True, text=text, encoding='utf-8' if text else None).stdout

def front():
    # "In front" means: lock screen not showing AND the app's window has input focus.
    win = adb('shell', 'dumpsys', 'window')
    if 'isKeyguardShowing=true' in win: return ''
    m = re.search(r'mCurrentFocus=Window\{\S+ \S+ ([\w.]+)/', win)
    return m.group(1) if m else ''

def guard():
    f = front()
    if f != PKG:
        print(f'STOP: foreground app is not the lesson-test app ({"another app" if f else "unknown"})'); sys.exit(3)

def nodes():
    guard()
    adb('shell', 'uiautomator', 'dump', '/sdcard/zs_ui.xml')
    xml = adb('exec-out', 'cat', '/sdcard/zs_ui.xml')
    adb('shell', 'rm', '/sdcard/zs_ui.xml')
    root = ET.fromstring(xml[xml.index('<'):])
    out = []
    for n in root.iter('node'):
        b = re.findall(r'\d+', n.get('bounds', ''))
        if len(b) == 4:
            x1, y1, x2, y2 = map(int, b)
            out.append({'text': n.get('text', ''), 'desc': n.get('content-desc', ''), 'click': n.get('clickable') == 'true',
                        'checked': n.get('checked') == 'true', 'selected': n.get('selected') == 'true', 'enabled': n.get('enabled') != 'false',
                        'cx': (x1 + x2) // 2, 'cy': (y1 + y2) // 2, 'y1': y1, 'y2': y2})
    return out

def label(n): return (n['text'] or n['desc']).replace('\n', ' ')

def main():
  cmd, *args = sys.argv[1:]
  if cmd == 'front':
      print('ZeuStudy in front' if front() == PKG else 'NOT in front')
  elif cmd == 'dump':
      f = args[0].lower() if args else ''
      for n in nodes():
          t = label(n)
          flags = ('*' if n['click'] else ' ') + ('C' if n['checked'] else ' ') + ('S' if n['selected'] else ' ') + (' ' if n['enabled'] else 'X')
          if t and f in t.lower(): print(f"{flags} {n['cy']:5d} {t[:150]}")
  elif cmd in ('tap', 'tapdesc', 'find'):
      want = args[0]; nth = int(args[1]) if len(args) > 1 else 0
      hits = [n for n in nodes() if (want in (n['desc'] if cmd == 'tapdesc' else label(n)))]
      if len(hits) <= nth: print(f'NOT FOUND: {want}'); sys.exit(1)
      n = hits[nth]
      if cmd == 'find': print(f"found at y={n['cy']}: {label(n)[:120]}"); sys.exit(0)
      adb('shell', 'input', 'tap', str(n['cx']), str(n['cy'])); time.sleep(1.2); print(f'tapped: {label(n)[:80]}')
  elif cmd == 'type':
      guard(); adb('shell', 'input', 'text', args[0].replace(' ', '%s')); time.sleep(0.5); print('typed')
  elif cmd == 'key':
      guard(); adb('shell', 'input', 'keyevent', args[0]); time.sleep(0.8); print('key', args[0])
  elif cmd == 'scroll':
      guard()
      if (args[0] if args else 'down') == 'down': adb('shell', 'input', 'swipe', '540', '1900', '540', '700', '350')
      else: adb('shell', 'input', 'swipe', '540', '700', '540', '1900', '350')
      time.sleep(0.9); print('scrolled')

if __name__ == '__main__':
    main()
