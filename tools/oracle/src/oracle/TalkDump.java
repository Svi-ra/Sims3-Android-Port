package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import sims3.GameState;

/**
 * People of the original among others: who is at home, who comes, whom they talk to and what the other one answers. The whole step of the game
 * runs here, not only that of people as in DeedDump. Needs the classes made by News with "deeds".
 */
class TalkDump {
    static final Class<?> I = int.class, V = void.class, B = boolean.class;

    static void write(GameState s, Path out, List<Object> all) throws Exception {
        Class<?> rc = Class.forName("r"), ic = Class.forName("i"), Ss = short[].class;
        Object world = s.world(), player = s.player();
        Random r = new Random(9911);
        Map<String, Field> p = new HashMap<>();
        for (String n : "c B E am an ao ap L I".split(" ")) p.put(n, GameState.field(s.p, n, I));
        Field changed = GameState.field(s.p, "n", B), changedPeople = GameState.field(s.p, "o", B), random = GameState.field(s.x, "f", long.class), came = GameState.field(s.p, "c", byte.class), before = GameState.field(s.p, "a", byte.class),
            map = GameState.field(s.u, "e", I), from = GameState.field(s.u, "f", I), host = GameState.field(s.u, "d", I), met = GameState.field(s.u, "g", I), greeted = GameState.field(s.p, "i", B), first = GameState.field(s.p, "u", B),
            menu = GameState.field(s.p, "d", B), asked = GameState.field(s.p, "b", s.a), ticker = GameState.field(s.p, "c", short.class), wishShown = GameState.field(s.j, "b", B), dream = GameState.field(s.p, "g", B), will = GameState.field(s.x, "v", B),
            hurry = GameState.field(s.j, "c", B), visitor = GameState.field(s.y, "g", I), heroField = GameState.field(s.p, "a", rc);
        Field type = GameState.field(s.a, "b", I), id = GameState.field(s.a, "c", I), taken = GameState.field(s.a, "n", I), target = GameState.field(rc, "b", s.a), fighters = GameState.field(s.j, "l", I), kisses = GameState.field(s.j, "k", I);
        Field[] shown = {GameState.field(rc, "c", I), GameState.field(rc, "m", I), GameState.field(rc, "n", I), GameState.field(rc, "k", I), GameState.field(rc, "d", I), GameState.field(rc, "e", I), GameState.field(rc, "p", I), GameState.field(rc, "h", I), GameState.field(rc, "r", I),
            GameState.field(s.a, "h", I), GameState.field(s.a, "i", I), GameState.field(s.a, "j", I), GameState.field(s.a, "e", I), GameState.field(rc, "l", I),
            GameState.field(rc, "g", I), GameState.field(rc, "C", I), GameState.field(rc, "D", I), GameState.field(rc, "f", I), GameState.field(rc, "u", I)};
        Field[] ofThing = {type, GameState.field(s.a, "h", I), GameState.field(s.a, "i", I), GameState.field(s.a, "j", I), GameState.field(s.a, "e", I), GameState.field(s.a, "f", I), GameState.field(s.a, "b", short.class)};
        Method open = GameState.method(s.p, "a", V, I), step = GameState.method(s.p, "i", V, I), act = GameState.method(s.p, "b", V, I, s.a, I, I), told = GameState.method(s.p, "G", V), phone = GameState.method(s.p, "i", V, I, I),
            seen = GameState.method(s.p, "a", V, I, rc, s.a), bed = GameState.method(s.p, "a", V, rc), begin = GameState.method(rc, "a", V, I, s.a, I, I), answer = GameState.method(rc, "a", B, I, rc), smells = GameState.method(rc, "o", V, I), smellsNot = GameState.method(rc, "p", V, I),
            choices = GameState.method(s.j, "a", V, s.a, Ss, Ss), outcome = GameState.method(s.j, "r", I, I, I);
        int[] typeFlags = (int[]) GameState.get(GameState.field(s.y, "a", int[].class), world), actionFlags = (int[]) GameState.get(GameState.field(s.j, "a", int[].class), player);
        short[] actions = (short[]) GameState.get(GameState.field(s.y, "l", Ss), world), firstAction = (short[]) GameState.get(GameState.field(s.y, "m", Ss), world);
        short[][] said = (short[][]) GameState.get(GameState.field(s.j, "l", short[][].class), player);
        News.ask = GameState.method(rc, "a", V, I, s.a); News.type = type; News.id = id;
        List<Integer> ofTwo = new ArrayList<>(); for (int a = 26; a < actionFlags.length; a++) if ((actionFlags[a] & 1) != 0) ofTwo.add(a);

        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out.resolve("talks.txt"), StandardCharsets.UTF_8))) {
            LifeDump life = new LifeDump(s, w);
            int[] places = {0, 1, -2, 0, -6, -1, 2, -3, 0, 5, -4, -6, 0, 8, -5, 0, 3, -1, 0, 4, 0, 6, -2, 0, -6, 7, 0, -1, 0, -4, 0, 9, 1, 0, 2, -3,
                -1, 0, -1, 3, -1, 0, 5, -1, 0, -4, 0, 10, 0, -5, 0, 6, -1, 0, 9, 0, -2, 1, 0, -1, 0, 4, -3, 0, 7, 0};
            // what the player seldom comes to by chance
            List<Integer> rare = List.of(82, 87, 88, 89, 90, 91, 93, 97, 98, 100, 101, 102, 103, 104, 105, 108);
            String[] maps = {"streetside", "district_art", "district_fashion", "district_festival", "district_sports", "macromap"}; int[] numbers = {84, 79, 80, 81, 82, 0};
            boolean broken = true;
            for (int n = 0; n < places.length; n++) {
                int where = places[n]; News.hero = null;
                all.clear(); changed.set(null, true); changedPeople.set(null, true);
                for (String l : new String[] {"a", "b"}) GameState.field(s.y, l, ic).set(world, null);
                if (broken || n % 5 == 0) {
                    long seed = 900 + n * 77L; life.fresh(seed); int character = r.nextInt(4); life.f("h", I).set(player, character); life.call("f", V); fighters.set(player, 0); kisses.set(player, 0);
                    p.get("ao").set(null, 0); before.set(null, (byte) 0); visitor.set(world, -1);
                    GameState.method(s.y, "a", V).invoke(world);
                    w.println("life " + seed + " " + character);
                } else { int until = (Integer) life.call("b", I) + 30 + r.nextInt(1000); life.call("a", V, until); w.println("sleep " + until); }
                hurry.set(player, false); broken = false;
                int person = where == -1 ? 1 + r.nextInt(20) : -1;
                boolean inside = before.getByte(null) == 0;
                map.set(null, where < 0 ? numbers[-where - 1] : 0); from.set(null, 79); host.set(null, Math.max(where, 0)); met.set(null, person);
                for (String q : new String[] {"d", "e", "f"}) GameState.field(s.p, q, int[].class).set(null, new int[] {-1, -1, -1}); // what the player is going to do
                GameState.field(s.p, "b", Array.newInstance(s.a, 0).getClass()).set(null, Array.newInstance(s.a, 3)); GameState.field(s.p, "aq", I).set(null, 0);
                open.invoke(null, where >= 0 ? -1 : where == -6 ? 98 : 100);
                long seed = 6000 + n * 313L; random.set(null, seed);
                w.println("place " + (where >= 0 ? "house" + where : maps[-where - 1]) + " " + map.get(null) + " " + seed + " " + inside + " " + person);
                visitor.set(world, -1);
                p.get("c").set(null, 1); // places are made while the game loads: only so everybody is counted
                byte[] slots = new byte[6]; Arrays.fill(slots, (byte) -1); GameState.field(s.p, "a", byte[].class).set(null, slots);
                if (where >= 0) GameState.method(s.y, "b", V, I).invoke(world, where);
                else if (where == -6) GameState.method(s.y, "c", V).invoke(world);
                else GameState.method(s.y, "a", V, I, B).invoke(world, Arrays.asList((String[]) GameState.get(GameState.field(s.x, "c", String[].class), null)).indexOf("map_" + maps[-where - 1] + ".bin"), false);
                News.hero = heroField.get(null);
                if (where == 0) { p.get("ap").set(null, 5); if (p.get("ao").getInt(null) == 0) p.get("ao").set(null, (Integer) life.call("b", I) - 2880); }
                p.get("c").set(null, 5); p.get("B").set(null, -1); greeted.set(null, true); first.set(null, false); menu.set(null, false); asked.set(null, null); News.told.setLength(0);
                w.println("chance " + random.get(null));
                will.set(null, r.nextInt(3) > 0); w.println("will " + will.get(null));
                List<Object> known = new ArrayList<>();
                ArrayDeque<String> plan = new ArrayDeque<>(); plan.add("time 100 1");
                for (int k = 0; k < 330; k++) try {
                    List<Object> people = new ArrayList<>(); for (Object o : all) if (rc.isInstance(o)) people.add(o);
                    DeedDump.know(all, known, rc, type);
                    Object hero = heroField.get(null);
                    if (plan.isEmpty()) {
                        int c = r.nextInt(100), i = people.size() > 1 ? 1 + r.nextInt(people.size() - 1) : -1, who = i == -1 ? -1 : id.getInt(people.get(i));
                        if (c < 22 && i != -1) plan.add("menu " + who);
                        else if (c < 38 && i != -1 && where != -6) {
                            List<Integer> can = new ArrayList<>(); for (int a : ofTwo) if ((Integer) outcome.invoke(player, who, a) != -1) can.add(a);
                            if (!can.isEmpty()) plan.add("say " + who + " " + can.get(r.nextInt(can.size())));
                        }
                        else if (c < 41) plan.add("asked " + (r.nextInt(3) > 0 ? -1 : who));
                        else if (c < 45) plan.add("feel " + (i == -1 ? 1 + r.nextInt(20) : who) + " " + (r.nextInt(50) - 18) + " " + (r.nextInt(30) - 8));
                        else if (c < 47) plan.add("relation " + (i == -1 ? 1 + r.nextInt(20) : who) + " " + (1 + r.nextInt(14)));
                        else if (c < 50) plan.add("need " + r.nextInt(6) + " " + ((r.nextInt(120) - (r.nextInt(3) == 0 ? 80 : 30)) << 16));
                        else if (c < 51) plan.add("later " + (30 + r.nextInt(500)));
                        else if (c < 53 && where != -6) plan.add("phone " + (143 + r.nextInt(2)) + " " + (1 + r.nextInt(20)));
                        else if (c < 55 && i != -1 && where != -6) plan.add("seen " + (21 + r.nextInt(5)) + " " + (r.nextInt(3) == 0 ? 0 : who));
                        else if (c < 59 && where != -6) {
                            List<Integer> can = new ArrayList<>();
                            for (int t = 0; t < known.size(); t++) if (all.contains(known.get(t))) { int y = type.getInt(known.get(t)); if (y > 7 && actions[firstAction[y]] != 119 && (typeFlags[y] & 0x2000) != 0 && firstAction[y + 1] > firstAction[y] && (actionFlags[actions[firstAction[y]]] & 1) == 0) can.add(t); }
                            if (!can.isEmpty()) { int t = can.get(r.nextInt(can.size())); plan.add("act " + actions[firstAction[type.getInt(known.get(t))]] + " " + t); }
                        }
                        else if (c < 60) plan.add("trait " + r.nextInt(16));
                        else if (c < 62 && where != -6) plan.add((r.nextBoolean() ? "smell " : "clean ") + 0 /* others are always clean, the original has no answer to that */);
                        else if (c < 63) plan.add("will " + r.nextBoolean());
                        else if (c < 64) plan.add("job " + r.nextInt(4) + " " + r.nextInt(5));
                        else if (c < 65 && i != -1 && where >= 0) plan.add("bed " + who);
                        else if (c < 67) plan.add("skill " + r.nextInt(4) + " " + 65536 * r.nextInt(6));
                        else if (c < 70 && i != -1) { byte[] of = ((byte[][]) GameState.get(GameState.field(s.j, "j", byte[][].class), player))[who]; if (of.length > 0) plan.add("favour " + of[r.nextInt(of.length)] + " " + who); }
                        else if (c < 71) plan.add("mark " + (1 + r.nextInt(20)) + " " + (4 << r.nextInt(5)));
                        else if (c < 72) plan.add("bag " + r.nextInt(((byte[]) life.v("s", byte[].class)).length));
                        else if (c < 73) plan.add(r.nextBoolean() ? "told" : "wish " + r.nextInt(4) + " " + (r.nextInt(3) == 0 ? r.nextInt(20) : r.nextBoolean() ? 6 : 17));
                        else plan.add("time " + (40 + r.nextInt(110)) + " " + (1 + r.nextInt(r.nextInt(3) == 0 ? 100 : 25)));
                    }
                    if (plan.isEmpty()) plan.add("time 90 8");
                    if (System.getenv("FINE") != null && plan.peek().startsWith("time") && !plan.peek().endsWith(" 1")) { String[] t = plan.remove().split(" "); k -= Integer.parseInt(t[2]) - 1; for (int c = Integer.parseInt(t[2]); c > 0; c--) plan.addFirst("time " + t[1] + " 1"); }
                    String event = plan.remove(); String[] w1 = event.split(" "); int[] n1 = new int[4]; for (int c = 1; c < w1.length; c++) if (w1[c].matches("-?\\d+")) n1[c] = Integer.parseInt(w1[c]);
                    Object o = null, no = null; for (Object q : people) { if (id.getInt(q) == n1[1]) o = q; if (id.getInt(q) == n1[2]) no = q; }
                    String result = ""; boolean ghost = false;
                    switch (w1[0]) {
                        case "menu": {
                            short[] a = new short[55], b = new short[55]; choices.invoke(player, o, a, b);
                            result = Arrays.toString(Arrays.copyOfRange(b, 5, 5 + b[0]));
                            if (b[0] > 0 && where != -6 && r.nextInt(4) > 0) {
                                int say = b[5 + r.nextInt(b[0])];
                                if (r.nextInt(3) == 0) for (int c = 0; c < b[0]; c++) if (rare.contains((int) b[5 + c]) && r.nextInt(3) == 0) say = b[5 + c];
                                plan.add("with " + say + " " + n1[1]);
                                if (rare.contains(say)) plan.add("time 100 " + (60 + r.nextInt(60)));
                            }
                            break;
                        }
                        case "with": told.invoke(null); act.invoke(null, n1[1], no, 0, 0); break;
                        case "act": told.invoke(null); act.invoke(null, n1[1], known.get(n1[2]), 0, 0); break;
                        case "say": result = answer.invoke(o, n1[2], hero).toString(); break;
                        case "asked": asked.set(null, o); break;
                        case "feel": life.call("a", V, n1[1], n1[2], n1[3]); break;
                        case "relation": life.call("j", V, n1[1], n1[2]); break;
                        case "need": life.call("c", V, n1[1], n1[2]); break;
                        case "later": life.call("a", V, (Integer) life.call("b", I) + n1[1]); break;
                        case "phone": phone.invoke(null, n1[1], n1[2]); break;
                        case "seen": seen.invoke(null, n1[1], hero, no); break;
                        case "trait": life.call("i", V, n1[1]); break;
                        case "smell": smells.invoke(o, 9); break;
                        case "clean": smellsNot.invoke(o, 9); break;
                        case "will": will.set(null, w1[1].equals("true")); break;
                        case "job": life.call("b", V, n1[1], n1[2]); break;
                        case "bed": bed.invoke(null, o); break;
                        case "skill": ((int[]) life.v("j", int[].class))[n1[1]] = n1[2]; break;
                        case "favour": life.b("v")[n1[1]] = (byte) n1[2]; break;
                        case "mark": life.call("e", V, n1[1], n1[2]); break;
                        case "bag": life.call("a", I, n1[1], 1); break;
                        case "told": told.invoke(null); break;
                        case "wish": life.b("u")[n1[1]] = (byte) n1[2]; break;
                        case "time": for (int t = 0; t < n1[2]; t++) { came.set(null, (byte) 0); wishShown.set(player, true); dream.set(null, false); ticker.set(null, (short) 1); p.get("L").set(null, 0); step.invoke(null, n1[1]); for (Object q : all) if (rc.isInstance(q) && shown[5].getInt(q) == 8 && rc.isInstance(target.get(q)) && !all.contains(target.get(q))) ghost = true; }
                    }
                    // somebody waits for a person who has left, and would talk to nobody: a fault that the core does not repeat
                    if (ghost) { System.out.println("nobody there at " + n + " " + k); broken = true; break; }
                    DeedDump.know(all, known, rc, type);
                    StringBuilder b = new StringBuilder(event).append(" = ").append(result).append(" [").append(News.told).append(']'); News.told.setLength(0);
                    int things = 0;
                    for (Object q : all) if (rc.isInstance(q)) {
                        b.append(' ').append(id.get(q)).append(':'); for (Field f : shown) b.append(f.get(q)).append(',');
                        Object t = target.get(q); b.append(t == null ? "-" : rc.isInstance(t) ? "p" + id.get(t) : "" + known.indexOf(t));
                    } else { for (Field f : ofThing) things = things * 31 + ((Number) f.get(q)).intValue(); things = things * 31 + (taken.getInt(q) != 0 ? 1 : 0); if (w1[0].equals(System.getenv("THINGS"))) { for (Field f : ofThing) System.out.print((f == type ? " " : ",") + f.get(q)); System.out.print("," + (taken.getInt(q) != 0)); } }
                    b.append(" | ").append(all.size()).append(' ').append(things).append(' ').append(hurry.get(player)).append(" v").append(visitor.get(world)).append(',').append(p.get("am").get(null)).append(',').append(p.get("an").get(null)).append(',').append(p.get("ao").get(null))
                        .append(" k").append(kisses.get(player)).append(',').append(fighters.get(player)).append(' ').append(Arrays.deepHashCode(Arrays.copyOfRange(said, 1, said.length)));
                    w.println(b + " |" + life.print());
                } catch (InvocationTargetException e) {
                    // a kiss that is not possible any more, a call for somebody who has left: the original ends here, and so does this life
                    Throwable t = e.getCause(); System.out.println("broken at " + n + " " + k + ": " + t + " " + t.getStackTrace()[0] + " " + t.getStackTrace()[Math.min(1, t.getStackTrace().length - 1)]); broken = true; break;
                }
            }
        }
    }
}
