"""Proof for docs/BUILDING.md: draws a house of the original as cells with walls of full height, cut before a person, low, and with a roof.
Needs work/res_named. Writes work/preview/building.png (material of the original: stays in work/)."""
import struct
from PIL import Image, ImageDraw
RES = 'work/res_named/'
codes = {l.split()[0]: list(map(int, l.split()[1:])) for l in open('importer/src/main/resources/port/sims3/importer/codes.txt', encoding='utf8') if l.strip()}
data = open(RES + 'simshouses.bin', 'rb').read(); at = 0
def i8():
    global at; at += 1; return struct.unpack('b', data[at-1:at])[0]
def i16():
    global at; at += 2; return struct.unpack('>h', data[at-2:at])[0]
c = codes['houses']; houses = []
for _ in range(i8()):
    i16(); rooms = [(i8(), i8(), i8(), i8(), c[i16()], c[i16()]) for _ in range(i8())]
    doors = [(i8(), i8(), abs(i8())) for _ in range(i8())]
    for _ in range(i16()): i8(); i8(); i16(); i16()
    houses.append((rooms, doors))
walls = Image.open(RES + 'tileset_wall_styles.png').convert('RGBA'); street = Image.open(RES + 'tileset_streetside.png').convert('RGBA')
def tile(sheet, n): return sheet.crop((n % 8 * 16, n // 8 * 8, n % 8 * 16 + 16, n // 8 * 8 + 8))
FLOOR = [9, 0, 1]; PILLAR = [18, 22, 82, 86]
TALL = 46; LOW = 6
# A wall is half a cell thick and goes through the middle of its cells. Here a cell is 4x4 parts, a part is 8x4 pixels:
# the wall takes the two middle parts and goes on to the sides where the next cell is a wall too.
def strips(style, right):
    """Eight columns of a side of the wall, from the floor upwards: the skirting, the body that repeats, the cap."""
    n = PILLAR[style] + right; im = Image.new('RGBA', (16, 40))
    for i in range(5): im.paste(tile(walls, n + 8 * i), (0, 8 * i))
    im = im.crop((8, 0, 16, 40) if not right else (0, 0, 8, 40)); out = []
    for x in range(8):
        slope = x // 2 if not right else 3 - x // 2
        out.append([im.getpixel((x, 35 + slope - k)) for k in range(32)])
    return out
STRIPS = {(s, r): strips(s, r) for s in range(4) for r in (0, 1)}
def colour(style, right, column, k, height):
    s = STRIPS[style, right][column % 8]
    if height == LOW: return s[k]
    return s[k] if k < 8 else s[31 - (height - 1 - k)] if height - k <= 7 else s[8 + (k - 8) % 12]
def place(x, y): return (x - y) * 8 // 2 + 512, (x + y) * 2 + 264     # upper corner of a part
def draw(house, mode, person=None, back=False):
    rooms, doors = house
    room = {(x, y): i for i, r in enumerate(rooms) for x in range(r[0], r[0] + r[2]) for y in range(r[1], r[1] + r[3])}
    wall = {(x + i, y + j) for x, y in room for i in (-1, 0, 1) for j in (-1, 0, 1)} - set(room)
    opening = set()
    for x, y, n in doors:
        along = (x - 1, y) in wall
        for i in range(n): cell = (x + i, y) if along else (x, y + i); wall.discard(cell); opening.add(cell)
    im = Image.new('RGBA', (1024, 512)); px = im.load()
    for y in range(64):
        for x in range(64): im.paste(tile(street, 16 + (x * 7 + y * 3) % 2), (x * 16, y * 8))
    floors = [tile(street, t) for t in FLOOR]
    def owner(qx, qy):
        """The room a part belongs to, or None outside."""
        x, y = qx // 4, qy // 4
        if (x, y) in room: return room[x, y]
        i = -1 if qx % 4 < 2 else 1; j = -1 if qy % 4 < 2 else 1
        for n in ((x + i, y), (x, y + j), (x + i, y + j), (x - i, y), (x, y - j)) if (x, y) in opening else ((x + i, y), (x, y + j), (x + i, y + j)):
            if n not in wall and n not in opening: return room.get(n)
        return None
    def solid(qx, qy):
        x, y = qx // 4, qy // 4
        if (x, y) not in wall: return False
        a, b = qx % 4, qy % 4; ma, mb = a in (1, 2), b in (1, 2)
        return ma and mb or mb and (x + (-1 if a == 0 else 1), y) in wall or ma and (x, y + (-1 if b == 0 else 1)) in wall
    parts = [(x * 4 + i, y * 4 + j) for x, y in set(room) | wall | opening for i in range(4) for j in range(4)]
    for q in parts:
        o = owner(*q)
        if o is None or q[0] // 4 * 4 == q[0] and False: continue
        sx, sy = place(*q); t = floors[rooms[o][4]]
        for r, (l, w) in enumerate(((3, 2), (1, 6), (0, 8), (0, 8), (1, 6), (3, 2))[:4]):
            for x in range(sx - 4 + l, sx - 4 + l + w): px[x, sy + r] = t.getpixel((x % 16, (sy + r) % 8))
    def height(qx, qy):
        x, y = qx // 4, qy // 4
        if mode == 'floor': return LOW
        if person:   # a wall between the person and the eye, that covers the figure
            dx, dy = x - person[0], y - person[1]
            if dx >= 0 and dy >= 0 and abs(dx - dy) <= 3 and dx + dy <= 8: return LOW
        if back: return TALL if owner(qx // 4 * 4 + 5, qy // 4 * 4 + 5) is not None else LOW
        return TALL
    thick = [q for q in parts if solid(*q)]
    things = sorted(thick + ([(person[0] * 4 + 2, person[1] * 4 + 2)] if person else []), key=lambda q: (q[0] + q[1], q[0]))
    d = ImageDraw.Draw(im)
    for qx, qy in things:
        sx, sy = place(qx, qy)
        if not solid(qx, qy):
            d.ellipse((sx - 6, sy - 36, sx + 6, sy - 24), (240, 200, 160), (60, 40, 30)); d.rectangle((sx - 6, sy - 23, sx + 6, sy + 2), (60, 90, 200), (20, 30, 70)); continue
        h = height(qx, qy)
        for right, (nx, ny) in ((0, (qx, qy + 1)), (1, (qx + 1, qy))):
            if solid(nx, ny) and height(nx, ny) >= h: continue
            o = owner(nx, ny); style = 0 if o is None else rooms[o][5]
            for x in range(4):
                base = sy + 2 + (x // 2 if not right else 1 - x // 2)
                for k in range(h): px[sx - 4 + 4 * right + x, base - k] = colour(style, right, sx + 4 * right + x, k, h)
        for r, (l, w) in enumerate(((2, 4), (0, 8), (0, 8), (2, 4))):
            for x in range(sx - 4 + l, sx - 4 + l + w): px[x, sy - h + r] = (136, 136, 136)
        for nx, ny, ends in ((qx - 1, qy, (-4, 0)), (qx, qy - 1, (0, 4))):
            if not solid(nx, ny):
                for x in range(*ends): px[sx + x, sy - h + (1 - (x + 4) // 2 if ends[0] < 0 else x // 2)] = (186, 176, 170)
    if mode == 'roof':
        base = set(room) | wall | opening
        def deep(x, y):
            k = 0
            while all((x + i, y + j) in base for i in range(-k - 1, k + 1) for j in range(-k - 1, k + 1)): k += 1
            return k
        for x, y in sorted(base, key=lambda p: (p[0] + p[1], p[0])):
            q = [(x, y), (x + 1, y), (x + 1, y + 1), (x, y + 1)]; h = [deep(*p) for p in q]
            pts = [((a - b) * 16 + 512, (a + b) * 8 + 264 - TALL + 3 - 6 * v) for (a, b), v in zip(q, h)]
            tone = (186, 92, 68) if h[1] + h[2] < h[0] + h[3] else (128, 56, 46) if h[3] + h[2] < h[0] + h[1] else (150, 70, 56)
            d.polygon(pts, tone)
            dark = tuple(v - 24 for v in tone)
            if h[1] + h[2] < h[0] + h[3]: d.line([pts[1], pts[2]], dark)
            elif h[3] + h[2] < h[0] + h[1]: d.line([pts[2], pts[3]], dark)
    return im
box = (140, 0, 960, 460); h = houses[0]; who = (3, 4)
views = [draw(h, 'floor', who), draw(h, 'walls', who), draw(h, 'roof'), draw(h, 'walls', back=True)]
out = Image.new('RGB', (1640, 920))
for i, v in enumerate(views): out.paste(v.crop(box).convert('RGB'), (i % 2 * 820, i // 2 * 460))
out.save('work/preview/building.png')
