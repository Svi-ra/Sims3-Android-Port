package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.file.Path;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/** The screen of the original where a person is made, with its own steps, for CoreCheck.kt. Must be the last: it changes sheets of the original. */
class EditorDump {
    static void write(GameState s, Path out, Image screen) throws Exception {
        Class<?> I = int.class, V = void.class, B = boolean.class, z = Class.forName("z");
        Constructor<?> app = Class.forName("g").getDeclaredConstructor(); app.setAccessible(true); app.newInstance(); // the clock counts from it
        int[] px = screen.pixels();
        Random r = new Random(23);
        GameState.field(Class.forName("h"), "a", B).set(null, false);
        Method open = GameState.method(s.x, "G", V, I), dress = GameState.method(s.x, "b", V, B), step = GameState.method(s.x, "q", V, I, I), clock = GameState.method(Class.forName("q"), "a", long.class);
        Method at = GameState.method(s.x, "i", I, I, I), name = GameState.method(s.u, "a", I, I);
        Field screenKind = GameState.field(s.x, "bl", I), last = GameState.field(s.x, "e", long.class), passed = GameState.field(s.x, "bo", I), random = GameState.field(s.x, "f", long.class);
        Field next = GameState.field(s.x, "O", I), drop = GameState.field(s.x, "P", I), now = GameState.field(s.x, "ew", I), before = GameState.field(s.x, "ex", I);
        Field looks = GameState.field(s.j, "h", byte[][].class), row = GameState.field(s.x, "br", I), value = GameState.field(s.x, "bB", I);
        GameState.field(s.x, "en", I).set(null, 1); GameState.field(s.x, "D", I).set(null, -1); GameState.field(s.x, "bm", I).set(null, 0);
        try (PrintWriter w = new PrintWriter(out.resolve("editor.txt").toFile())) {
            for (int n = 0; n < 40; n++) {
                long seed = 5000 + n * 991L;
                // nothing from the visit before
                for (String f : new String[] {"m", "n", "o"}) { Constructor<?> c = z.getDeclaredConstructor(); c.setAccessible(true); GameState.field(s.x, f, z).set(null, c.newInstance()); }
                value.set(null, 0);
                screenKind.set(null, 0); random.set(null, seed);
                GameState.method(s.x, "v", V).invoke(null);
                open.invoke(null, 10); dress.invoke(null, false);
                now.set(null, 0); before.set(null, 0); next.set(null, 0); drop.set(null, 0);
                w.println("open " + seed + " " + name.invoke(null, 2) + " " + name.invoke(null, 4));
                int held = 0;
                for (int k = 0; k < 150; k++) {
                    if (r.nextInt(3) > 0) held = r.nextInt(4) == 0 ? 0 : k < 12 && n % 3 > 0 ? 8 << r.nextInt(2) : 8 << r.nextInt(4);
                    Object a = now.get(null), b = before.get(null);
                    next.set(null, held);
                    Arrays.fill(px, 0xFF405060); screen.getGraphics().setClip(0, 0, 240, 320);
                    last.set(null, (Long) clock.invoke(null) - r.nextInt(140));
                    step.invoke(null, 1, 1);
                    if ((Integer) screenKind.get(null) != 10) throw new IllegalStateException("left the editor");
                    int h = 1;
                    for (int y = 0; y < 320; y += 7) for (int x = 0; x < 240; x += 9) h = h * 31 + (Integer) at.invoke(null, x, y);
                    w.println("step " + a + " " + b + " " + passed.get(null) + " " + row.get(null) + " " + value.get(null) + " "
                        + Arrays.toString(((byte[][]) looks.get(s.player()))[0]).replace(" ", "") + " " + h + " " + Arrays.hashCode(px));
                }
            }
        }
    }
}
