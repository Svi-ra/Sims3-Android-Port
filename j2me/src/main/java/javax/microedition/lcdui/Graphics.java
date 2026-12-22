package javax.microedition.lcdui;

import j2me.Phone;

/** Software renderer into an int array. No platform graphics: a frame is bit-identical on a PC and on Android. */
public class Graphics {
    private final int[] dst;
    private final int dw, dh;
    private int color = 0xFF000000;
    private int cx, cy, cw, ch;      // clip as the game set it
    private int x0, y0, x1, y1;      // clip limited to the image, x1/y1 exclusive

    Graphics(Image im) { dst = im.px; dw = im.w; dh = im.h; setClip(0, 0, dw, dh); }

    public void setColor(int rgb) { color = 0xFF000000 | rgb; }
    public void setColor(int r, int g, int b) { setColor((r & 255) << 16 | (g & 255) << 8 | b & 255); }
    public int getColor() { return color & 0xFFFFFF; }
    public Font getFont() { return Font.DEFAULT; }

    public void setClip(int x, int y, int w, int h) {
        cx = x; cy = y; cw = Math.max(0, w); ch = Math.max(0, h);
        x0 = Math.max(0, x); y0 = Math.max(0, y);
        x1 = (int) Math.min(dw, (long) x + cw); y1 = (int) Math.min(dh, (long) y + ch);
    }
    public int getClipX() { return cx; }
    public int getClipY() { return cy; }
    public int getClipWidth() { return cw; }
    public int getClipHeight() { return ch; }

    private void dot(int x, int y) { if (x >= x0 && x < x1 && y >= y0 && y < y1) dst[y * dw + x] = color; }
    /** Pixels xa..xb inclusive. */
    private void span(int xa, int xb, int y) {
        if (y < y0 || y >= y1) return;
        if (xa < x0) xa = x0;
        if (xb >= x1) xb = x1 - 1;
        for (int o = y * dw + xa, e = y * dw + xb; o <= e; o++) dst[o] = color;
    }

    public void fillRect(int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        for (int j = Math.max(y, y0), e = (int) Math.min(y1, (long) y + h); j < e; j++) span(x, x + w - 1, j);
    }
    public void drawRect(int x, int y, int w, int h) {
        if (w < 0 || h < 0) return;
        span(x, x + w, y);
        span(x, x + w, y + h);
        for (int j = y + 1; j < y + h; j++) { dot(x, j); dot(x + w, j); }
    }
    public void drawLine(int xa, int ya, int xb, int yb) {
        if (ya == yb) { span(Math.min(xa, xb), Math.max(xa, xb), ya); return; }
        int dx = Math.abs(xb - xa), dy = -Math.abs(yb - ya), sx = xa < xb ? 1 : -1, sy = ya < yb ? 1 : -1, e = dx + dy;
        while (true) {
            dot(xa, ya);
            if (xa == xb && ya == yb) return;
            int e2 = 2 * e;
            if (e2 >= dy) { e += dy; xa += sx; }
            if (e2 <= dx) { e += dx; ya += sy; }
        }
    }
    public void fillTriangle(int xa, int ya, int xb, int yb, int xc, int yc) {
        int top = Math.max(y0, Math.min(ya, Math.min(yb, yc))), bottom = Math.min(y1 - 1, Math.max(ya, Math.max(yb, yc)));
        for (int y = top; y <= bottom; y++) {
            lo = Integer.MAX_VALUE; hi = Integer.MIN_VALUE;
            edge(xa, ya, xb, yb, y); edge(xb, yb, xc, yc, y); edge(xc, yc, xa, ya, y);
            if (lo <= hi) span(lo, hi, y);
        }
    }
    private int lo, hi;
    private void edge(int xa, int ya, int xb, int yb, int y) {
        if (y < Math.min(ya, yb) || y > Math.max(ya, yb)) return;
        if (ya == yb) { lo = Math.min(lo, Math.min(xa, xb)); hi = Math.max(hi, Math.max(xa, xb)); return; }
        int x = xa + Math.round((float) ((xb - xa) * (y - ya)) / (yb - ya));
        lo = Math.min(lo, x); hi = Math.max(hi, x);
    }

    /** The game only draws full ellipses. */
    public void fillArc(int x, int y, int w, int h, int start, int angle) { ellipse(x, y, w, h, true); }
    public void drawArc(int x, int y, int w, int h, int start, int angle) { ellipse(x, y, w + 1, h + 1, false); }
    private void ellipse(int x, int y, int w, int h, boolean fill) {
        if (w <= 0 || h <= 0) return;
        int prev = -1;
        for (int j = 0; j < h; j++) {
            int in = inset(j, w, h);
            if (fill) span(x + in, x + w - 1 - in, y + j);
            else {
                // connect to the narrower neighbouring row so that the outline has no gaps
                int narrow = Math.max(j > 0 ? prev : (w - 1) / 2, j + 1 < h ? inset(j + 1, w, h) : (w - 1) / 2);
                int to = Math.max(in, Math.min(narrow - 1, (w - 1) / 2));
                if (j == 0 || j == h - 1) to = (w - 1) / 2;
                span(x + in, x + to, y + j);
                span(x + w - 1 - to, x + w - 1 - in, y + j);
            }
            prev = in;
        }
    }
    private static int inset(int j, int w, int h) {
        double t = (2.0 * j + 1 - h) / h;
        return Math.max(0, Math.min((w - 1) / 2, (int) Math.round(w / 2.0 * (1 - Math.sqrt(1 - t * t)))));
    }

    public void drawString(String s, int x, int y, int anchor) { Phone.logOnce("system font text is not drawn: " + s); }
    public void drawSubstring(String s, int offset, int len, int x, int y, int anchor) { drawString(s.substring(offset, offset + len), x, y, anchor); }

    public void drawImage(Image im, int x, int y, int anchor) { blit(im, 0, 0, im.w, im.h, 0, x, y, anchor); }
    public void drawRegion(Image im, int sx, int sy, int w, int h, int transform, int x, int y, int anchor) {
        if (sx < 0 || sy < 0 || sx + w > im.w || sy + h > im.h) {
            Phone.logOnce("drawRegion outside the image: " + sx + "," + sy + " " + w + "x" + h + " of " + im.w + "x" + im.h);
            throw new IllegalArgumentException("region");
        }
        if (w > 0 && h > 0) blit(im, sx, sy, w, h, transform, x, y, anchor);
    }

    /** transform: MIDP values 0 none, 1 mirror+180, 2 mirror, 3 180, 4 mirror+270, 5 90, 6 270, 7 mirror+90. */
    private void blit(Image im, int sx, int sy, int w, int h, int transform, int x, int y, int anchor) {
        boolean swap = transform >= 4;
        int tw = swap ? h : w, th = swap ? w : h;
        if ((anchor & 8) != 0) x -= tw; else if ((anchor & 1) != 0) x -= tw / 2;
        if ((anchor & 32) != 0) y -= th; else if ((anchor & 2) != 0) y -= th / 2;
        int xa = Math.max(x, x0), xb = Math.min(x + tw, x1), ya = Math.max(y, y0), yb = Math.min(y + th, y1);
        if (xa >= xb || ya >= yb) return;
        // source offset of the first pixel and steps along the destination axes
        int s = sx + sy * im.w, a = w - 1, b = (h - 1) * im.w, start, ix, iy;
        switch (transform) {
            case 0: start = s; ix = 1; iy = im.w; break;
            case 1: start = s + b; ix = 1; iy = -im.w; break;
            case 2: start = s + a; ix = -1; iy = im.w; break;
            case 3: start = s + a + b; ix = -1; iy = -im.w; break;
            case 4: start = s; ix = im.w; iy = 1; break;
            case 5: start = s + b; ix = -im.w; iy = 1; break;
            case 6: start = s + a; ix = im.w; iy = -1; break;
            case 7: start = s + a + b; ix = -im.w; iy = -1; break;
            default: throw new IllegalArgumentException("transform " + transform);
        }
        int[] src = im.px, out = dst;
        start += (xa - x) * ix + (ya - y) * iy;
        for (int j = ya; j < yb; j++, start += iy) {
            for (int o = j * dw + xa, e = j * dw + xb, p = start; o < e; o++, p += ix) {
                int c = src[p], al = c >>> 24;
                if (al == 255) out[o] = c;
                else if (al != 0) {
                    int d = out[o], n = 255 - al;
                    out[o] = 0xFF000000 | div((c >> 16 & 255) * al + (d >> 16 & 255) * n) << 16
                            | div((c >> 8 & 255) * al + (d >> 8 & 255) * n) << 8 | div((c & 255) * al + (d & 255) * n);
                }
            }
        }
    }
    private static int div(int v) { return (v + 127) / 255; }
}
