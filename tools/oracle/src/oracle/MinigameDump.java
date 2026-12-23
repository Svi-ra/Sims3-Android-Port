package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/**
 * The four minigames of the original, played well or badly to their end, and what they change in the life of the player. Needs the classes made by News
 * with "minigames". The whole field is drawn in every step (PARTIAL=1: only what the original would draw).
 */
class MinigameDump {
    static final Class<?> I = int.class, V = void.class, B = boolean.class;
    static GameState s; static Random r = new Random(4409);
    static int i(Class<?> c, String name) { return (Integer) GameState.get(GameState.field(c, name, I), null); }
    static void set(Class<?> c, String name, int v) throws Exception { GameState.field(c, name, I).set(null, v); }
    static boolean flag(Class<?> c, String name) { return (Boolean) GameState.get(GameState.field(c, name, B), null); }
    static void flag(Class<?> c, String name, boolean v) throws Exception { GameState.field(c, name, B).set(null, v); }
    static int[] ints(String name) { return (int[]) GameState.get(GameState.field(s.x, name, int[].class), null); }

    static int[] key(int k) { return new int[] {k}; }
    static int[] touch(int x, int y) { return new int[] {x, y}; }
    static int[] inside(int[] rect) { return touch(rect[0] + 3 + r.nextInt(rect[2] - 6), rect[1] + 3 + r.nextInt(rect[3] - 6)); }
    static int[] middle() { return r.nextBoolean() ? key(1) : touch(5 + r.nextInt(230), 60 + r.nextInt(220)); }
    static int aim = 3;
    /** What the player does now: a key, a touch or nothing. [skill]: how often it is the right thing. */
    static int[] act(int game, double skill) throws Exception {
        boolean right = r.nextDouble() < skill;
        switch (game) {
            case 0: {
                int state = i(s.x, "ca"); int[][] rects = (int[][]) GameState.get(GameState.field(s.x, "a", int[][].class), null);
                // a touch after the end lets the original paint one cell too many and fall
                if (flag(s.x, "H") || state == 0 || state == 4 || r.nextInt(5) > 0) return null;
                if (state == 1) return r.nextInt(6) > 0 ? null : r.nextInt(3) == 0 ? middle() : key(1);
                int[] order = ints("J"), pattern = ints("I"); int cell = order[Math.min(i(s.x, "cc"), order.length - 1)], color = right ? pattern[cell] : r.nextInt(6), now = i(s.x, "ch");
                if (state == 2) {
                    if (now == color) return r.nextBoolean() ? key(1) : inside(rects[3 + (right ? cell : r.nextInt(9))]);
                    return r.nextBoolean() ? key(now > color ? 32 : 64) : inside(rects[now > color ? 1 : 2]);
                }
                return r.nextInt(25) == 0 ? inside(rects[12]) : inside(rects[3 + (right ? cell : r.nextInt(9))]);
            }
            case 1: {
                int e = ints("W")[i(s.x, "cM")], place = e & 0xFFFF, kind = e >> 16;
                boolean fits = kind != 0 && ints("V")[place] == kind && ints("U")[place] != kind;
                return right && fits ? middle() : r.nextInt(right ? 400 : 30) == 0 ? middle() : null;
            }
            case 2: {
                int half = i(s.x, "dh") >> 1, at = i(s.x, "dg"); int[] y = ints("aa"), lane = ints("Z"), x = {i(s.x, "dm"), i(s.x, "dn"), i(s.x, "do")};
                boolean[] caught = (boolean[]) GameState.get(GameState.field(s.x, "b", boolean[].class), null);
                for (int n = i(s.x, "dw"); n <= Math.min(i(s.x, "dx"), y.length - 1); n++) if (!caught[n] && y[n] > at - half && y[n] <= at + half && right)
                    return touch(x[lane[n] == i(s.x, "dj") ? 0 : lane[n] == i(s.x, "dk") ? 1 : 2] - 8 + r.nextInt(17), 220 + r.nextInt(70));
                return r.nextInt(60) == 0 ? touch(r.nextInt(240), 60 + r.nextInt(230)) : null;
            }
            default:
                if (!flag(s.x, "N")) { aim = r.nextInt(3) == 0 ? r.nextInt(7) : 1 + r.nextInt(5); return r.nextInt(50) == 0 ? middle() : null; }
                return i(s.x, "eg") == aim && r.nextInt(4) == 0 ? middle() : null;
        }
    }

    static void write(GameState state, Path out, Image screen, List<Object> all) throws Exception {
        s = state;
        Class<?> z = Class.forName("z"), rc = Class.forName("r"), ic = Class.forName("i");
        Object world = s.world(), player = s.player();
        int[] px = screen.pixels();
        Constructor<?> app = Class.forName("g").getDeclaredConstructor(); app.setAccessible(true); app.newInstance(); // it has the clock
        Constructor<?> anim = z.getDeclaredConstructor(); anim.setAccessible(true);
        for (String n : new String[] {"a", "b", "c", "d"}) GameState.field(s.p, n, z).set(null, anim.newInstance());
        Object[] signs = (Object[]) Array.newInstance(z, 4); for (int k = 0; k < 4; k++) signs[k] = anim.newInstance(); GameState.field(s.p, "a", signs.getClass()).set(null, signs);
        GameState.method(s.x, "v", V).invoke(null); GameState.method(s.x, "t", V).invoke(null); GameState.method(s.x, "H", V).invoke(null); set(s.x, "ez", 240); set(s.x, "eA", 320);
        for (String n : new String[] {"a", "b", "c", "d"}) if (GameState.get(GameState.field(s.x, n, z), null) == null) GameState.field(s.x, n, z).set(null, anim.newInstance());
        GameState.method(s.p, "s", V).invoke(null);
        for (String n : new String[] {"a", "b", "c", "d", "e", "f"}) GameState.field(s.p, n, short[].class).set(null, new short[100]);
        Method step = GameState.method(s.p, "u", V), input = GameState.method(s.x, "J", V), busy = GameState.method(rc, "a", V, I, I, I, B, B), clock = GameState.method(s.x, "a", long.class), start = GameState.method(s.x, "a", V, I, s.a), put = GameState.method(s.p, "a", s.a, I, I, I, I, I),
            press = GameState.method(s.x, "b", V, I, I), release = GameState.method(s.x, "c", V, I, I), free = GameState.method(s.y, "b", B, I, I), cell = GameState.method(s.y, "g", I, I, I);
        Field last = GameState.field(s.p, "a", long.class), random = GameState.field(s.x, "f", long.class), kind = GameState.field(s.p, "a", byte.class), map = GameState.field(s.u, "e", I), host = GameState.field(s.u, "d", I),
            changed = GameState.field(s.p, "n", B), changedPeople = GameState.field(s.p, "o", B);
        Field[] off = {GameState.field(s.p, "a", B), GameState.field(s.p, "d", B), GameState.field(s.p, "e", B), GameState.field(s.p, "f", B), GameState.field(s.p, "k", B), GameState.field(s.p, "q", B), GameState.field(s.p, "h", B), GameState.field(s.x, "j", B)};
        int[] districts = {79, 80, 81, 82}; String[] maps = {"district_art", "district_fashion", "district_festival", "district_sports"};
        set(s.p, "h", 240); set(s.p, "i", 265);
        News.type = GameState.field(s.a, "b", I); News.id = GameState.field(s.a, "c", I); News.state = GameState.field(s.p, "c", I);
        boolean whole = System.getenv("PARTIAL") == null; String shots = "," + System.getenv("SHOTS") + ","; int lines = 0; int[] ended = new int[12];

        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.resolve("minigames.txt"), StandardCharsets.UTF_8))) {
            LifeDump life = new LifeDump(s, w);
            for (int n = 0; n < 10; n++) {
                int where = n % 5 == 0 ? -1 : n % 5 - 1;
                News.hero = null; all.clear(); changed.set(null, true); changedPeople.set(null, true);
                for (String l : new String[] {"a", "b"}) GameState.field(s.y, l, ic).set(world, null);
                long seed = 300 + n * 91L; int character = r.nextInt(4); life.fresh(seed);
                life.f("h", I).set(player, character); life.call("f", V); GameState.method(s.y, "a", V).invoke(world);
                w.println("life " + seed + " " + character);
                kind.set(null, (byte) (where < 0 ? 0 : 1)); map.set(null, where < 0 ? 0 : districts[where]); host.set(null, -1);
                seed = 100 + n * 13L; random.set(null, seed);
                try {
                    if (where < 0) GameState.method(s.y, "b", V, I).invoke(world, 0);
                    else GameState.method(s.y, "a", V, I, B).invoke(world, Arrays.asList((String[]) GameState.get(GameState.field(s.x, "c", String[].class), null)).indexOf("map_" + maps[where] + ".bin"), false);
                } catch (InvocationTargetException e) { if (where < 0) throw e; }
                for (Object o : all.toArray()) if (rc.isInstance(o)) all.remove(o);
                for (Object o : all) for (String bed : new String[] {"a", "b"}) GameState.field(s.a, bed, rc).set(o, null);
                changed.set(null, true); changedPeople.set(null, true); set(s.p, "c", 4); life.call("d", V);
                w.println("place " + (where < 0 ? "house0" : maps[where]) + " " + map.get(null) + " " + seed);
                int[] spot = new int[2]; DeedDump.spot(r, free, world, cell, spot, where < 0);
                Object hero = put.invoke(null, 0, spot[0], spot[1], 1, 0); GameState.field(rc, "b", I).set(hero, 0);
                w.println("person 0 " + spot[0] + " " + spot[1] + " 1");
                DeedDump.spot(r, free, world, cell, spot, where < 0); int id = 1 + r.nextInt(20);
                Object friend = put.invoke(null, 1, spot[0], spot[1], 1, id);
                w.println("person " + id + " " + spot[0] + " " + spot[1] + " 1");
                set(s.x, "K", 0); set(s.x, "L", 0); changed.set(null, true); changedPeople.set(null, true);
                boolean master = n == 5; // wins ten in a row
                for (int turn = 0; turn < 16; turn++) {
                    int game = master ? turn % 2 : (n + turn) % 4, level = (turn / 4 + n + turn) % 6; boolean two = !master && r.nextInt(3) == 0;
                    double skill = master ? 1 : r.nextInt(3) > 0 ? 0.98 : 0.4; int leaveAt = !master && r.nextInt(14) == 0 ? 5 + r.nextInt(150) : -1;
                    set(s.p, "c", 4);
                    List<String> events = new ArrayList<>();
                    int which = new int[] {0, 2, 1, 3}[game], amount = 65536 * level + (level == 5 ? 0 : r.nextInt(65536));
                    events.add("skill " + which + " " + amount); ((int[]) life.v("j", int[].class))[which] = amount;
                    for (int k = r.nextInt(4); k > 0; k--) { int item = r.nextInt(life.b("s").length); life.call("a", I, item, 1); events.add("carry " + item + " 1"); }
                    boolean idea = r.nextInt(4) == 0; flag(s.x, "m", idea); events.add("idea " + idea);
                    List<Integer> kept = new ArrayList<>(List.of(20, 26, 37, 49, 22, 0, 1, 30, 41)); Collections.shuffle(kept, r); StringBuilder keep = new StringBuilder("wishes");
                    for (int k = 0; k < 4; k++) { life.b("u")[k] = (byte) (int) kept.get(k); keep.append(' ').append(kept.get(k)); } events.add(keep.toString());
                    if (r.nextInt(3) == 0) { ((short[]) life.v("g", short[].class))[0] = 3; events.add("mood 3"); }
                    seed = r.nextInt(1 << 30); random.set(null, seed); events.add("random " + seed);
                    for (String e : events) w.println(e);
                    for (Field f : off) f.set(null, false);
                    for (String f : "I v g n K".split(" ")) set(s.p, f, 0);
                    set(s.p, "F", (Integer) life.v("w", I));
                    for (String f : "O P V ew ex aR cj ck cW cn co".split(" ")) set(s.x, f, 0); // the original begins where the last game has ended
                    set(s.x, "en", 0); set(s.x, "D", -1); set(s.x, "w", -1); flag(s.x, "J", false); flag(s.x, "x", false); GameState.method(s.u, "a", V, I, I).invoke(null, 0, 0);
                    GameState.field(s.u, "b", long.class).set(null, 0L); GameState.field(s.u, "c", long.class).set(null, 0L);
                    if (two) busy.invoke(friend, 4, 1000000, -1, false, false); // so the friend has no thoughts of one's own
                    set(s.x, "J", two ? id : -1); News.told.setLength(0);
                    start.invoke(null, game, two ? friend : null);
                    GameState.method(s.x, "u", V).invoke(null);
                    w.println("enter " + game + " " + two + " = " + random.get(null));
                    Arrays.fill(px, 0xFF405060); aim = 3;
                    int now = 0, was = 0, x = 0, y = 0; boolean touching = false;
                    for (int k = 0; ; k++) {
                        was = now; String touch = "-"; int[] a = touching || now != 0 ? null : k == leaveAt && !flag(s.x, "n") ? (r.nextBoolean() ? key(2048) : touch(8, 310)) : act(game, skill);
                        if (touching && r.nextInt(3) > 0 || a != null && a.length == 2) {
                            if (!touching) { x = a[0]; y = k == leaveAt ? a[1] : Math.min(a[1], 293); now = 0; } // the keys under the field reach into it
                            set(s.x, "O", 0); set(s.x, "P", 0); (touching ? release : press).invoke(null, x, y); touching = !touching;
                            touch = (touching ? "press " : "release ") + x + " " + y + " " + i(s.x, "O") + " " + i(s.x, "P");
                            // a finger put down holds its key; one taken away lets it go in this step
                            now = touching ? i(s.x, "O") : 0;
                        } else if (!touching) now = a == null ? 0 : a[0];
                        set(s.x, "ew", now); set(s.x, "ex", was);
                        if (whole) flag(s.x, "F", true);
                        screen.getGraphics().setClip(0, 0, 240, 320);
                        int passed = r.nextInt(12) == 0 ? 150 : 25 + r.nextInt(50);
                        last.set(null, (Long) clock.invoke(null) - passed); set(s.x, "bo", passed);
                        lines++;
                        boolean leaving = (now & 2048) != 0; // else the place would make its step too
                        if (leaving) { set(s.p, "u", 0); input.invoke(null); } else step.invoke(null);
                        if (shots.contains("," + lines + ",")) shot(px, out, "minigame" + lines + ".png");
                        boolean closed = i(s.p, "c") != 16;
                        if (k > 5000) throw new IllegalStateException("game " + game + " does not end");
                        w.print("step " + i(s.p, "u") + " " + now + " " + was + " " + touch + " = ");
                        if (!closed) { w.println(i(s.x, "bT") + " " + Arrays.hashCode(px) + " " + random.get(null)); continue; }
                        String told = News.told.toString().replace("went 3;", ""); int first = told.indexOf("window "), end = first < 0 ? 0 : told.indexOf(';', first) + 1;
                        if (first >= 0 && told.indexOf(told.substring(first, end), end) >= 0) told = told.substring(0, first) + told.substring(end); // the second window comes in place of the first
                        w.print("closed [" + told + "] " + i(s.x, "L") + " " + i(s.x, "K") + " " + flag(s.x, "k") + "," + (flag(s.x, "k") ? GameState.get(GameState.field(s.x, "a", byte.class), null) : -1) + "," + flag(s.x, "l") + " " + i(s.p, "n") + " " + random.get(null));
                        for (String f : "c E h F".split(" ")) w.print(" " + (!two ? 0 : GameState.field(rc, f, I).get(friend)));
                        w.println(" |" + life.print());
                        ended[game * 3 + (leaving ? 2 : flag(s.x, "l") ? 0 : 1)]++;
                        flag(s.x, "k", false); flag(s.x, "l", false);
                        break;
                    }
                }
            }
        }
        System.out.println("minigames: " + lines + " steps; won, lost, left: " + Arrays.toString(ended));
    }
    private static void shot(int[] px, Path out, String name) throws Exception {
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(240, 320, 1); im.setRGB(0, 0, 240, 320, px, 0, 240); javax.imageio.ImageIO.write(im, "png", out.resolve(name).toFile());
    }
}
