package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.file.Path;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/** Every type of object of the original under random events: breaking, switching, growing, time. Called by WorldDump. */
class ThingDump {
    static final Class<?> I = int.class, V = void.class, B = boolean.class;
    static void write(GameState s, Path out, Image screen, List<Object> all) throws Exception {
        Class<?> z = Class.forName("z"), rc = Class.forName("r");
        Object world = s.world(), player = s.player(); int[] px = screen.pixels();
        GameState.field(s.p, "a", byte.class).set(null, (byte) 0);
        all.clear(); GameState.field(s.p, "n", B).set(null, true);
        for (String layer : new String[] {"a", "b"}) GameState.field(s.y, layer, Class.forName("i")).set(world, null); // they are as big as the last place
        GameState.method(s.y, "b", V, I).invoke(world, 0);
        Object somebody = null;
        for (Object o : all) if (rc.isInstance(o)) somebody = o;
        GameState.field(s.p, "a", rc).set(null, somebody);
        Field busy = GameState.field(rc, "c", I), fast = GameState.field(s.p, "I", I), real = GameState.field(s.p, "E", I), random = GameState.field(s.x, "f", long.class), place = GameState.field(s.y, "c", I);
        Field changed = GameState.field(s.p, "n", B), cameraX = GameState.field(s.y, "a", I), cameraY = GameState.field(s.y, "b", I);
        Method list = GameState.method(s.p, "a", Array.newInstance(s.a, 0).getClass());
        Method put = GameState.method(s.p, "a", s.a, I, I, I, I, I), save = GameState.method(s.a, "F", V), keep = GameState.method(s.j, "b", V, I, I, I), kept = GameState.method(s.j, "o", I, I, I);
        Method advance = GameState.method(s.a, "d", V, I), draw = GameState.method(s.a, "C", V), left = GameState.method(s.y, "a", I), top = GameState.method(s.y, "b", I);
        Method mapX = GameState.method(s.y, "a", I, I, I), mapY = GameState.method(s.y, "b", I, I, I);
        Field kinds = GameState.field(s.y, "a", byte[].class), states = GameState.field(s.y, "b", short[][].class), flags = GameState.field(s.y, "a", int[].class);
        byte[] kind = (byte[]) kinds.get(world); short[][] pictures = (short[][]) states.get(world); int[] typeFlags = (int[]) flags.get(world);
        String[] simple = {"G", "e", "H", "f", "g", "h", "k", "l", "s", "q"};
        Field[] shown = {GameState.field(s.a, "b", I), GameState.field(s.a, "d", I), GameState.field(s.a, "e", I), GameState.field(s.a, "f", I), GameState.field(s.a, "g", I), GameState.field(s.a, "b", short.class),
            GameState.field(s.a, "j", I), GameState.field(s.a, "p", I), GameState.field(s.a, "q", I), GameState.field(s.a, "d", short.class)};
        Field layers = GameState.field(s.a, "a", Array.newInstance(z, 0).getClass());
        Field[] layer = {GameState.field(z, "a", I), GameState.field(z, "b", I), GameState.field(z, "c", I), GameState.field(z, "d", I)};
        Field atX = GameState.field(s.a, "h", I), atY = GameState.field(s.a, "i", I);
        Method amount = GameState.method(s.p, "b", V, I, I, I);
        Class<?> b0 = Class.forName("b"); Object[] ring = (Object[]) Array.newInstance(b0, 25); // buffers of texts
        for (int k = 0; k < 25; k++) { Constructor<?> c = b0.getDeclaredConstructor(int.class); c.setAccessible(true); ring[k] = c.newInstance(100); }
        GameState.field(s.x, "c", b0.arrayType()).set(null, ring);
        Random r = new Random(77);
        try (PrintWriter w = new PrintWriter(out.resolve("things.txt").toFile())) {
            w.println("house");
            for (int type = 0; type < kind.length; type++) {
                if ((typeFlags[type] & 0x4000) != 0 || type == 5) continue;
                int k = kind[type];
                for (int round = 0; round < (k == 15 ? 12 : k == 3 || k == 9 || k == 21 || (typeFlags[type] & 0x6000000) != 0 ? 4 : 2); round++) {
                    all.clear(); changed.set(null, true);
                    int home = r.nextInt(4) == 0 ? 1 : 0; place.set(world, home);
                    int saved = 0;
                    if (k == 15) saved = r.nextInt(2) == 0 ? 0 : new int[] {1, 2, 3}[r.nextInt(3)];
                    if (type == 65) saved = r.nextInt(3);
                    if (k == 15 && type == 41) saved = 0;
                    if ((typeFlags[type] & 0x2000000) != 0 && r.nextInt(3) == 0) saved |= 0x1000000;
                    if ((typeFlags[type] & 0x4000000) != 0 && r.nextInt(3) == 0) saved |= 0x2000000;
                    if ((typeFlags[type] & 0x6000000) != 0) saved |= r.nextInt(301);
                    keep.invoke(player, home, 5, saved);
                    int x = (r.nextInt(20) << 19) + (1 << 18), y = (r.nextInt(20) << 19) + (1 << 18), d = r.nextInt(4);
                    long seed = r.nextInt(1 << 30); random.set(null, seed);
                    fast.set(null, 0); busy.set(somebody, 1);
                    int money = r.nextInt(3) == 0 ? -r.nextInt(3000) : r.nextInt(2000000);
                    Object o;
                    if (type == 6) { amount.invoke(null, x, y, money); o = all.get(all.size() - 1); saved = money; d = 3; } else o = put.invoke(null, type, x, y, d, 5);
                    w.println("new " + type + " " + x + " " + y + " " + d + " " + saved + " " + (home == 0) + " " + seed + " " + (o == null));
                    if (o == null) break;
                    cameraX.set(world, mapX.invoke(null, x, y)); cameraY.set(world, mapY.invoke(null, x, y));
                    for (int n = 0; n < 60; n++) {
                        String event = null;
                        int what = type == 6 ? 4 : r.nextInt(5);
                        if (what == 0) {
                            String name = simple[r.nextInt(simple.length)];
                            boolean can = switch (name) { case "k", "l" -> k == 3; case "s", "q" -> k == 15; case "g", "h" -> k != 15; case "G" -> (typeFlags[type] & 0x2000000) != 0; case "H" -> (typeFlags[type] & 0x4000000) != 0; default -> true; };
                            if (can && !(name.equals("q") && (Integer) shown[0].get(o) == 41)) { GameState.method(s.a, name, V).invoke(o); event = name; }
                        } else if (what == 1) {
                            int v;
                            switch (r.nextInt(9)) {
                                case 7: v = new int[] {-1, 110, 117, 118, 119}[r.nextInt(5)]; if (k != 15) { GameState.method(s.a, "i", V, I).invoke(o, v); event = "i " + v; } break;
                                case 0: v = r.nextInt(400); GameState.method(s.a, "o", V, I).invoke(o, v); event = "o " + v; break;
                                case 1: v = r.nextInt(4); GameState.method(s.a, "k", V, I).invoke(o, v); event = "k " + v; break;
                                case 2: v = 30 + r.nextInt(5); if (k == 15 && (Integer) shown[0].get(o) == 41) { GameState.method(s.a, "g", V, I).invoke(o, v); event = "g " + v; } break;
                                case 3: case 4:
                                    v = k == 9 || k == 16 || k == 18 || k == 2 ? r.nextInt(2) : k == 7 ? r.nextInt(3) : k == 3 ? r.nextInt(4) : type == 65 ? r.nextInt(3) : k == 15 ? 1 + r.nextInt(3) : r.nextInt(3);
                                    if (k == 15 && (Integer) shown[0].get(o) == 41) v = 0;
                                    GameState.method(s.a, "n", V, I).invoke(o, v); event = "n " + v; break;
                                case 5: v = 500 + r.nextInt(2000); if (pictures[type].length > 1 && k != 15) { GameState.method(s.a, "h", V, I).invoke(o, v); event = "h " + v; } break;
                                case 6: v = 137 + r.nextInt(2); if (k == 21) { GameState.method(s.a, "a", B, I, rc).invoke(o, v, somebody); event = "a " + v; } break;
                                default: v = new int[] {1024, 2048, 4096, 65536}[r.nextInt(4)]; GameState.method(s.a, r.nextBoolean() ? "a" : "b", V, I).invoke(o, v); event = "e " + shown[2].get(o);
                            }
                        }
                        if (event == null && type == 142 && r.nextInt(3) == 0) { int v = 300 + r.nextInt(400); GameState.method(s.a, "h", V, I).invoke(o, v); event = "h " + v; }
                        if (event == null) {
                            boolean stop = r.nextInt(4) == 0; int doing = r.nextInt(3) == 0 ? 4 : r.nextInt(2) * 2 + 1;
                            fast.set(null, stop ? 1 : 0); busy.set(somebody, doing);
                            int ms = r.nextInt(6) == 0 && type != 6 ? r.nextInt(5000) : r.nextInt(160), slow = r.nextInt(160);
                            real.set(null, slow);
                            for (Object q : ((Object[]) list.invoke(null)).clone()) advance.invoke(q, ms);
                            event = "time " + ms + " " + slow + " " + !stop + " " + (doing == 4);
                        }
                        save.invoke(o);
                        StringBuilder b = new StringBuilder();
                        for (Field f : shown) b.append(' ').append(f.get(o));
                        for (Object l : (Object[]) layers.get(o)) if (l == null) b.append(" -"); else { b.append(' '); for (Field f : layer) b.append(f.get(l)).append(','); }
                        b.append(" | ").append(all.contains(o)).append(' ').append(kept.invoke(player, home, 5));
                        StringBuilder rest = new StringBuilder();
                        for (Object q : all) if (q != o) rest.append(shown[0].get(q)).append(',').append(atX.get(q)).append(',').append(atY.get(q)).append(',').append(shown[7].get(q)).append(',').append(layer[0].get(((Object[]) layers.get(q))[0])).append(';');
                        Arrays.fill(px, 0xFF405060);
                        draw.invoke(o);
                        int sx = (Integer) left.invoke(world) + ((x - y) >> 15) + 512, sy = (Integer) top.invoke(world) + ((x + y) >> 16) + 264;
                        b.append(' ').append(rest.length() == 0 ? "-" : rest).append(' ').append(sx).append(' ').append(sy).append(' ').append(Arrays.hashCode(px)).append(' ').append(Arrays.hashCode((byte[]) GameState.get(GameState.field(s.y, "l", byte[].class), world)));
                        w.println(event + " =" + b);
                        if (!all.contains(o)) break;
                    }
                }
            }
        }
        all.clear(); changed.set(null, true); place.set(world, 0); fast.set(null, 0);
    }
}
