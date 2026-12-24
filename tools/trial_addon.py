"""Draws the pictures of addons/trial. All of them are our own, nothing is taken from the game."""
from PIL import Image, ImageDraw
import os
OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'addons', 'trial')
COLORS = [(255, 0, 255), (40, 24, 32), (150, 30, 40), (205, 50, 50), (240, 110, 90), (250, 240, 220), (214, 196, 168), (160, 136, 112), (96, 78, 70), (255, 236, 130), (255, 250, 200), (120, 84, 50), (170, 128, 80)]
NONE, LINE, DARK, RED, LIGHT, WHITE, CREAM, SHADE, DEEP, GLOW, BRIGHT, WOOD, WOOD_LIGHT = range(13)

def new(w, h):
    im = Image.new('P', (w, h), NONE); im.putpalette([c for rgb in COLORS for c in rgb]); return im
def save(im, name): im.save(os.path.join(OUT, name), transparency=NONE, bits=4)

def cap(d, x, y, w, h, lit):
    d.pieslice((x, y, x + w, y + 2 * h), 180, 360, fill=LIGHT if lit else RED, outline=LINE)
    d.pieslice((x + 2, y + 2, x + w - 6, y + 2 * h - 6), 180, 270, fill=GLOW if lit else LIGHT)
    d.line((x, y + h, x + w, y + h), fill=LINE); d.line((x + 1, y + h - 1, x + w - 1, y + h - 1), fill=RED if lit else DARK)
    for (dx, dy, s) in ((w // 4, h // 2, 2), (w // 2, h // 4, 3), (w * 3 // 4 - 1, h // 2 + 1, 2)): d.ellipse((x + dx, y + dy, x + dx + s, y + dy + s), fill=BRIGHT if lit else WHITE)

def lamp(d, x, lit, wide=False):
    d.ellipse((x + 5, 38, x + 18, 45), fill=WOOD, outline=LINE); d.ellipse((x + 7, 38, x + 16, 42), fill=WOOD_LIGHT)
    d.polygon([(x + 9, 16), (x + 14, 16), (x + 15, 41), (x + 8, 41)], fill=GLOW if lit else CREAM, outline=LINE)
    d.line((x + 13, 18, x + 14, 40), fill=CREAM if lit else SHADE)
    cap(d, x + 1, 2 if not wide else 1, 21, 14 if not wide else 15, lit)

def main():
    os.makedirs(OUT, exist_ok=True)
    im = new(72, 48); d = ImageDraw.Draw(im)
    lamp(d, 0, False); lamp(d, 24, True); lamp(d, 48, True, True)
    save(im, 'lamp.png')
    im = new(36, 18); d = ImageDraw.Draw(im)
    d.polygon([(6, 8), (11, 8), (12, 16), (5, 16)], fill=CREAM, outline=LINE); cap(d, 1, 1, 15, 8, False)
    d.pieslice((19, 1, 34, 16), 0, 180, fill=WOOD, outline=LINE); d.ellipse((19, 5, 34, 11), fill=CREAM, outline=LINE)
    d.ellipse((23, 6, 26, 9), fill=RED); d.ellipse((28, 7, 31, 9), fill=LIGHT)
    save(im, 'icons.png')
if __name__ == '__main__': main()
