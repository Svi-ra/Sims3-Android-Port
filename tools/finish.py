"""Floors, wallpapers, roofs, doors and windows of The Sims (catalogue made in D:/SimsResearch) in the size of this game.

  python -X utf8 tools/finish.py [D:/SimsResearch]          writes art/finish out of tools/finish.tsv
  python -X utf8 tools/finish.py D:/SimsResearch --all       all of them for choosing: work/preview/finish_*.png

A cell of The Sims is 128x64 on the screen and ours is 32x16. The pictures belong to EA: art/finish is not kept in git.
"""
import glob, os, re, sys
from PIL import Image, ImageDraw, ImageEnhance, ImageFilter

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WALL = 76   # HouseView.TALL
TOP = 64; WIDE = 28   # Surfaces.FIT_HEIGHT and FIT_WIDTH: nearly as wide as the front door of the game, that is 30x59
SIZES = {'floor': (32, 16), 'wall': (16, WALL), 'roof': (16, 16), 'door': (WIDE * 3, TOP), 'window': (WIDE, TOP)}
# colours that are not painted: here is the wall, and here one sees through
IS_WALL = (0, 255, 0); IS_HOLE = (255, 0, 255)

def crisp(im, sharp=70, contrast=1.08):
    return ImageEnhance.Contrast(im.filter(ImageFilter.UnsharpMask(0.7, sharp, 0))).enhance(contrast)

def solid(im):
    """Colours of the nearest painted pixels under the empty ones, so nothing dark comes to the edges."""
    out = im.convert('RGBA')
    for _ in range(8):
        r, g, b, a = out.split()
        if a.getextrema()[0] == 255: break
        p = Image.merge('RGBa', [Image.composite(c, Image.new('L', c.size), a.point(lambda v: 255 if v else 0)) for c in (r, g, b)] + [a.point(lambda v: 255 if v else 0)])
        big = Image.new('RGBa', (out.width + 2, out.height + 2)); big.paste(p, (1, 1))
        acc = [[0, 0, 0, 0] for _ in range(out.width * out.height)]; src = big.load(); res = out.load()
        for y in range(out.height):
            for x in range(out.width):
                if res[x, y][3]: continue
                n = [src[x + 1 + i, y + 1 + j] for i in (-1, 0, 1) for j in (-1, 0, 1) if src[x + 1 + i, y + 1 + j][3]]
                if n: acc[x + y * out.width] = [sum(c[k] for c in n) // len(n) for k in range(3)] + [255]
        for i, c in enumerate(acc):
            if c[3]: res[i % out.width, i // out.width] = tuple(c)
    return out.convert('RGB')

def floor(path):
    im = Image.open(path).convert('RGBA'); wide = Image.new('RGBA', (128, 64)); wide.paste(im, (0, 0)); wide.paste(im, (1, 0), im); wide.paste(im, (0, 0), im)
    small = wide.convert('RGBa').resize((32, 16), Image.BOX).convert('RGBA')
    small.putalpha(small.getchannel('A').point(lambda v: 255 if v > 100 else 0))
    return crisp(solid(small))
def wall(path):
    im = Image.open(path).convert('RGBA'); im = im.crop(im.getchannel('A').getbbox()).convert('RGB')
    return crisp(im.resize((16, WALL), Image.BOX))
def roof(path): return crisp(Image.open(path).convert('RGB').resize((16, 16), Image.BOX), 90, 1.1)

def straight(path, window):
    """A thing in a wall as it is seen from its front, wider than in The Sims: the lines of The Sims fall by 1 for every 2 points."""
    im = Image.open(path).convert('RGBA'); im = im.crop(im.getchannel('A').getbbox())
    im = im.crop((max(0, im.width - 78), 0, im.width, im.height)); w, h = im.size  # an open leaf is behind the wall to the left
    out = Image.new('RGBA', (w, h + w // 2))
    for x in range(w): out.paste(im.crop((x, 0, x + 1, h)), (x, x // 2))
    out = out.crop(out.getchannel('A').getbbox())
    small = out.convert('RGBa').resize((WIDE - 2 if window else WIDE, min(TOP - 2, round(out.height / (2.7 if window else 3.42)))), Image.BOX).convert('RGBA')
    if window: im = Image.new('RGBA', (WIDE, small.height)); im.paste(small, (1, 0)); return im
    return small
def fitting(path, window, glass=True, top=None):
    """Empty points that go on to the sides or the top are of the wall, others are glass or a hole."""
    im = straight(path, window); small = Image.new('RGBA', (WIDE, TOP)); high = im.height
    y0 = TOP - high if not window or high > 54 else 11 if high < 25 else 3
    small.paste(im, (0, y0))
    if top:  # an open leaf shows over its frame, but there is the wall
        for x in range(WIDE):
            for y in range(top[x]): small.putpixel((x, y), (0, 0, 0, 0))
    a = small.getchannel('A').load(); paint = crisp(solid(small), 50).load(); empty = lambda x, y: a[x, y] < 110 and not (glass and not window and y > TOP - 4)
    out = Image.new('RGB', (WIDE, TOP)); px = out.load(); wall = set(); go = [(x, y) for x in range(WIDE) for y in range(TOP) if empty(x, y) and (y == 0 or window and (y == TOP - 1 or x in (0, WIDE - 1)) or not window and x in (0, WIDE - 1) and y < TOP - 4)]
    while go:
        x, y = go.pop()
        if (x, y) in wall or not (0 <= x < WIDE and 0 <= y < TOP - (0 if window else 4)) or not empty(x, y): continue
        wall.add((x, y)); go += [(x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)]
    for y in range(TOP):
        for x in range(WIDE):
            if (x, y) in wall: px[x, y] = IS_WALL
            elif not empty(x, y) or not window and (x < 5 or x > WIDE - 5): px[x, y] = paint[x, y]  # slits beside the frame are none
            elif not glass: px[x, y] = IS_HOLE
            else: px[x, y] = (178, 214, 232) if (x + y) % 22 in (3, 4, 5, 8) else (132, 178, 208) if y < y0 + high / 2 else (118, 164, 196)
    return out
CURTAINS = ('21332B58',)  # one sees through them
def window(path): return fitting(path, True)
def door(path):
    """Shut, half open and open. Those without a leaf are always open."""
    root, name = os.path.split(path); states = [f'{root}/../states/{name[:8]}_{k}.png' for k in (1, 2)]
    shut = fitting(path, False, name[:8] not in CURTAINS); top = [next(y for y in range(TOP) if shut.getpixel((x, y)) != IS_WALL) for x in range(WIDE)]
    pictures = [shut] + [fitting(s, False, False, top) for s in states] if all(map(os.path.exists, states)) else [fitting(path, False, False)] * 3
    out = Image.new('RGB', (WIDE * 3, TOP))
    for i, p in enumerate(pictures): out.paste(p, (i * WIDE, 0))
    return out
MAKE = {'floor': floor, 'wall': wall, 'roof': roof, 'door': door, 'window': window}
def pack(sheet):
    """With a palette that keeps the two colours that are not painted."""
    keys = (IS_WALL, IS_HOLE); sheet = sheet.copy(); px = sheet.load(); marks = {(x, y): keys.index(px[x, y]) for x in range(sheet.width) for y in range(sheet.height) if px[x, y] in keys}
    for p in marks: px[p] = (128, 128, 128)
    out = sheet.quantize(254, Image.MEDIANCUT, dither=Image.NONE); colours = (out.getpalette() + [0] * 768)[:254 * 3]
    out.putpalette(colours + [c for k in keys for c in k]); to = out.load()
    for p, k in marks.items(): to[p] = 254 + k
    return out

def source(root, kind, name): return f'{root}/catalog/img/{kind}s/{name}' + {'floor': '_0', 'wall': '_2', 'roof': ''}[kind] + '.png' if kind in ('floor', 'wall', 'roof') else f'{root}/catalog/img/items/{name}_4.png'

def choose(root):
    for kind in ('floor', 'wall', 'roof'):
        w, h = SIZES[kind]
        names = sorted({re.sub(r'_\d$', '', os.path.basename(f)[:-4]) for f in glob.glob(f'{root}/catalog/img/{kind}s/*.png')})
        cw, ch, cols = {'floor': (128, 64, 14), 'wall': (64, WALL * 2, 28), 'roof': (96, 96, 9)}[kind]
        out = Image.new('RGB', (cols * (cw + 4), -(-len(names) // cols) * (ch + 11)), (70, 70, 70)); d = ImageDraw.Draw(out)
        for i, n in enumerate(names):
            t = MAKE[kind](source(root, kind, n)); x = i % cols * (cw + 4); y = i // cols * (ch + 11)
            if kind == 'floor':
                p = Image.new('RGB', (64, 32), (70, 70, 70)); m = Image.new('L', (32, 16)); ImageDraw.Draw(m).polygon([(15, 0), (16, 0), (31, 7), (31, 8), (16, 15), (15, 15), (0, 8), (0, 7)], 255)
                for a, b in ((16, 0), (0, 8), (32, 8), (16, 16)): p.paste(t, (a, b), m)
            else:
                k = 2 if kind == 'wall' else 3; p = Image.new('RGB', (w * k, h * (1 if kind == 'wall' else 3)))
                for a in range(k):
                    for b in range(1 if kind == 'wall' else 3): p.paste(t, (a * w, b * h))
            out.paste(p.resize((cw, ch), Image.NEAREST), (x, y + 11)); d.text((x, y), n.replace('builtin_', 'b'), fill=(255, 255, 0))
        out.save(f'{HERE}/work/preview/finish_{kind}.png')

def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]; root = args[0] if args else 'D:/SimsResearch'
    if '--all' in sys.argv: return choose(root)
    to = f'{HERE}/art/finish'; os.makedirs(to, exist_ok=True)
    rows = [l.rstrip('\n').split('\t') for l in open(f'{HERE}/tools/finish.tsv', encoding='utf8') if l.strip() and not l.startswith('#')]
    assert len({(r[0], r[1]) for r in rows}) == len(rows), 'a number is there twice'
    for kind, (w, h) in SIZES.items():
        mine = [r for r in rows if r[0] == kind]; sheet = Image.new('RGB', (w * 8, h * -(-len(mine) // 8)))
        for i, r in enumerate(mine): sheet.paste(MAKE[kind](source(root, kind, r[3])), (i % 8 * w, i // 8 * h))
        (pack(sheet) if kind in ('door', 'window') else sheet.quantize(256, Image.MEDIANCUT, dither=Image.NONE)).save(f'{to}/{kind}s.png', optimize=True)
    with open(f'{to}/finish.tsv', 'w', encoding='utf8', newline='\n') as f: f.writelines('\t'.join(r) + '\n' for r in rows)
    print(', '.join(f"{sum(r[0] == k for r in rows)} {k}s" for k in SIZES), 'to', to)
if __name__ == '__main__': main()
