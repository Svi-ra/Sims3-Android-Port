package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.file.Path;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/** People of the original walk, sit and lie down in houses, districts and in town. Their actions are made of the steps that only move the body. */
class PeopleDump {
    static final Class<?> I = int.class, V = void.class, B = boolean.class;
    static void write(GameState s, Path out, Image screen, List<Object> all) throws Exception {
        Class<?> z = Class.forName("z"), rc = Class.forName("r"), i = Class.forName("i");
        Object world = s.world(), player = s.player(); int[] px = screen.pixels();
        Field changed = GameState.field(s.p, "n", B), changedPeople = GameState.field(s.p, "o", B), random = GameState.field(s.x, "f", long.class), kind = GameState.field(s.p, "a", byte.class), place = GameState.field(s.y, "c", I);
        Field[] shown = {GameState.field(rc, "c", I), GameState.field(rc, "m", I), GameState.field(rc, "n", I), GameState.field(rc, "j", I), GameState.field(rc, "k", I), GameState.field(rc, "e", I), GameState.field(rc, "h", I),
            GameState.field(s.a, "h", I), GameState.field(s.a, "i", I), GameState.field(s.a, "j", I), GameState.field(s.a, "e", I)};
        Field spot = GameState.field(rc, "v", I), reserved = GameState.field(rc, "c", s.a), seat = GameState.field(rc, "a", s.a), action = GameState.field(rc, "d", I), sheets = GameState.field(rc, "b", I), since = GameState.field(rc, "l", I);
        Field layers = GameState.field(s.a, "a", Array.newInstance(z, 0).getClass()), type = GameState.field(s.a, "b", I);
        Field[] layer = {GameState.field(z, "a", I), GameState.field(z, "b", I), GameState.field(z, "c", I), GameState.field(z, "d", I)};
        Method list = GameState.method(s.p, "a", Array.newInstance(s.a, 0).getClass());
        Method put = GameState.method(s.p, "a", s.a, I, I, I, I, I), begin = GameState.method(rc, "a", V, I, s.a, I, I), stop = GameState.method(rc, "F", V), advance = GameState.method(s.a, "d", V, I), draw = GameState.method(s.y, "e", V);
        Method free = GameState.method(s.y, "b", B, I, I), spots = GameState.method(s.y, "f", I, I), drives = GameState.method(rc, "p", B), mark = GameState.method(s.a, "a", V, I), unmark = GameState.method(s.a, "b", V, I);
        byte[][] steps = (byte[][]) GameState.get(GameState.field(s.j, "a", byte[][].class), player); int[] flags = (int[]) GameState.get(GameState.field(s.j, "a", int[].class), player); short[] poses = (short[]) GameState.get(GameState.field(s.j, "f", short[].class), player);
        byte[] kinds = (byte[]) GameState.get(GameState.field(s.y, "a", byte[].class), world);
        Field cameraX = GameState.field(s.y, "a", I), cameraY = GameState.field(s.y, "b", I);
        Method mapX = GameState.method(s.y, "a", I, I, I), mapY = GameState.method(s.y, "b", I, I, I);
        GameState.field(s.p, "I", I).set(null, 0);
        List<String> names = Arrays.asList((String[]) GameState.get(GameState.field(s.x, "c", String[].class), null));
        int[][] programs = {{1}, {1, 2}, {1, 3, 4}, {1, 2, 48}, {1, 2, 6}, {1, 2, 5}, {1, 2, 7}, {1, 30, 48, 29}, {1, 30, 34, 48}, {1, 30, 34, 5, 29, 2}, {1, 30, 35, 48, 31, 29}, {1, 29, 2, 33, 48, 29}, {1, 29, 2, 36, 48, 29}, {1, 29, 2, 37, 48, 29}, {1, 30}, {3, 1, 4}};
        final int FIRST = 40;
        byte[][] oldSteps = steps.clone(); int[] oldFlags = flags.clone(); short[] oldPoses = poses.clone();
        flags[0] &= ~2; // so that people decide nothing themselves
        Random r = new Random(99);
        try (PrintWriter w = new PrintWriter(out.resolve("people.txt").toFile())) {
            int[] places = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 1, 4, 7, -2, -3, -4, -1, -1, -1};
            for (int n = 0; n < places.length; n++) {
                all.clear(); changed.set(null, true); changedPeople.set(null, true);
                for (String l : new String[] {"a", "b"}) GameState.field(s.y, l, i).set(world, null);
                long seed = 5000 + n * 991L; random.set(null, seed);
                kind.set(null, (byte) (places[n] >= 0 ? 0 : places[n] == -1 ? 2 : 1));
                try {
                    if (places[n] >= 0) GameState.method(s.y, "b", V, I).invoke(world, places[n]);
                    else if (places[n] == -1) GameState.method(s.y, "c", V).invoke(world);
                    else GameState.method(s.y, "a", V, I, B).invoke(world, names.indexOf("map_" + WorldDump.MAPS[-places[n]] + ".bin"), false);
                } catch (InvocationTargetException e) { if (places[n] >= 0) throw e; }
                for (Object o : all.toArray()) if (rc.isInstance(o)) all.remove(o);
                for (Object o : all) { for (String bed : new String[] {"a", "b"}) GameState.field(s.a, bed, rc).set(o, null); GameState.field(s.a, "n", I).set(o, 0); }
                changed.set(null, true); changedPeople.set(null, true);
                place.set(world, 1); // nothing wears out here
                w.println("place " + (places[n] >= 0 ? "house" + places[n] : WorldDump.MAPS[-places[n] - 1 < 1 ? 0 : -places[n]]) + " " + seed);
                List<Object> things = new ArrayList<>(all), people = new ArrayList<>(), useful = new ArrayList<>();
                for (Object o : things) if ((Integer) spots.invoke(world, type.get(o)) > 0) useful.add(o);
                seed = r.nextInt(1 << 30); random.set(null, seed); w.println("random " + seed);
                int many = 1 + r.nextInt(4);
                for (int k = 0; k < many; k++) {
                    int x, y, tries = 0;
                    do { x = (r.nextInt(40) - 20 << 19) + (1 << 18); y = (r.nextInt(40) - 20 << 19) + (1 << 18); } while (!(Boolean) free.invoke(world, x, y) && tries++ < 5000);
                    int id = 1 + r.nextInt(20), d = r.nextInt(4);
                    Object o = put.invoke(null, 1, x, y, d, id);
                    sheets.set(o, 0); people.add(o);
                    w.println("person " + id + " " + x + " " + y + " " + d + " " + drives.invoke(o));
                }
                Object ground = GameState.get(GameState.field(s.y, "a", i), world);
                int focus = 0, width = (Integer) GameState.get(GameState.field(i, "g", I), ground) * 16, height = (Integer) GameState.get(GameState.field(i, "h", I), ground) * 8;
                for (int k = 0; k < 900; k++) {
                    int who = r.nextInt(people.size()); Object o = people.get(who);
                    if (!all.contains(o)) continue;
                    String event;
                    int chance = r.nextInt(100);
                    if (((Integer) action.get(o) == 0 && chance < 30) || chance == 0) {
                        int program = r.nextInt(programs.length); if (places[n] == -1) program = r.nextInt(3);
                        Object target = useful.isEmpty() ? null : useful.get(r.nextInt(useful.size()));
                        int p = r.nextInt(16) % 7, q = 0;
                        // tables have chairs of their own, which are used in another way
                        boolean lone = program == 0 && r.nextInt(3) == 0;
                        if (lone || target == null) { target = null; program = 0; p = (r.nextInt(40) - 20 << 19) + (1 << 18); q = (r.nextInt(40) - 20 << 19) + (1 << 18); }
                        // other people are targets too; their numbers go after those of the things
                        int partner = r.nextInt(people.size());
                        boolean talk = !lone && partner != who && r.nextInt(3) == 0;
                        if (talk) { program = r.nextInt(7); target = people.get(partner); }
                        int a = FIRST + who;
                        byte[] own = new byte[programs[program].length]; for (int c = 0; c < own.length; c++) own[c] = (byte) programs[program][c];
                        steps[a] = own; flags[a] = 0; poses[a] = (short) new int[] {0, 4, -2, -2, -2, -2, -3, -4}[r.nextInt(8)];
                        if (r.nextInt(3) == 0) poses[a] = (short) r.nextInt(45);
                        event = "begin " + who + " " + Arrays.toString(own).replace(" ", "") + " " + poses[a] + " " + (target == null ? -1 : talk ? things.size() + partner : things.indexOf(target)) + " " + p + " " + q;
                        begin.invoke(o, a, target, p, q);
                        focus = who;
                    } else if (chance == 1) { stop.invoke(o); event = "stop " + who; }
                    else if (chance == 2) { int v = r.nextBoolean() ? 2048 : 4096; unmark.invoke(o, 6144); if (r.nextBoolean()) mark.invoke(o, v); event = "marks " + who + " " + shown[10].get(o); }
                    else {
                        int ms = r.nextInt(5) == 0 ? r.nextInt(900) : 20 + r.nextInt(140);
                        for (Object q : ((Object[]) list.invoke(null)).clone()) if (all.contains(q)) advance.invoke(q, ms);
                        event = "time " + ms;
                    }
                    StringBuilder b = new StringBuilder(event + " =");
                    for (Object q : people) {
                        b.append(' ');
                        for (Field f : shown) b.append(f.get(q)).append(',');
                        b.append(spot.get(q)).append(',').append(people.contains(reserved.get(q)) ? things.size() + people.indexOf(reserved.get(q)) : things.indexOf(reserved.get(q))).append(',').append(things.indexOf(seat.get(q)));
                        for (Object l : (Object[]) layers.get(q)) if (l != null) { b.append('/'); for (Field f : layer) b.append(f.get(l)).append(','); }
                    }
                    Object at = people.get(focus);
                    int cx = (Integer) mapX.invoke(null, shown[7].get(at), shown[8].get(at)), cy = (Integer) mapY.invoke(null, shown[7].get(at), shown[8].get(at));
                    cx = Math.max(120 << 16, Math.min(cx, width - 121 << 16)); cy = Math.max(133 << 16, Math.min(cy, height - 133 << 16));
                    cameraX.set(world, cx); cameraY.set(world, cy);
                    draw.invoke(world); Arrays.fill(px, 0xFF405060); draw.invoke(world);
                    w.println(b + " | " + random.get(null) + " " + cx + " " + cy + " " + Arrays.hashCode(px));
                }
            }
        }
        System.arraycopy(oldSteps, 0, steps, 0, steps.length); System.arraycopy(oldFlags, 0, flags, 0, flags.length); System.arraycopy(oldPoses, 0, poses, 0, poses.length);
        all.clear(); changed.set(null, true); changedPeople.set(null, true); place.set(world, 0); kind.set(null, (byte) 0);
        for (String l : new String[] {"a", "b"}) GameState.field(s.y, l, i).set(world, null);
    }
}
