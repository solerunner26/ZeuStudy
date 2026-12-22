"""Draws the ZeuStudy mark as PNG icons for the owner web app and the Android launcher."""
import sys
from pathlib import Path
from PIL import Image, ImageDraw

def mark(size, rounded=True, pad=0.0):
    s = size * 4
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if rounded:
        d.rounded_rectangle([0, 0, s - 1, s - 1], radius=int(s * 0.234), fill="#4B3FD6")
    k = s / 512 * (1 - 2 * pad)
    o = s * pad
    pts = [(150, 160), (362, 160), (212, 352), (362, 352)]
    pts = [(o + x * k, o + y * k) for x, y in pts]
    d.line(pts, fill="white", width=int(48 * k), joint="curve")
    for x, y in (pts[0], pts[-1]):
        r = 24 * k
        d.ellipse([x - r, y - r, x + r, y + r], fill="white")
    cx, cy, r = o + 378 * k, o + 136 * k, 26 * k
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill="#FFD166")
    return img.resize((size, size), Image.LANCZOS)

root = Path(sys.argv[1])
pub = root / "cloud/public/admin"
mark(192).save(pub / "icon-192.png")
mark(512).save(pub / "icon-512.png")
res = root / "app/src/main/res"
for name, px in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
    p = res / f"mipmap-{name}"
    p.mkdir(parents=True, exist_ok=True)
    mark(px).save(p / "ic_launcher.png")
# Adaptive icon foreground: mark without its own background, inside the safe zone.
fg = res / "drawable-nodpi"
fg.mkdir(parents=True, exist_ok=True)
mark(432, rounded=False, pad=0.2).save(fg / "ic_launcher_fg.png")
print("icons written")
