package j2me;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;

/**
 * The emulated phone. Static because the original game keeps its whole state in statics: one process runs one game.
 * now/sleep/resource/gc are the targets of the calls redirected by the patcher.
 */
public final class Phone {
    public static final int W = 240, H = 320;
    public static volatile Host host;
    private static final Set<String> logged = new HashSet<>();

    private Phone() {}

    public static long now() { return host.now(); }
    public static void sleep(long ms) throws InterruptedException { host.sleep(ms); }
    /** The game also calls this on String.class, which cannot see application files on Android. */
    public static InputStream resource(Class<?> ignored, String name) { return host.resource(name); }
    /** The game requests a full collection after every unloaded image. */
    public static void gc() {}

    public static void logOnce(String message) {
        synchronized (logged) { if (!logged.add(message)) return; }
        host.log(message);
    }

    /** Set host first. The original classes are not known to this module. */
    public static void startGame() throws ReflectiveOperationException {
        Class<?> c = Class.forName("com.ea.game.MainMIDlet");
        c.getMethod("startApp").invoke(c.getDeclaredConstructor().newInstance());
    }

    private static Canvas canvas() {
        Displayable d = Display.current;
        return d instanceof Canvas ? (Canvas) d : null;
    }
    private static final sims3.TouchKeys touchKeys = new sims3.TouchKeys();
    /** After every tick of the game, on its thread. */
    public static void tick() { touchKeys.tick(); }
    public static void key(int code, boolean down) {
        if (touchKeys.key(code, down)) return;
        Canvas c = canvas();
        if (c != null) { if (down) c.press(code); else c.release(code); }
    }
    public static void keyRepeat(int code) { if (touchKeys.holds(code)) return; Canvas c = canvas(); if (c != null) c.repeat(code); }
    public static final int DOWN = 0, MOVE = 1, UP = 2;
    public static void pointer(int action, int x, int y) {
        Canvas c = canvas();
        if (c != null) c.pointer(action, Math.max(0, Math.min(W - 1, x)), Math.max(0, Math.min(H - 1, y)));
    }
    public static void pause() { Canvas c = canvas(); if (c != null) c.hide(); }
    public static void resume() { Canvas c = canvas(); if (c != null) c.unhide(); }
}
