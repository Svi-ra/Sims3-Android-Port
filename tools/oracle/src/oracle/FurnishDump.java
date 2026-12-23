package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.file.Path;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/** Furniture of every house is bought, turned, moved and sold by the methods the original calls for it. Called by WorldDump. */
class FurnishDump {
    static final Class<?> I = int.class, V = void.class, B = boolean.class;
    static void write(GameState s, Path out, Image screen, List<Object> all) throws Exception {
        Class<?> rc = Class.forName("r"), i = Class.forName("i"), A = short[].class;
        Object world = s.world(); int[] px = screen.pixels();
        Field changed = GameState.field(s.p, "n", B), changedPeople = GameState.field(s.p, "o", B), random = GameState.field(s.x, "f", long.class), kind = GameState.field(s.p, "a", byte.class), place = GameState.field(s.y, "c", I);
        Field map = GameState.field(Class.forName("u"), "e", I);
        Field[] shown = {GameState.field(s.a, "b", I), GameState.field(s.a, "h", I), GameState.field(s.a, "i", I), GameState.field(s.a, "j", I), GameState.field(s.a, "p", I), GameState.field(s.a, "q", I), GameState.field(s.a, "e", I), GameState.field(s.a, "c", I)};
        Method put = GameState.method(s.p, "a", s.a, I, I, I, I, I), offer = GameState.method(s.y, "a", I, I), end = GameState.method(s.p, "l", V), directions = GameState.method(s.y, "a", I, I, I, I);
        Method take = GameState.method(s.a, "b", V, B), lift = GameState.method(s.a, "c", V), unlift = GameState.method(s.a, "d", V), move = GameState.method(s.a, "a", V, I, I, I), turn = GameState.method(s.a, "D", V), gone = GameState.method(s.a, "a", V), used = GameState.method(s.a, "k", B), menu = GameState.method(s.a, "a", V, A);
        Method hold = GameState.method(s.a, "c", B, I), leave = GameState.method(s.a, "c", V, I), spots = GameState.method(s.y, "f", I, I), draw = GameState.method(s.y, "e", V);
        Method add = GameState.method(s.y, "a", I, I, I, I, I), remove = GameState.method(s.y, "a", V, I), setTurn = GameState.method(s.y, "a", V, I, I), set = GameState.method(s.y, "a", V, I, I, I, I), deliver = GameState.method(s.j, "a", B, I);
        Method count = GameState.method(s.y, "c", I), item = GameState.method(s.y, "i", I, I), start = GameState.method(s.y, "a", V);
        Method mapX = GameState.method(s.y, "a", I, I, I), mapY = GameState.method(s.y, "b", I, I, I);
        Field cameraX = GameState.field(s.y, "a", I), cameraY = GameState.field(s.y, "b", I), sheets = GameState.field(rc, "b", I), seat = GameState.field(rc, "a", s.a);
        int[] flags = (int[]) GameState.get(GameState.field(s.y, "a", int[].class), world); short[] prices = (short[]) GameState.get(GameState.field(s.y, "d", short[].class), world);
        int oldMap = map.getInt(null);
        Random r = new Random(4242);
        try (PrintWriter w = new PrintWriter(out.resolve("furnish.txt").toFile())) {
            for (int shop : new int[] {0, 79, 80, 81, 82}) {
                kind.set(null, (byte) (shop == 0 ? 0 : 1)); map.set(null, shop);
                int n = (Integer) count.invoke(world);
                StringBuilder b = new StringBuilder("shop " + shop);
                for (int k = 0; k < n; k++) b.append(' ').append(item.invoke(world, k));
                w.println(b);
            }
            kind.set(null, (byte) 0); map.set(null, oldMap);
            for (int n = 0; n < 33; n++) {
                all.clear(); changed.set(null, true); changedPeople.set(null, true);
                for (String l : new String[] {"a", "b"}) GameState.field(s.y, l, i).set(world, null);
                long seed = 9000 + n * 313L; random.set(null, seed); int house = n % 11;
                start.invoke(world); // house 0 is built from the list
                GameState.method(s.y, "b", V, I).invoke(world, house);
                for (Object o : all.toArray()) if (rc.isInstance(o)) all.remove(o);
                for (Object o : all) { for (String bed : new String[] {"a", "b"}) GameState.field(s.a, bed, rc).set(o, null); GameState.field(s.a, "n", I).set(o, 0); }
                changed.set(null, true); changedPeople.set(null, true); place.set(world, 0);
                // the list of things exists only for the house of the player: this one becomes it
                start.invoke(world);
                byte[] fx = (byte[]) GameState.get(GameState.field(s.y, "f", byte[].class), world), fy = (byte[]) GameState.get(GameState.field(s.y, "g", byte[].class), world), fd = (byte[]) GameState.get(GameState.field(s.y, "h", byte[].class), world);
                short[] ft = (short[]) GameState.get(GameState.field(s.y, "k", short[].class), world);
                Arrays.fill(ft, (short) -1);
                Object[] plan = {((byte[][]) GameState.get(GameState.field(s.y, "l", byte[][].class), world))[house], ((byte[][]) GameState.get(GameState.field(s.y, "m", byte[][].class), world))[house], ((short[][]) GameState.get(GameState.field(s.y, "d", short[][].class), world))[house], ((byte[][]) GameState.get(GameState.field(s.y, "n", byte[][].class), world))[house]};
                Object[] to = {fx, fy, ft, fd};
                for (int k = 0; k < 4; k++) System.arraycopy(plan[k], 0, to[k], 0, Array.getLength(plan[k]));
                seed = r.nextInt(1 << 30); random.set(null, seed);
                w.println("house " + house + " " + (9000 + n * 313L) + " " + seed);
                List<Object> held = new ArrayList<>(), people = new ArrayList<>();
                Object lifted = null, at = null; int chosen = -1;
                for (int k = 0; k < 500; k++) {
                    List<Object> marks = new ArrayList<>(), things = new ArrayList<>();
                    for (Object o : all) { int f = flags[shown[0].getInt(o)]; if ((f & 4) != 0) marks.add(o); else if (!rc.isInstance(o) && shown[0].getInt(o) != 54 && (Integer) shown[7].get(o) >= 0) // the mat has the number of its door
                        things.add(o); }
                    String event = null; Object o = null;
                    if (lifted != null || chosen != -1) {
                        boolean full = true; for (short t : ft) full &= t != -1; // then the game does not let the player choose
                        boolean back = marks.isEmpty() || r.nextInt(5) == 0 || lifted == null && full;
                        Object mark = back ? null : marks.get(r.nextInt(marks.size()));
                        int number = back ? -1 : all.indexOf(mark);
                        int x = 0, y = 0, d = 0; if (!back) { x = shown[1].getInt(mark); y = shown[2].getInt(mark); d = shown[3].getInt(mark); }
                        if (lifted != null) {
                            event = "drop " + number;
                            unlift.invoke(lifted);
                            if (!back) { move.invoke(lifted, x, y, d); take.invoke(lifted, true); set.invoke(world, shown[7].getInt(lifted), x, y, d); end.invoke(null); } else { end.invoke(null); take.invoke(lifted, true); }
                            at = lifted; lifted = null;
                        } else {
                            event = "buy " + chosen + " " + number;
                            if (back) end.invoke(null);
                            else { int id = (Integer) add.invoke(world, chosen, x, y, d); end.invoke(null); at = put.invoke(null, chosen, x, y, d, id); }
                            chosen = -1;
                        }
                    } else switch (r.nextInt(12)) {
                        case 0, 1, 2 -> {
                            int t; do t = r.nextInt(flags.length); while ((flags[t] & 0x4004) != 0 || (flags[t] & 0xF00) == 0 || prices[t] == -1 && r.nextInt(8) > 0);
                            event = "offer " + t + " " + offer.invoke(world, t); chosen = t;
                        }
                        case 3 -> {
                            int t = r.nextInt(flags.length); if ((flags[t] & 0x4000) != 0) continue;
                            StringBuilder b = new StringBuilder("where " + t);
                            for (int q = 0; q < 40; q++) { int x = r.nextInt(70) - 35, y = r.nextInt(70) - 35; if (q > 9) { x = fx[q]; y = fy[q]; } b.append(' ').append(x).append(' ').append(y).append(' ').append((Integer) directions.invoke(world, t, x, y) >> 8); }
                            w.println(b); continue;
                        }
                        case 4 -> {
                            o = things.get(r.nextInt(things.size())); if ((Integer) spots.invoke(world, shown[0].getInt(o)) == 0) continue;
                            int spot = r.nextInt((Integer) spots.invoke(world, shown[0].getInt(o)));
                            if (r.nextInt(3) == 0 || held.size() > 5) { leave.invoke(o, spot); event = "leave " + all.indexOf(o) + " " + spot; held.remove(o); }
                            else { event = "take " + all.indexOf(o) + " " + spot + " " + hold.invoke(o, spot); held.add(o); }
                        }
                        case 5 -> {
                            if (people.size() > 3) continue;
                            int q; do q = r.nextInt(ft.length); while (ft[q] == -1 || (flags[ft[q]] & 4) == 0 && r.nextInt(20) > 0);
                            Object who = put.invoke(null, 1, (fx[q] << 19) + (1 << 18), (fy[q] << 19) + (1 << 18), 1, 1 + people.size()); sheets.set(who, 0); people.add(who);
                            event = "person " + (people.size()) + " " + fx[q] + " " + fy[q];
                        }
                        case 6 -> { if (r.nextInt(4) > 0) continue; int t; do t = r.nextInt(flags.length); while ((flags[t] & 0x4000) != 0); event = "deliver " + t + " " + deliver.invoke(null, t); }
                        default -> {
                            o = things.get(r.nextInt(things.size())); int number = shown[7].getInt(o), index = all.indexOf(o), type = shown[0].getInt(o);
                            if ((flags[type] & 0xF00) == 0 && r.nextInt(5) > 0) continue;
                            short[] choices = new short[40]; menu.invoke(o, (Object) choices);
                            StringBuilder can = new StringBuilder(); boolean free = !(Boolean) used.invoke(o);
                            for (int code : new int[] {99, 86, 101}) { boolean has = false; for (int c = 0; c < choices[0]; c++) has |= choices[5 + c] == code; can.append(has ? 1 : 0); }
                            w.println("menu " + index + " " + !free + " " + can + " " + random.get(null));
                            at = o;
                            if (free) switch (r.nextInt(4)) {
                                case 0 -> { turn.invoke(o); setTurn.invoke(world, number, shown[3].getInt(o)); event = "turn " + index; }
                                case 1, 2 -> { take.invoke(o, false); lift.invoke(o); event = "lift " + index + " " + offer.invoke(world, type); lifted = o; }
                                default -> { if (can.charAt(2) == '0') continue; remove.invoke(world, number); gone.invoke(o); event = "sell " + index; at = null; }
                            } else continue;
                        }
                    }
                    StringBuilder b = new StringBuilder(); int hash = 1;
                    for (Object q : all) { for (Field f : shown) if (f != shown[7] || !rc.isInstance(q) && shown[0].getInt(q) != 54) hash = hash * 31 + f.getInt(q); }
                    int rows = 1; for (int q = 0; q < ft.length; q++) if (ft[q] != -1) rows = ((((rows * 31 + q) * 31 + ft[q]) * 31 + fx[q]) * 31 + fy[q]) * 31 + fd[q];
                    Object near = at != null && all.contains(at) ? at : all.get(r.nextInt(all.size()));
                    int cx = Math.max(120 << 16, Math.min((Integer) mapX.invoke(null, shown[1].get(near), shown[2].get(near)), 903 << 16)), cy = Math.max(133 << 16, Math.min((Integer) mapY.invoke(null, shown[1].get(near), shown[2].get(near)), 379 << 16));
                    cameraX.set(world, cx); cameraY.set(world, cy);
                    draw.invoke(world); Arrays.fill(px, 0xFF405060); draw.invoke(world);
                    w.println(event + " = " + all.size() + " " + hash + " " + rows + " " + Arrays.hashCode((byte[]) GameState.get(GameState.field(s.y, "l", byte[].class), world)) + " " + random.get(null) + " " + cx + " " + cy + " " + Arrays.hashCode(px));
                }
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream(); GameState.method(s.y, "a", V, java.io.DataOutputStream.class).invoke(world, new java.io.DataOutputStream(bytes));
                StringBuilder hex = new StringBuilder("saved "); for (byte q : bytes.toByteArray()) hex.append(Character.forDigit(q >> 4 & 15, 16)).append(Character.forDigit(q & 15, 16));
                w.println(hex);
            }
        }
        start.invoke(world);
        all.clear(); changed.set(null, true); changedPeople.set(null, true);
        for (String l : new String[] {"a", "b"}) GameState.field(s.y, l, i).set(world, null);
    }
}
