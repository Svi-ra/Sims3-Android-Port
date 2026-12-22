package j2me;

import java.lang.reflect.Method;
import java.util.Arrays;
import sims3.GameState;

/** Shortcuts into the original game and a player of its minigames, for tests only. */
final class Cheats {
    private final Host log;
    private GameState s;
    private boolean playing, touch;
    private int pause, ticks, game;

    Cheats(Host log) { this.log = log; }

    void run(char c, String arg) {
        if (s == null) s = new GameState();
        int[] n = c == 'a' || c == 'e' ? null : Arrays.stream(arg.split(",")).mapToInt(Integer::parseInt).toArray();
        try {
            switch (c) {
                // 98 town map, 99 own workplace, 0..4 areas on foot, 1000+N inside building N
                case 'g': {
                    int scene = n[0] >= 1000 ? 100 : n[0] >= 98 ? n[0] : -1;
                    if (scene == -1) GameState.method(s.u, "e", void.class, int.class).invoke(null, n[0]);
                    if (scene == 100) GameState.method(s.u, "f", void.class, int.class).invoke(null, n[0] - 1000);
                    GameState.method(s.p, "k", void.class, int.class).invoke(null, scene);
                    break;
                }
                // the cursor goes to the object; opening its menu is left to a key press
                case 'o': {
                    Object found = null;
                    for (Object e : entities()) if (type(e) == n[0] && (n.length < 2 || n[1]-- == 0)) { found = e; break; }
                    if (found == null) { log.log("no object of type " + n[0]); break; }
                    GameState.method(s.p, "c", void.class, s.a).invoke(null, found);
                    break;
                }
                case 'e': {
                    StringBuilder b = new StringBuilder("objects");
                    for (Object e : entities()) b.append(' ').append(type(e)).append('@').append(at(e));
                    log.log(b.toString());
                    break;
                }
                case 'n': Arrays.fill((int[]) GameState.get(GameState.field(s.j, "m", int[].class), s.player()), n[0]); break;
                case 'm': GameState.method(s.x, "a", void.class, int.class, s.a).invoke(null, n[0], null); break;
                case 'l': ((int[]) GameState.get(GameState.field(s.j, "j", int[].class), s.player()))[n[0]] = n[1] << 16; break;
                case '$': GameState.field(s.j, "w", int.class).setInt(s.player(), n[0]); break;
                case 'j': GameState.method(s.j, "b", void.class, int.class, int.class).invoke(s.player(), n[0], n[1]); break;
                default: playing = true; touch = arg.equals("T"); pause = 0; ticks = 0; game = s.minigame(); break;
            }
        } catch (ReflectiveOperationException e) { log.log("cheat " + c + arg + " failed: " + (e.getCause() != null ? e.getCause() : e)); }
    }
    boolean playing() { return playing; }

    private Object[] entities() throws ReflectiveOperationException {
        Class<?> array = java.lang.reflect.Array.newInstance(s.a, 0).getClass();
        return (Object[]) GameState.method(s.p, "a", array).invoke(null);
    }
    private int type(Object e) throws ReflectiveOperationException { return (Integer) GameState.method(s.a, "a", int.class).invoke(e); }
    private String at(Object e) throws ReflectiveOperationException {
        return ((Integer) GameState.method(s.a, "e", int.class).invoke(e) >> 16) + "," + ((Integer) GameState.method(s.a, "f", int.class).invoke(e) >> 16);
    }

    String state() {
        try {
            if (s == null) s = new GameState();
            Object me = s.player(), world = s.world();
            String r = "screen=" + s.screen() + " scene=" + s.scene() + (s.popup() ? " popup" : "") + " minigame=" + s.minigame();
            if (world != null) r += " place=" + GameState.get(GameState.field(s.y, "c", int.class), world);
            if (me != null) r += " money=" + GameState.get(GameState.field(s.j, "w", int.class), me) + " minutes=" + GameState.get(GameState.field(s.j, "v", int.class), me)
                    + " skills=" + Arrays.toString((int[]) GameState.get(GameState.field(s.j, "j", int[].class), me))
                    + " needs=" + Arrays.toString((int[]) GameState.get(GameState.field(s.j, "m", int[].class), me));
            Object hero = GameState.get(GameState.field(s.p, "a", cls("r")), null);
            if (hero != null) r += " at=" + at(hero);
            return r;
        } catch (ReflectiveOperationException | RuntimeException e) { return "state: " + e; }
    }

    void tick() {
        if (release != null && --releaseIn <= 0) { release.run(); release = null; }
        if (!playing) return;
        if (s.minigame() < 0) { stop("ended"); return; }
        if (++ticks > 40 * 150) { stop("no result"); return; }
        if (pause-- > 0) return;
        if (s.popup()) { key(-5); pause = 20; return; }
        switch (game) {
            case GameState.ART: art(); break;
            case GameState.FASHION: {
                int item = s.xa("W")[s.xi("cM")], slot = item & 0xFFFF, id = item >> 16;
                if (id != 0 && s.xa("V")[slot] == id && s.xa("U")[slot] != id) { ok(); pause = 6; }
                break;
            }
            case GameState.MUSIC: music(); break;
            default: if (s.xi("eg") == 3) { ok(); pause = 10; }
        }
    }
    private void stop(String how) { playing = false; log.log("minigame " + game + " " + how + ", " + ticks + " ticks, " + state()); }

    private void art() {
        int phase = s.xi("ca"), chosen = s.xi("ch");
        if (phase == 1) { ok(); pause = 20; return; }
        int step = s.xi("cc");
        int[] order = s.xa("J"), colours = s.xa("I");
        if (step >= order.length || phase != 2 && phase != 3) return;
        int cell = order[step];
        if (phase == 2) {
            int want = colours[cell];
            key(chosen == want ? -5 : chosen < want ? -2 : -1);
        } else if (touch) {
            int[] r = ((int[][]) GameState.get(GameState.field(s.x, "a", int[][].class), null))[3 + cell];
            tap(r[0] + r[2] / 2, r[1] + r[3] / 2);
        } else key(chosen % 3 < cell % 3 ? -4 : chosen % 3 > cell % 3 ? -3 : chosen / 3 < cell / 3 ? -2 : chosen / 3 > cell / 3 ? -1 : -5);
        pause = 12;
    }
    private void music() {
        int[] at = s.xa("aa"), lane = s.xa("Z");
        boolean[] hit = (boolean[]) GameState.get(GameState.field(s.x, "b", boolean[].class), null);
        int line = s.xi("dg"), half = s.xi("dh") >> 1;
        for (int i = s.xi("dw"); i <= Math.min(s.xi("dx"), at.length - 1); i++) {
            if (i < 0 || hit[i] || at[i] <= line - half || at[i] > line + half) continue;
            int k = lane[i] == s.xi("dj") ? 0 : lane[i] == s.xi("dk") ? 1 : 2;
            if (touch) tap(s.xi(new String[] {"dm", "dn", "do"}[k]), 280); else key(new int[] {-3, -5, -4}[k]);
            pause = 5;
            return;
        }
    }
    private void ok() { if (touch) tap(120, 160); else key(-5); }

    // press now, release two ticks later
    private int held, heldX, heldY;
    private void key(int code) { releaseIn = 2; Phone.key(code, true); held = code; release = () -> Phone.key(held, false); }
    private void tap(int x, int y) { releaseIn = 2; heldX = x; heldY = y; Phone.pointer(Phone.DOWN, x, y); release = () -> Phone.pointer(Phone.UP, heldX, heldY); }
    private static Class<?> cls(String n) throws ClassNotFoundException { return Class.forName(n); }
    private Runnable release;
    private int releaseIn;
}
