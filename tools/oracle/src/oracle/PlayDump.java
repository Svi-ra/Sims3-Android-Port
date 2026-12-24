package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/**
 * Whole steps of the original game in a place, with everything that belongs to them: the cursor, the camera, the menus, what the player is going to do, the darkness, the windows,
 * the panel and the trips. What is heard and felt follows as "heard". Needs the classes made by News with "play".
 */
class PlayDump {
    static final Class<?> I = int.class, V = void.class, B = boolean.class;
    static GameState s;
    static int i(Class<?> c, String name) { return (Integer) GameState.get(GameState.field(c, name, I), null); }
    static boolean b(Class<?> c, String name) { return (Boolean) GameState.get(GameState.field(c, name, B), null); }
    static void set(Class<?> c, String name, int v) throws Exception { GameState.field(c, name, I).set(null, v); }
    static void set(Class<?> c, String name, boolean v) throws Exception { GameState.field(c, name, B).set(null, v); }

    static boolean home() { return b(s.x, "R") && i(s.x, "eo") == 96; }
    /** What takes the screen. */
    static String shown() {
        int c = i(s.p, "c");
        if (c == 1 || c == 2 || c == 4 || home()) return "trip"; // the last is the way home of somebody who has fallen asleep elsewhere
        if (b(s.p, "e")) return i(s.x, "D") == 1 ? "options" : i(s.x, "D") == 3 ? "help" : i(s.x, "D") == 4 ? "helptext" : new String[] {"pause", "leave", "savego", "savemenu", "savequit"}[i(s.p, "U")];
        if (c == 3) return "remind";
        if (c == 5 && b(s.p, "d")) return "menu";
        if (c == 5 && b(s.p, "q")) return "game";
        if (b(s.p, "a") || c == 9) return "message";
        if (c == 5 && b(s.p, "f")) return "guide";
        if (c == 5) return i(s.p, "I") != 0 ? "dark" + i(s.p, "I") : "place";
        return c == 16 ? "minigame" : c == 6 ? "people" : c == 7 ? "catalogue" + i(s.p, "k") : c == 19 ? "memory" + i(s.x, "Y") : "screen" + c;
    }

    static void write(GameState state, Path out, Image screen, List<Object> all) throws Exception {
        s = state; Class<?> rc = Class.forName("r"), z = Class.forName("z"), As = Array.newInstance(s.a, 0).getClass(), Ss = short[].class;
        Object world = s.world(), player = s.player(); int[] px = screen.pixels();
        Constructor<?> app = Class.forName("g").getDeclaredConstructor(); app.setAccessible(true); app.newInstance(); // it has the clock
        Constructor<?> anim = z.getDeclaredConstructor(); anim.setAccessible(true);
        GameState.method(s.x, "v", V).invoke(null); GameState.method(s.x, "t", V).invoke(null);
        GameState.field(s.x, "d", z).set(null, anim.newInstance());
        Field came = GameState.field(s.p, "c", byte.class); Method first = GameState.method(s.p, "v", V), one = GameState.method(s.p, "w", V), step = GameState.method(s.p, "u", V), clock = GameState.method(s.x, "a", long.class), open = GameState.method(s.p, "a", V, I), press = GameState.method(s.x, "b", V, I, I), release = GameState.method(s.x, "c", V, I, I), drag = GameState.method(s.x, "d", V, I, I),
            at = GameState.method(s.x, "i", I, I, I), attach = GameState.method(s.x, "a", V, s.a);
        Field last = GameState.field(s.p, "a", long.class), random = GameState.field(s.x, "f", long.class), type = GameState.field(s.a, "b", I), id = GameState.field(s.a, "c", I), cursor = GameState.field(s.x, "a", s.a), kind = GameState.field(s.p, "a", byte.class), changed = GameState.field(s.p, "n", B),
            heroField = GameState.field(s.p, "a", rc), queueOf = GameState.field(s.p, "b", As), ticker = GameState.field(s.p, "c", short.class), hurry = GameState.field(s.j, "c", B), visitor = GameState.field(s.y, "g", I), target = GameState.field(rc, "b", s.a);
        Field[] ofPerson = {GameState.field(rc, "d", I), GameState.field(rc, "e", I), GameState.field(rc, "h", I), GameState.field(s.a, "h", I), GameState.field(s.a, "i", I), GameState.field(s.a, "j", I), GameState.field(s.a, "e", I), GameState.field(rc, "f", I), GameState.field(rc, "g", I)};
        Field[] ofThing = {type, GameState.field(s.a, "h", I), GameState.field(s.a, "i", I), GameState.field(s.a, "j", I), GameState.field(s.a, "e", I), GameState.field(s.a, "f", I), GameState.field(s.a, "b", short.class)};
        int[] typeFlags = (int[]) GameState.get(GameState.field(s.y, "a", int[].class), world);
        Field paused = GameState.field(s.p, "d", Ss); GameState.method(s.x, "E", V).invoke(null); // makes the lists of the options and the help
        Field[] switches = {GameState.field(Class.forName("h"), "a", B), GameState.field(s.x, "S", B), GameState.field(s.x, "u", B), GameState.field(s.x, "v", B), GameState.field(s.x, "w", B)};
        News.sound = switches[0]; News.shake = switches[1];
        News.type = type; News.id = id;
        String shots = "," + System.getenv("SHOTS") + ","; int lines = 0, lastShot = 0; if (System.getenv("SHOTS") != null) for (String q : System.getenv("SHOTS").split(",")) lastShot = Math.max(lastShot, Integer.parseInt(q));
        int part = number("PLAY_FROM", 0), parts = number("PLAY_STEP", 1); // several programs share the lives

        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.resolve("play.txt"), StandardCharsets.UTF_8))) {
            LifeDump life = new LifeDump(s, w);
            int[] places = {0, -2, 0, -6, 3, -3, 0, 6, -4, 0, -5, 9, -6, 0, 1, -2, 0, -4, 7, 0};
            int[] maps = {84, 79, 80, 81, 82, 0};
            for (int n = part; n < 80; n += parts) {
                Random r = new Random(5501 + n * 31L);
                int where = n < 56 ? places[n % places.length] : n < 76 ? 0 : -6; // then the house is furnished, and the last lives begin at work
                News.hero = null; all.clear();
                long seed = 900 + n * 77L; int character = r.nextInt(4); life.fresh(seed); life.f("h", I).set(player, character); life.call("f", V);
                GameState.method(s.y, "a", V).invoke(world);
                set(s.x, "en", 0); set(s.x, "M", 0); for (Field q : switches) q.set(null, true); boolean asks = n % 3 != 0; set(s.x, "w", asks); // the question before a trip
                for (String q : new String[] {"d", "e", "f"}) GameState.field(s.p, q, int[].class).set(null, new int[] {-1, -1, -1});
                queueOf.set(null, Array.newInstance(s.a, 3)); set(s.p, "aq", 0); set(s.p, "ao", 0); set(s.p, "I", 0); set(s.p, "K", 0); set(s.x, "R", false); set(s.p, "n", 0); set(s.x, "D", -1); set(s.u, "g", -1); set(s.u, "f", 79); set(s.u, "d", 0); set(s.u, "e", -1); set(s.p, "j", false); set(s.p, "k", 0); set(s.x, "b", false);
                // nobody of the life before is waiting for a picture
                Arrays.fill((byte[]) GameState.get(GameState.field(s.p, "a", byte[].class), null), (byte) -1); came.setByte(null, (byte) 0); set(s.p, "A", 0); set(s.p, "B", -1);
                for (String q : new String[] {"Q", "R", "S", "T"}) set(s.p, q, 0); // the camera stands
                GameState.field(s.p, "a", z).set(null, null); // all small animations are made anew, else the wishes of the last life are still shown
                set(s.x, "ac", 0);
                set(s.x, "a", true); GameState.field(s.y, "c", I).setInt(world, 0); // the last house
                boolean taught = n % 4 == 0 && n < 48; // the first lessons are only in some lives, else nothing but them would be seen; one that comes in the dark can not be closed
                set(s.x, "aC", taught ? 0 : -1);
                kind.set(null, (byte) (n >= 56 && n < 76 ? 0 : where == -6 ? 1 : where < 0 ? 2 : n % 2 == 0 ? 1 : 0));
                StringBuilder looks = new StringBuilder(); for (byte q : ((byte[][]) life.v("h", byte[][].class))[0]) looks.append(looks.length() == 0 ? "" : ",").append(q);
                News.told.setLength(0); w.println("life " + seed + " " + character + " " + taught + " " + looks + " " + asks);
                int code = where >= 0 ? -1 : where == -6 ? 98 : 100; if (where >= 0) GameState.method(s.u, "e", V, I).invoke(null, where); else if (where != -6) GameState.method(s.u, "f", V, I).invoke(null, maps[-where - 1]); else set(s.u, "e", 79);
                if (n >= 76) { code = 99; life.call("b", V, n - 76, 1); set(s.p, "m", n - 76); w.println("job " + (n - 76) + " 1"); }
                boolean dead = false; String before = ""; List<Object> known = new ArrayList<>();
                for (int trip = 0; trip < 4 && !dead; trip++) {
                    seed = 6000 + n * 313L + trip * 17; boolean inside = kind.getByte(null) == 0;
                    paused.set(null, null); GameState.field(s.x, "Q", B).set(null, false);
                    random.set(null, seed); all.clear(); changed.set(null, true); known.clear();
                    for (String l : new String[] {"a", "b"}) GameState.field(s.y, l, Class.forName("i")).set(world, null);
                    // the sheets of people are read again and get their colours: those made for the other checks have none
                    Object[][] sets = (Object[][]) GameState.get(GameState.field(s.x, "a", Array.newInstance(Class.forName("c"), 0, 0).getClass()), null);
                    short[] ids = (short[]) GameState.get(GameState.field(Class.forName("t"), "a", Ss), null); int[] sheets = (int[]) GameState.get(GameState.field(s.u, "b", int[].class), null);
                    for (int q = 0; q < ids.length; q++) { boolean his = ids[q] >= 52 && ids[q] <= 65 || ids[q] == 9 || ids[q] == 10 || ids[q] == 31 || ids[q] == 34; for (int z2 = 0; z2 < sheets.length; z2 += 2) his |= sheets[z2] == ids[q] && (sheets[z2 + 1] & 384) != 0; if (his) for (Object[] set : sets) set[q] = null; }
                    set(s.x, "V", 0); // else the cursor may rest at nothing, for ever
                    GameState.field(s.x, "d", z).set(null, anim.newInstance()); // the ornament of a shop would go on from life to life
                    set(s.p, "h", false); // no finger is left from the place before
                    open.invoke(null, code); random.set(null, seed);
                    int guard = 0; int x = 0, y = 0;
                    while (i(s.p, "c") == 1 && guard++ < 400) { last.set(null, (Long) clock.invoke(null) - 1); set(s.x, "ew", 0); set(s.x, "ex", 0); try { step.invoke(null); } catch (InvocationTargetException e) { throw new IllegalStateException("life " + n + " trip " + trip + " code " + code + " house " + i(s.u, "d") + " map " + i(s.u, "e") + " at " + i(s.p, "z"), e.getCause()); }
                    }
                    if (i(s.p, "c") == 1) throw new IllegalStateException("not loaded " + code);
                    w.println("place " + code + " " + (kind.getByte(null) == 0 ? i(s.u, "d") : i(s.u, "e")) + " " + seed + " " + inside + " " + random.get(null) + " " + i(s.p, "n")); heard(w);
                    int now = 0, was = 0, hold = 0, key = 0; boolean touching = false; int length = 500 + r.nextInt(500), busy = 0; ArrayDeque<Integer> plan = new ArrayDeque<>();
                    for (int k = 0; k < length; k++) {
                        String sh = shown(); if (sh.equals("trip") || sh.equals("minigame")) break;
                        DeedDump.know(all, known, rc, type); boolean moving = b(s.x, "j"); int c = i(s.p, "c");
                        // in the last lives the player is so tired that he or she falls asleep where it happens
                        if (n >= 40 && n < 48 && k % 150 == 60 && sh.equals("place") && !moving) { life.call("c", V, 1, -200 << 16); w.println("need 1 " + (-200 << 16)); }
                        if (n >= 48 && k % 110 >= 60 && k % 110 < 80 && sh.equals("place") && !moving) {
                            short[] of = (short[]) life.v("g", Ss); int at5 = -1; for (int q = 5; q >= 0; q--) if (of[q] == -1 && at5 == -1 || of[q] >= 3 && of[q] <= 5) at5 = q;
                            if (at5 != -1) { life.call("c", V, 1, -200 << 16); w.println("need 1 " + (-200 << 16)); of[at5] = 5; ((int[]) life.v("q", int[].class))[at5] = 1000000000; w.println("tired " + at5); k += 80 - k % 110; }
                        }
                        // what happens by itself seldom
                        if (sh.equals("place") && !moving && r.nextInt(30) == 0) {
                            int d = r.nextInt(13), who = 1 + r.nextInt(20); String e = null;
                            switch (d) {
                                case 0: case 1: { int a = r.nextInt(6), by = (r.nextInt(120) - (r.nextInt(3) == 0 ? 80 : 30)) << 16; e = "need " + a + " " + by; life.call("c", V, a, by); break; }
                                case 2: { int v = 1 + r.nextInt(13); e = "relation " + who + " " + v; life.call("j", V, who, v); break; }
                                case 3: { int a = r.nextInt(4), v = 65536 * r.nextInt(6); e = "skill " + a + " " + v; ((int[]) life.v("j", int[].class))[a] = v; break; }
                                case 4: { int a = r.nextInt(life.b("s").length); e = "bag " + a; life.call("a", I, a, 1); break; }
                                case 5: { int a = r.nextInt(4), v = r.nextInt(5); e = "job " + a + " " + v; life.call("b", V, a, v); set(s.p, "m", a); break; }
                                case 6: { int v = 100 + r.nextInt(900); e = "later " + v; life.call("a", V, (Integer) life.call("b", I) + v); break; }
                                case 7: { int v = r.nextInt(900) - 200; e = "pay " + v; life.call("a", V, v, -1); break; }
                                case 8: { int a = r.nextInt(4), v = r.nextInt(40); e = "wish " + a + " " + v; life.b("u")[a] = (byte) v; break; }
                                case 9: { int a = r.nextInt(16); e = "trait " + a; life.call("i", V, a); break; }
                                case 10: { int v = 60 + r.nextInt(3) * 60; e = "waited " + v * 1000; life.f("x", I).set(player, v * 1000); break; } // the next wish
                                case 11: { int v = 21 + r.nextInt(4); e = "visited " + new int[] {111, 113, 112, 114}[v - 21]; life.call("e", V, new int[] {111, 113, 112, 114}[v - 21]); break; }
                                default: { int m = r.nextInt(13); e = "mood " + m; int free = -1; short[] of = (short[]) life.v("g", Ss); for (int q = 0; q < 6; q++) if (of[q] == -1 && free == -1) free = q; boolean has = false; for (short q : of) has |= q == m;
                                    if (free == -1 || has || m == 5 || m == 10) e = null; else { life.call("i", V, free, m); e = "mood " + free + " " + m; } }
                            }
                            if (e != null) w.println(e);
                        }
                        if (sh.equals("place") && !moving && plan.isEmpty() && hold == 0 && !touching && r.nextInt(12) == 0 && !b(s.x, "b")) {
                            List<Object> can = new ArrayList<>(); boolean people = r.nextInt(3) == 0;
                            for (Object o : all) { int f = typeFlags[type.getInt(o)]; if ((f & 1) != 0 && rc.isInstance(o) == people && (people || known.contains(o))) can.add(o); }
                            if (!can.isEmpty()) {
                                Object o = can.get(r.nextInt(can.size())); attach.invoke(null, o); w.println("cursor " + (rc.isInstance(o) ? "p" + id.get(o) : "" + known.indexOf(o)));
                                for (int q = 0; q < 12; q++) plan.add(0); plan.add(1); plan.add(0);
                            }
                        }
                        if (n >= 56 && n < 76 && kind.getByte(null) == 0 && i(s.u, "d") == 0 && sh.equals("place") && !moving && r.nextInt(20) == 0) {
                            if (i(s.p, "F") < 5000) { life.call("a", V, 9000, -1); w.println("pay 9000"); }
                            if (r.nextInt(3) == 0) { set(s.x, "w", -1); /* a held arrow would go on from the list before */ GameState.method(s.p, "t", V).invoke(null); w.println("furnish"); sh = shown(); }
                        }
                        boolean onMap = (sh.equals("place") || sh.equals("catalogue1") || sh.equals("catalogue4") || sh.equals("catalogue10")) && !moving;
                        was = now; String touch = "-"; boolean touchable = sh.equals("menu") || sh.equals("game") || sh.equals("pause") || sh.equals("options") || sh.equals("help") || sh.equals("helptext") || sh.equals("remind") || sh.startsWith("save") || sh.equals("message") || sh.equals("guide") || sh.startsWith("screen");
                        if (touching || touchable && !moving && hold == 0 && r.nextInt(9) == 0 || onMap && hold == 0 && plan.isEmpty() && r.nextInt(sh.equals("place") ? 30 : 8) == 0) {
                            boolean pulled = touching && onMap && r.nextInt(3) > 0; Method m = pulled ? drag : touching ? release : press;
                            if (m == drag) { x = Math.max(0, Math.min(239, x - 30 + r.nextInt(61))); y = Math.max(0, Math.min(319, y - 30 + r.nextInt(61))); }
                            if (m == press && onMap) { now = 0; if (r.nextInt(3) == 0) { x = Math.max(0, i(s.x, "W") - 6 + r.nextInt(42)); y = Math.max(0, i(s.x, "X") - 6 + r.nextInt(42)); } else { x = r.nextInt(240); y = r.nextInt(5) == 0 ? r.nextInt(320) : r.nextInt(265); } }
                            else if (m == press) { now = 0; x = r.nextInt(240); y = r.nextInt(320); for (int t = 0; t < 12 && (Integer) at.invoke(null, x, y) < 0; t++) { x = r.nextInt(240); y = r.nextInt(320); } if (sh.equals("guide") && (Integer) at.invoke(null, x, y) < 0) { x = 5; y = 310; } }
                            set(s.x, "O", 0); set(s.x, "P", 0); m.invoke(null, x, y);
                            if (m == release) set(s.p, "h", false); // with a menu or a message in between the original goes on as if the finger was still there
                            touch = (m == press ? "press " : m == drag ? "drag " : "release ") + x + " " + y + " " + i(s.x, "O") + " " + i(s.x, "P");
                            touching = m != release; now = m == drag ? now | i(s.x, "O") : touching ? now & ~i(s.x, "P") | i(s.x, "O") : i(s.x, "O"); // a line is chosen when the finger leaves it
                        } else if (hold > 0) { hold--; now = key; }
                        else if (!plan.isEmpty()) now = sh.equals("place") ? plan.remove() : 0 * plan.remove();
                        else {
                            int d = r.nextInt(100);
                            key = switch (sh) {
                                case "place" -> d < 14 ? 8 << r.nextInt(8) : d < 18 ? 1 : d < 20 ? 2048 : d == 20 && r.nextInt(4) == 0 ? 4 : d == 21 ? 4096 : 0;
                                case "menu", "game" -> d < 30 ? 64 : d < 40 ? 32 : d < 62 ? 1 : d < 72 ? 2048 : d < 76 ? 4096 : d < 78 ? 4 : 0;
                                case "pause" -> d < 15 ? 1 : d < 40 ? 64 : d < 50 ? 32 : d < 55 ? 4096 : d < 60 ? 2048 : 0;
                                case "options", "help" -> d < 20 ? 1 : d < 45 ? 64 : d < 55 ? 32 : d < 60 ? 4096 : d < 65 ? 2048 : 0;
                                case "helptext" -> d < 30 ? 64 : d < 40 ? 32 : d < 45 ? 4096 : d < 50 ? 1 : 0;
                                case "remind", "savego" -> d < 15 ? 1 : d < 25 ? 2048 : d < 40 ? 4096 : 0;
                                case "savequit" -> d < 25 ? 1 : d < 40 ? 4096 : 0;
                                case "leave", "savemenu" -> d < 40 ? 4096 : d < 80 ? 4 : d < 85 ? 1 : 0;
                                case "message" -> d < 20 ? 1 : d < 40 ? 2048 : d < 50 ? 64 : d < 55 ? 32 : d == 60 && !sh.equals("message") ? 4096 : 0;
                                case "catalogue1", "catalogue4", "catalogue10" -> d < 12 ? 1 : d < 55 ? 8 << r.nextInt(8) : d < 58 ? 4096 : d < 61 ? 2048 : 0;
                                case "catalogue2" -> d < 12 ? 1 : d < 45 ? 64 : d < 60 ? 32 : d < 63 ? 4096 : 0;
                                case "guide" -> d < 25 ? 16 : d < 50 ? 8 : d < 60 ? 1 : d < 64 ? 2048 : d < 66 ? 4096 : 0;
                                case "dark1", "dark2", "dark3" -> d < 2 ? 4 : d < 10 ? 1 << r.nextInt(12) : 0;
                                default -> d < 10 ? 1 : d < 16 ? 2048 : d < 30 ? 4096 : d < 45 ? 64 : d < 55 ? 16 : d < 60 ? 8 : 0;
                            };
                            if (sh.startsWith("memory")) key = d < 10 ? 1 : d < 14 ? 2048 : 0; // the key 4 ends a picture twice
                            hold = (sh.equals("place") || sh.startsWith("catalogue")) && key >= 8 && key < 2048 ? r.nextInt(9) : 0;
                            now = now != 0 && hold == 0 ? 0 : key;
                        }
                        set(s.x, "ew", now); set(s.x, "ex", was);
                        Arrays.fill(px, 0xFF405060); screen.getGraphics().setClip(0, 0, 240, 320);
                        int passed = r.nextInt(9) == 0 ? 150 : 25 + r.nextInt(80); if (sh.startsWith("memory")) passed = 150;
                        { long t = System.currentTimeMillis(); while (System.currentTimeMillis() == t) Thread.onSpinWait(); } // the step reads the clock in the same millisecond
                        last.set(null, (Long) clock.invoke(null) - passed); set(s.x, "bo", passed);
                        // the book is on a sheet of furniture, so people read without one where there is no such furniture, and others always: the core has it for all
                        GameState.method(s.x, "a", B, I, int[].class, int[].class, I).invoke(null, 23, null, null, 0);
                        { Object[][] all6 = (Object[][]) GameState.get(GameState.field(s.x, "a", sets.getClass()), null); int q = 0; while (ids[q] != 23) q++; for (Object[] set : all6) set[q] = all6[0][q]; }
                        // the original falls over when what somebody works with is taken away in between: this life ends here
                        try { step.invoke(null); } catch (InvocationTargetException e) { if (!(e.getCause() instanceof NullPointerException)) throw e; System.err.println("life " + n + " fell over in " + e.getCause().getStackTrace()[0]); dead = true; break; }
                        lines++;
                        // pictures of those who came are made at once, as while a place is loaded: the core has them all
                        boolean unseen = came.getByte(null) > 0; // the picture of this step is without them, it is not compared
                        if (unseen) { first.invoke(null); while (came.getByte(null) > 0) one.invoke(null); }
                        if (shots.contains("," + lines + ",")) { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(240, 320, 1); im.setRGB(0, 0, 240, 320, px, 0, 240); javax.imageio.ImageIO.write(im, "png", out.resolve("screen" + lines + ".png").toFile()); }
                        if (lastShot > 0 && lines >= lastShot) return;
                        DeedDump.know(all, known, rc, type);
                        String past = sh; sh = shown();
                        // the menu of the game leaves its running lines behind, and a later menu with the same line would begin in the middle of it: the core does not repeat that
                        if (past.equals("game") && sh.equals("place")) GameState.method(s.x, "s", V).invoke(null);
                        StringBuilder o = new StringBuilder("step " + i(s.p, "u") + " " + now + " " + was + " " + touch + " = " + sh);
                        boolean gone = sh.equals("trip") || sh.equals("minigame"); boolean quits = i(s.p, "c") == 4; if (quits) { int at4 = News.told.lastIndexOf("save;"); News.told.delete(at4, at4 + 5); } // it is saved a second time behind the curtain
                        dead = quits || gone && i(s.p, "e") == 1 && !home();
                        if (!gone) {
                            int h = 1; for (int v = 0; v < 320; v += 7) for (int t = 0; t < 240; t += 9) h = h * 31 + (Integer) at.invoke(null, t, v);
                            o.append(" pix").append(unseen ? "-" : "" + Arrays.hashCode(px)).append(" zone").append(h).append(" cur").append(i(s.x, "a")).append(',').append(i(s.x, "b")).append(',').append(name(cursor.get(null), known, rc, id));
                            o.append(" cam").append(GameState.get(GameState.field(s.y, "a", I), world)).append(',').append(GameState.get(GameState.field(s.y, "b", I), world)).append(" dark").append(i(s.p, "I") == 2 ? 1000 : i(s.p, "K")).append(" mood").append(i(s.p, "ar")).append(" money").append(i(s.p, "F"));
                            o.append(" plan"); int[] acts = (int[]) GameState.get(GameState.field(s.p, "d", int[].class), null); for (int q = 0; q < i(s.p, "aq"); q++) o.append(acts[q]).append('@').append(name(Array.get(queueOf.get(null), q), known, rc, id)).append(',');
                            o.append(" rows"); Field list = switch (sh) { case "menu" -> GameState.field(s.p, "a", Ss); case "game" -> GameState.field(s.p, "e", Ss); case "pause" -> paused; case "options" -> GameState.field(s.x, "p", Ss); case "help" -> GameState.field(s.x, "q", Ss); default -> null; };
                            if (list != null) { short[] m = (short[]) list.get(null); o.append(m[1]).append(':').append(m[2]).append(':'); for (int q = 0; q < m[0]; q++) o.append(m[5 + q]).append(','); }
                            int things = 0;
                            for (Object q : all) if (rc.isInstance(q)) { o.append(' ').append(id.get(q)).append(':'); for (Field f : ofPerson) o.append(f.get(q)).append(','); o.append(name(target.get(q), known, rc, id)); }
                                else { for (Field f : ofThing) things = things * 31 + ((Number) f.get(q)).intValue(); }
                            o.append(" things").append(all.size()).append(',').append(things).append(" hurry").append(hurry.get(player)).append(" v").append(kind.getByte(null) == 0 ? visitor.get(world) : -1).append(',').append(i(s.p, "am")).append(',').append(i(s.p, "an"));
                            String print = life.print(); o.append(" |").append(print.equals(before) ? "" : print); before = print;
                        } else if (sh.equals("trip")) o.append(' ').append(quits ? "quit" : home() ? "96" : i(s.p, "e") == 1 ? "over" : "" + i(s.p, "f"));
                        w.println(o); heard(w);
                        if (dead) break;
                    }
                    String sh = shown(); if (dead) break;
                    if (sh.equals("trip")) { code = home() ? 96 : i(s.p, "f"); if (home()) set(s.p, "j", true); set(s.x, "R", false); continue; } // from the house of others the original brings the player home awake: it has lost the code of this trip
                    break; // a minigame, or enough of this place
                }
            }
        }
    }
    private static void heard(PrintWriter w) { if (News.told.length() > 0) w.println("heard " + News.told); News.told.setLength(0); }
    private static int number(String name, int or) { String v = System.getenv(name); return v == null ? or : Integer.parseInt(v); }
    private static String name(Object o, List<Object> known, Class<?> person, Field id) throws Exception {
        if (o == null) return "-";
        if (person.isInstance(o)) return "p" + id.get(o);
        for (int k = 0; k < known.size(); k++) if (known.get(k) == o) return "" + k;
        return "?";
    }
}
