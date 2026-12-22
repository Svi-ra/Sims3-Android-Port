package oracle;

import java.io.PrintWriter;
import java.lang.reflect.*;
import java.util.*;
import javax.microedition.lcdui.Image;
import sims3.GameState;

/** The cursor of the original among the objects of a place, called from WorldDump. The view always has the cursor in its middle. */
class CursorDump {
    static void write(GameState s, PrintWriter w, String place, List<Object> all, Image screen, int width, int height, int number) throws Exception {
        Class<?> I = int.class, V = void.class, B = boolean.class, z = Class.forName("z"), b = Class.forName("b");
        Object world = s.world(); int[] px = screen.pixels();
        Random r = new Random(number * 31L + 5);
        Field x = GameState.field(s.x, "a", I), y = GameState.field(s.x, "b", I), goalX = GameState.field(s.x, "c", I), goalY = GameState.field(s.x, "d", I), target = GameState.field(s.x, "a", s.a);
        Field arrived = GameState.field(s.x, "a", B), gliding = GameState.field(s.x, "c", B), rest = GameState.field(s.x, "V", I), over = GameState.field(s.x, "e", I), keys = GameState.field(s.x, "ew", I), mode = GameState.field(s.p, "k", I);
        Field cameraX = GameState.field(s.y, "a", I), cameraY = GameState.field(s.y, "b", I);
        Method steer = GameState.method(s.x, "b", V), step = GameState.method(s.x, "c", V, I), draw = GameState.method(s.x, "d", V), mask = GameState.method(s.x, "d", V, I), near = GameState.method(s.x, "f", V), attach = GameState.method(s.x, "a", V, s.a);
        Method name = GameState.method(s.a, "g", I), advance = GameState.method(z, "a", B, I), stop = GameState.method(s.x, "a", V);
        Field layers = GameState.field(s.a, "a", Array.newInstance(z, 0).getClass());
        GameState.field(s.p, "h", I).set(null, 240); GameState.field(s.p, "i", I).set(null, 265);
        GameState.field(s.p, "I", I).set(null, 0); GameState.field(s.p, "f", B).set(null, false);
        GameState.method(s.x, "v", V).invoke(null); GameState.method(s.x, "s", V).invoke(null);
        Object[] made = (Object[]) Array.newInstance(b, 10);
        for (int k = 0; k < 10; k++) { Constructor<?> c = b.getDeclaredConstructor(); c.setAccessible(true); made[k] = c.newInstance(); }
        for (Field t : s.x.getDeclaredFields()) if (t.getName().equals("b") && t.getType() == b.arrayType()) { t.setAccessible(true); t.set(null, made); }
        GameState.method(Class.forName("n"), "a", B, I).invoke(null, 1);
        Object graphics = GameState.get(GameState.field(s.x, "b", Class.forName("l")), null);
        GameState.field(Class.forName("l"), "a", Class.forName("javax.microedition.lcdui.Graphics")).set(graphics, screen.getGraphics());
        Object[] fonts = (Object[]) GameState.get(GameState.field(s.x, "a", Object[].class), null);
        GameState.method(Class.forName("n"), "a", V, Object.class).invoke(null, fonts[0]);
        GameState.field(s.x, "g", I).set(null, 0);
        int held = 0;
        for (int k = 0; k < 240; k++) {
            String state;
            if (k % 80 == 0) {
                Constructor<?> c = z.getDeclaredConstructor(); c.setAccessible(true); GameState.field(s.x, "a", z).set(null, c.newInstance());
                x.set(null, r.nextInt(width) << 16); y.set(null, r.nextInt(height) << 16); attach.invoke(null, (Object) null);
                arrived.set(null, false); rest.set(null, 0); over.set(null, 0); stop.invoke(null); GameState.field(s.x, "f", I).set(null, 0);
                w.println(place + " cursor new " + x.get(null) + " " + y.get(null));
                int m = new int[] {1, 2, 4, 7, 16}[r.nextInt(5)];
                mask.invoke(null, m);
                w.println(place + " cursor mask " + m + " " + state(x, y, goalX, goalY, target, arrived, gliding, all));
                if (k == 80) { near.invoke(null); w.println(place + " cursor near " + state(x, y, goalX, goalY, target, arrived, gliding, all)); }
                continue;
            }
            if (r.nextInt(8) == 0) held = r.nextInt(5) == 0 ? 0 : r.nextInt(6) == 0 ? 8 << r.nextInt(2) | 32 << r.nextInt(2) : 8 << r.nextInt(8);
            int ms = r.nextInt(6) == 0 ? r.nextInt(150) : r.nextInt(50);
            boolean sticky = r.nextInt(4) > 0;
            for (Object o : all) advance.invoke(((Object[]) layers.get(o))[0], ms);
            keys.set(null, held); mode.set(null, sticky ? 10 : 0);
            steer.invoke(null); step.invoke(null, ms);
            cameraX.set(world, x.get(null)); cameraY.set(world, y.get(null));
            Arrays.fill(px, 0xFF405060); screen.getGraphics().setClip(0, 0, 240, 320);
            draw.invoke(null);
            w.println(place + " cursor go " + held + " " + ms + " " + sticky + " " + state(x, y, goalX, goalY, target, arrived, gliding, all) + " " + Arrays.hashCode(px));
        }
    }
    private static String state(Field x, Field y, Field goalX, Field goalY, Field target, Field arrived, Field gliding, List<Object> all) throws Exception {
        return x.get(null) + " " + y.get(null) + " " + goalX.get(null) + " " + goalY.get(null) + " " + all.indexOf(target.get(null)) + " " + arrived.get(null) + " " + gliding.get(null);
    }
}
