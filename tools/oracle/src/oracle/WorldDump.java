package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.nio.file.Path;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/** Places with their objects, the order of drawing and the camera of the original code, for CoreCheck.kt. People are taken out. */
class WorldDump {
    static final int W = 240, H = 265;
    static final Class<?> I = int.class, V = void.class, B = boolean.class;
    static final String[] MAPS = {"macromap", "streetside", "district_art", "district_fashion", "district_festival", "district_sports"};

    static void write(GameState s, Path out, Image screen, Object graphics) throws Exception {
        Class<?> y = s.y, i = Class.forName("i"), z = Class.forName("z"), l = Class.forName("l");
        Method step = GameState.method(s.u, "h", V, I);
        for (int k = 0; k < 3; k++) step.invoke(null, k);
        Object world = s.world();
        Stack<Object> all = new Stack<>();
        GameState.field(s.p, "a", Stack.class).set(null, all);
        GameState.field(s.p, "a", byte[].class).set(null, new byte[] {-1, -1, -1, -1, -1, -1});
        GameState.field(s.x, "a", l).set(null, graphics);
        GameState.method(y, "a", V).invoke(world);
        GameState.method(y, "b", V, I, I, I, I).invoke(world, 0, 0, W, H);
        Field kind = GameState.field(s.p, "a", byte.class), random = GameState.field(s.x, "f", long.class), changed = GameState.field(s.p, "n", B), changedPeople = GameState.field(s.p, "o", B);
        Method house = GameState.method(y, "b", V, I), district = GameState.method(y, "a", V, I, B), town = GameState.method(y, "c", V), draw = GameState.method(y, "e", V);
        Method list = GameState.method(s.p, "a", Array.newInstance(s.a, 0).getClass()), has = GameState.method(s.a, "a", B, I), advance = GameState.method(z, "a", B, I);
        Field cameraX = GameState.field(y, "a", I), cameraY = GameState.field(y, "b", I), ground = GameState.field(y, "a", i), walls = GameState.field(y, "b", i), tiles = GameState.field(i, "a", byte[].class);
        Field layers = GameState.field(s.a, "a", Array.newInstance(z, 0).getClass()), animation = GameState.field(z, "a", I), frame = GameState.field(z, "b", I);
        List<String> names = Arrays.asList((String[]) GameState.get(GameState.field(s.x, "c", String[].class), null));
        int houses = ((byte[][]) GameState.get(GameState.field(y, "c", byte[][].class), world)).length;
        int[] px = screen.pixels();
        Random r = new Random(11);

        if ("deeds".equals(System.getenv("CORE_PART"))) { DeedDump.write(s, out, all); return; }
        if ("talks".equals(System.getenv("CORE_PART"))) { TalkDump.write(s, out, all); return; }
        if (List.of("screens", "pages").contains(String.valueOf(System.getenv("CORE_PART")))) { ScreenDump.write(s, out, screen, all); return; }
        if ("play".equals(System.getenv("CORE_PART"))) { PlayDump.write(s, out, screen, all); return; }
        if ("minigames".equals(System.getenv("CORE_PART"))) { MinigameDump.write(s, out, screen, all); return; }
        if ("people".equals(System.getenv("CORE_PART"))) { FurnishDump.write(s, out, screen, all); PeopleDump.write(s, out, screen, all); return; }

        try (PrintWriter w = new PrintWriter(out.resolve("scenes.txt").toFile())) {
            for (int n = 0; n < houses * 4 + MAPS.length; n++) {
                int place = n - houses * 4;
                String name = place < 0 ? "house" + n % houses : MAPS[place];
                long seed = 1000L + n * 77777L;
                all.clear(); changed.set(null, true); changedPeople.set(null, true);
                random.set(null, seed);
                kind.set(null, (byte) (place < 0 ? 0 : place == 0 ? 2 : 1));
                try {
                    if (place < 0) house.invoke(world, n % houses);
                    else if (place == 0) town.invoke(world);
                    else district.invoke(world, names.indexOf("map_" + name + ".bin"), false);
                } catch (InvocationTargetException e) {
                    // after the objects come the people, who need a running game
                    if (n < houses * 4) throw e;
                    w.flush(); System.out.println(name + ": no people, " + e.getCause());
                }
                for (Object o : all.toArray()) if ((Boolean) has.invoke(o, 0x4000)) all.remove(o);
                // and out of their beds
                for (Object o : all) for (String bed : new String[] {"a", "b"}) GameState.field(s.a, bed, Class.forName("r")).set(o, null);
                changed.set(null, true); changedPeople.set(null, true);
                w.println(name + " start " + seed);
                w.println(name + " ground " + Arrays.hashCode((byte[]) tiles.get(ground.get(world))));
                if (place < 0) w.println(name + " walls " + Arrays.hashCode((byte[]) tiles.get(walls.get(world))));
                w.println(name + " grid " + Arrays.hashCode((byte[]) GameState.get(GameState.field(y, "l", byte[].class), world)));
                StringBuilder b = new StringBuilder(name + " objects");
                for (Object o : all) {
                    b.append(' ');
                    for (Object v : new Object[] {GameState.field(s.a, "b", I).get(o), GameState.field(s.a, "h", I).get(o), GameState.field(s.a, "i", I).get(o), GameState.field(s.a, "j", I).get(o),
                        GameState.field(s.a, "p", I).get(o), GameState.field(s.a, "q", I).get(o), animation.get(((Object[]) layers.get(o))[0])}) b.append(v).append(',');
                }
                w.println(b);
                int mw = (Integer) GameState.get(GameState.field(i, "g", I), ground.get(world)) * 16, mh = (Integer) GameState.get(GameState.field(i, "h", I), ground.get(world)) * 8;
                for (int k = 0; k < 60; k++) {
                    int ms = r.nextInt(150);
                    int x = W / 2 + r.nextInt(mw - W), t = H / 2 + r.nextInt(mh - H);
                    int cx = (x << 16) + r.nextInt(65536), cy = (t << 16) + r.nextInt(65536);
                    for (Object o : all) advance.invoke(((Object[]) layers.get(o))[0], ms);
                    cameraX.set(world, cx); cameraY.set(world, cy);
                    // after a long jump the original only fills its scroll buffer and shows the ground in the next frame
                    draw.invoke(world);
                    Arrays.fill(px, 0xFF405060);
                    draw.invoke(world);
                    Object[] order = (Object[]) list.invoke(null);
                    int hash = 1;
                    for (Object o : order) hash = hash * 31 + all.indexOf(o);
                    w.println(name + " draw " + ms + " " + cx + " " + cy + " " + hash + " " + Arrays.hashCode(px));
                }
                PathDump.write(s, w, name, all, 500 + n);
                CursorDump.write(s, w, name, all, screen, mw, mh, n);
            }
        }

        // the last place stays loaded: the camera needs the size of its map
        GameState.field(s.p, "h", I).set(null, W); GameState.field(s.p, "i", I).set(null, H);
        Method ride = GameState.method(s.p, "d", V, I), jump = GameState.method(s.p, "B", V);
        Field targetX = GameState.field(s.x, "c", I), targetY = GameState.field(s.x, "d", I), fast = GameState.field(s.p, "f", B), arrived = GameState.field(s.p, "c", B);
        try (PrintWriter w = new PrintWriter(out.resolve("camera.txt").toFile())) {
            for (int k = 0; k < 20000; k++) {
                if (k % 80 == 0) {
                    targetX.set(null, r.nextInt(1400 << 16) - (100 << 16)); targetY.set(null, r.nextInt(800 << 16) - (100 << 16));
                    fast.set(null, r.nextInt(4) == 0);
                    if (k % 1600 == 0) { jump.invoke(null); w.print("jump"); } else w.print("go");
                    w.println(" " + targetX.get(null) + " " + targetY.get(null) + " " + fast.get(null) + " " + cameraX.get(world) + " " + cameraY.get(world));
                } else {
                    int ms = r.nextInt(8) == 0 ? r.nextInt(151) : 30;
                    ride.invoke(null, ms);
                    w.println("ride " + ms + " " + cameraX.get(world) + " " + cameraY.get(world) + " " + arrived.get(null));
                }
            }
        }
        ThingDump.write(s, out, screen, all);
    }
}
