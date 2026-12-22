package j2me;

import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** Small PNG decoder (non-interlaced, up to 8 bits per channel) that gives the same pixels on every platform. */
public final class Png {
    public int width, height;
    public int[] argb;

    private static int i32(byte[] b, int o) {
        return (b[o] & 255) << 24 | (b[o + 1] & 255) << 16 | (b[o + 2] & 255) << 8 | b[o + 3] & 255;
    }

    public static Png decode(byte[] b, int off, int len) {
        if (len < 33 || i32(b, off) != 0x89504E47) throw new IllegalArgumentException("not a PNG");
        Png p = new Png();
        int end = off + len, depth = 0, type = 0;
        int[] pal = null;
        byte[] trns = null, raw = null;
        int rawLen = 0, bpp = 1, stride = 0;
        Inflater inf = new Inflater();
        try {
            for (int o = off + 8; o + 12 <= end; ) {
                int n = i32(b, o), t = i32(b, o + 4), d = o + 8;
                if (n < 0 || d + n > end) throw new IllegalArgumentException("truncated PNG");
                if (t == 0x49484452) { // IHDR
                    p.width = i32(b, d); p.height = i32(b, d + 4); depth = b[d + 8]; type = b[d + 9];
                    if (p.width <= 0 || p.height <= 0 || depth > 8 || b[d + 12] != 0) throw new IllegalArgumentException("unsupported PNG");
                    int ch = type == 2 ? 3 : type == 4 ? 2 : type == 6 ? 4 : 1;
                    bpp = Math.max(1, ch * depth / 8);
                    stride = (p.width * ch * depth + 7) / 8;
                    raw = new byte[(stride + 1) * p.height];
                } else if (t == 0x504C5445) { // PLTE
                    pal = new int[256];
                    for (int i = 0; i < n / 3; i++) pal[i] = 0xFF000000 | (b[d + i * 3] & 255) << 16 | (b[d + i * 3 + 1] & 255) << 8 | b[d + i * 3 + 2] & 255;
                } else if (t == 0x74524E53) { // tRNS
                    trns = new byte[n];
                    System.arraycopy(b, d, trns, 0, n);
                } else if (t == 0x49444154) { // IDAT
                    inf.setInput(b, d, n);
                    for (int r; rawLen < raw.length && (r = inf.inflate(raw, rawLen, raw.length - rawLen)) > 0; ) rawLen += r;
                } else if (t == 0x49454E44) break; // IEND
                o = d + n + 4;
            }
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("bad PNG data");
        } finally { inf.end(); }
        if (raw == null || rawLen < raw.length || type == 3 && pal == null) throw new IllegalArgumentException("incomplete PNG");
        if (type == 3 && trns != null) for (int i = 0; i < trns.length && i < 256; i++) pal[i] = pal[i] & 0xFFFFFF | (trns[i] & 255) << 24;
        p.unfilter(raw, stride, bpp);
        p.argb = new int[p.width * p.height];
        int max = (1 << depth) - 1;
        for (int y = 0, q = 0; y < p.height; y++) {
            int row = y * (stride + 1) + 1;
            for (int x = 0; x < p.width; x++, q++) {
                int c;
                if (type == 3 || type == 0) {
                    int bit = x * depth, v = (raw[row + (bit >> 3)] & 255) >> (8 - depth - (bit & 7)) & max;
                    if (type == 3) c = pal[v];
                    else {
                        int g = v * 255 / max;
                        c = (trns != null && ((trns[0] & 255) << 8 | trns[1] & 255) == v ? 0 : 0xFF000000) | g * 0x10101;
                    }
                } else if (type == 4) {
                    int o = row + x * 2;
                    c = (raw[o + 1] & 255) << 24 | (raw[o] & 255) * 0x10101;
                } else {
                    int o = row + x * bpp;
                    c = (raw[o] & 255) << 16 | (raw[o + 1] & 255) << 8 | raw[o + 2] & 255;
                    if (type == 6) c |= (raw[o + 3] & 255) << 24;
                    else if (trns == null || c != ((trns[1] & 255) << 16 | (trns[3] & 255) << 8 | trns[5] & 255)) c |= 0xFF000000;
                }
                p.argb[q] = c;
            }
        }
        return p;
    }

    private void unfilter(byte[] r, int stride, int bpp) {
        for (int y = 0; y < height; y++) {
            int o = y * (stride + 1), f = r[o++], up = o - stride - 1;
            for (int i = 0; i < stride; i++) {
                int a = i >= bpp ? r[o + i - bpp] & 255 : 0, b = y > 0 ? r[up + i] & 255 : 0, c = i >= bpp && y > 0 ? r[up + i - bpp] & 255 : 0, v;
                switch (f) {
                    case 0: v = 0; break;
                    case 1: v = a; break;
                    case 2: v = b; break;
                    case 3: v = a + b >> 1; break;
                    case 4: int e = a + b - c, pa = Math.abs(e - a), pb = Math.abs(e - b), pc = Math.abs(e - c);
                        v = pa <= pb && pa <= pc ? a : pb <= pc ? b : c; break;
                    default: throw new IllegalArgumentException("bad PNG filter " + f);
                }
                r[o + i] += (byte) v;
            }
        }
    }
}
