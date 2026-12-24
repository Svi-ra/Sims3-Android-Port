#!/usr/bin/env python3
"""Furniture from the sides the original has no pictures for.
  python -X utf8 tools/sides.py            writes art/finish/sides*.png and sides.tsv
  python -X utf8 tools/sides.py --show     the same and a sheet of everything: work/preview/sides_new.png

art/_sides/raw holds what PixelLab has drawn (tools/sides.tsv: request and job of every thing), art/_sides/game the pictures of the game itself
(SidesDump, 128x144, the point of the thing at 64,112). The new sides are made after pictures of EA, so art is not kept in git; a folder that begins with _ does not get into the APK.
Direction 0 looks to the lower right, 1 to the lower left, 2 to the upper left, 3 to the upper right; the game shows 0 and 2 as mirrored 1 and 3.
A line of sides.tsv: type, state (number, or "cover": drawn over people in it), directions ("3,2m": 2 is mirrored 3), then a sheet, x, y, w, h and the point
of the thing in it for every frame; or "=1" for the picture that direction 1 already has."""
import json, os, sys
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); S = f'{HERE}/art/_sides'
canvas = json.load(open(f'{S}/canvas.json')); W, H = 128, 144
rows = []; pictures = []  # (type, state, directions, [frames as whole 128x144 pictures] or '=n')

def whole(im, name, dx=0, dy=0):
    s, x, y = canvas[name]; o = Image.new('RGBA', (W, H)); o.paste(im, (x + dx, y + dy)); return o
def raw(name, side):
    im = Image.open(f'{S}/raw/{name}_{side}.png').convert('RGBA'); p = im.load()
    for j in range(im.height):
        for i in range(im.width): r, g, b, a = p[i, j]; p[i, j] = (r, g, b, 255) if a > 127 else (0, 0, 0, 0)
    return whole(im, name)
def game(name): return Image.open(f'{S}/game/{name}.png').convert('RGBA')
def exists(name): return os.path.exists(f'{S}/game/{name}.png')
def moved(im, dy): o = Image.new('RGBA', (W, H)); o.paste(im, (0, dy)); return o
def over(under, top): o = under.copy(); o.alpha_composite(top); return o
def keep(im, name, test):
    """Only the points of a picture for which test(x, y, colour) holds, x and y are those of the picture PixelLab has drawn."""
    s, x, y = canvas[name]; o = Image.new('RGBA', (W, H)); p = im.load(); q = o.load()
    for j in range(H):
        for i in range(W):
            if p[i, j][3] and test(i - x, j - y, p[i, j]): q[i, j] = p[i, j]
    return o
def half(im, right, middle): o = Image.new('RGBA', (W, H)); box = (middle, 0, W, H) if right else (0, 0, middle, H); o.paste(im.crop(box), box[:2]); return o
def frames(n, d=1):
    """How many frames the state 1 has, and how far each is moved: things in use tremble."""
    names = [f'{n}_1_{d}'] + [f'{n}_1_{d}_{i}' for i in range(1, 99)]; top = game(f'{n}_0_{d}').getbbox()[1]
    return [game(f).getbbox()[1] - top for f in names if exists(f)]
def add(n, state, directions, *f): pictures.append((n, state, directions, list(f)))
def same(n, state, *pairs):
    for d, of in pairs: pictures.append((n, state, str(d), f'={of}'))

BACK = '3,2m'
# one picture from behind is enough
for n in (49, 57, 64, 67, 75, 78, 84, 85, 90, 92): add(n, 0, BACK, raw(f'{n}_0', 'ne'))
# in use they look the same from behind, or tremble
for n in (47, 80, 72):
    add(n, 0, BACK, raw(f'{n}_0', 'ne')); add(n, 1, BACK, raw(f'{n}_0', 'ne'))
for n in (51, 62, 79):
    b = raw(f'{n}_0', 'ne'); add(n, 0, BACK, b); add(n, 1, BACK, *[moved(b, dy) for dy in frames(n)])
b = raw('90_0', 'ne'); add(90, 1, BACK, *[moved(b, dy) for dy in frames(90)])
# refrigerators: the open door behind the same back
for n in (56, 82):
    b = raw(f'{n}_0', 'ne'); add(n, 0, BACK, b); add(n, 1, BACK, over(raw(f'{n}_1', 'ne'), b))
# the shower: the side has the same outline from behind, so its steamed glass is that of the game
b = raw('61_0', 'ne'); add(61, 0, BACK, b)
def steamed(f): return over(b, keep(f, '61_0', lambda x, y, c: x >= 50))
add(61, 1, BACK, *[steamed(game(f)) for f in ('61_1_1', '61_1_1_1', '61_1_1_2')])
# lamps: the shade takes the colours that it has in the game when it is on
for n in (88, 89):
    b = raw(f'{n}_0', 'ne'); off = game(f'{n}_0_1'); on = game(f'{n}_1_1'); lit = {}; add(n, 0, BACK, b); low = 0
    for j in range(H):
        for i in range(W):
            p, q = off.getpixel((i, j)), on.getpixel((i, j))
            if p != q and p[3]: lit.setdefault(p, {}).setdefault(q, 0); lit[p][q] += 1; low = max(low, j)
    lit = {p: max(q, key=q.get) for p, q in lit.items()}; o = b.copy()
    def nearest(c): return min(lit, key=lambda p: sum((a - z) ** 2 for a, z in zip(p, c)))
    for j in range(low + 1):
        for i in range(W):
            c = b.getpixel((i, j))
            if c[3] and sum((a - z) ** 2 for a, z in zip(nearest(c), c)) < 900: o.putpixel((i, j), lit[nearest(c)])
    add(n, 1, BACK, o)
# the night table: no slot behind
b = raw('94_0', 'ne'); p = b.load()
for j in range(H):
    for i in range(1, W):
        if p[i, j][3] and p[i, j][0] > 150 and p[i, j][1] < 90: p[i, j] = p[i - 1, j]
add(94, 0, BACK, b)
# the television from its front: 1 is drawn, 0 is mirrored
def tv(shades):
    s, x, y = canvas['66_0']; o = Image.open(f'{S}/raw/66_0_se.png').convert('RGBA')
    if shades:
        q = o.load()
        for j in range(30, 43):
            for i in range(33, 46):
                r, g, b, a = q[i, j]
                if a and abs(r - g) < 22 and abs(g - b) < 26 and r > 50: q[i, j] = shades[(i * 7 + j // 2 * 3) % 5 // 2] + (255,)
    return whole(o, '66_0')
add(66, 0, '0,1m', tv(None))
add(66, 1, '0,1m', *[tv(c) for c in ([(168, 190, 236), (206, 220, 248), (120, 150, 214)], [(150, 206, 214), (214, 236, 240), (110, 166, 190)], [(196, 184, 232), (226, 220, 246), (146, 132, 206)])])
# beds and sofas: a second picture covers people
b = raw('48_0', 'ne'); add(48, 0, BACK, b); add(48, 'cover', BACK, keep(b, '48_0', lambda x, y, c: x <= 42 and y >= 36 and c[0] > c[2] + 35))
b = raw('83_0', 'ne'); add(83, 0, BACK, b)
b = raw('52_0', 'ne'); add(52, 0, BACK, b); add(52, 'cover', BACK, keep(b, '52_0', lambda x, y, c: x < 26 or x > 62 or y >= 25 + (x - 26) * 17 / 37))
b = raw('87_0', 'ne'); add(87, 0, BACK, b); add(87, 'cover', BACK, keep(b, '87_0', lambda x, y, c: 21 <= x <= 58 and y >= 35 + (x - 23) * .49 or x > 58 and y >= 54 - (x - 58) * .43))
b = raw('95_0', 'ne'); add(95, 0, BACK, b); add(95, 'cover', BACK, keep(b, '95_0', lambda x, y, c: not (x >= 28 and x < 40 and y < 28 or x >= 22 and y < 24 and x < 40)))
# corners: 0 is in the far corner, 1 in the right one, 2 in the near one, 3 in the left one; made of the halves of the straight ones
for n, a, straight in ((58, 'a396', '57_0'), (76, 'a393', '75_0')):
    front = game(a); back = raw(straight, 'ne'); m = back.transpose(0)
    x0 = (front.getbbox()[0] + front.getbbox()[2]) // 2; x1 = (back.getbbox()[0] + back.getbbox()[2]) // 2; dy = front.getbbox()[3] - back.getbbox()[3]
    def put(im): o = Image.new('RGBA', (W, H)); o.paste(im, (x0 - (im.getbbox()[0] + im.getbbox()[2]) // 2, dy)); return o
    left = half(put(back), False, x0); right = half(put(m), True, x0)
    add(n, 0, '1', over(half(front, False, x0), right)); add(n, 0, '3', over(half(front, True, x0), left)); add(n, 0, '2', over(left, right))
# round and plain things
same(70, 0, (2, 0), (3, 1)); same(73, 0, (2, 0), (3, 1)); same(73, 1, (2, 0), (3, 1)); same(74, 0, (2, 0), (3, 1))
# the rewards of careers, that had one side
b = raw('33_0', 'nw'); frame = {c for i in range(W) for c in [game('a177').getpixel((i, 60))] if c[3] and c[0] > c[2] + 60}; p = b.load(); s, x, y = canvas['33_0']
L, T, R, B = b.getbbox(); inside = {}
for i in range(L, R):
    col = [j for j in range(H) if p[i, j][3]]
    for j in col:
        r, g, bl, _ = p[i, j]
        if not (r > bl + 60 and g < r * .72 and r < 215): inside.setdefault(i, []).append(j)
for i, col in inside.items():
    if not L + 3 <= i < R - 3: continue
    lo, hi = min(col), max(col)
    for j in range(lo, hi + 1): p[i, j] = (150, 106, 66, 255) if abs((j - lo) * 2 - (hi - lo)) <= 2 or abs(i * 2 - L - R + 1) <= 2 else (214, 198, 164, 255) if (i + j) % 5 else (200, 182, 146, 255)
for n, im in ((33, b), (34, raw('34_0', 'nw')), (35, raw('35_0', 'nw')), (36, raw('36_0', 'nw'))): add(n, 0, '2,3m', im); pictures.append((n, 0, '1', '=0m'))

# sheets of at most 255 colours
sheets = []; lines = []
class SheetMaker:
    def __init__(s): s.colours = set(); s.items = []
seen = {}
for n, state, directions, f in pictures:
    if isinstance(f, str): lines.append([n, state, directions, f]); continue
    line = [n, state, directions]; lines.append(line)
    for im in f:
        box = im.getbbox(); c = im.crop(box); key = (c.size, c.tobytes())
        if key not in seen:
            colours = {q for _, q in c.getcolors(99999) if q[3]}
            sh = next((s for s in sheets if len(s.colours | colours) <= 255), None)
            if sh is None: sh = SheetMaker(); sheets.append(sh)
            sh.colours |= colours; item = [c, sheets.index(sh), 0, 0]; sh.items.append(item); seen[key] = item
        line.append((seen[key], 64 - box[0], 112 - box[1]))
to = f'{HERE}/art/finish'; os.makedirs(to, exist_ok=True)
for k, sh in enumerate(sheets):
    x = y = high = 0
    for it in sorted(sh.items, key=lambda i: -i[0].height):
        if x + it[0].width > 512: x = 0; y += high; high = 0
        it[2], it[3] = x, y; x += it[0].width; high = max(high, it[0].height)
    pal = sorted(sh.colours); index = {c: i + 1 for i, c in enumerate(pal)}; o = Image.new('P', (512, y + high), 0); q = o.load()
    for it in sh.items:
        p = it[0].load()
        for j in range(it[0].height):
            for i in range(it[0].width):
                if p[i, j][3]: q[it[2] + i, it[3] + j] = index[p[i, j]]
    o.putpalette([0, 0, 0] + [v for c in pal for v in c[:3]]); o.save(f'{to}/sides{k}.png', transparency=0, optimize=False)
with open(f'{to}/sides.tsv', 'w', encoding='utf8', newline='\n') as f:
    for l in lines: f.write('\t'.join([str(v) for v in l[:3]] + [v if isinstance(v, str) else f'{v[0][1]},{v[0][2]},{v[0][3]},{v[0][0].width},{v[0][0].height},{v[1]},{v[2]}' for v in l[3:]]) + '\n')
print(len({p[0] for p in pictures}), 'things,', len(seen), 'pictures,', [len(s.colours) for s in sheets], 'colours')
if '--show' in sys.argv:
    show = [(p[0], p[1], im) for p in pictures if not isinstance(p[3], str) for im in p[3][:2]]; Z = 2; C = 11
    o = Image.new('RGB', (C * 170, (len(show) + C - 1) // C * 150), (110, 140, 110)); d = ImageDraw.Draw(o)
    for i, (n, st, im) in enumerate(show):
        c = im.crop(im.getbbox()); c = c.resize((c.width * Z, c.height * Z), 0); x, y = i % C * 170, i // C * 150; o.paste(c, (x, y + 10), c); d.text((x, y), f'{n} {st}', fill='white')
    os.makedirs(f'{HERE}/work/preview', exist_ok=True); o.save(f'{HERE}/work/preview/sides_new.png')
