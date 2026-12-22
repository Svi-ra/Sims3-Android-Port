package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.util.*;
import sims3.GameState;

/** Ways over the cells of a place and the spots from which its objects are used. Called by WorldDump for every place. */
class PathDump {
    static void write(GameState s, PrintWriter w, String name, List<Object> all, int seed) throws Exception {
        Class<?> I = int.class, V = void.class, B = boolean.class, A = int[].class;
        Object world = s.world();
        Method find = GameState.method(s.y, "a", I, I, I, I, I, I, A), nobody = GameState.method(s.y, "f", V), avoid = GameState.method(s.y, "c", V, I, I), free = GameState.method(s.y, "b", B, I, I);
        Random r = new Random(seed);
        int[] way = new int[529 * 2];
        for (int k = 0; k < (name.equals("macromap") ? 1500 : 80); k++) {
            int x = 0, y = 0, tx = 0, ty = 0;
            for (int i = 0; i < 200; i++) { x = (r.nextInt(68) - 34 << 19) + r.nextInt(1 << 19); y = (r.nextInt(68) - 34 << 19) + r.nextInt(1 << 19); if (i > 0 && (Boolean) free.invoke(world, x, y)) break; }
            for (int i = 0; i < 200; i++) {
                int near = r.nextBoolean() ? 68 : 12;
                tx = near == 12 ? x + (r.nextInt(12) - 6 << 19) : r.nextInt(68) - 34 << 19; ty = near == 12 ? y + (r.nextInt(12) - 6 << 19) : r.nextInt(68) - 34 << 19;
                if (r.nextInt(12) == 0 || (Boolean) free.invoke(world, tx, ty)) break;
            }
            int manner = new int[] {0, 2, 4, 8, 9, 9, 1, 12}[r.nextInt(8)];
            nobody.invoke(world);
            StringBuilder people = new StringBuilder();
            for (int i = r.nextInt(12); i > 0; i--) {
                int part = r.nextInt(100), px = (x >> 19) + ((tx >> 19) - (x >> 19)) * part / 100, py = (y >> 19) + ((ty >> 19) - (y >> 19)) * part / 100;
                if (r.nextInt(3) == 0) { px += r.nextInt(3) - 1; py += r.nextInt(3) - 1; } // most of them right in the way
                avoid.invoke(world, px, py);
                if (people.toString().split(",").length <= 19) people.append(people.length() == 0 ? "" : ",").append(px).append(',').append(py);
            }
            int length = (Integer) find.invoke(world, x, y, tx, ty, manner, way);
            w.println(name + " path " + x + " " + y + " " + tx + " " + ty + " " + manner + " " + (people.length() == 0 ? "-" : people) + " " + length + " " + Arrays.hashCode(Arrays.copyOf(way, length)));
        }
        nobody.invoke(world);
        Method spot = GameState.method(s.a, "a", V, A, I), nearest = GameState.method(s.a, "a", I, I, I, B, Class.forName("r")), take = GameState.method(s.a, "c", B, I), leave = GameState.method(s.a, "c", V, I),
            unused = GameState.method(s.a, "b", B), room = GameState.method(s.a, "c", B), count = GameState.method(s.y, "f", I, I);
        Field type = GameState.field(s.a, "b", I);
        int[] at = new int[10];
        for (int n = 0; n < all.size(); n++) {
            Object o = all.get(n);
            int spots = (Integer) count.invoke(world, type.get(o));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < spots; i++) { spot.invoke(o, at, i); b.append(' ').append(at[0]).append(' ').append(at[1]); }
            w.println(name + " spots " + n + b);
            if (spots == 0) continue;
            for (int i = 0; i < spots; i++) leave.invoke(o, i); // somebody who was taken out of the place may have been in it
            for (int k = 0; k < 12; k++) {
                int i = r.nextInt(spots);
                int what = r.nextInt(5);
                if (what < 2) w.println(name + " take " + n + " " + i + " " + take.invoke(o, i) + " " + unused.invoke(o) + " " + room.invoke(o));
                else if (what == 2) { leave.invoke(o, i); w.println(name + " leave " + n + " " + i + " " + unused.invoke(o) + " " + room.invoke(o)); }
                else {
                    int x = r.nextInt(64 << 19) - (32 << 19), y = r.nextInt(64 << 19) - (32 << 19); boolean only = r.nextInt(3) > 0;
                    w.println(name + " nearest " + n + " " + x + " " + y + " " + only + " " + nearest.invoke(o, x, y, only, null));
                }
            }
            for (int i = 0; i < spots; i++) leave.invoke(o, i);
        }
    }
}
