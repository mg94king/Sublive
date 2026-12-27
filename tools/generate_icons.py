#!/usr/bin/env python3
"""Regenerate launcher icon PNGs from icon/ic_launcher_512.png.b64 (requires Pillow)."""
import base64, io, pathlib
from PIL import Image
root = pathlib.Path(__file__).resolve().parent.parent
img = Image.open(io.BytesIO(base64.b64decode((root/'icon/ic_launcher_512.png.b64').read_text()))).convert('RGB')
res = root/'app/src/main/res'
for d, s in {'mdpi':48,'hdpi':72,'xhdpi':96,'xxhdpi':144,'xxxhdpi':192}.items():
    out = res/f'mipmap-{d}'; out.mkdir(parents=True, exist_ok=True)
    im = img.resize((s, s), Image.LANCZOS)
    im.save(out/'ic_launcher.png'); im.save(out/'ic_launcher_round.png')
    fs = int(s*2.25); fg = Image.new('RGBA', (fs, fs), (0,0,0,0)); inner = int(fs*0.72)
    fg.paste(img.resize((inner, inner), Image.LANCZOS), ((fs-inner)//2, (fs-inner)//2))
    fg.save(out/'ic_launcher_foreground.png')
print('launcher icons regenerated')
