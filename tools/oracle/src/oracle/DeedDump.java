package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import sims3.GameState;

/**
 * The player and others in houses and districts of the original do real actions with real things, and the needs, the money and the things change.
 * Everything runs as in the game: a tick for the things and people, then one for the rules. Needs the classes made by News with "deeds".
 */
class DeedDump {
    static final int PLOT = 15;
    static final Class<?> I = int.class, V = void.class, B = boolean.class;

    static void write(GameState s, Path out, List<Object> all) throws Exception {
        Class<?> z = Class.forName("z"), rc = Class.forName("r"), ic = Class.forName("i");
        Object world = s.world(), player = s.player();
        Random r = new Random(4477);
        Field changed = GameState.field(s.p, "n", B), changedPeople = GameState.field(s.p, "o", B), random = GameState.field(s.x, "f", long.class), kind = GameState.field(s.p, "a", byte.class), map = GameState.field(s.u, "e", I),
            host = GameState.field(s.u, "d", I), heroField = GameState.field(s.p, "a", rc), state = GameState.field(s.p, "c", I), real = GameState.field(s.p, "E", I), hurry = GameState.field(s.j, "c", B);
        Field type = GameState.field(s.a, "b", I), number = GameState.field(s.a, "c", I), id = number, quiet = GameState.field(rc, "u", I), sheets = GameState.field(rc, "b", I);
        Field[] shown = {GameState.field(rc, "c", I), GameState.field(rc, "m", I), GameState.field(rc, "n", I), GameState.field(rc, "j", I), GameState.field(rc, "k", I), GameState.field(rc, "e", I), GameState.field(rc, "h", I),
            GameState.field(s.a, "h", I), GameState.field(s.a, "i", I), GameState.field(s.a, "j", I), GameState.field(s.a, "e", I), GameState.field(rc, "v", I), GameState.field(rc, "d", I), GameState.field(rc, "r", I)};
        Field[] ofThing = {type, GameState.field(s.a, "h", I), GameState.field(s.a, "i", I), GameState.field(s.a, "j", I), GameState.field(s.a, "e", I), GameState.field(s.a, "f", I), GameState.field(s.a, "b", short.class), GameState.field(s.a, "d", short.class)};
        Field held = GameState.field(rc, "c", s.a);
        Field target = GameState.field(rc, "b", s.a), taken = GameState.field(s.a, "n", I), step = GameState.field(rc, "e", I), trail = GameState.field(s.a, "d", short.class);
        Field layers = GameState.field(s.a, "a", Array.newInstance(z, 0).getClass());
        Field[] layer = {GameState.field(z, "a", I), GameState.field(z, "b", I), GameState.field(z, "c", I), GameState.field(z, "d", I)};
        Method list = GameState.method(s.p, "a", Array.newInstance(s.a, 0).getClass()), put = GameState.method(s.p, "a", s.a, I, I, I, I, I), begin = GameState.method(rc, "a", V, I, s.a, I, I), ask = GameState.method(rc, "a", V, I, s.a),
            stop = GameState.method(rc, "F", V), advance = GameState.method(s.a, "d", V, I), next = GameState.method(rc, "c", V, B), free = GameState.method(s.y, "b", B, I, I), add = GameState.method(s.y, "a", I, I, I, I, I);
        Method broken = GameState.method(s.a, "G", V), dirty = GameState.method(s.a, "H", V), cell = GameState.method(s.y, "g", I, I, I);
        int[] typeFlags = (int[]) GameState.get(GameState.field(s.y, "a", int[].class), world), actionFlags = (int[]) GameState.get(GameState.field(s.j, "a", int[].class), player);
        byte[] kinds = (byte[]) GameState.get(GameState.field(s.y, "a", byte[].class), world);
        short[] actions = (short[]) GameState.get(GameState.field(s.y, "l", short[].class), world), from = (short[]) GameState.get(GameState.field(s.y, "m", short[].class), world);
        int recipes = ((short[][]) GameState.get(GameState.field(s.y, "a", short[][].class), world)).length;
        short[][] needed = (short[][]) GameState.get(GameState.field(s.y, "a", short[][].class), world); byte[][] steps = (byte[][]) GameState.get(GameState.field(s.j, "a", byte[][].class), player);
        Method move = GameState.method(s.a, "a", V, I, I), on = GameState.method(s.a, "g", V), spotsOf = GameState.method(s.y, "f", I, I), spotAt = GameState.method(s.a, "a", V, int[].class, I);
        int radio = 0; while (kinds[radio] != 17) radio++;
        News.ask = ask; News.type = type; News.id = id;
        Field slots = GameState.field(s.p, "a", byte[].class), loading = GameState.field(s.p, "B", I);
        List<Integer> useful = new ArrayList<>(), special = new ArrayList<>();
        for (int t = 8; t < kinds.length; t++) if ((typeFlags[t] & 0x2000) != 0 && (typeFlags[t] & 0x4004) == 0 && from[t + 1] > from[t] && kinds[t] != 9 && kinds[t] != 11 && kinds[t] != 15) { useful.add(t); if (t >= 111) special.add(t); }

        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.resolve("deeds.txt"), StandardCharsets.UTF_8))) {
            LifeDump life = new LifeDump(s, w);
            int[] places = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 2, 3, 5, 8, -2, -3, -4, -5, -1};
            boolean overflow = false; // after that the player is in a state that the game never has
            for (int n = 0; n < places.length * 2; n++) {
                int where = places[n / 2]; boolean again = n % 2 == 1; if (again && overflow) { overflow = false; continue; }
                News.hero = null;
                all.clear(); changed.set(null, true); changedPeople.set(null, true);
                for (String l : new String[] {"a", "b"}) GameState.field(s.y, l, ic).set(world, null);
                if (!again) {
                    long seed = 700 + n * 331L; life.fresh(seed);
                    int character = n / 2 % 4; life.f("h", I).set(player, character); life.call("f", V);
                    GameState.method(s.y, "a", V).invoke(world); // the house of the player is built from the list
                    w.println("life " + seed + " " + character);
                } else { int until = (Integer) life.call("b", I) + 100 + r.nextInt(3000); life.call("a", V, until); w.println("sleep " + until); }
                hurry.set(player, false); News.told.setLength(0);
                kind.set(null, (byte) (where >= 0 ? 0 : 1)); map.set(null, where >= 0 ? 0 : where == -1 ? 84 : new int[] {79, 80, 81, 82}[-where - 2]); host.set(null, where > 0 ? where : -1);
                String[] maps = {"streetside", "district_art", "district_fashion", "district_festival", "district_sports"};
                long seed = 5000 + n * 991L; random.set(null, seed);
                try {
                    if (where >= 0) GameState.method(s.y, "b", V, I).invoke(world, where);
                    else GameState.method(s.y, "a", V, I, B).invoke(world, Arrays.asList((String[]) GameState.get(GameState.field(s.x, "c", String[].class), null)).indexOf("map_" + maps[-where - 1] + ".bin"), false);
                } catch (InvocationTargetException e) { if (where >= 0) throw e; }
                for (Object o : all.toArray()) if (rc.isInstance(o)) all.remove(o);
                slots.set(null, new byte[] {-1, -1, -1, -1, -1, -1}); loading.set(null, -1);
                for (Object o : all) { for (String bed : new String[] {"a", "b"}) GameState.field(s.a, bed, rc).set(o, null); taken.set(o, 0); }
                changed.set(null, true); changedPeople.set(null, true); state.set(null, 4);
                life.call("d", V); News.told.setLength(0);
                w.println("place " + (where >= 0 ? "house" + where : maps[-where - 1]) + " " + map.get(null) + " " + seed);
                seed = r.nextInt(1 << 30); random.set(null, seed); w.println("random " + seed);
                int[] at = new int[2];
                List<Object> known = new ArrayList<>(), people = new ArrayList<>(); List<String> before = new ArrayList<>();
                if (!again || where != 0) for (int k = 0; k < 29; k++) { // things to be busy with
                    int t = k == 27 ? radio : k > 20 && k < 26 ? k + 21 : k < 9 ? special.get((k + n * 3) % special.size()) : k < 11 ? 65 : k == 11 ? 7 : useful.get(r.nextInt(useful.size())), d = r.nextInt(4);
                    if (!spot(r, free, world, cell, at, where == 0 || r.nextInt(3) > 0)) continue;
                    int as = where == 0 ? (Integer) add.invoke(world, t, at[0], at[1], d) : -1;
                    put.invoke(null, t, at[0], at[1], d, as);
                    w.println("put " + t + " " + at[0] + " " + at[1] + " " + d + " " + as);
                }
                int many = 1 + r.nextInt(3);
                for (int k = 0; k < many; k++) {
                    spot(r, free, world, cell, at, r.nextInt(2) == 0);
                    int who = k == 0 ? 0 : 1 + r.nextInt(20), d = r.nextInt(4); boolean twice = false;
                    for (Object o : people) twice |= id.getInt(o) == who;
                    if (twice) continue;
                    Object o = put.invoke(null, k == 0 ? 0 : 1, at[0], at[1], d, who);
                    if (k == 0) News.hero = o;
                    sheets.set(o, 0); quiet.setInt(o, -1000000000); people.add(o); // so they decide nothing themselves
                    w.println("person " + who + " " + at[0] + " " + at[1] + " " + d + " " + shown[3].get(o));
                }
                ArrayDeque<String> plan = new ArrayDeque<>();
                for (int k = 0; k < 420; k++) try {
                    if (plan.isEmpty()) {
                        int who = r.nextInt(3) > 0 ? 0 : r.nextInt(people.size()); Object o = people.get(who);
                        if (!all.contains(o)) continue;
                        int doing = (Integer) shown[12].get(o), now = step.getInt(o), chance = r.nextInt(100);
                        know(all, known, rc, type);
                        // on the way into the house of others the original forgets why the player goes there when something else is begun; the core does not
                        if (who == 0 && (shown[10].getInt(o) & 16) != 0 && chance < 60) chance = 99;
                        if (now >= 51 && now <= 54 && r.nextInt(3) == 0 || now == 25 && r.nextInt(3) == 0) plan.add("next " + who);
                        else if ((doing == 0 && chance < 60) || chance < 2) {
                            List<Integer> things = new ArrayList<>(), can = new ArrayList<>();
                            boolean lies = who != 0 && r.nextInt(4) == 0;
                            for (int c = 0; c < known.size(); c++) if (all.contains(known.get(c))) { int t = type.getInt(known.get(c)); for (int a = from[t]; a < from[t + 1]; a++) if ((actionFlags[actions[a]] & 1) == 0 && (kinds[t] != PLOT || number.getInt(known.get(c)) != -1) && (!lies || has(steps[actions[a]], 35))) { things.add(c); can.add((int) actions[a]); } }
                            int thing = -1, a, p = 0, q = 0;
                            if (things.isEmpty() || r.nextInt(10) == 0) { a = r.nextInt(3) == 0 ? 111 : 3 + r.nextInt(13); if (a == 15) a = 17; if (a == 111) { spot(r, free, world, cell, at, r.nextBoolean()); p = at[0]; q = at[1]; } else p = r.nextInt(3) == 0 ? r.nextInt(7) : 0; }
                            else {
                                // every action has the same chance, however many things allow it
                                List<Integer> kindsOfDeeds = new ArrayList<>(new TreeSet<>(can)); a = kindsOfDeeds.get(r.nextInt(kindsOfDeeds.size()));
                                int c; do c = r.nextInt(can.size()); while (can.get(c) != a); thing = things.get(c);
                                Object target2 = known.get(thing); int f = typeFlags[type.getInt(target2)];
                                if (a == 119) { p = 30 + r.nextInt(5); if (r.nextInt(4) > 0) plan.add("carry " + p + " 1"); }
                                else if (a == 133) { p = r.nextInt(recipes); if (r.nextInt(5) > 0) for (short item : needed[p]) plan.add("carry " + item + " 2"); }
                                else if (a == 143 || a == 144) p = 1 + r.nextInt(20);
                                boolean common = (actionFlags[a] & 0x10000000) != 0;
                                for (byte does : steps[common ? 26 : a]) {
                                    boolean marked = (GameState.field(s.a, "e", I).getInt(target2) & 768) != 0;
                                    if (does == 13 && !marked && (f & 0x4000000) != 0 || does == 16 && !marked && (f & 0x4000000) != 0 && r.nextInt(6) == 0) plan.add("dirty " + thing);
                                    if (does == 14 && !marked && (f & 0x2000000) != 0 || (does == 20 || does == 15 || does == 38) && !marked && (f & 0x2000000) != 0 && r.nextInt(6) == 0) plan.add("break " + thing);
                                    if (does == 40 && who == 0 && r.nextInt(3) > 0) plan.add("mood 5 " + (11 + r.nextInt(2)));
                                    if (does == 44 && r.nextInt(4) > 0) { plan.add("carry 28 1"); plan.add("carry 29 1"); }
                                }
                                // not every place can be reached
                                if (shown[0].getInt(o) == 1 && shown[1].getInt(o) == 0 && !(where > 0 && r.nextBoolean()) && r.nextInt(8) > 0) {
                                    int spots = (Integer) spotsOf.invoke(world, type.getInt(target2)); int[] to = new int[2];
                                    for (int n2 = 0; n2 < spots; n2++) { spotAt.invoke(target2, to, n2); if ((Boolean) free.invoke(world, to[0], to[1])) { plan.add("move " + who + " " + to[0] + " " + to[1]); break; } }
                                }
                            }
                            boolean moved = !plan.isEmpty() && plan.getLast().startsWith("move"), polite = p == 0 && (doing != 0 ? r.nextInt(6) == 0 : moved && r.nextInt(8) == 0) && (where <= 0 || who != 0); // the original forgets what was put off when the player has to be let in first
                            plan.add((polite ? "ask " : "begin ") + who + " " + a + " " + thing + " " + p + " " + q);
                        } else if (chance < 3) plan.add("stop " + who);
                        else if (chance < 5) plan.add("carry " + r.nextInt(((byte[]) life.v("s", byte[].class)).length) + " " + (1 + r.nextInt(4)));
                        else if (chance < 11) plan.add("need " + r.nextInt(6) + " " + ((r.nextInt(120) - (r.nextInt(4) == 0 ? 80 : 20)) << 16));
                        else if (chance < 12) plan.add("pay " + (r.nextInt(3) == 0 ? -(Integer) life.v("w", I) + r.nextInt(20) : 300));
                        else if (chance < 13) plan.add("job " + r.nextInt(4) + " " + r.nextInt(3));
                        else if (chance < 14) plan.add("relation " + (1 + r.nextInt(20)) + " " + (r.nextInt(5) + 1));
                        else if (chance < 16) { int[] some = {2, 4, 9, 10, 11, 15, 31, 33, 44}; StringBuilder t = new StringBuilder("wishes"); int c = r.nextInt(some.length); for (int q = 0; q < 4; q++) t.append(' ').append(some[(c + q) % some.length]); plan.add(t.toString()); }
                        else if (chance < 20) { // music plays near by
                            for (int c = 0; c < known.size(); c++) if (all.contains(known.get(c)) && kinds[type.getInt(known.get(c))] == 17 && shown[0].getInt(o) == 1 && shown[1].getInt(o) == 0) {
                                at[0] = ofThing[1].getInt(known.get(c)) + (r.nextInt(17) - 8 << 19); at[1] = ofThing[2].getInt(known.get(c)) + (r.nextInt(5) - 2 << 19);
                                if (Math.abs(at[0]) < 20 << 19 && Math.abs(at[1]) < 20 << 19 && (Boolean) free.invoke(world, at[0], at[1])) { plan.add("on " + c); plan.add("move " + who + " " + at[0] + " " + at[1]); plan.add("time 130 45"); break; }
                            }
                            if (plan.isEmpty()) plan.add("time 90 5");
                        }
                        else if (chance < 21) plan.add("skill " + r.nextInt(4) + " " + 65536 * r.nextInt(6));
                        else plan.add("time " + (20 + r.nextInt(130)) + " " + (1 + r.nextInt(r.nextInt(3) == 0 ? 60 : 12)));
                    }
                    if (System.getenv("FINE") != null && plan.peek().startsWith("time") && !plan.peek().endsWith(" 1")) { String[] t = plan.remove().split(" "); k -= Integer.parseInt(t[2]) - 1; for (int c = Integer.parseInt(t[2]); c > 0; c--) plan.addFirst("time " + t[1] + " 1"); }
                    String event = plan.remove(); String[] w1 = event.split(" "); int[] n1 = new int[w1.length]; for (int c = 1; c < n1.length; c++) n1[c] = Integer.parseInt(w1[c]);
                    Object o = people.get(event.startsWith("next") || event.startsWith("begin") || event.startsWith("ask") || event.startsWith("stop") || event.startsWith("move") ? n1[1] : 0);
                    switch (w1[0]) {
                        case "next": next.invoke(o, false); break;
                        case "begin": begin.invoke(o, n1[2], n1[3] == -1 ? null : known.get(n1[3]), n1[4], n1[5]); break;
                        case "ask": ask.invoke(o, n1[2], n1[3] == -1 ? null : known.get(n1[3])); break;
                        case "stop": stop.invoke(o); break;
                        case "move": move.invoke(o, n1[2], n1[3]); break;
                        case "carry": life.call("a", I, n1[1], n1[2]); break;
                        case "need": life.call("c", V, n1[1], n1[2]); break;
                        case "pay": life.call("a", V, n1[1], -1); break;
                        case "job": life.call("b", V, n1[1], n1[2]); break;
                        case "relation": life.call("j", V, n1[1], n1[2]); break;
                        case "skill": ((int[]) life.v("j", int[].class))[n1[1]] = n1[2]; break;
                        case "wishes": for (int c = 0; c < 4; c++) life.b("u")[c] = (byte) n1[c + 1]; break;
                        case "mood": ((short[]) life.v("g", short[].class))[n1[1]] = (short) n1[2]; break;
                        case "on": on.invoke(known.get(n1[1])); break;
                        case "break": broken.invoke(known.get(n1[1])); break;
                        case "dirty": dirty.invoke(known.get(n1[1])); break;
                        case "time":
                            real.set(null, n1[1]);
                            for (int t = 0; t < n1[2]; t++) {
                                int time = hurry.getBoolean(player) ? n1[1] << 2 : n1[1];
                                for (Object q : ((Object[]) list.invoke(null)).clone()) if (all.contains(q)) advance.invoke(q, time);
                                life.call("k", V, hurry.getBoolean(player) ? n1[1] << 4 : n1[1]);
                            }
                    }
                    know(all, known, rc, type);
                    for (Object q : all) if (rc.isInstance(q) && !people.contains(q)) people.add(q);
                    StringBuilder b = new StringBuilder(event).append(" = [").append(News.told).append(']'); News.told.setLength(0);
                    for (Object q : people) {
                        b.append(' ');
                        for (Field f : shown) b.append(f == shown[11] && held.get(q) == null ? -1 : f.get(q)).append(','); // the number of the spot means nothing when nothing is held
                        b.append(trail.get(q)).append(',').append(known.indexOf(target.get(q))).append(',').append(all.contains(q));
                        for (Object l : (Object[]) layers.get(q)) if (l != null) { b.append('/'); for (Field f : layer) b.append(f.get(l)).append(','); }
                    }
                    b.append(" |");
                    for (int c = 0; c < known.size(); c++) {
                        Object q = known.get(c); String now2;
                        if (!all.contains(q)) now2 = "gone"; else {
                            StringBuilder t = new StringBuilder(); for (Field f : ofThing) t.append(f.get(q)).append(',');
                            t.append(taken.getInt(q) != 0); Object l = ((Object[]) layers.get(q))[0]; t.append(',').append(layer[0].get(l)); now2 = t.toString();
                        }
                        if (c < before.size()) { if (before.get(c).equals(now2)) continue; before.set(c, now2); } else before.add(now2);
                        b.append(' ').append(c).append(':').append(now2);
                    }
                    b.append(" | ").append(all.size()).append(' ').append(Arrays.hashCode((byte[]) GameState.get(GameState.field(s.y, "l", byte[].class), world))).append(' ').append(Arrays.hashCode((short[]) GameState.get(GameState.field(s.y, "k", short[].class), world))).append(' ').append(hurry.get(player));
                    w.println(b + " |" + life.print());
                } catch (InvocationTargetException e) {
                    // what was put off is begun again and again if it is impossible: the original ends here, and so does this place
                    if (!(e.getCause() instanceof StackOverflowError || e.getCause() instanceof ArrayIndexOutOfBoundsException)) throw e; // or somebody comes to a place that the table of spots does not have
                    System.out.println("overflow at " + n + " " + k); overflow = !again; break;
                }
            }
        }
    }
    private static boolean has(byte[] steps, int step) { for (byte b : steps) if (b == step) return true; return false; }
    /** Things get numbers as they appear. */
    static void know(List<Object> all, List<Object> known, Class<?> person, Field type) throws Exception {
        for (Object o : all) if (!person.isInstance(o) && type.getInt(o) != 5 && type.getInt(o) != 6) { boolean old = false; for (Object k : known) old |= k == o; if (!old) known.add(o); }
    }
    static boolean spot(Random r, Method free, Object world, Method cell, int[] at, boolean inside) throws Exception {
        for (int tries = 0; tries < 4000; tries++) {
            int cx = r.nextInt(34) - 14, cy = r.nextInt(34) - 14; // away from the edge: big things must fit
            at[0] = (cx << 19) + (1 << 18); at[1] = (cy << 19) + (1 << 18);
            if ((Boolean) free.invoke(world, at[0], at[1]) && (!inside || ((Integer) cell.invoke(world, cx, cy) & 16) != 0 || tries > 2000)) return true;
        }
        return false;
    }
}
