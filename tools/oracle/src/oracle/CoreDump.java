package oracle;

import java.io.PrintWriter;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.Arrays;
import j2me.Phone;
import javax.microedition.lcdui.*;
import sims3.GameState;

/** Runs parts of the original code alone and writes what they give. The new core must give the same: see CoreCheck.kt. args: gameResourcesDir outDir */
public class CoreDump {
    static final int W = 240, H = 320;

    public static void main(String[] args) throws Exception {
        Path out = Files.createDirectories(Path.of(args[1]));
        Phone.host = new Main(Path.of(args[0]), out);
        GameState s = new GameState();
        Class<?> l = Class.forName("l"), c = Class.forName("c"), z = Class.forName("z"), I = int.class, A = int[].class, V = void.class, B = boolean.class;

        try (PrintWriter w = new PrintWriter(out.resolve("math.txt").toFile())) {
            Method mul = GameState.method(s.x, "f", I, I, I), div = GameState.method(s.x, "g", I, I, I), cos = GameState.method(s.x, "c", I, I),
                sin = GameState.method(s.x, "d", I, I), step = GameState.method(s.x, "b", I, I, I, I), next = GameState.method(s.x, "d", I), nextInt = GameState.method(s.x, "n", I),
                range = GameState.method(s.u, "a", I, I, I);
            GameState.method(s.x, "L", V).invoke(null);
            for (int i = 0; i < 2000; i++) w.println(i % 3 == 0 ? nextInt.invoke(null) : i % 3 == 1 ? next.invoke(null) : range.invoke(null, -i, i / 7));
            long r = 12345;
            for (int i = 0; i < 20000; i++) {
                int a = (int) (r = r * 6364136223846793005L + 1442695040888963407L) >> (i % 20), b = (int) ((r >>> 32) | 1) >> (i % 17) | 1;
                w.println(mul.invoke(null, a, b) + " " + div.invoke(null, a, b) + " " + cos.invoke(null, a) + " " + sin.invoke(null, a) + " " + step.invoke(null, 0, 58982, a & 0x1FFFF));
            }
            Method root = GameState.method(s.x, "h", I, I), acos = GameState.method(s.x, "g", I, I), angle = GameState.method(s.x, "m", I, I, I), turn = GameState.method(s.x, "f", I, I);
            for (int i = 0; i < 20000; i++) {
                int a = (int) (r = r * 6364136223846793005L + 1442695040888963407L) >> (i % 20), b = (int) (r >>> 32) >> 8 + i % 17;
                w.println(root.invoke(null, a & 0x7FFFFFFF) + " " + acos.invoke(null, (a & 0x3FFFF) - 131072) + " " + angle.invoke(null, b, a >> 10) + " " + turn.invoke(null, b));
            }
        }

        // the loading steps of the original, only for graphics
        GameState.field(s.x, "a", Canvas.class).set(null, new Canvas() { @Override protected void paint(Graphics g) { } });
        GameState.method(s.x, "R", V).invoke(null);
        GameState.method(s.x, "m", V).invoke(null);
        GameState.method(s.x, "a", B).invoke(null);
        Method images = GameState.method(s.x, "b", B), animations = GameState.method(s.x, "c", B);
        while (!(Boolean) images.invoke(null)) { }
        while (!(Boolean) animations.invoke(null)) { }
        short[] sheets = (short[]) GameState.get(GameState.field(Class.forName("t"), "a", short[].class), null);
        Method load = GameState.method(s.x, "a", B, I);
        for (short n : sheets) if (!(Boolean) load.invoke(null, (int) n)) throw new IllegalStateException("sheet " + n);

        Image screen = Image.createImage(W, H);
        Object graphics = Arrays.stream(l.getDeclaredConstructors()).findFirst().map(k -> { k.setAccessible(true); try { return k.newInstance(); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } }).get();
        GameState.method(l, "a", V, Object.class).invoke(graphics, screen.getGraphics());
        GameState.field(s.x, "b", l).set(null, graphics);
        if ("life".equals(System.getenv("CORE_PART"))) { TextDump.write(s, out, graphics, screen); LifeDump.write(s, out, graphics, screen); System.out.flush(); Runtime.getRuntime().halt(0); }
        if (java.util.List.of("screens", "pages", "minigames", "play").contains(String.valueOf(System.getenv("CORE_PART")))) { TextDump.write(s, out, graphics, screen); LifeDump.prepare(s); WorldDump.write(s, out, screen, graphics); System.out.flush(); Runtime.getRuntime().halt(0); }
        if (java.util.List.of("deeds", "talks").contains(String.valueOf(System.getenv("CORE_PART")))) { TextDump.write(s, out, graphics, screen); LifeDump.prepare(s); WorldDump.write(s, out, screen, graphics); System.out.flush(); Runtime.getRuntime().halt(0); }
        Method color = GameState.method(l, "a", V, I), draw = GameState.method(s.x, "a", V, I, I, I, I), frames = GameState.method(s.x, "a", I, I);
        int[] px = screen.pixels();
        try (PrintWriter w = new PrintWriter(out.resolve("animations.txt").toFile())) {
            for (int a = 0; a < 798; a++) for (int f = 0, n = (Integer) frames.invoke(null, a); f < n; f++) {
                StringBuilder b = new StringBuilder(a + " " + f);
                for (int k = 0; k < 4; k++) {
                    Arrays.fill(px, 0xFF405060);
                    color.invoke(graphics, 0);
                    draw.invoke(null, a | (k & 1) << 14, f, k < 2 ? 120 : 3, k < 2 ? 200 : 5);
                    b.append(' ').append(Arrays.hashCode(px));
                }
                w.println(b);
            }
        }

        // the sheets have no half-transparent pixels, but new content may
        try (PrintWriter w = new PrintWriter(out.resolve("blend.txt").toFile())) {
            Image im = Image.createImage(256, 1);
            for (int i = 0; i < 256; i++) im.pixels()[i] = i << 24 | i * 0x9E3779 & 0xFFFFFF;
            for (int back = 0; back < 256; back++) {
                Arrays.fill(px, 0xFF000000 | back * 0x7F4A7C & 0xFFFFFF);
                screen.getGraphics().drawRegion(im, 0, 0, 240, 1, 2, 0, 0, 20);
                w.println(Arrays.hashCode(px));
            }
        }

        // recolouring: replace colours taken from the palette of the sheet itself, so that chains of replacements happen too
        Method recolor = GameState.method(s.x, "a", c, I, A, A);
        try (PrintWriter w = new PrintWriter(out.resolve("recolor.txt").toFile())) {
            for (int i = 0; i < sheets.length; i++) {
                int[] plain = pixels(recolor.invoke(null, (int) sheets[i], new int[] {0xFF00FF}, new int[] {0}), c);
                int[] from = Arrays.stream(plain).map(v -> v & 0xFFFFFF).distinct().limit(6).toArray(), to = new int[from.length];
                for (int k = 0; k < to.length; k++) to[k] = k % 2 == 0 && k + 1 < to.length ? from[k + 1] : 0x123456 * (k + 1) & 0xFFFFFF;
                w.println(i + " " + join(from) + " " + join(to) + " " + Arrays.hashCode(plain) + " " + Arrays.hashCode(pixels(recolor.invoke(null, (int) sheets[i], from, to), c)));
            }
        }

        try (PrintWriter w = new PrintWriter(out.resolve("player.txt").toFile())) {
            Object player = z.getDeclaredConstructor().newInstance();
            Method play = GameState.method(z, "a", V, I, I), advance = GameState.method(z, "a", B, I);
            java.util.Random r = new java.util.Random(7);
            int last = 0;
            for (int i = 0; i < 40000; i++) {
                if (i % 25 == 0) {
                    if (r.nextInt(3) > 0) last = r.nextInt(798);
                    while ((Integer) frames.invoke(null, last) == 0) last = r.nextInt(798);
                    int flags = r.nextInt(2) * 4 + r.nextInt(2) * 16;
                    play.invoke(player, last, flags);
                    w.println("play " + last + " " + flags);
                }
                int ms = r.nextInt(180);
                w.println(ms + " " + advance.invoke(player, ms) + " " + GameState.get(GameState.field(z, "b", I), player) + " " + GameState.method(z, "a", B).invoke(player));
            }
        }
        // the menu and the people take as long as all the rest, so they are made by other processes, see core-check.sh
        String part = System.getenv("CORE_PART"); boolean all = !"menu".equals(part);
        TextDump.write(s, out, graphics, screen);
        if ("scenes".equals(part) || "people".equals(part)) { WorldDump.write(s, out, screen, graphics); System.exit(0); } // while working on places
        if (all) MapDump.write(s, out, screen);
        WorldDump.write(s, out, screen, graphics);
        UiDump.write(s, out, screen, graphics);
        if (all) EditorDump.write(s, out, screen);
        if (!"rest".equals(part)) MenuDump.write(s, Path.of(args[0]), out, screen);
        DataDump.write(s, out);
        System.out.println("reference written to " + out);
        Runtime.getRuntime().halt(0);
    }
    private static int[] pixels(Object wrapped, Class<?> c) { return ((Image) GameState.get(GameState.field(c, "a", Image.class), wrapped)).pixels(); }
    private static String join(int[] v) { return String.join(",", Arrays.stream(v).mapToObj(Integer::toString).toArray(String[]::new)); }
}
