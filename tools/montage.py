"""python montage.py <dir under work/oracle> : one image with all screenshots"""
import sys, pathlib
from PIL import Image, ImageDraw
d = pathlib.Path(__file__).resolve().parent.parent/'work/oracle'/sys.argv[1]
f = sorted((p for p in d.glob('*.png') if p.name != 'all.png'), key=lambda p: (len(p.stem), p.stem)); n = min(6, len(f)); r = -(-len(f)//n)
c = Image.new('RGB', (n*246, r*336), (90, 90, 90)); D = ImageDraw.Draw(c)
for i, p in enumerate(f):
    x, y = i % n*246, i//n*336; D.text((x+2, y+1), p.stem, fill='yellow'); c.paste(Image.open(p).convert('RGB'), (x, y+13))
c.save(d/'all.png')
