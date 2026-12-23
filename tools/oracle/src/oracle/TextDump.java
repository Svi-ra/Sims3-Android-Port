package oracle;

import java.io.PrintWriter;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;
import javax.microedition.lcdui.Image;
import javax.microedition.midlet.MIDlet;
import sims3.GameState;

/** Phrases, line breaks and letters of the original code, for CoreCheck.kt. */
class TextDump {
    static final int PHRASES = 1114, COMMON = 5;
    static final int[] WIDTHS = {30, 77, 150, 226}, ALIGNS = {20, 17, 24, 33, 65, 0, 18};
    /** Templates with unusual use of the backslash; # stands for it here and in the output. */
    static final String[] TEMPLATES = {"a##0b", "#1#0", "x#/y#2", "#", "", "###3", "||a |", "q#"};

    static void write(GameState s, Path out, Object graphics, Image screen) throws Exception {
        Class<?> n = Class.forName("n"), b = Class.forName("b"), l = Class.forName("l"), I = int.class, V = void.class, S = short[].class;
        GameState.method(n, "a", V, MIDlet.class).invoke(null, new MIDlet() {
            @Override protected void startApp() { }
            @Override protected void pauseApp() { }
            @Override protected void destroyApp(boolean unconditional) { }
        });
        GameState.method(n, "a", V, l).invoke(null, graphics);
        GameState.method(s.x, "r", V).invoke(null);
        GameState.method(s.x, "q", V).invoke(null);
        if (java.util.List.of("life", "deeds", "talks").contains(String.valueOf(System.getenv("CORE_PART")))) return; // needs only that texts can be read
        Object[] fonts = (Object[]) GameState.get(GameState.field(s.x, "a", Object[].class), null);
        Method language = GameState.method(n, "a", boolean.class, I), block = GameState.method(n, "a", I, I);
        Method common = GameState.method(n, "a", b, I, I, b), phrase = GameState.method(n, "a", b, I, b);
        Method use = GameState.method(n, "a", V, Object.class), width = GameState.method(n, "a", I, b), part = GameState.method(n, "a", I, b, I, I);
        Method wrap = GameState.method(n, "a", S, b, S, I, short.class), draw = GameState.method(n, "a", V, b, I, I, I);
        Method lines = GameState.method(n, "a", V, b, S, I, I, I, I, I), spaced = GameState.method(s.x, "a", V, b, S, I, I, I, I, I);
        Method fill = GameState.method(b, "a", b, b.arrayType()), color = GameState.method(l, "a", V, I);
        Constructor<?> latin = b.getDeclaredConstructor(String.class);
        latin.setAccessible(true);
        int[] px = screen.pixels();
        Random r = new Random(11);
        try (PrintWriter text = writer(out, "text"); PrintWriter drawn = writer(out, "textdraw"); PrintWriter filled = writer(out, "textfill")) {
            for (int lang = 0; lang < 2; lang++) {
                language.invoke(null, lang);
                block.invoke(null, 1);
                block.invoke(null, 2);
                for (int id = 0; id < PHRASES; id++) {
                    Object t = id < COMMON ? common.invoke(null, lang, id, null) : phrase.invoke(null, id, null);
                    String string = t.toString();
                    int length = string.length(), half = length / 2;
                    StringBuilder a = new StringBuilder(lang + " " + id + " " + length + " " + string.hashCode()), d = new StringBuilder(lang + " " + id);
                    for (int k = 0; k < fonts.length; k++) {
                        use.invoke(null, fonts[k]);
                        a.append(' ').append(width.invoke(null, t)).append(' ').append(part.invoke(null, t, half, length - half));
                        for (int to : WIDTHS) {
                            short[] w = (short[]) wrap.invoke(null, t, null, to, (short) 124);
                            StringBuilder starts = new StringBuilder();
                            for (int i = 1; i < w[0] + 2; i++) starts.append(i > 1 ? "," : "").append(w[i]);
                            a.append(' ').append(starts.toString().hashCode());
                            if (to == WIDTHS[0]) continue;
                            int align = ALIGNS[(id + k + to) % ALIGNS.length], first = w[0] / 3;
                            Arrays.fill(px, 0xFF405060);
                            color.invoke(graphics, 0x123456);
                            if (to == WIDTHS[1]) draw.invoke(null, t, 100, 100, align);
                            else if (to == WIDTHS[2]) lines.invoke(null, t, w, 1, (int) w[0], 90, 40, align);
                            else spaced.invoke(null, t, w, 1 + first, w[0] - first, 90, 40, align);
                            d.append(' ').append(Arrays.hashCode(px));
                        }
                    }
                    text.println(a);
                    drawn.println(d);

                    Object args = Array.newInstance(b, 5);
                    StringBuilder ids = new StringBuilder();
                    for (int k = 0; k < 5; k++) {
                        int other = COMMON + r.nextInt(PHRASES - COMMON);
                        boolean plain = r.nextInt(3) == 0;
                        Array.set(args, k, plain ? latin.newInstance("$" + other) : phrase.invoke(null, other, null));
                        ids.append(' ').append(plain ? -other : other);
                    }
                    filled.println(lang + " " + id + ids + " " + fill.invoke(t, args).toString().hashCode());
                }
                for (String t : TEMPLATES) {
                    Object args = Array.newInstance(b, 5);
                    for (int k = 0; k < 5; k++) Array.set(args, k, latin.newInstance("<" + k + ">"));
                    filled.println(lang + " =" + t + " " + fill.invoke(latin.newInstance(t.replace('#', (char) 92)), args).toString().hashCode());
                }
            }
        }
    }
    private static PrintWriter writer(Path out, String name) throws java.io.IOException { return new PrintWriter(out.resolve(name + ".txt").toFile()); }
}
