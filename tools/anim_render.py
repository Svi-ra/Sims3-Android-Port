"""Decode image.bin / animdata.bin and render animations and tile maps. Mirrors x.boolean_b/boolean_c/void_a and i.a(int)."""
import struct, re, pathlib, json
from PIL import Image, ImageDraw
root = pathlib.Path(__file__).resolve().parent.parent/'work'; R = root/'res_named'
x = (root/'cfr/x.java').read_text('utf8')
def arr(pat, src=x):
    return [int(v, 0) for v in re.findall(r'-?\w+', re.search(pat+r' = new \w+\[\]\{([^}]*)\}', src).group(1))]
FILES = re.findall(r'"([^"]+)"', re.search(r'var_java_lang_String_arr_c = new String\[\]\{([^}]*)\}', x).group(1))
SHEETS = arr(r'short\[\] a', (root/'cfr/t.java').read_text())
d = (R/'image.bin').read_bytes(); FR = [struct.unpack_from('>B4h', d, i) for i in range(0, len(d), 9)]
assert len(d) % 9 == 0
d = (R/'animdata.bin').read_bytes(); o = 0; AN = []
def g(f):
    global o
    v = struct.unpack_from('>'+f, d, o); o += struct.calcsize('>'+f); return v[0] if len(v) == 1 else v
while o < len(d):
    a = []
    for _ in range(g('B')):
        dur = g('h'); ops = []
        for _ in range(g('B')):
            t = g('B')
            if t in (0, 11): ops.append((t, g('3h')))      # frame, dx, dy  (11 = mirrored)
            elif t in (1, 2, 3, 4, 5, 6, 8): ops.append((t, g('4h')))
            elif t == 7: ops.append((t, g('2h')))
            elif t == 10: ops.append((t, (g('b'),)))
            else: raise ValueError((len(AN), t, o))
        a.append((dur, ops))
    AN.append(a)
cache = {}
def sheet(s):
    if s not in cache: cache[s] = Image.open(R/FILES[SHEETS[s]]).convert('RGBA')
    return cache[s]
def draw(im, a, f, px, py):
    for t, v in AN[a][f][1]:
        if t in (0, 11):
            s, sx, sy, w, h = FR[v[0]]; c = sheet(s).crop((sx, sy, sx+w, sy+h))
            if t == 11: c = c.transpose(Image.FLIP_LEFT_RIGHT)
            im.paste(c, (px+v[1], py+v[2]), c)
def tilemap(name, tiles):
    b = (R/name).read_bytes(); n, w, h, p, q = b[:5]; k = w*h; T = Image.open(R/tiles).convert('RGBA')
    im = Image.new('RGBA', (w*16, h*8))
    for i, c in enumerate(b[5:5+k]):
        if c != 255: im.paste(T.crop(((c & 7)*16, (c >> 3)*8, (c & 7)*16+16, (c >> 3)*8+8)), (i % w*16, i//w*8))
    e = 5+k; layers = []
    for _ in range(2):
        m = b[e]; layers.append([struct.unpack_from('>3h', b, e+1+6*i) for i in range(m)]); e += 1+6*m
    print(name, 'size', w, h, 'objects', [len(l) for l in layers], 'left', len(b)-e); return im, layers
if __name__ == '__main__':
    print('sheets', len(SHEETS), 'frames', len(FR), 'anims', len(AN), 'anim frames', sum(map(len, AN)), 'left', len(d)-o)
    c = Image.new('RGBA', (1300, 1000), (70, 70, 90, 255)); D = ImageDraw.Draw(c); n = 0
    for a in (0, 48, 7, 8, 716, 674, 41, 144, 150, 200, 260, 300, 350, 400, 450, 500, 560, 600, 640, 700, 740, 756, 761, 790):
        X, Y = 20+n % 8*160, 60+n//8*330; D.text((X, Y-50), str(a), fill='yellow'); n += 1
        if a < len(AN) and AN[a]:
            try: draw(c, a, 0, X+40, Y+120)
            except Exception as e: print('anim', a, e)
    c.save(root/'anims.png')
    A = arr('var_short_arr_a')
    for m, t in (('map_macromap.bin', 'tileset_macromap.png'), ('map_streetside.bin', 'tileset_streetside.png'), ('map_district_art.bin', 'tileset_streetside.png'), ('map_district_fashion.bin', 'tileset_streetside.png'), ('map_district_festival.bin', 'tileset_streetside.png'), ('map_district_sports.bin', 'tileset_streetside.png')):
        im, L = tilemap(m, t)
        im.save(root/(m[:-4]+'.png'))
