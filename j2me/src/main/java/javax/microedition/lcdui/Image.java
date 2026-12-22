package javax.microedition.lcdui;

import j2me.Phone;
import j2me.Png;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public class Image {
    final int w, h;
    /** 0xAARRGGBB */
    final int[] px;

    Image(int w, int h, int[] px) { this.w = w; this.h = h; this.px = px; }

    public static Image createImage(int w, int h) {
        if (w <= 0 || h <= 0) throw new IllegalArgumentException(w + "x" + h);
        int[] px = new int[w * h];
        java.util.Arrays.fill(px, 0xFFFFFFFF);
        return new Image(w, h, px);
    }
    public static Image createImage(String name) throws IOException {
        InputStream in = Phone.host.resource(name);
        if (in == null) throw new IOException(name);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return createImage(out.toByteArray(), 0, out.size());
        } finally { in.close(); }
    }
    public static Image createImage(byte[] data, int offset, int length) {
        Png p = Png.decode(data, offset, length);
        return new Image(p.width, p.height, p.argb);
    }
    public Graphics getGraphics() { return new Graphics(this); }
    public int getWidth() { return w; }
    public int getHeight() { return h; }
    /** For tests. */
    public int[] pixels() { return px; }
}
