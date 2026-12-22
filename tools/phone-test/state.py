import ui, re, sys, xml.etree.ElementTree as ET
def raw():
    ui.guard()
    ui.adb('shell','uiautomator','dump','/sdcard/zs_ui.xml'); x=ui.adb('exec-out','cat','/sdcard/zs_ui.xml'); ui.adb('shell','rm','/sdcard/zs_ui.xml')
    return ET.fromstring(x[x.index('<'):])
def options():
    """Radio rows with their text, checked flag; buttons with enabled flag."""
    r = raw(); out = []
    nodes = list(r.iter('node'))
    for i, n in enumerate(nodes):
        if n.get('checkable') == 'true':
            txt = next((c.get('text') for c in n.iter('node') if c.get('text')), '')
            b = list(map(int, re.findall(r'\d+', n.get('bounds'))))
            out.append(('opt', txt, n.get('checked') == 'true', n.get('enabled') == 'true', (b[0]+b[2])//2, (b[1]+b[3])//2))
        elif n.get('clickable') == 'true' and n.get('checkable') != 'true':
            txt = next((c.get('text') for c in n.iter('node') if c.get('text')), n.get('content-desc') or '')
            b = list(map(int, re.findall(r'\d+', n.get('bounds'))))
            out.append(('btn', txt, None, n.get('enabled') == 'true', (b[0]+b[2])//2, (b[1]+b[3])//2))
    return out
if __name__ == '__main__':
    for o in options(): print(o[:4])
