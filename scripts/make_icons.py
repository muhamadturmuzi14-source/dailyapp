import os
from PIL import Image, ImageDraw

SRC = Image.open('assets/icon-only.png').convert('RGBA')
BG = (234, 244, 255, 255)
RES = 'android/app/src/main/res'
ART = SRC.crop(SRC.getbbox())
DENS = {'mdpi': 1, 'hdpi': 1.5, 'xhdpi': 2, 'xxhdpi': 3, 'xxxhdpi': 4}

def legacy(n, round_):
    base = Image.new('RGBA', (n, n), BG)
    k = 0.78 * n / max(ART.size)
    a = ART.resize((max(1, int(ART.width * k)), max(1, int(ART.height * k))), Image.LANCZOS)
    base.alpha_composite(a, ((n - a.width) // 2, (n - a.height) // 2))
    m = Image.new('L', (n, n), 0)
    d = ImageDraw.Draw(m)
    if round_:
        d.ellipse((0, 0, n - 1, n - 1), fill=255)
    else:
        d.rounded_rectangle((0, 0, n - 1, n - 1), radius=int(n * 0.22), fill=255)
    out = Image.new('RGBA', (n, n), (0, 0, 0, 0))
    out.paste(base, (0, 0), m)
    return out

for d, s in DENS.items():
    p = f'{RES}/mipmap-{d}'
    os.makedirs(p, exist_ok=True)
    SRC.resize((int(108 * s), int(108 * s)), Image.LANCZOS).save(f'{p}/ic_launcher_foreground.png')
    legacy(int(48 * s), False).save(f'{p}/ic_launcher.png')
    legacy(int(48 * s), True).save(f'{p}/ic_launcher_round.png')

os.makedirs(f'{RES}/values', exist_ok=True)
open(f'{RES}/values/ic_launcher_background.xml', 'w').write(
    '<?xml version="1.0" encoding="utf-8"?>\n<resources><color name="ic_launcher_background">#EAF4FF</color></resources>\n')
os.makedirs(f'{RES}/mipmap-anydpi-v26', exist_ok=True)
xml = ('<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
       '  <background android:drawable="@color/ic_launcher_background"/>\n'
       '  <foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n</adaptive-icon>\n')
for n in ('ic_launcher.xml', 'ic_launcher_round.xml'):
    open(f'{RES}/mipmap-anydpi-v26/{n}', 'w').write(xml)
print('Ikon selesai dibuat')
