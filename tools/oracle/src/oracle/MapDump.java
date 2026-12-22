package oracle;

import java.io.PrintWriter;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/** Maps of the original code, for CoreCheck.kt. */
class MapDump {
    static final String[][] MAPS = {
        {"macromap", "tileset_macromap"}, {"streetside", "tileset_streetside"}, {"district_art", "tileset_streetside"},
        {"district_fashion", "tileset_streetside"}, {"district_festival", "tileset_streetside"}, {"district_sports", "tileset_streetside"}};

    static void write(GameState s, Path out, Image screen) throws Exception {
        Class<?> i = Class.forName("i"), c = Class.forName("c"), I = int.class, S = short[].class;
        String[] names = (String[]) GameState.get(GameState.field(s.x, "c", String[].class), null);
        Method picture = GameState.method(s.x, "a", c, I), draw = GameState.method(i, "a", void.class, boolean.class, I, I, I, I, I, I);
        Constructor<?> open = i.getDeclaredConstructor(I, c);
        open.setAccessible(true);
        int[] px = screen.pixels();
        Random r = new Random(5);
        try (PrintWriter w = new PrintWriter(out.resolve("maps.txt").toFile())) {
            for (String[] m : MAPS) {
                Object map = open.newInstance(index(names, "map_" + m[0] + ".bin"), picture.invoke(null, index(names, m[1] + ".png")));
                int columns = (Integer) GameState.get(GameState.field(i, "g", I), map), rows = (Integer) GameState.get(GameState.field(i, "h", I), map);
                w.println(m[0] + " size " + columns + " " + rows);
                w.println(m[0] + " objects " + Arrays.toString((short[]) GameState.get(GameState.field(i, "a", S), map)));
                w.println(m[0] + " decorations " + Arrays.toString((short[]) GameState.get(GameState.field(i, "b", S), map)));
                for (int k = 0; k < 1500; k++) {
                    // whole screens over the map and beyond its edges, then small windows
                    int x = r.nextInt(columns * 16 + 240) - 240, y = r.nextInt(rows * 8 + 320) - 320;
                    int dx = k % 2 == 0 ? 0 : r.nextInt(100), dy = k % 2 == 0 ? 0 : r.nextInt(100), width = k % 2 == 0 ? 240 : r.nextInt(140), height = k % 2 == 0 ? 320 : r.nextInt(200);
                    Arrays.fill(px, 0xFF405060);
                    draw.invoke(map, false, x, y, dx, dy, width, height);
                    w.println(m[0] + " draw " + x + " " + y + " " + dx + " " + dy + " " + width + " " + height + " " + Arrays.hashCode(px));
                }
            }
        }
        Method[] ground = {GameState.method(s.y, "a", I, I, I), GameState.method(s.y, "b", I, I, I), GameState.method(s.y, "e", I, I, I), GameState.method(s.y, "f", I, I, I)};
        try (PrintWriter w = new PrintWriter(out.resolve("ground.txt").toFile())) {
            for (int k = 0; k < 5000; k++) {
                int x = r.nextInt() >> 4, y = r.nextInt() >> 4;
                w.print(x + " " + y);
                for (Method g : ground) w.print(" " + g.invoke(null, x, y));
                w.println();
            }
        }
    }
    private static int index(String[] names, String name) {
        int n = Arrays.asList(names).indexOf(name);
        if (n < 0) throw new IllegalStateException(name);
        return n;
    }
}
