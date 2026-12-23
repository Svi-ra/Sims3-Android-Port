package oracle;

import j2me.Phone;
import j2me.ScriptHost;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;

/** The original game on a PC, headless. args: gameResourcesDir outDir tokens... (see ScriptHost). */
public class Main extends ScriptHost {
    private final Path res, out;

    Main(Path res, Path out) { this.res = res; this.out = out; }

    @Override public InputStream resource(String n) {
        try { return new ByteArrayInputStream(Files.readAllBytes(res.resolve(n.substring(1)))); } catch (IOException e) { return null; }
    }
    @Override public void log(String m) { System.out.println("[" + elapsed() + "] " + m); }
    /** The records of the game as they are now: used to check the reading of them, see OriginalSave. */
    @Override public void save(String name, byte[] data) {
        super.save(name, data);
        try { Files.write(out.resolve(name + ".rms"), data); } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    @Override protected void screenshot(String name, int[] px) throws IOException {
        BufferedImage im = new BufferedImage(Phone.W, Phone.H, BufferedImage.TYPE_INT_RGB);
        im.setRGB(0, 0, Phone.W, Phone.H, px, 0, Phone.W);
        javax.imageio.ImageIO.write(im, "png", out.resolve(name + ".png").toFile());
    }
    @Override protected void finished(String frames, String summary, int code) {
        try { Files.writeString(out.resolve("frames.txt"), frames); } catch (IOException e) { e.printStackTrace(); code = 3; }
        System.out.println(summary);
        Runtime.getRuntime().halt(code);
    }
    public static void main(String[] a) throws Exception {
        Path out = Files.createDirectories(Path.of(a[1]));
        new Main(Path.of(a[0]), out).run(Arrays.copyOfRange(a, 2, a.length));
    }
}
