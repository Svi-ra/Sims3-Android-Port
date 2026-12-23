package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/**
 * Shops, the catalogue of furniture, offers of work, the pay day, leaving the job, the pages about the player and the pictures to remember: whole steps of the original game under random keys and touches.
 * The place behind the windows is not drawn. Needs the classes made by News with "screens".
 */
class ScreenDump {
    static final Class<?> I = int.class, V = void.class, B = boolean.class;
    /** What people feel, by person and scale. */
    static final String SCALES = "h";
    static GameState s;
    static int i(Class<?> c, String name) { return (Integer) GameState.get(GameState.field(c, name, I), null); }
    static void set(Class<?> c, String name, int v) throws Exception { GameState.field(c, name, I).set(null, v); }

    static void write(GameState state, Path out, Image screen, List<Object> all) throws Exception {
        s = state; boolean pages = "pages".equals(System.getenv("CORE_PART"));
        Class<?> z = Class.forName("z"), rc = Class.forName("r"), ic = Class.forName("i");
        Object world = s.world(), player = s.player();
        int[] px = screen.pixels();
        Constructor<?> app = Class.forName("g").getDeclaredConstructor(); app.setAccessible(true); app.newInstance(); // it has the clock
        Random r = new Random(pages ? 9101 : 8101);
        Constructor<?> anim = z.getDeclaredConstructor(); anim.setAccessible(true);
        for (String n : new String[] {"a", "b", "c", "d"}) GameState.field(s.p, n, z).set(null, anim.newInstance());
        Object[] signs = (Object[]) Array.newInstance(z, 4); for (int k = 0; k < 4; k++) signs[k] = anim.newInstance(); GameState.field(s.p, "a", signs.getClass()).set(null, signs);
        GameState.method(s.x, "v", V).invoke(null); GameState.method(s.x, "t", V).invoke(null);
        for (String n : new String[] {"a", "b", "c", "d"}) if (GameState.get(GameState.field(s.x, n, z), null) == null) GameState.field(s.x, n, z).set(null, anim.newInstance());
        GameState.method(s.p, "s", V).invoke(null);
        Method step = GameState.method(s.p, "u", V), clock = GameState.method(s.x, "a", long.class), enter = GameState.method(s.p, "b", V, I), page = GameState.method(s.p, "q", V, I), list = GameState.method(s.p, "t", V),
            job = GameState.method(s.p, "f", V, I, I), quit = GameState.method(s.p, "q", V), shop = GameState.method(s.p, "f", V, s.a), menu = GameState.method(s.p, "t", V, I), own = GameState.method(s.p, "s", V, I), memory = GameState.method(s.x, "b", V, I, I, I, I), phase = GameState.method(s.x, "z", V, I),
            press = GameState.method(s.x, "b", V, I, I), release = GameState.method(s.x, "c", V, I, I), drag = GameState.method(s.x, "d", V, I, I), at = GameState.method(s.x, "i", I, I, I), attach = GameState.method(s.x, "a", V, s.a),
            put = GameState.method(s.p, "a", s.a, I, I, I, I, I), free = GameState.method(s.y, "b", B, I, I), cell = GameState.method(s.y, "g", I, I, I), may = GameState.method(s.a, "a", V, short[].class), add = GameState.method(s.y, "a", I, I, I, I, I);
        Method question = GameState.method(s.x, "c", I, I, I, I), gathered = GameState.method(s.p, "c", V, I, I, I);
        Field last = GameState.field(s.p, "a", long.class), random = GameState.field(s.x, "f", long.class), type = GameState.field(s.a, "b", I), cursor = GameState.field(s.x, "a", s.a);
        Field kind = GameState.field(s.p, "a", byte.class), map = GameState.field(s.u, "e", I), host = GameState.field(s.u, "d", I), changed = GameState.field(s.p, "n", B), changedPeople = GameState.field(s.p, "o", B);
        Field[] off = {GameState.field(s.p, "a", B), GameState.field(s.p, "d", B), GameState.field(s.p, "e", B), GameState.field(s.p, "f", B), GameState.field(s.p, "k", B), GameState.field(s.p, "q", B), GameState.field(s.p, "h", B), GameState.field(s.x, "j", B), GameState.field(s.x, "b", B), GameState.field(s.x, "c", B)};
        int[] itemFlags = (int[]) GameState.get(GameState.field(s.y, "b", int[].class), world), shopFlags = {8192, 16384, 65536, 32768, 131072}; Method count = GameState.method(s.p, "h", V, I);
        Method chance = GameState.method(s.u, "a", I);
        String[] counters = {"l", "s", "o", "p", "q", "r"};
        int[] districts = {79, 80, 81, 82}, shops = {115, 123, 131, 145, 158};
        String[] maps = {"district_art", "district_fashion", "district_festival", "district_sports"};
        Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe"); unsafe.setAccessible(true);
        Object building = ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(s.a);
        for (String n : new String[] {"a", "b", "c", "d", "e", "f"}) GameState.field(s.p, n, short[].class).set(null, new short[100]);
        set(s.p, "h", 240); set(s.p, "i", 265); set(s.p, "ab", (Integer) GameState.method(s.x, "d", I, I, I).invoke(null, 743, 1) + 6); set(s.p, "ac", i(s.p, "ab") >> 1);
        GameState.method(z, "a", V, I, I).invoke(GameState.get(GameState.field(s.p, "b", z), null), 725, 4); // pictures ask for its height and do not use it
        News.type = type; News.id = GameState.field(s.a, "c", I);
        String shots = "," + System.getenv("SHOTS") + ","; int lines = 0, late = 0;

        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.resolve(pages ? "pages.txt" : "screens.txt"), StandardCharsets.UTF_8))) {
            LifeDump life = new LifeDump(s, w);
            for (int n = pages ? 60 : 0; n < (pages ? 100 : 60); n++) {
                boolean about = pages; // these lives are for the pages about the player and the pictures
                int where = n % 3 == 2 ? n / 3 % 4 : -1; // a district or the house of the player
                News.hero = null;
                all.clear(); changed.set(null, true); changedPeople.set(null, true);
                for (String l : new String[] {"a", "b"}) GameState.field(s.y, l, ic).set(world, null);
                long seed = 900 + n * 77L; int character = r.nextInt(4); life.fresh(seed);
                life.f("h", I).set(player, character); life.call("f", V); GameState.method(s.y, "a", V).invoke(world);
                GameState.field(s.x, "d", z).set(null, anim.newInstance());
                w.println("life " + seed + " " + character);
                // the colours of the face of the player
                int[] from = new int[32], to = new int[32]; GameState.method(s.y, "a", V, I, int[].class, int[].class).invoke(world, 0, from, to);
                int sheet = (Integer) GameState.method(s.j, "l", I, I, I).invoke(player, 0, 0) == 0 ? 60 : 52; GameState.method(s.x, "a", B, I, I).invoke(null, sheet, 0);
                GameState.method(s.x, "a", B, I, int[].class, int[].class, I).invoke(null, sheet, from, to, 0);
                kind.set(null, (byte) (where < 0 ? 0 : 1)); map.set(null, where < 0 ? 0 : districts[where]); host.set(null, -1);
                seed = 100 + n * 13L; random.set(null, seed);
                try {
                    if (where < 0) GameState.method(s.y, "b", V, I).invoke(world, 0);
                    else GameState.method(s.y, "a", V, I, B).invoke(world, Arrays.asList((String[]) GameState.get(GameState.field(s.x, "c", String[].class), null)).indexOf("map_" + maps[where] + ".bin"), false);
                } catch (InvocationTargetException e) { if (where < 0) throw e; }
                for (Object o : all.toArray()) if (rc.isInstance(o)) all.remove(o);
                for (Object o : all) for (String bed : new String[] {"a", "b"}) GameState.field(s.a, bed, rc).set(o, null);
                changed.set(null, true); changedPeople.set(null, true); set(s.p, "c", 4);
                life.call("d", V);
                w.println("place " + (where < 0 ? "house0" : maps[where]) + " " + map.get(null) + " " + seed);
                seed = r.nextInt(1 << 30); random.set(null, seed); w.println("random " + seed);
                int[] spot = new int[2]; DeedDump.spot(r, free, world, cell, spot, where < 0);
                Object hero = put.invoke(null, 0, spot[0], spot[1], 1, 0); GameState.field(rc, "b", I).set(hero, 0);
                w.println("person 0 " + spot[0] + " " + spot[1] + " 1 1");
                if (n % 15 == 3) { // no room for more
                    int many = 0; while ((Integer) add.invoke(world, 5, 0, 0, 0) != -1) many++;
                    w.println("fill " + many);
                }
                String before = "";
                for (int visit = 0; visit < (about ? 6 : 9); visit++) {
                    set(s.p, "c", 4); // so nothing is closed by what is changed here
                    List<String> events = new ArrayList<>();
                    boolean selling = r.nextInt(3) == 0, ready = r.nextInt(5) < 2; int trade = r.nextBoolean() ? character : r.nextInt(4);
                    int last2 = ((short[][]) life.v("b", short[][].class))[trade].length - 2;
                    if (ready) events.add("job " + trade + " " + (r.nextInt(3) > 0 ? last2 : r.nextInt(last2 + 1))); else events.add("job " + (r.nextInt(6) == 0 ? "-1 0" : r.nextInt(4) + " " + r.nextInt(10)));
                    if (ready) { events.add("days " + (3 + r.nextInt(40))); events.add("carry " + (new int[] {0, 14, 7, 21}[trade] + r.nextInt(3)) + " 1"); }
                    for (int k = r.nextInt(8); k > 0; k--) events.add(r.nextInt(3) == 0 ? "relation " + (1 + r.nextInt(20)) + " " + r.nextInt(6) : r.nextInt(3) == 0 ? "skill " + r.nextInt(4) + " " + 65536 * r.nextInt(6) : "carry " + r.nextInt(life.b("s").length) + " " + (1 + r.nextInt(12)));
                    int wanted = r.nextInt(3) == 0 ? r.nextInt(300) : r.nextInt(3) > 0 ? 90000 : r.nextInt(6000);
                    events.add("pay " + wanted);
                    int made = new int[] {5, 12, 19, 26, 4, 11, 18, 25, 3}[r.nextInt(9)];
                    if (selling) { events.add("carry " + made + (r.nextBoolean() ? " 12" : " 10")); for (int t : new int[] {2, 9, 16, 23}) if (r.nextInt(4) > 0) events.add("carry " + t + " 1"); }
                    if (ready) { for (int k = 0; k < 4; k++) events.add("skill " + k + " " + 65536 * 5); for (int k = 1; k <= 20; k++) events.add("relation " + k + " " + 5); }
                    List<Integer> kept = new ArrayList<>(List.of(3, 18, 42, 43, 53, 54, 54, 55, 21, 38, 27, 50, 13, 35, 12, 47, 19, 25, 36, 48, 0, 1, 2)); Collections.shuffle(kept, r);
                    if (ready) { kept.add(0, 18); kept.add(0, new int[] {19, 25, 36, 48}[trade]); } else { kept.add(0, new int[] {21, 38, 27, 50}[made / 7]); kept.add(0, 54); kept.add(0, 53); }
                    StringBuilder keep = new StringBuilder("wishes"); for (int k = 0; k < 4; k++) keep.append(' ').append(kept.get(k)); events.add(keep.toString());
                    events.add("spent " + (3000 + r.nextInt(2100)) + " " + (1300 + r.nextInt(750)) + (" " + (r.nextBoolean() ? 9 : r.nextInt(10))).repeat(4));
                    if (about) {
                        for (int k = r.nextInt(3) == 0 ? 0 : r.nextInt(14); k > 0; k--) { int who = 1 + r.nextInt(20); events.add("relation " + who + " " + r.nextInt(13)); for (int m = 0; m < 4; m++) if (r.nextBoolean()) events.add("scale " + who + " " + m + " " + (r.nextInt(200) - 100)); }
                        for (int k = 0; k < 5; k++) events.add("trait " + r.nextInt(20));
                        for (int k = r.nextInt(30); k > 0; k--) events.add("notice " + (1 + r.nextInt(20)) + " " + r.nextInt(8));
                        for (int k = r.nextInt(6); k > 0; k--) events.add("done " + r.nextInt(56));
                        for (int k = 0; k < 4; k++) events.add("skill " + k + " " + r.nextInt(65536 * 5 + 1));
                        // food opens the page of its recipe, and the works at home change at the top of a career
                        if (r.nextBoolean()) for (int k = 0; k < itemFlags.length; k++) if ((itemFlags[k] & 1024) != 0 && r.nextInt(3) == 0) events.add("carry " + k + " 1");
                        if (n % 15 != 3 && visit % 2 == 0) for (int k = 37; k < 41; k++) if (r.nextInt(4) > 0) events.add("stand " + k);
                        for (int k = r.nextInt(20); k > 0; k--) events.add("carry " + r.nextInt(life.b("s").length) + " " + (1 + r.nextInt(12)));
                        StringBuilder few = new StringBuilder("wishes"); for (int k = 0; k < 4; k++) few.append(' ').append(r.nextInt(3) == 0 ? -1 : kept.get(k)); events.add(few.toString());
                        events.add("come " + (r.nextInt(3) == 0 ? -1 : r.nextInt(56)));
                        for (int k = 0; k < 6; k++) events.add("need " + k + " " + r.nextInt(6553601));
                        for (int k = 0; k < 4; k++) events.add("give " + r.nextInt(900) + " " + k);
                        StringBuilder many = new StringBuilder("counts"); for (int k = 0; k < 9; k++) many.append(' ').append(r.nextInt(3) == 0 ? 0 : r.nextInt(130)); events.add(many.toString());
                    }
                    for (String e : events) {
                        String[] q = e.split(" "); int a = Integer.parseInt(q[1]), b = q.length > 2 ? Integer.parseInt(q[2]) : 0;
                        if (q[0].equals("job") && a != -1) { b = b % ((short[][]) life.v("b", short[][].class))[a].length; e = "job " + a + " " + b; }
                        if (q[0].equals("pay")) { a -= (Integer) life.v("w", I); e = "pay " + a; }
                        switch (q[0]) {
                            case "spent": for (int k = 0; k < 6; k++) set(s.p, counters[k], Integer.parseInt(q[k + 1])); break;
                            case "days": for (int k = 0; k < a; k++) life.call("i", I); break;
                            case "job": life.call("b", V, a, b); break;
                            case "relation": life.call("j", V, a, b); break;
                            case "skill": ((int[]) life.v("j", int[].class))[a] = b; break;
                            case "carry": life.call("a", I, a, b); break;
                            case "pay": life.call("a", V, a, -1); break;
                            case "scale": { int[] of = ((int[][]) life.v(SCALES, int[][].class))[a]; b %= of.length; of[b] = Integer.parseInt(q[3]) * 65536; e = "scale " + a + " " + b + " " + of[b]; break; }
                            case "stand": add.invoke(world, a, 0, 0, 0); break;
                            case "trait": life.call("i", V, a); break;
                            case "notice": { byte[] of = ((byte[][]) life.v("i", byte[][].class))[a]; if (of.length == 0) continue; b = of[b % of.length]; e = "notice " + a + " " + b; life.call("e", B, a, b); break; }
                            case "done": life.call("d", V, a); break;
                            case "come": life.f("b", byte.class).set(player, (byte) a); break;
                            case "need": ((int[]) life.v("m", int[].class))[a] = b; break;
                            case "give": life.call("a", V, a, b); break;
                            case "counts": { String[] own9 = {"n", "f", "g", "k", "l"}; for (int k = 0; k < 5; k++) life.f(own9[k], I).set(player, Integer.parseInt(q[k + 1]));
                                set(s.x, "L", Integer.parseInt(q[6])); set(s.p, "b", Integer.parseInt(q[7])); set(s.p, "j", Integer.parseInt(q[8])); set(s.p, "a", Integer.parseInt(q[9])); break; }
                            case "wishes": for (int k = 0; k < 4; k++) life.b("u")[k] = Byte.parseByte(q[k + 1]); break;
                        }
                        w.println(e);
                    }
                    for (Field f : off) f.set(null, false);
                    set(s.p, "I", 0); set(s.p, "v", 0); set(s.p, "g", 0); set(s.p, "n", 0); set(s.p, "K", 0); set(s.p, "F", (Integer) life.v("w", I)); set(s.x, "en", 0); set(s.x, "D", -1); set(s.x, "O", 0); set(s.x, "P", 0); set(s.x, "V", 0);
                    set(s.x, "ew", 0); set(s.x, "ex", 0); set(s.x, "w", -1); set(s.x, "aR", 0); GameState.method(s.u, "a", V, I, I).invoke(null, 0, 0);
                    GameState.field(s.u, "b", long.class).set(null, 0L); GameState.field(s.u, "c", long.class).set(null, 0L);
                    int seen = 0; boolean slow = false;
                    int what = about ? 12 : selling ? r.nextInt(4) : ready && r.nextInt(3) > 0 ? 11 : r.nextInt(12), career = (Integer) (int) life.b("b")[0]; String name;
                    int window = about ? r.nextInt(7) : 9, wished = (Byte) life.v("b", byte.class);
                    if (window == 0 && wished != -1) { boolean room = false; for (int k = 0; k < 4; k++) room |= life.b("u")[k] == -1; question.invoke(null, room ? 325 : 327, 1, i(s.x, "r")); enter.invoke(null, 14); name = "wish"; }
                    else if (window == 1) { int item = r.nextInt(life.b("s").length), many = 1 + r.nextInt(3); gathered.invoke(null, item, many, 361); enter.invoke(null, 15); name = "gathered " + item + " " + many; }
                    else if (about && r.nextInt(5) < 3) { int first = Math.min(6, r.nextInt(9)); set(s.p, "W", -1); enter.invoke(null, 8); own.invoke(null, first); name = "pages " + first; }
                    else if (about) {
                        do seen = Math.min(9, r.nextInt(12)); while ((career == -1 || n % 15 == 3) && (seen == 5 || seen == 6 || seen == 9)); // the original falls when the house is full
                        int who = seen == 4 ? r.nextInt(4) : seen == 9 ? Math.max(0, r.nextInt(8) - 3) : seen > 0 && seen < 4 ? 1 + r.nextInt(20) : -1, above = seen == 8 || seen == 9 ? -1 : new int[] {817, 143, 141, 941, 857, 947, 496, 643}[seen], below = seen == 4 || seen == 7 ? 856 : -1;
                        // a picture that was left before its end: the original forgets these when it is closed
                        for (String l : new String[] {"g", "h", "i", "j", "k", "l"}) GameState.field(s.x, l, z).set(null, null);
                        GameState.field(s.x, "g", short[].class).set(null, null); for (String l : new String[] {"s", "t"}) GameState.field(s.x, l, B).set(null, false);
                        for (int l : new int[] {9, 10}) GameState.method(s.x, "a", B, I, I).invoke(null, l, 0); // the hands get other colours every time
                        if (career != -1) set(s.p, "m", career);
                        set(s.x, "ac", 0); // the time of the falling signs goes on from picture to picture
                        memory.invoke(null, seen, who, above, below); phase.invoke(null, 2); // the camera is there at once
                        name = "memory " + seen + " " + who + " " + above + " " + below; slow = seen == 9 && r.nextBoolean();
                    }
                    else if (what < 4) { int t = shops[r.nextInt(5)], line = -1;
                        if (selling) for (int u = 0; u < 5; u++) if ((itemFlags[made] & shopFlags[u]) != 0) { t = shops[u]; line = 0; for (int k = 0; k < made; k++) if ((itemFlags[k] & shopFlags[u]) != 0) line++; }
                        type.setInt(building, t); shop.invoke(null, building); name = "shop " + t; if (line >= 0) { set(s.x, "aQ", line); count.invoke(null, 0); name += " " + line; } }
                    else if (what < 8) {
                        int cx = 512 + r.nextInt(100) - 50 << 16, cy = 264 + r.nextInt(80) - 40 << 16;
                        set(s.x, "a", cx); set(s.x, "b", cy); set(s.x, "c", cx); set(s.x, "d", cy); cursor.set(null, null);
                        if (where < 0 && what < 6) { enter.invoke(null, 7); page.invoke(null, 1); name = "look " + cx + " " + cy; } else { set(s.p, "k", 0); list.invoke(null); name = "catalogue " + cx + " " + cy; }
                    }
                    else if (what == 8 && career != -1) { quit.invoke(null); name = "quit"; }
                    else if (what == 9 && career != -1) { long luck; int roll, wanted15 = r.nextInt(4); // the question after work comes below 15: both sides of the limit are wanted
                        do { luck = r.nextInt(1 << 30); random.set(null, luck); roll = (Integer) chance.invoke(null); } while (wanted15 < 3 && roll != 13 + wanted15);
                        random.set(null, luck); w.println("random " + luck); enter.invoke(null, 11); name = "payday"; }
                    else if (what == 10) { enter.invoke(null, 8); own.invoke(null, 1); name = "pages 1"; }
                    else if (r.nextInt(8) == 0) { job.invoke(null, -1, 0); name = "job? -1 0"; }
                    else {
                        int c = career != -1 && (ready || r.nextBoolean()) ? career : r.nextInt(4), size = ((short[][]) life.v("b", short[][].class))[c].length;
                        int p = c == career ? Math.min(life.b("l")[0] + 1, size - 1) : r.nextInt(3) == 0 ? r.nextInt(size) : 0;
                        job.invoke(null, c, p); name = "job? " + c + " " + p;
                    }
                    GameState.field(s.p, "c", byte.class).set(null, (byte) 1); // when the game goes on it waits for people first, so nothing happens there
                    GameState.method(s.x, "u", V).invoke(null); // nothing to touch before the first drawing
                    w.println("enter " + name);
                    int now = 0, was = 0, hold = 0, x = 0, y = 0, key = 0; boolean touching = false; int length = slow ? 700 : name.startsWith("cat") && where < 0 ? 200 + r.nextInt(150) : 60 + r.nextInt(80);
                    for (int k = 0; k < length; k++) {
                        int c = i(s.p, "c"), q = i(s.p, "k");
                        if (!(c == 7 || c == 8 || c == 19 || c >= 10 && c <= 15 || c == 17 || c == 18 || c == 9 && i(s.p, "G") == 8)) break;
                        boolean placing = c == 7 && (q == 1 || q == 4 || q == 10 || q == 6), touchable = c != 7 || q == 2;
                        was = now; String touch = "-";
                        if (c == 7 && q == 1 && !touching && cursor.get(null) != null && (Boolean) GameState.get(GameState.field(s.x, "a", B), null) && r.nextInt(3) == 0) {
                            short[] can = new short[60]; may.invoke(cursor.get(null), (Object) can);
                            List<Integer> ids = new ArrayList<>(); for (int m = 5; m < 5 + can[0]; m++) if (can[m] == 101 || can[m] == 99 || can[m] == 86) ids.add((int) can[m]);
                            if (!ids.isEmpty()) { int id = ids.get(r.nextInt(ids.size())); w.println("choose " + id); menu.invoke(null, id); }
                        }
                        if (touching || touchable && !slow && hold == 0 && r.nextInt(5) == 0) {
                            Method m = touching ? r.nextInt(3) == 0 && touchable ? drag : release : press;
                            if (m == press) { now = 0; x = r.nextInt(240); y = r.nextInt(320); for (int t = 0; t < 12 && (Integer) at.invoke(null, x, y) < 0; t++) { x = r.nextInt(240); y = r.nextInt(320); } }
                            else if (m == drag || r.nextInt(5) == 0) { x += r.nextInt(9) - 4; y += r.nextInt(121) - 60; }
                            set(s.x, "O", 0); set(s.x, "P", 0); m.invoke(null, x, y);
                            // the original looks for the thing in the shop that was visited last and falls, so a touched line of the catalogue is chosen now and then only
                            if (m == press && c == 7 && i(s.x, "aG") >= 12) set(s.x, "aQ", i(s.x, "aO") + i(s.x, "aG") - 12);
                            touch = (m == press ? "press " : m == drag ? "drag " : "release ") + x + " " + y + " " + i(s.x, "O") + " " + i(s.x, "P");
                            touching = m != release; now = touching ? now & ~i(s.x, "P") | i(s.x, "O") : 0;
                        } else if (hold > 0) { hold--; now = key; }
                        else {
                            int d = r.nextInt(20);
                            // after the key 4 the original ends a picture twice, so a night counts for two: a mistake that the core does not have
                            key = c == 19 ? r.nextInt(seen == 8 ? 2 : slow ? 9 : 30) > 0 ? 0 : d < 6 ? 1 : d < 9 ? 2048 : d < 14 ? 64 : d < 18 ? 32 : d == 18 && !slow && seen != 3 ? 4 : 0
                                : c == 8 ? d < 2 ? 1 : d < 4 ? 2048 : d == 4 && r.nextInt(3) == 0 ? 4096 : d == 5 && r.nextInt(4) == 0 ? 4 : d < 9 ? 64 : d < 11 ? 32 : d < 14 ? 16 : d < 16 ? 8 : 0
                                : c == 7 && (q == 5 || q == 9) ? d < 6 ? 1 : d < 8 ? 4096 : 0 : placing ? d < 13 ? 8 << r.nextInt(4) : d < 16 && q != 1 ? 1 : d == 16 && r.nextInt(3) == 0 ? 4096 : 0
                                : c == 17 && selling ? d < 12 ? 8 : d < 15 ? 64 : d == 15 ? 32 : d < 18 ? 2048 : 0
                                : c == 17 ? d < 9 ? 16 : d < 11 ? 8 : d < 15 ? 64 : d == 15 ? 32 : d < 18 ? 2048 : d == 18 ? 1 : r.nextInt(4) == 0 ? 4 : 0
                                : c == 7 && q == 2 ? d < 9 ? 64 : d < 11 ? 32 : d < 14 ? 1 : d < 15 ? 2048 : d == 15 && r.nextInt(5) == 0 ? 4096 : 0
                                : d < 5 ? 1 : d < 8 ? 2048 : d < 9 ? 4096 : d < 10 ? 4 : d < 12 ? 64 : 0;
                            hold = placing && key > 7 && key < 128 ? r.nextInt(9) : r.nextInt(25) == 0 && (key & 96) != 0 ? 12 : 0;
                            now = now != 0 && !placing ? 0 : key;
                        }
                        set(s.x, "ew", now); set(s.x, "ex", was);
                        Arrays.fill(px, 0xFF405060); screen.getGraphics().setClip(0, 0, 240, 320);
                        int passed = slow || r.nextInt(8) == 0 ? 150 : 20 + r.nextInt(100); boolean exact = (now & 96) != 0 && !placing;
                        if (exact) { long t = System.currentTimeMillis(); while (System.currentTimeMillis() == t) Thread.onSpinWait(); } // the step reads the clock in the same millisecond
                        last.set(null, (Long) clock.invoke(null) - passed); set(s.x, "bo", passed); // lists have the time of the whole program
                        long chances = random.getLong(null); int wishesBefore = Arrays.hashCode(life.b("u"));
                        News.told.setLength(0); step.invoke(null);
                        String tune = name.startsWith("memory") && News.told.indexOf("sound ") >= 0 ? " tune " + News.told.substring(News.told.indexOf("sound ") + 6, News.told.indexOf(";", News.told.indexOf("sound "))) : "";
                        if (i(s.p, "c") == 2 && seen == 0) random.set(null, chances); // the main menu begins the chances anew
                        if (exact && i(s.p, "u") != passed) late++;
                        lines++;
                        if (shots.contains("," + lines + ",")) { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(240, 320, 1); im.setRGB(0, 0, 240, 320, px, 0, 240); javax.imageio.ImageIO.write(im, "png", out.resolve("screen" + lines + ".png").toFile()); }
                        c = i(s.p, "c"); q = c == 7 ? i(s.p, "k") : c == 9 ? 20 : 0;
                        boolean closed = c == 19 ? i(s.x, "g") != 2 || i(s.x, "Y") != seen : !(c == 7 || c == 8 || c >= 10 && c <= 15 || c == 17 || c == 18 || c == 9 && i(s.p, "G") == 8);
                        int h = 1; for (int v = 0; v < 320; v += 7) for (int t = 0; t < 240; t += 9) h = h * 31 + (Integer) at.invoke(null, t, v);
                        // in the moment when a wish is kept the lines stand for one frame as if the text before were there: that is not compared
                        String print = life.print(); for (String n1 : counters) print += " " + i(s.p, n1);
                        String shown = print.equals(before) ? "" : print; before = print;
                        w.println("step " + i(s.p, "u") + " " + now + " " + was + " " + touch + " = " + (closed ? "closed" : c == 7 || c == 9 ? "page " + q : "open") + " " + (closed ? "" : (c == 17 || c == 7 && q == 2 ? i(s.x, "aQ") + " " + i(s.x, "aO") : "") + " " + (c == 17 ? i(s.p, "ax") : 0) + " " + i(s.p, "F") + " " + h + " " + (wishesBefore != Arrays.hashCode(life.b("u")) ? "kept" : Arrays.hashCode(px)))
                            + (c == 7 ? " " + i(s.x, "a") + " " + i(s.x, "b") + " " + (cursor.get(null) == null ? -1 : type.getInt(cursor.get(null))) : "")
                            + " " + all.size() + " " + Arrays.hashCode((byte[]) GameState.get(GameState.field(s.y, "l", byte[].class), world)) + " " + Arrays.hashCode((short[]) GameState.get(GameState.field(s.y, "k", short[].class), world)) + " |" + shown + tune);
                        if (closed) break;
                    }
                    // what is being moved is put back
                    if (i(s.p, "c") == 7 && i(s.p, "k") == 10 || i(s.p, "c") == 7 && (i(s.p, "k") == 4 || i(s.p, "k") == 5)) break;
                }
            }
        }
        if (late > 0) System.out.println("time of the list differs in steps: " + late);
    }
}
