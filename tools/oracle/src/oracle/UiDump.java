package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.file.Path;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/** Windows, menus, soft keys and forms of the original code, for CoreCheck.kt. Every line holds what was asked for and the hash of the screen. */
class UiDump {
    static final Class<?> I = int.class, V = void.class, B = boolean.class, S = short[].class;
    static GameState s;
    static Random r = new Random(17);
    static int[] px;
    static Image screen;
    static PrintWriter w;

    static Method x(String name, Class<?> result, Class<?>... args) { return GameState.method(s.x, name, result, args); }
    static Class<?>[] ints(int n) { Class<?>[] a = new Class<?>[n]; Arrays.fill(a, I); return a; }
    static Field f(Class<?> c, String name, Class<?> type) { return GameState.field(c, name, type); }
    static int in(int from, int to) { return from + r.nextInt(to - from + 1); }
    static int phrase() { return in(5, 1113); }
    static void clear() { Arrays.fill(px, 0xFF405060); screen.getGraphics().setClip(0, 0, 240, 320); }
    static void line(String name, Object... args) {
        StringBuilder b = new StringBuilder(name);
        for (Object a : args) b.append(' ').append(a);
        w.println(b.append(' ').append(Arrays.hashCode(px)));
    }
    static Object[] box(int[] v) { return Arrays.stream(v).boxed().toArray(); }

    static void write(GameState state, Path out, Image image, Object graphics) throws Exception {
        s = state; screen = image; px = image.pixels();
        Class<?> b = Class.forName("b"), l = Class.forName("l"), z = Class.forName("z"), n = Class.forName("n");
        GameState.field(l, "a", Class.forName("javax.microedition.lcdui.Graphics")).set(graphics, screen.getGraphics());
        x("v", V).invoke(null); x("t", V).invoke(null); x("s", V).invoke(null);
        Object[] made = (Object[]) Array.newInstance(b, 10);
        for (int k = 0; k < 10; k++) { Constructor<?> c = b.getDeclaredConstructor(); c.setAccessible(true); made[k] = c.newInstance(); }
        for (Field t : s.x.getDeclaredFields()) if (t.getName().equals("b") && t.getType() == b.arrayType()) { t.setAccessible(true); t.set(null, made); }
        short[] slots = (short[]) GameState.get(f(s.x, "n", S), null);
        Object ornament = z.getDeclaredConstructor().newInstance();
        Method play = GameState.method(z, "a", V, I, I), advance = GameState.method(z, "a", B, I);
        play.invoke(ornament, 754, 4);
        f(s.x, "d", z).set(null, ornament);
        Object[] arrows = {GameState.get(f(s.x, "e", z), null), GameState.get(f(s.x, "f", z), null), ornament};
        Method language = GameState.method(n, "a", B, I);
        language.invoke(null, 1);
        GameState.method(n, "a", I, I).invoke(null, 1); GameState.method(n, "a", I, I).invoke(null, 2);
        Method use = GameState.method(n, "a", V, Object.class);
        use.invoke(null, ((Object[]) GameState.get(f(s.x, "a", Object[].class), null))[0]);

        try (PrintWriter p = new PrintWriter(out.resolve("ui.txt").toFile())) {
            w = p;
            Method ease = x("c", I, ints(4));
            for (int k = 0; k < 7; k++) for (int i = 0; i < 300; i++) {
                int from = in(-300, 300), to = in(-300, 300), t = in(0, 65536);
                w.println("ease " + from + " " + to + " " + t + " " + k + " " + ease.invoke(null, from, to, t, k));
            }
            Method[] four = {x("j", V, ints(4)), x("k", V, ints(4)), x("d", V, ints(4))};
            String[] names = {"panel", "sheet", "box"};
            for (int k = 0; k < 600; k++) {
                int[] a = {in(-20, 150), in(-20, 200), in(20, 200), in(20, 200)};
                clear(); four[k % 3].invoke(null, box(a)); line(names[k % 3], box(a));
            }
            Method button = x("a", V, I, I, I, I, B, I), window = x("b", V, ints(6)), one = x("a", I, ints(4)), two = x("e", I, ints(4));
            for (int k = 0; k < 400; k++) {
                int px0 = in(0, 100), y = in(0, 200), wide = in(40, 140), high = in(20, 60), id = k % 5 == 0 ? 489 : phrase();
                clear(); button.invoke(null, px0, y, wide, high, k % 2 == 0, id); line("button", px0, y, wide, high, k % 2 == 0, id);
                clear(); int h1 = (Integer) one.invoke(null, px0, wide, high, id); line("tab", px0, wide, high, id, h1);
                int second = k % 3 == 0 ? -1 : phrase();
                clear(); int h2 = (Integer) two.invoke(null, px0, wide, id, second); line("tab2", px0, wide, id, second, h2);
            }
            int[] kinds = {1, 2, 3, 4, 39};
            for (int k = 0; k < 500; k++) {
                int ms = in(0, 200);
                for (Object a : arrows) advance.invoke(a, ms);
                Object[] a = {in(0, 40), in(0, 80), in(120, 200), in(60, 200), k % 7 == 0 ? -1 : phrase(), kinds[k % 5]};
                clear(); window.invoke(null, a);
                line("window " + ms, a);
            }
            Method bar = x("a", V, I, I, I, I, I, I, B, B);
            for (int k = 0; k < 800; k++) {
                int count = in(0, 60), seen = in(1, 20), first = in(0, Math.max(0, count - seen));
                Object[] a = {in(0, 200), in(0, 50), in(60, 240), first, seen, count, r.nextBoolean(), r.nextBoolean()};
                clear(); bar.invoke(null, a); line("scroll", a);
            }
            Method fitted = x("b", V, ints(5)), run = x("b", V, ints(7)), tick = x("n", V, I);
            for (int k = 0; k < 500; k++) {
                Object[] a = {phrase(), in(0, 5), in(0, 100), in(0, 250), in(30, 150)};
                clear(); fitted.invoke(null, a); line("fitted", a);
            }
            int[] aligns = {17, 20, 24};
            for (int k = 0; k < 60; k++) {
                Object[] a = {in(0, 21), phrase(), in(0, 1), in(0, 100), in(0, 250), in(30, 150), aligns[k % 3]};
                x("s", V).invoke(null);
                for (int i = 0; i < 25; i++) {
                    int ms = in(0, 900);
                    tick.invoke(null, ms); clear(); run.invoke(null, a); line("run " + (i == 0 ? "new" : "on") + " " + ms, a);
                }
            }

            menus(b);
            softKeys();
            forms(slots, arrows, advance);
            holds();
        }
    }

    static void keys(int now, int before) throws Exception { f(s.x, "ew", I).set(null, now); f(s.x, "ex", I).set(null, before); }

    static void menus(Class<?> b) throws Exception {
        Method draw = x("b", V, S, I), up = GameState.method(s.u, "a", B, S), across = GameState.method(s.u, "b", B, S), tick = x("n", V, I);
        Field first = f(s.x, "aH", I), kind = f(s.x, "D", I), height = f(s.p, "g", I);
        Object world = s.world();
        Field viewX = f(s.y, "d", I), viewWidth = f(s.y, "e", I);
        // 847, 938 and 142 are the switches of the options menu
        String[] switches = {"S", "u", "v", "w"};
        for (String name : switches) f(s.x, name, B).set(null, name.equals("u") || name.equals("w"));
        Field sound = f(Class.forName("h"), "a", B);
        sound.set(null, true);
        int[] looks = {0, 1, 1, 2, 3, 4, 5, 8, 16, 17, 33};
        for (int k = 0; k < 240; k++) {
            int count = in(1, k % 3 == 0 ? 14 : 5), look = looks[k % looks.length], style = k % 3, title = phrase();
            short[] menu = new short[count + 6];
            menu[0] = (short) count; menu[1] = (short) title; menu[4] = -1;
            StringBuilder ids = new StringBuilder();
            for (int i = 0; i < count; i++) {
                int id = k % 6 == 1 ? new int[] {847, 938, 937, 142, 780}[i % 5] : phrase();
                if (id == 44 || id == 64) id = 45;
                menu[5 + i] = (short) id;
                ids.append(i > 0 ? "," : "").append(id);
            }
            int vx = in(0, 60), vw = in(130, 180), h = k % 2 == 0 ? 0 : in(200, 300);
            first.set(null, 0); kind.set(null, new int[] {0, 1, -1}[style]); height.set(null, h); viewX.set(world, vx); viewWidth.set(world, vw);
            x("s", V).invoke(null); x("u", V).invoke(null);
            w.println("menu " + title + " " + ids + " " + look + " " + style + " " + vx + " " + vw + " " + h);
            for (int i = 0; i < 14; i++) {
                int now = 8 << r.nextInt(4), before = r.nextInt(4) == 0 ? now : 0, ms = in(0, 700);
                keys(now, before);
                boolean moved = (Boolean) (i % 2 == 0 ? up : across).invoke(null, new Object[] {menu});
                tick.invoke(null, ms);
                clear(); draw.invoke(null, menu, look);
                line("step", i % 2, now, before, ms, moved, menu[2], zones());
            }
        }
        kind.set(null, -1);
    }
    /** What a finger finds at the points of a net. */
    static int zones() throws Exception {
        Method at = x("i", I, I, I);
        int h = 1;
        for (int py = 0; py < 320; py += 7) for (int q = 0; q < 240; q += 9) h = h * 31 + (Integer) at.invoke(null, q, py);
        return h;
    }

    static void softKeys() throws Exception {
        Method show = GameState.method(s.u, "a", V, I, I), tick = GameState.method(s.u, "b", V, I), draw = GameState.method(s.u, "c", V, I), name = GameState.method(s.u, "a", I, I);
        Method close = x("B", V), open = x("C", V), move = x("q", V, I), cover = x("r", V, I), moving = x("j", B);
        show.invoke(null, 0, 0); f(s.u, "b", long.class).set(null, 400L); f(s.u, "c", long.class).set(null, 400L);
        for (int k = 0; k < 600; k++) {
            if (k % 12 == 0) {
                int right = r.nextInt(4) == 0 ? 0 : 1 << r.nextInt(16), left = r.nextInt(4) == 0 ? 0 : 1 << r.nextInt(16);
                show.invoke(null, right, left);
                w.println("names " + name.invoke(null, left) + " " + name.invoke(null, right));
            }
            if (k % 100 == 50) { boolean down = k % 200 == 50; (down ? close : open).invoke(null); w.println(down ? "close" : "open"); }
            int ms = in(0, 90), low = k % 5 == 0 ? in(0, 25) : 0;
            move.invoke(null, ms); tick.invoke(null, ms);
            clear(); draw.invoke(null, low); cover.invoke(null, -1);
            line("keys", ms, low, moving.invoke(null), f(s.x, "o", I).get(null), f(s.x, "p", I).get(null));
        }
    }

    static void forms(short[] slots, Object[] arrows, Method advance) throws Exception {
        Field table = f(s.u, "a", short[][].class);
        short[][] all = made((short[][]) GameState.get(table, null));
        table.set(null, all);
        Object player = s.player();
        Method set = x("b", V, I, I, I), move = x("i", B), page = x("a", V, I, I, B), wide = x("h", V, I, I), scroll = x("A", V), draw = x("e", V, I, I);
        Field first = f(s.x, "aO", I), selected = f(s.x, "aQ", I), top = f(s.x, "v", I), kind = f(s.x, "x", I), dt = f(s.x, "bo", I), repeat = f(s.x, "w", I), wait = f(s.x, "aR", I);
        Field names = f(s.j, "a", S), chosen = f(s.j, "h", I), mode = f(s.x, "en", I), tab = f(s.x, "bl", I);
        for (int n = 0; n < all.length * 8; n++) {
            int id = n % all.length;
            if (own(all, id)) continue;
            StringBuilder values = new StringBuilder();
            for (int k = 0; k < 12; k++) { slots[k] = (short) (r.nextInt(8) == 0 ? 558 : phrase()); values.append(k > 0 ? "," : "").append(slots[k]); }
            int text = phrase(), count = in(1, 30), at = in(-1, count - 1), pick = in(0, count - 1), y = n % 4 == 0 ? in(0, 60) : 0, short1 = n % 3 == 0 ? 1 : 0, screenKind = new int[] {-1, 0, 9, 3}[n / all.length % 4];
            // the original puts names and versions into these, for which a game must run
            while (Arrays.asList(9, 460, 462, 464, 470, 977, 980).contains(text)) text = phrase();
            short[] list = new short[count];
            StringBuilder lines = new StringBuilder();
            for (int k = 0; k < count; k++) { list[k] = (short) phrase(); lines.append(k > 0 ? "," : "").append(list[k]); }
            names.set(player, list); chosen.set(player, pick);
            kind.set(null, screenKind);
            mode.set(null, 1); tab.set(null, n % 2 == 0 ? 11 : 0);
            short keep = slots[0];
            if (short1 == 1) wide.invoke(null, text, (int) keep); else page.invoke(null, text, (int) keep, true);
            top.set(null, 0); repeat.set(null, -1); wait.set(null, 0);
            set.invoke(null, count, 32, at);
            x("u", V).invoke(null);
            w.println("form " + Arrays.toString(all[id]).replace(" ", "") + " " + y + " " + values + " " + text + " " + short1 + " " + lines + " " + at + " " + pick + " " + screenKind + " " + (n % 2 == 0 ? 1 : 3));
            for (int k = 0; k < (n % 4 == 1 ? 40 : 12); k++) {
                int now = r.nextInt(3) == 0 ? 0 : 32 << r.nextInt(2), before = r.nextInt(2) == 0 ? now : 0, ms = in(0, 400);
                if (n % 4 == 1) { // a key held for long
                    now = n % 8 == 1 ? 64 : 32; before = k == 0 ? 0 : now; ms = in(20, 250);
                }
                keys(now, before); dt.set(null, ms);
                // both use the same clock of the held key, so a screen moves one of them
                boolean moved = false;
                if (n % 5 == 0) scroll.invoke(null); else moved = (Boolean) move.invoke(null);
                for (Object a : arrows) advance.invoke(a, ms);
                clear(); draw.invoke(null, id, y);
                line("step", n % 5 == 0 ? "page" : "list", now, before, ms, moved, first.get(null), selected.get(null), top.get(null), zones());
            }
        }
    }
    /** Keys held for a long time move a list or a page; nothing is drawn. */
    static void holds() throws Exception {
        Method set = x("b", V, I, I, I), move = x("i", B), scroll = x("A", V);
        Field first = f(s.x, "aO", I), seen = f(s.x, "aP", I), selected = f(s.x, "aQ", I), top = f(s.x, "v", I), dt = f(s.x, "bo", I), repeat = f(s.x, "w", I), wait = f(s.x, "aR", I);
        short[] page = (short[]) GameState.get(f(s.x, "k", S), null);
        f(s.x, "en", I).set(null, 1); f(s.x, "bl", I).set(null, 11);
        int now = 0;
        for (int n = 0; n < 20000; n++) {
            if (n % 200 == 0) {
                set.invoke(null, 90, 32, n % 400 == 0 ? 45 : -1); seen.set(null, 6); page[0] = 90; top.set(null, 40); repeat.set(null, -1); wait.set(null, 0); now = 0;
                w.println("hold new " + selected.get(null));
            }
            int before = now, ms = in(1, 90);
            if (r.nextInt(25) == 0) now = new int[] {0, 32, 64, 96}[r.nextInt(4)];
            keys(now, before); dt.set(null, ms);
            Object moved = false;
            if (n / 200 % 3 == 0) scroll.invoke(null); else moved = move.invoke(null);
            w.println("hold " + (n / 200 % 3 == 0 ? "page" : "list") + " " + now + " " + before + " " + ms + " " + moved + " " + first.get(null) + " " + selected.get(null) + " " + top.get(null));
        }
    }
    /** Adds forms of our own: elements in any order, lists and forms in forms, which the game itself uses only together with a running game. */
    static short[][] made(short[][] all) {
        short[][] out = Arrays.copyOf(all, all.length + 60);
        int[] plain = {0, 9, 10, 11, 12, 13, 14, 15, 15, 16, 18, 20, 21, 22, 22, 23, 24, 25, 26, 27, 28, 29, 7, 6};
        for (int n = all.length; n < out.length; n++) {
            int count = in(2, 9);
            short[] f = new short[count * 2 + 4];
            f[0] = 5; f[2] = (short) in(1, 4); f[3] = -13;
            for (int k = 2; k < count + 2; k++) {
                int e = k == count + 1 && r.nextInt(3) == 0 ? (r.nextBoolean() ? 17 : 19) : plain[r.nextInt(plain.length)];
                f[k * 2] = (short) e;
                f[k * 2 + 1] = (short) (e >= 9 && e <= 14 || e == 21 ? -13 - r.nextInt(12) : e == 16 ? in(1, 5) : e == 18 ? in(40, 50) : e == 22 ? in(1, 3) : e >= 23 && e <= 26 ? in(1, 8) : e == 29 ? new int[] {7, 1, 2, 9}[r.nextInt(4)] : 0);
            }
            out[n] = f;
        }
        return out;
    }
    /** Has an element that needs a running game. */
    static boolean own(short[][] all, int id) {
        for (int k = 0; k < all[id].length; k += 2) {
            int e = all[id][k], v = all[id][k + 1];
            if (e >= 30 && e <= 38 || e == 27 && v != 0 || e == 29 && own(all, v)) return true;
        }
        return false;
    }
}
