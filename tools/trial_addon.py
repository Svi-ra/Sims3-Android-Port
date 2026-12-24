"""Builds the sheets of addons/trial out of the pictures in addons/trial/art (made with PixelLab, see art/README.md)."""
from PIL import Image
import os
OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'addons', 'trial')
NONE = 255

def art(name):
    im = Image.open(os.path.join(OUT, 'art', name + '.png')).convert('RGBA')
    im.putalpha(im.getchannel('A').point(lambda a: 255 if a > 127 else 0))
    return im

def lit(im, part):
    """The lamp switched on, as the lamps of the game show it: the same colours nearer to white, the dark outline less."""
    out = im.copy()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = im.getpixel((x, y))
            k = part if r + g + b > 240 else part / 3
            out.putpixel((x, y), (round(r + (255 - r) * k), round(g + (255 - g) * k), round(b + (255 - b) * k), a))
    return out

def spots(im):
    """A few cream spots on the cap, so that it is seen to be a mushroom. Only over the red of the cap."""
    for x, y, w, h in ((6, 6, 2, 2), (12, 5, 2, 1), (11, 10, 3, 2), (4, 12, 2, 1), (15, 12, 1, 1)):
        for i in range(x, x + w):
            for j in range(y, y + h):
                r, g, b, a = im.getpixel((i, j))
                if a and r > g + 40: im.putpixel((i, j), (236, 214, 190, a) if j == y else (222, 190, 166, a))
    return im

def save(pictures, name):
    """Side by side, with a palette; the game reads no other PNGs."""
    w, h = pictures[0].size
    sheet = Image.new('RGBA', (w * len(pictures), h))
    for i, p in enumerate(pictures): sheet.paste(p, (i * w, 0))
    pixels = list(sheet.getdata())
    colors = sorted({p[:3] for p in pixels if p[3]})
    if len(colors) > NONE: raise SystemExit(name + ': too many colours')
    number = {c: i for i, c in enumerate(colors)}
    out = Image.new('P', sheet.size, NONE)
    out.putpalette([v for c in colors + [(255, 0, 255)] * (256 - len(colors)) for v in c])
    out.putdata([number[p[:3]] if p[3] else NONE for p in pixels])
    out.save(os.path.join(OUT, name), transparency=NONE)

def main():
    lamp = art('lamp')
    lamp = spots(lamp.crop(lamp.getchannel('A').getbbox()))
    save([lamp, lit(lamp, 0.22), lit(lamp, 0.28)], 'lamp.png')
    save([art('mushroom'), art('soup')], 'icons.png')
    print('lamp', lamp.size)

if __name__ == '__main__': main()
