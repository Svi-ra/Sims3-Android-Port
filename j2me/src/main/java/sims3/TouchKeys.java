package sims3;

import j2me.Phone;
import java.util.ArrayDeque;

/**
 * This build of the game was made for a touch phone: the music minigame looks only at where the screen is touched, and
 * in the art minigame a cell can be chosen only by touch. Here phone keys become touches of the right places.
 *   music: left/4, OK/up/down/5, right/6 are the three strings
 *   art, choosing a cell: arrows or 2 4 6 8 move, OK or 5 paints, * returns to the colours
 * Fashion and sport need only OK and work as they are.
 */
public final class TouchKeys {
    private static final int NONE = Integer.MIN_VALUE;
    /** The game sees a new press only if it has seen the screen released for a whole tick. */
    private static final int GAP_TICKS = 2;

    private static final int[] SWALLOW = {};

    private GameState state;
    private final ArrayDeque<int[]> queue = new ArrayDeque<>();
    private int heldKey = NONE, heldX, heldY, wait;

    /** Returns true when the key was turned into a touch and must not reach the game. */
    public synchronized boolean key(int code, boolean down) {
        if (!down) {
            if (code != heldKey) return false;
            lift();
            return true;
        }
        if (state == null) state = new GameState();
        if (!state.minigameActive()) return false;
        int[] at = null;
        int game = state.minigame();
        if (game == GameState.MUSIC) at = string(code);
        else if (game == GameState.ART && state.xi("ca") == 3) at = cell(code);
        if (at == null) return false;
        if (at == SWALLOW) return true;
        lift();
        heldKey = code; heldX = at[0]; heldY = at[1];
        queue.add(new int[] {Phone.DOWN, heldX, heldY});
        flush();
        return true;
    }
    /** This key is pressed and works as a touch. */
    public synchronized boolean holds(int code) { return heldKey == code; }
    private void lift() {
        if (heldKey == NONE) return;
        heldKey = NONE;
        queue.add(new int[] {Phone.UP, heldX, heldY});
        flush();
    }
    /** Called after every tick of the game. */
    public synchronized void tick() { if (wait > 0) wait--; flush(); }
    private void flush() {
        while (!queue.isEmpty() && (wait == 0 || queue.peek()[0] == Phone.UP)) {
            int[] e = queue.poll();
            Phone.pointer(e[0], e[1], e[2]);
            wait = GAP_TICKS;
        }
    }

    private static int dx(int code) { return code == -3 || code == '4' ? -1 : code == -4 || code == '6' ? 1 : 0; }
    private static int dy(int code) { return code == -1 || code == '2' ? -1 : code == -2 || code == '8' ? 1 : 0; }
    private static boolean ok(int code) { return code == -5 || code == '5'; }

    private int[] string(int code) {
        String lane = dx(code) < 0 ? "dm" : dx(code) > 0 ? "do" : ok(code) || dy(code) != 0 ? "dn" : null;
        return lane == null ? null : new int[] {state.xi(lane), state.xi("bJ") + state.xi("bL") - 30};
    }
    private int[] cell(int code) {
        int[][] areas = (int[][]) GameState.get(GameState.field(state.x, "a", int[][].class), null);
        if (code == '*') return centre(areas[12]);
        if (!ok(code) && dx(code) == 0 && dy(code) == 0) return null;
        int c = state.xi("ch"), col = c % 3 + dx(code), row = c / 3 + dy(code);
        // a second touch of the chosen cell would paint it, so a move over the edge is swallowed
        if (col < 0 || col > 2 || row < 0 || row > 2) return SWALLOW;
        return centre(areas[3 + row * 3 + col]);
    }
    private static int[] centre(int[] r) { return new int[] {r[0] + r[2] / 2, r[1] + r[3] / 2}; }
}
