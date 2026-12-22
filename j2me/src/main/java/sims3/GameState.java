package sims3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Read access to the state of the original game. Its fields have one or two letter names, and several fields of
 * a class may share a name and differ in type only, so every lookup is by name and type.
 */
public final class GameState {
    public static final int ART = 0, FASHION = 1, MUSIC = 2, SPORT = 3;
    /** Value of p.c while a minigame is on. */
    private static final int SCENE_MINIGAME = 16;

    public final Class<?> x = cls("x"), p = cls("p"), u = cls("u"), j = cls("j"), y = cls("y"), a = cls("a");
    private final Field screen = field(x, "en", int.class), scene = field(p, "c", int.class), game = field(x, "bI", int.class);
    private final Field popup = field(p, "e", boolean.class), blocked = field(p, "a", boolean.class);

    private static Class<?> cls(String n) {
        try { return Class.forName(n); } catch (ClassNotFoundException e) { throw new IllegalStateException(e); }
    }
    public static Field field(Class<?> c, String name, Class<?> type) {
        for (Field f : c.getDeclaredFields()) if (f.getName().equals(name) && f.getType() == type) { f.setAccessible(true); return f; }
        throw new IllegalStateException(c.getName() + "." + name + " " + type);
    }
    public static Method method(Class<?> c, String name, Class<?> result, Class<?>... args) {
        for (Method m : c.getDeclaredMethods())
            if (m.getName().equals(name) && m.getReturnType() == result && java.util.Arrays.equals(m.getParameterTypes(), args)) { m.setAccessible(true); return m; }
        throw new IllegalStateException(c.getName() + "." + name + "()");
    }
    public static Object get(Field f, Object o) {
        try { return f.get(o); } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }
    /** Static int of class x. */
    public int xi(String name) { return (Integer) get(field(x, name, int.class), null); }
    public int[] xa(String name) { return (int[]) get(field(x, name, int[].class), null); }

    public int screen() { return (Integer) get(screen, null); }
    public int scene() { return (Integer) get(scene, null); }
    /** A message window is open. */
    public boolean popup() { return (Boolean) get(popup, null); }
    /** ART, FASHION, MUSIC, SPORT or -1 when no minigame is running. */
    public int minigame() { return screen() == 0 && scene() == SCENE_MINIGAME ? (Integer) get(game, null) : -1; }
    /** The minigame accepts input. */
    public boolean minigameActive() { return minigame() >= 0 && !popup() && !(Boolean) get(blocked, null); }

    /** Object of class j: the player's character and progress. */
    public Object player() { return get(field(u, "a", j), null); }
    public Object world() { return get(field(u, "a", y), null); }
    static boolean isStatic(Field f) { return Modifier.isStatic(f.getModifiers()); }
}
