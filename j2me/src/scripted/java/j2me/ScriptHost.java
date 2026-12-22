package j2me;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.zip.CRC32;
import javax.microedition.media.Player;

/**
 * Runs the game in virtual time: sleep() moves the clock at once and fires due script events, so a run is fast
 * and repeatable. Used by the PC oracle and by debug builds on Android; both must give the same frames.txt.
 * Script tokens: wN wait N ms, kCODE press+release, tX,Y tap, sNAME screenshot;
 * cheats, see Cheats: gN go to place N, mN start minigame N, lS,L set skill S to level L, $N money, jC,L job,
 * oT[,K] put the cursor on (the K-th) object of type T, e list the objects, nN set all needs to N,
 * aK or aT play the running minigame with keys or by touch until it ends.
 */
public abstract class ScriptHost implements Host {
    private static final class Event {
        final long time; final Runnable action;
        Event(long time, Runnable action) { this.time = time; this.action = action; }
    }
    private static final long T0 = 1_300_000_000_000L;
    private long now = T0;
    private long shift;
    private boolean hold;
    private final ArrayDeque<Event> script = new ArrayDeque<>();
    private final Properties props = new Properties();
    private final Map<String, byte[]> store = new HashMap<>();
    private final int[] front = new int[Phone.W * Phone.H];
    private final byte[] rgb = new byte[Phone.W * Phone.H * 3];
    private final StringBuilder frames = new StringBuilder();
    private final CRC32 total = new CRC32();
    private int count;
    private final Cheats cheats = new Cheats(this);

    /** Saves front, 0xFFRRGGBB. */
    protected abstract void screenshot(String name, int[] pixels) throws IOException;
    /** The run is over; does not return. */
    protected abstract void finished(String framesTxt, String summary, int code);

    /** Blocks the caller for good; the end is reported through finished(). */
    public final void run(String[] tokens) throws Exception {
        try (InputStream in = resource("/MANIFEST.MF")) {
            new java.util.jar.Manifest(in).getMainAttributes().forEach((k, v) -> props.put(k.toString(), v));
        }
        parse(tokens);
        Phone.host = this;
        Phone.startGame();
        Thread.sleep(120_000);
        log("watchdog: the script did not finish in 120 s");
        finish(2);
    }

    @Override public synchronized long now() { return now; }
    @Override public synchronized void sleep(long ms) {
        now += Math.max(1, ms);
        if (hold) {
            if (cheats.playing()) { shift += Math.max(1, ms); return; }
            hold = false;
        }
        while (!hold && !script.isEmpty() && now - T0 - shift >= script.peek().time) script.poll().action.run();
    }
    @Override public String appProperty(String key) { return props.getProperty(key); }
    @Override public void present(int[] px) {
        System.arraycopy(px, 0, front, 0, px.length);
        String h = hash();
        frames.append(h).append('\n');
        total.update(h.getBytes());
        count++;
        cheats.tick();
    }
    private String hash() {
        for (int i = 0, o = 0; i < front.length; i++) {
            rgb[o++] = (byte) (front[i] >> 16); rgb[o++] = (byte) (front[i] >> 8); rgb[o++] = (byte) front[i];
        }
        CRC32 c = new CRC32();
        c.update(rgb);
        return String.format(Locale.ROOT, "%08x", c.getValue());
    }
    @Override public Player createPlayer(byte[] data, String type) {
        return new Player() {
            int state = UNREALIZED;
            @Override public void realize() { state = REALIZED; }
            @Override public void prefetch() { state = PREFETCHED; }
            @Override public void start() { state = STARTED; log("sound " + type + " " + data.length + " bytes"); }
            @Override public void stop() { state = PREFETCHED; }
            @Override public void deallocate() { state = REALIZED; }
            @Override public void close() { state = CLOSED; }
            @Override public int getState() { return state; }
            @Override public void setLoopCount(int n) {}
            @Override public long setMediaTime(long t) { return t; }
        };
    }
    @Override public void vibrate(int ms) {}
    @Override public byte[] load(String name) { return store.get(name); }
    @Override public void save(String name, byte[] data) { store.put(name, data); log("save " + name + " " + data.length + " bytes"); }
    @Override public void exit() { log("game exit"); finish(0); }
    protected final long elapsed() { return now - T0; }

    private void shot(String name) {
        try { screenshot(name, front); } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        log("shot " + name + " frame " + count + " crc " + hash() + " " + cheats.state());
    }
    private void finish(int code) {
        finished(frames.toString(), String.format(Locale.ROOT, "frames %d total %08x", count, total.getValue()), code);
    }
    private void parse(String[] tokens) {
        long t = 0;
        for (String token : tokens) {
            String s = token.substring(1);
            switch (token.charAt(0)) {
                case 'w': t += Long.parseLong(s); break;
                case 's': script.add(new Event(t, () -> shot(s))); break;
                case 'k': {
                    int k = Integer.parseInt(s);
                    script.add(new Event(t, () -> Phone.key(k, true)));
                    script.add(new Event(t += 90, () -> Phone.key(k, false)));
                    t += 250;
                    break;
                }
                case 't': {
                    String[] p = s.split(",");
                    int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]);
                    script.add(new Event(t, () -> Phone.pointer(Phone.DOWN, x, y)));
                    script.add(new Event(t += 90, () -> Phone.pointer(Phone.UP, x, y)));
                    t += 250;
                    break;
                }
                case 'o': case 'e': case 'n': case 'g': case 'm': case 'l': case '$': case 'j': case 'a': {
                    char c = token.charAt(0);
                    script.add(new Event(t, () -> cheats.run(c, s)));
                    // the player works on its own time, the rest of the script waits for it
                    if (c == 'a') script.add(new Event(t, () -> hold = true));
                    break;
                }
                default: throw new IllegalArgumentException(token);
            }
        }
        script.add(new Event(t, () -> finish(0)));
    }
}
