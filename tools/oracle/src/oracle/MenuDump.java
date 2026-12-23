package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.file.Path;
import java.util.*;
import j2me.Phone;
import javax.microedition.lcdui.Image;
import javax.microedition.media.Player;
import sims3.GameState;

/** The whole main menu of the original under random keys and touches, for CoreCheck.kt. */
class MenuDump {
    /** The one player that is on, and what was heard and felt in this step. */
    static Player on; static final StringBuilder heard = new StringBuilder();
    /** Music is MIDI, 2 in the game; the only other sound of the menu is 0. */
    static class Sound implements Player {
        final String name; int state = UNREALIZED, loops = 1;
        Sound(String name) { this.name = name; }
        public void realize() { state = REALIZED; }
        public void prefetch() { state = PREFETCHED; }
        public void start() { state = STARTED; on = this; heard.append(" play ").append(name).append(loops < 0 ? " true" : " false"); }
        public void stop() { state = PREFETCHED; if (on == this) { on = null; heard.append(" stop"); } }
        public void deallocate() { state = REALIZED; }
        public void close() { if (state == STARTED) stop(); state = CLOSED; }
        public int getState() { return state; }
        public void setLoopCount(int n) { loops = n; }
        public long setMediaTime(long t) { return t; }
    }
    static final Class<?> I = int.class, V = void.class, B = boolean.class;
    static GameState s;
    static Field f(String name, Class<?> type) { return GameState.field(s.x, name, type); }
    static int i(Field f) throws Exception { return (Integer) f.get(null); }

    static void write(GameState state, Path res, Path out, Image screen) throws Exception {
        s = state;
        Phone.host = new Main(res, out) { @Override public void log(String m) { } @Override public Player createPlayer(byte[] data, String type) { return new Sound(type.contains("mid") ? "2" : "0"); } @Override public void vibrate(int ms) { heard.append(" shake ").append(ms); } @Override public String appProperty(String n) { return "MIDlet-Version".equals(n) ? "9.8.7" : null; } };
        Constructor<?> app = Class.forName("g").getDeclaredConstructor(); app.setAccessible(true); app.newInstance();
        Class<?> b = Class.forName("b");
        int[] px = screen.pixels();
        Random r = new Random(29);
        Method step = GameState.method(s.x, "q", V, I, I), clock = GameState.method(Class.forName("q"), "a", long.class), at = GameState.method(s.x, "i", I, I, I);
        Method press = GameState.method(s.x, "b", V, I, I), release = GameState.method(s.x, "c", V, I, I), drag = GameState.method(s.x, "d", V, I, I);
        Method language = GameState.method(Class.forName("n"), "a", B, I), hint = GameState.method(s.x, "i", V), save = GameState.method(s.x, "h", B), soft = GameState.method(s.u, "a", V, I, I);
        Method blank = GameState.method(s.x, "o", V), choose = GameState.method(s.x, "C", V, I), menuReset = GameState.method(s.x, "a", V, short[].class, I);
        Field kind = f("bl", I), window = f("D", I), last = f("e", long.class), passed = f("bo", I), random = f("f", long.class), entry = f("eo", I), left = f("R", B), goal = f("N", I);
        Field next = f("O", I), drop = f("P", I), now = f("ew", I), before = f("ex", I), loading = f("bp", I);
        Field used = f("a", boolean[].class), names = f("a", b.arrayType()), slot = f("aB", I), given = f("a", long.class), done = f("b", long.class), tongue = f("j", I);
        Field[] switches = {GameState.field(Class.forName("h"), "a", B), f("S", B), f("u", B), f("v", B), f("w", B)};
        Field looks = GameState.field(s.j, "h", byte[][].class), traits = GameState.field(s.j, "i", byte[][].class), dream = GameState.field(s.j, "h", I), mood = GameState.field(s.j, "j", I),
            money = GameState.field(s.j, "w", I), career = GameState.field(s.j, "b", byte[].class), feelings = GameState.field(s.j, "g", short[].class);
        Method letters = GameState.method(b, "a", char.class, I), length = GameState.method(b, "a", I);
        Method reset = GameState.method(s.x, "X", V);
        f("en", I).set(null, 1); f("bm", I).set(null, 0); window.set(null, -1);
        Constructor<?> text = b.getDeclaredConstructor(I); text.setAccessible(true);
        for (int k = 0; k < 3; k++) ((Object[]) names.get(null))[k] = text.newInstance(8);
        Object[] lines = (Object[]) Array.newInstance(b, 25); // for texts put together
        for (int k = 0; k < 25; k++) lines[k] = text.newInstance(100);
        f("c", b.arrayType()).set(null, lines);
        GameState.method(Class.forName("h"), "a", V).invoke(null);
        GameState.method(Class.forName("h"), "a", I, I, String.class, I).invoke(null, 2, "menu", 1);
        GameState.method(Class.forName("h"), "a", I, I, String.class, I).invoke(null, 0, "ui_toggle", 6);
        GameState.method(s.j, "i", V).invoke(s.player()); // other checks have put their own names there
        GameState.method(s.x, "E", V).invoke(null); // makes the menus
        reset.invoke(null);
        for (int k = 0; k < 3; k++) { slot.set(null, k); blank.invoke(null); save.invoke(null); }
        try (PrintWriter w = new PrintWriter(out.resolve("menu.txt").toFile())) {
            String shots = "," + System.getenv("SHOTS") + ","; // numbers of lines to look at
            int[] entries = {4, 7, 7, 14, 5, 7, 6};
            int visits = 0, held = 0, idle = 0, x = 0, y = 0; boolean touching = false, enter = true;
            Object j = s.player(); int kinds = ((byte[][]) GameState.field(s.j, "c", byte[][].class).get(j)).length, jobs = ((short[]) GameState.field(s.j, "i", short[].class).get(j)).length;
            for (int n = 0; n < 24000; n++) {
                if (enter || n % 1500 == 0) {
                    enter = false; touching = false; idle = 0;
                    int to = entries[visits % entries.length]; long seed = 700 + 77L * visits;
                    window.set(null, -1); f("bm", I).set(null, 0); f("j", B).set(null, false); left.set(null, false);
                    StringBuilder t = new StringBuilder("enter " + to + " " + seed);
                    // saved games of all kinds
                    if (visits % 5 == 2) for (int k = 0; k < 3; k++) {
                        if (r.nextInt(3) == 0) continue;
                        slot.set(null, k); blank.invoke(null);
                        byte[] look = ((byte[][]) looks.get(j))[0], own = ((byte[][]) traits.get(j))[0];
                        int[] most = {2, 4, 3, 5, 3, 6, 2, 6, 2, 6};
                        for (int q = 0; q < 10; q++) look[q] = (byte) r.nextInt(most[q]);
                        for (int q = 0; q < 5; q++) own[q] = (byte) (q * 3 + r.nextInt(3));
                        dream.set(j, r.nextInt(4)); money.set(j, r.nextInt(5) == 0 ? -r.nextInt(3000) : r.nextInt(1 << 4 + r.nextInt(20))); ((byte[]) career.get(j))[0] = (byte) (r.nextInt(jobs + 1) - 1);
                        short[] feel = (short[]) feelings.get(j); for (int q = 0; q < 6; q++) feel[q] = (short) (r.nextInt(kinds + 1) - 1);
                        ((boolean[]) used.get(null))[k] = true; save.invoke(null);
                        choose.invoke(null, k);
                        t.append(" game ").append(k).append(' ').append(state(j, looks, traits, dream, career, money, mood));
                    }
                    if (visits % 4 == 1) { given.set(null, r.nextLong() & (1L << 56) - 1); done.set(null, (Long) given.get(null) & r.nextLong()); for (Field q : switches) if (q != switches[0]) q.set(null, r.nextBoolean()); }
                    if (visits % 3 == 1) tongue.set(null, r.nextInt(2));
                    if (to == 4) tongue.set(null, -1);
                    language.invoke(null, Math.max(0, i(tongue)));
                    Field menu = f("t", short[].class); if (menu.get(null) != null) ((short[]) menu.get(null))[2] = (short) Math.max(0, i(tongue));
                    Field l = f("l", short[].class), m = f("m", short[].class); if (l.get(null) != null) { menuReset.invoke(null, l.get(null), -1); menuReset.invoke(null, m.get(null), -1); }
                    GameState.method(s.x, "s", V).invoke(null);
                    blank.invoke(null); choose.invoke(null, 0); random.set(null, seed); soft.invoke(null, 0, 0);
                    hint.invoke(null); f("u", I).set(null, 0); f("h", B).set(null, false); // time of the running texts
                    f("bg", I).set(null, 0);
                    heard.setLength(0); entry.set(null, to); step.invoke(null, 1, 0);
                    now.set(null, 0); before.set(null, 0); next.set(null, 0); drop.set(null, 0); held = 0;
                    t.append(" settings ").append(given.get(null)).append(' ').append(done.get(null)).append(' ').append(i(tongue));
                    for (Field q : switches) t.append(' ').append(q.get(null));
                    w.println(t);
                    visits++;
                }
                String touch = "-";
                // now and then nobody touches anything, so that long texts run to their end
                if (idle == 0 && !touching && (i(kind) == 11 || i(kind) == 8) && r.nextInt(60) == 0) idle = 130;
                if (idle > 0) { idle--; held = 0; next.set(null, 0); }
                else if (touching || r.nextInt(6) == 0) {
                    Method what = touching ? r.nextInt(3) == 0 ? drag : release : press;
                    if (what == press) {
                        next.set(null, 0); held = 0; x = r.nextInt(240); y = r.nextInt(320);
                        for (int q = 0; q < 30 && (Integer) at.invoke(null, x, y) < 0; q++) { x = r.nextInt(240); y = r.nextInt(320); }
                    } else if (what == drag || r.nextInt(5) == 0) { x += r.nextInt(9) - 4; y += r.nextInt(61) - 30; }
                    drop.set(null, 0); int was = i(next); next.set(null, 0);
                    what.invoke(null, x, y);
                    touch = (what == press ? "press " : what == drag ? "drag " : "release ") + x + " " + y + " " + i(next) + " " + i(drop);
                    touching = what != release;
                    next.set(null, touching ? was | i(next) : i(next)); // a finger holds the key of its zone
                } else {
                    int at0 = i(kind), k = r.nextInt(20);
                    if (held != 0 && r.nextInt(3) > 0) held = 0;
                    else held = k < 7 ? 64 : k < 9 ? 32 : k < 13 ? 1 : k < 16 ? 2048 : k == 16 ? r.nextInt(3) == 0 ? 4096 : 0 : k == 17 ? r.nextInt(3) == 0 ? 4 : 0 : 8 << r.nextInt(2);
                    if (i(window) >= 4 && i(window) < 6 && r.nextInt(6) == 0) held = 4096;
                    if (at0 == 3 || at0 == 19 && held == 1 && r.nextInt(3) > 0) held = 0;
                    next.set(null, held);
                }
                int a = i(now), c = i(before), keys = i(next) , once = i(drop);
                String ready = i(loading) == 2 ? "ready" : "-";
                f("i", B).set(null, true); // rows of the goals are measured anew: a scrolled one is laid out for one frame by its old text, see decision 21
                Arrays.fill(px, 0xFF405060); screen.getGraphics().setClip(0, 0, 240, 320);
                last.set(null, (Long) clock.invoke(null) - (idle > 0 || r.nextInt(8) == 0 ? 150 : r.nextInt(100)));
                step.invoke(null, 1, 1);
                if (shots.contains("," + (n + visits + 1) + ",")) { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(240, 320, 1); im.setRGB(0, 0, 240, 320, px, 0, 240); javax.imageio.ImageIO.write(im, "png", out.resolve("menu" + (n + visits + 1) + "o.png").toFile()); }
                int h = 1;
                for (int v = 0; v < 320; v += 7) for (int q = 0; q < 240; q += 9) h = h * 31 + (Integer) at.invoke(null, q, v);
                StringBuilder t = new StringBuilder("step " + a + " " + c + " " + keys + " " + ready + " " + i(passed) + " " + touch + " : " + i(kind) + " " + i(window) + " " + h + " " + i(now) + " " + i(before));
                if ((Boolean) left.get(null)) { t.append(" left ").append(i(goal)); enter = true; }
                t.append(' ').append(i(slot));
                for (Field q : switches) t.append(' ').append((Boolean) q.get(null) ? 1 : 0);
                t.append(' ').append(given.get(null)).append(' ').append(done.get(null)).append(' ').append(i(tongue));
                Object[] all = (Object[]) names.get(null); boolean[] have = (boolean[]) used.get(null);
                for (int k = 0; k < 3; k++) { t.append(' '); for (int q = 0; q < (Integer) length.invoke(all[k]); q++) t.append(letters.invoke(all[k], q)); t.append(have[k] ? '+' : '-'); }
                if (have[i(slot)] && enter && i(goal) == 0) t.append(' ').append(state(j, looks, traits, dream, career, money, mood));
                t.append(' ').append(enter ? 0 : Arrays.hashCode(px)).append(" heard").append(heard); heard.setLength(0);
                w.println(t);
            }
        }
    }
    private static String state(Object j, Field looks, Field traits, Field dream, Field career, Field money, Field mood) throws Exception {
        return (Arrays.toString(((byte[][]) looks.get(j))[0]) + " " + Arrays.toString(((byte[][]) traits.get(j))[0])).replace(", ", ",") + " " + dream.get(j) + " " + ((byte[]) career.get(j))[0] + " " + money.get(j) + " " + mood.get(j);
    }
}
