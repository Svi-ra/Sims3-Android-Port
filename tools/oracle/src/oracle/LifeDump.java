package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/** Whole lives by the rules of the original: many events by chance, and after each of them all that the player has. Needs the classes made by News. */
class LifeDump {
    static final Class<?> I = int.class, V = void.class, B = boolean.class;
    private final Class<?> J, Bs = byte[].class, Ss = short[].class, Is = int[].class;
    final Object j;
    private final PrintWriter w;
    private final Random r = new Random(77);
    private final Field random, windowOpen, real, place, map, seen, ever, inspired, allReached, posture;
    private final Object body;

    private final Map<String, Field> fields = new HashMap<>();
    Field f(String name, Class<?> t) { return fields.computeIfAbsent(name + t.getName(), k -> GameState.field(J, name, t)); }
    Object v(String name, Class<?> t) { return GameState.get(f(name, t), j); }
    private int i(String name) { return (Integer) v(name, I); }
    byte[] b(String name) { return (byte[]) v(name, Bs); }
    Object call(String name, Class<?> result, Object... a) throws Exception {
        Class<?>[] t = new Class<?>[a.length];
        for (int k = 0; k < t.length; k++) t[k] = a[k] instanceof Integer ? I : B;
        try { return GameState.method(J, name, result, t).invoke(j, a); } catch (InvocationTargetException e) { throw new IllegalStateException(name + Arrays.toString(a), e.getCause()); }
    }

    LifeDump(GameState s, PrintWriter w) throws Exception {
        J = s.j; j = s.player(); this.w = w;
        random = GameState.field(s.x, "f", long.class); windowOpen = GameState.field(s.p, "c", I); real = GameState.field(s.p, "E", I);
        place = GameState.field(s.p, "a", byte.class); map = GameState.field(s.u, "e", I);
        seen = GameState.field(s.x, "c", long.class); ever = GameState.field(s.x, "d", long.class); inspired = GameState.field(s.x, "m", B); allReached = GameState.field(s.p, "g", B);
        Class<?> rc = Class.forName("r"); posture = GameState.field(rc, "e", I);
        Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe"); unsafe.setAccessible(true);
        body = ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(rc);
        GameState.field(s.p, "a", rc).set(null, body);
        GameState.field(s.x, "b", long.class).set(null, 0L);
    }

    private int n(int below) { return r.nextInt(below); }
    private int size(String name, Class<?> t) { return Array.getLength(v(name, t)); }

    private void state(String event, Object result) throws Exception {
        String told = News.told.toString(); News.told.setLength(0);
        w.println(event + " = " + (result instanceof Boolean q ? (q ? 1 : 0) + "" : result == null ? "-" : result) + " [" + told + "]" + print());
    }
    /** All that the player has. */
    String print() throws Exception {
        StringBuilder o = new StringBuilder();
        for (String k : new String[] {"v", "u", "m", "w", "a", "b", "c", "d", "e", "f", "g", "n", "x", "y", "z", "j", "B", "A", "C", "D", "E"}) o.append(' ').append(i(k));
        o.append(' ').append(v("a", byte.class)).append(' ').append(v("a", short.class)).append(' ').append(v("b", short.class)).append(' ').append(v("b", byte.class)).append(' ').append(v("d", B)).append(' ').append(v("e", B));
        o.append(' ').append(allReached.get(null)).append(' ').append(inspired.get(null)).append(' ').append(seen.get(null)).append(' ').append(ever.get(null));
        o.append(" n").append(Arrays.toString((int[]) v("m", Is))).append(" s").append(Arrays.toString((int[]) v("j", Is))).append(" g").append(Arrays.toString((short[]) v("g", Ss))).append(Arrays.toString((int[]) v("q", Is)));
        o.append(" u").append(Arrays.toString(b("u"))).append(" t").append(Arrays.toString(((byte[][]) v("i", byte[][].class))[0])).append(" h");
        int[][] rows = {(int[]) v("o", Is), (int[]) v("p", Is), (int[]) v("r", Is), (int[]) v("k", Is), (int[]) v("s", Is)};
        for (int[] a : rows) o.append(' ').append(Arrays.hashCode(a));
        for (String k : new String[] {"s", "t", "c", "v"}) o.append(' ').append(Arrays.hashCode(b(k)));
        o.append(' ').append(Arrays.hashCode((short[]) v("S", Ss)));
        o.append(' ').append(b("b")[0]).append(' ').append(b("l")[0]);
        for (Object[] a : new Object[][] {(int[][]) v("g", int[][].class), tail((int[][]) v("h", int[][].class)), tail((int[][]) v("i", int[][].class)), tail((byte[][]) v("r", byte[][].class))}) o.append(' ').append(Arrays.deepHashCode(a));
        long kept = 0; short[] keys = (short[]) v("U", Ss); int[] values = (int[]) v("t", Is), times = (int[]) v("u", Is);
        for (int k = 0; k < 100; k++) if (keys[k] != -1) kept += (keys[k] * 31L + values[k]) * 31 + times[k];
        return o.append(' ').append(kept).append(' ').append(random.getLong(null)).toString();
    }
    private static Object[] tail(Object[] a) { return Arrays.copyOfRange(a, 1, a.length); }

    /** A new life. */
    void fresh(long seed) throws Exception {
        random.set(null, seed);
        for (String k : new String[] {"u", "m", "n"}) f(k, I).set(j, 0);
        for (int[] a : (int[][]) v("i", int[][].class)) if (a != null) Arrays.fill(a, 0);
        f("d", B).set(j, false); f("j", I).set(j, 479); f("B", I).set(j, 0);
        allReached.set(null, false); inspired.set(null, false); seen.set(null, 0L); ever.set(null, 0L); posture.set(body, 0); windowOpen.set(null, 4); real.set(null, 0);
        place.set(null, (byte) 0); map.set(null, 0);
        call("h", V);
    }
    private void life(int number) throws Exception {
        long seed = 500 + number * 991L; int character = number % 4;
        fresh(seed);
        // in some lives all wishes of others have come true before
        long before = 0; short[] masks = (short[]) v("u", Ss); int own = ((short[]) v("s", Ss))[character];
        if (number % 5 == 4) for (int k = 0; k < masks.length; k++) if ((masks[k] & own) == 0) before |= 1L << k;
        ever.set(null, before);
        state("life " + number + " " + seed + " " + before, null);
        f("h", I).set(j, character);
        call("f", V); state("begin " + character, null);
        int traits = size("d", Ss), items = size("s", Bs), people = i("r"), needs = i("o"), skills = size("j", Is), careers = size("t", Bs), wishes = size("t", Ss), moods = size("F", Ss), favours = size("M", Ss), recipes = ((short[][]) GameState.get(GameState.field(Class.forName("y"), "a", short[][].class), GameState.get(GameState.field(Class.forName("u"), "a", Class.forName("y")), null))).length;
        int types = ((int[]) GameState.get(GameState.field(Class.forName("y"), "a", Is), GameState.get(GameState.field(Class.forName("u"), "a", Class.forName("y")), null))).length;
        short[][] positions = (short[][]) v("b", short[][].class);
        for (int k = 0; k < 7; k++) { int t = n(traits); call("i", V, t); state("trait " + t, null); }
        boolean calm = number % 3 == 0, dreamer = number % 5 == 4, lazy = number % 8 == 5; int next = 0; // the lazy one keeps a job and does not go there; some keep their needs up, some have all their wishes come true
        for (int k = 0; k < 1500; k++) {
            if (k % 97 == 96) saved(number, r.nextInt(2) == 0);
            int career = b("b")[0], position = b("l")[0], person = 1 + n(people - 1), skill = n(skills), item = n(items), what = n(100);
            if (n(6) == 0) { // a few people are met often, so that something comes of it
                person = 1 + n(3); }
            if (what < 34) {
                int ms = lazy && n(3) == 0 ? 60000 * (1 + n(6)) : n(12) == 0 ? 60000 * (1 + n(2)) : n(4) == 0 ? 1000 + n(9000) : 20 + n(600), t = n(3) == 0 ? ms : Math.min(ms, 20 + n(400)); boolean rest = n(10) == 0, open = n(8) == 0;
                posture.set(body, rest ? 48 : number % 7 == 6 && n(3) == 0 ? 25 : 0); windowOpen.set(null, open ? 9 : 4); real.set(null, t);
                boolean busy = posture.getInt(body) == 25;
                call("k", V, ms);
                posture.set(body, 0); windowOpen.set(null, 4);
                state("time " + ms + " " + t + " " + rest + " " + open + " " + busy, null);
            } else if (what < 42) { int need = n(needs), by = (n(calm ? 100 : 160) - (calm ? 20 : 80)) * 65536 + n(65536); call("c", V, need, by); state("need " + need + " " + by, null);
            } else if (what < 45) { int need = n(needs), by = (n(40) - 15) * 32768; ((int[]) v("p", Is))[need] = by; state("push " + need + " " + by, null);
            } else if (what < 48) { int amount = n(2000) - 900, kind = n(5) - 1; call("a", V, amount, kind); state("pay " + amount + " " + kind, null);
            } else if (what < 53) { int many = n(6) == 0 && b("s")[item] > 0 ? -1 : 1 + n(3); state("carry " + item + " " + many, call("a", I, item, many));
            } else if (what < 54) { int recipe = n(recipes); state("cook " + recipe, call("b", B, recipe));
            } else if (what < 60) {
                if (n(3) == 0) { inspired.set(null, true); state("inspire", null); }
                call("c", V, skill); state("learn " + skill, null); call("b", V, skill); state("wear " + skill, null);
            } else if (what < 62) { int c = n(4) == 0 ? n(careers) : character, p = (Integer) call("i", I, c); state("start " + c, p); boolean fits = (Boolean) call("a", B, c, p); state("fits " + c + " " + p, fits); if (career != c && (career == -1 || !lazy)) { call("b", V, c, p); state("job " + c + " " + p, null); }
            } else if (what < 64) { int c = n(careers), p = n(positions[c].length), q = n(9), c2 = n(5); state("fits " + c + " " + p, call("a", B, c, p)); state("has " + q + " " + c2, call("b", I, q, c2));
            } else if (what < 71) {
                if (career == -1 || lazy && n(12) != 0) continue;
                int part = n(6);
                if (part == 0 && position < positions[career].length - 1) { call("b", V, career, position + 1); state("job " + career + " " + (position + 1), null); }
                else if (part == 1) { posture.set(body, 25); call("a", V); posture.set(body, 0); state("work", null); state("pay day", call("i", I)); }
                else if (part == 2) { call("g", V); state("bring", null); }
                else if (part == 3) { int e = (Integer) call("u", I); state("ask", e); boolean yes = r.nextBoolean(); int end = (Integer) call("a", I, e, yes); state("answer " + e + " " + yes, end); call("f", V, e, end); state("ending " + e + " " + end, null); }
                else if (part == 4) { posture.set(body, 25); call("a", V); posture.set(body, 0); state("work", null); state("pay day", call("i", I)); }
                else if (n(5) == 0) { call("b", V, -1, 0); state("job -1 0", null); }
            } else if (what < 74) { int who = n(people), at = (Integer) call("b", I) + n(3000); state("when " + who + " " + at, call("d", I, who, at)); state("can", (Boolean) GameState.method(J, "a", B, Class.forName("a")).invoke(j, (Object) null)); state("today", call("b", B));
            } else if (what < 76) { int who = n(3) == 0 ? n(people) : 0, until = (Integer) call("b", I, who); state("wakes " + who, until); if (who == 0) { call("a", V, until); state("sleep " + until, null); }
            } else if (what < 79) { call("c", V); state("keep", null);
            } else if (what < 81 || dreamer && what < 90) { int wish = dreamer ? next++ % wishes : n(wishes); call("d", V, wish); state("done " + wish, null); if (n(9) == 0) { f("b", B).set(j, true); state("go on", null); }
            } else if (what < 83) { state("meet " + person, call("g", B, person)); call("g", V, person); state("talk " + person, null);
            } else if (what < 84) { int relation = n(((short[]) v("C", Ss)).length); call("j", V, person, relation); state("relation " + person + " " + relation, null);
            } else if (what < 88) { int x = n(40) - 14, y = n(24) - 8; call("a", V, person, x, y); state("feel " + person + " " + x + " " + y, null);
            } else if (what < 91) { int mood = n(moods), by = 10 + n(90); boolean silent = n(4) == 0; call("a", V, person, mood, by, silent); state("turn " + person + " " + mood + " " + by + " " + silent, null);
            } else if (what < 94) { int t = n(3) == 0 ? n(traits) : -1; if (t == -1) { byte[] of = ((byte[][]) v("i", byte[][].class))[person]; t = of.length == 0 ? 0 : of[n(of.length)]; } state("notice " + person + " " + t, call("e", B, person, t));
            } else if (what < 95) { int kind = n(3), m = kind == 1 ? 79 + n(5) : 0; place.set(null, (byte) kind); map.set(null, m); call("d", V); state("arrive " + kind + " " + m, null);
            } else if (what < 96) { int bits = 1 << n(7); call("e", V, person, bits); state("mark " + person + " " + bits, null);
            } else if (what < 97) { int q = n(favours); b("v")[q] = (byte) person; state("favour " + q + " " + person, null); if (n(2) == 0) { call("h", V, q); state("did " + q, null); }
            } else if (what < 99) {
                int house = n(3), thing = n(10);
                if (n(8) == 0) { call("h", V, house, thing); state("forget " + house + " " + thing, null); } else { int value = n(3) == 0 ? 0 : 1 + n(9999); call("b", V, house, thing, value); state("put " + house + " " + thing + " " + value, null); }
                thing = n(10); state("thing " + house + " " + thing, call("o", I, house, thing) + "," + call("p", I, house, thing));
            } else { int t = n(types); call("e", V, t); state("visit " + t, null); t = n(types); state("visited " + t, call("d", B, t)); for (int q = n(3) == 0 ? 11 : 1; q > 0; q--) state("play", call("e", B)); }
        }
    }

    /** Saves the life, forgets it and goes on with what was saved. What the original does not save it is given back, as the core does save it: see "again". */
    private void saved(int number, boolean fromOriginal) throws Exception {
        for (Object[] c : COUNTERS) ((Field) c[0]).set(null, r.nextInt(2) == 0 ? r.nextInt(100) : (Integer) c[1]);
        for (String c : new String[] {"k", "l"}) f(c, I).set(j, r.nextInt(50));
        byte[] look = ((byte[][]) v("h", byte[][].class))[0]; for (int k = 0; k < look.length; k++) look[k] = (byte) r.nextInt(3);
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream(); java.io.DataOutputStream out = new java.io.DataOutputStream(bytes);
        GameState.method(J, "a", V, java.io.DataOutputStream.class).invoke(j, out);
        String[] ints = {"m", "n", "A", "C"}; Object[] kept = new Object[ints.length]; for (int k = 0; k < ints.length; k++) kept[k] = v(ints[k], I);
        boolean experienced = (Boolean) v("d", B), idea = inspired.getBoolean(null); int[] speeds = ((int[]) v("o", Is)).clone();
        call("h", V); inspired.set(null, false); f("j", I).set(j, 0); f("B", I).set(j, 0);
        for (String c : new String[] {"m", "n"}) f(c, I).set(j, 0); f("d", B).set(j, false);
        for (int[] a : (int[][]) v("i", int[][].class)) if (a != null) Arrays.fill(a, 0);
        GameState.method(J, "a", V, java.io.DataInputStream.class).invoke(j, new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())));
        System.arraycopy(speeds, 0, (int[]) v("o", Is), 0, speeds.length); // the original forgets them, an error
        StringBuilder hex = new StringBuilder(); for (byte b : bytes.toByteArray()) hex.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
        if (!fromOriginal) { for (int k = 0; k < ints.length; k++) f(ints[k], I).set(j, kept[k]); f("d", B).set(j, experienced); inspired.set(null, idea); }
        StringBuilder counters = new StringBuilder(); for (Object[] c : COUNTERS) counters.append(((Field) c[0]).get(null)).append(','); counters.append(i("k")).append(',').append(i("l"));
        state((fromOriginal ? "original " : "again ") + hex + " " + counters, null);
    }
    private static final Object[][] COUNTERS = new Object[9][];
    static {
        try {
            Class<?> p = Class.forName("p"), x = Class.forName("x"); String[] names = {"xK", "xL", "pl", "ps", "po", "pp", "pq", "pr", "pj"};
            for (int k = 0; k < names.length; k++) COUNTERS[k] = new Object[] {GameState.field(names[k].charAt(0) == 'x' ? x : p, names[k].substring(1), I), 0};
        } catch (Exception e) { throw new ExceptionInInitializerError(e); }
    }

    /** What the rules need of the loading. */
    static void prepare(GameState s) throws Exception {
        for (int k = 0; k < 3; k++) GameState.method(s.u, "h", V, I).invoke(null, k);
        Class<?> n = Class.forName("n"), b = Class.forName("b");
        GameState.method(n, "a", B, I).invoke(null, 0); GameState.method(n, "a", I, I).invoke(null, 1);
        News.phrase = GameState.method(s.x, "a", b, I);
        Constructor<?> latin = b.getDeclaredConstructor(String.class); latin.setAccessible(true);
        Object[] names = (Object[]) GameState.get(GameState.field(s.x, "a", b.arrayType()), null); Arrays.fill(names, latin.newInstance("Zed"));
        Constructor<?> room = b.getDeclaredConstructor(I); room.setAccessible(true);
        for (String k : new String[] {"b", "c"}) { Object[] buffers = (Object[]) Array.newInstance(b, 25); for (int i = 0; i < 25; i++) buffers[i] = room.newInstance(1500); GameState.field(s.x, k, b.arrayType()).set(null, buffers); }
    }
    static void write(GameState s, Path out, Object graphics, Image screen) throws Exception {
        prepare(s);
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.resolve("life.txt"), StandardCharsets.UTF_8))) {
            LifeDump d = new LifeDump(s, w);
            for (int k = 0; k < 24; k++) d.life(k);
        }
    }
}
