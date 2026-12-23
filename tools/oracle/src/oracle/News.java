package oracle;

import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;
import sims3.GameState;

/**
 * Makes copies of four classes of the original whose methods that only show something write down what they were asked to show. With them the
 * rules can run without a screen, and nothing that was told is missed. With "deeds" people do what they are told, but the windows, minigames
 * and trips that come of it are only written down. args: classes of the original, directory for the copies, [deeds, screens, minigames or play]
 */
public class News {
    private static final Map<String, List<String>> SHOW = Map.of(
        "p", List.of("c(I)V", "c(II)V", "b(II)V", "a(III)V", "a(BII)V", "e(I)V", "f(I)V", "g()V", "h(II)V", "r()V", "m(I)V", "b(I)V"),
        "r", List.of("o(I)V", "p(I)V", "F()V", "a(ILa;)V"), "h", List.of("a(II)Z"), "x", List.of("b(IIII)V"));
    private static final Map<String, List<String>> SHOW_DEEDS = Map.of(
        "p", List.of("c(I)V", "c(II)V", "b(II)V", "a(III)V", "a(BII)V", "e(I)V", "f(I)V", "h(II)V", "r()V", "m(I)V", "b(I)V",
            "f(II)V", "t()V", "f(La;)V", "h()V", "q()V", "j()V", "a(La;)V", "i()V", "c(La;)V", "s()V", "c(III)V", "g(II)V", "l(II)V", "m(II)V"),
        "h", List.of("a(II)Z"), "x", List.of("b(IIII)V", "a(ILa;)V", "v(I)V"));
    /** Everything about windows is real, only the place behind them is not drawn. */
    /** A minigame ends with a window, and windows are only written down. */
    private static final Map<String, List<String>> SHOW_MINIGAMES = Map.of(
        "p", List.of("c(I)V", "c(II)V", "b(II)V", "a(III)V", "a(BII)V", "e(I)V", "f(I)V", "h(II)V", "r()V", "m(I)V", "c()V"),
        "r", List.of("o(I)V", "p(I)V", "F()V", "a(ILa;)V"), "h", List.of("a(II)Z"), "x", List.of("b(IIII)V"));
    private static final Map<String, List<String>> SHOW_SCREENS = Map.of(
        "p", List.of("c(I)V", "c(II)V", "b(II)V", "a(BII)V", "e(I)V", "f(I)V", "h(II)V", "r()V", "m(I)V", "c()V"),
        "r", List.of("o(I)V", "p(I)V", "F()V", "a(ILa;)V"), "h", List.of("a(II)Z"), "x", List.of("v(I)V"));
    /** The whole step is real, only what is heard and felt is written down. */
    private static final Map<String, List<String>> SHOW_PLAY = Map.of("h", List.of("a(II)Z", "b()V"), "x", List.of("v(I)V", "h()Z"));
    /** Where a window leads to when it is set: it is not shown, and so the game must go on without it. */
    static java.lang.reflect.Field state;
    /** The player in a place, who takes part in what is told. */
    static Object hero; static Method ask; static java.lang.reflect.Field type, id;
    /** The switches of sound and vibration, whose places in the original are taken by [tell]. */
    static java.lang.reflect.Field sound, shake;
    private static boolean off(java.lang.reflect.Field f) { try { return f != null && !f.getBoolean(null); } catch (IllegalAccessException e) { throw new IllegalStateException(e); } }
    static final StringBuilder told = new StringBuilder();
    static Method phrase;

    public static void main(String[] a) throws Exception {
        boolean deeds = a.length > 2 && a[2].equals("deeds"), screens = a.length > 2 && a[2].equals("screens"), minigames = a.length > 2 && a[2].equals("minigames"), play = a.length > 2 && a[2].equals("play"); if (deeds) for (Path old : new Path[] {Path.of(a[1], "r.class"), Path.of(a[1], "y.class")}) Files.deleteIfExists(old);
        ClassFile cf = ClassFile.of(); Files.createDirectories(Path.of(a[1]));
        try (FileSystem jar = FileSystems.newFileSystem(Path.of(a[0]))) {
            for (var c : (deeds ? SHOW_DEEDS : screens ? SHOW_SCREENS : minigames ? SHOW_MINIGAMES : play ? SHOW_PLAY : SHOW).entrySet()) {
                int[] found = {0};
                byte[] b = cf.transformClass(cf.parse(Files.readAllBytes(jar.getPath(c.getKey() + ".class"))), (all, e) -> {
                    if (e instanceof MethodModel m && c.getValue().contains(m.methodName().stringValue() + m.methodType().stringValue())) {
                        found[0]++;
                        all.withMethodBody(m.methodName(), m.methodType(), m.flags().flagsMask(), body -> write(body, c.getKey(), m));
                    } else all.with(e);
                });
                if (found[0] != c.getValue().size()) throw new IllegalStateException(c.getKey() + ": " + found[0]);
                Files.write(Path.of(a[1], c.getKey() + ".class"), b);
            }
        }
    }
    private static void write(CodeBuilder b, String of, MethodModel m) {
        boolean still = (m.flags().flagsMask() & ClassFile.ACC_STATIC) != 0; int at = still ? 0 : 1, n = 0;
        b.loadConstant(of + "." + m.methodName().stringValue() + m.methodType().stringValue());
        for (ClassDesc t : m.methodTypeSymbol().parameterList()) if (t.isPrimitive()) { b.iload(at++); n++; } else if (!of.equals("r")) { b.aload(at++).invokestatic(ClassDesc.of("oracle.News"), "number", MethodTypeDesc.ofDescriptor("(Ljava/lang/Object;)I")); n++; }
        while (n++ < 4) b.iconst_0();
        b.invokestatic(ClassDesc.of("oracle.News"), "tell", MethodTypeDesc.ofDescriptor("(Ljava/lang/String;IIII)V"));
        if (m.methodTypeSymbol().returnType().descriptorString().equals("Z")) b.iconst_0().ireturn(); else b.return_();
    }

    private static String text(int id) { try { return phrase.invoke(null, id).toString(); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e.getCause()); } }
    /** Types of things, numbers of people from 1000 on. */
    public static int number(Object o) {
        try { return o == null ? -1 : type.getInt(o) < 2 ? 1000 + id.getInt(o) : type.getInt(o); } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }
    public static void tell(String of, int a, int b, int c, int d) {
        String s = switch (of) {
            case "p.b(II)V" -> "window " + text(a) + "|" + b + "|0";
            case "p.a(III)V" -> "window " + text(a) + "|" + b + "|" + c;
            case "p.c(I)V" -> "end " + text(a);
            case "p.c(II)V" -> "line " + text(a) + (b < 0 ? "" : " " + text(b));
            case "p.a(BII)V" -> "lesson " + a + "|" + b + "|" + c;
            case "p.e(I)V" -> "left " + a;
            case "p.f(I)V" -> "kept " + a;
            case "p.g()V" -> "asleep";
            case "p.h(II)V" -> "done " + a + "|" + b;
            case "p.r()V" -> "wish";
            case "p.m(I)V" -> a == 422 ? "late" : null;
            case "r.o(I)V" -> a == -1 ? null : "came " + a;
            case "r.p(I)V" -> a == -1 ? null : "went " + a;
            case "r.a(ILa;)V" -> "do " + a;
            case "h.a(II)Z" -> off(sound) ? null : "sound " + a;
            case "h.b()V" -> "silence";
            case "x.v(I)V" -> off(shake) ? null : "shake " + a;
            case "x.h()Z" -> "save";
            case "x.b(IIII)V" -> a == 9 ? "memory " + b : a == 1 ? "married " + b : a == 7 ? null : "moment " + a + "|" + b + "|" + c;
            case "p.f(II)V" -> "job " + a + "|" + b;
            case "p.g(II)V" -> "refused " + a + "|" + b;
            case "p.l(II)V" -> "favour " + a + "|" + b;
            case "p.m(II)V" -> "thanks " + a + "|" + b;
            case "p.t()V" -> "catalogue";
            case "p.f(La;)V" -> "shop " + a;
            case "p.h()V" -> "town";
            case "p.q()V" -> "quit";
            case "p.j()V" -> "skip";
            case "p.a(La;)V" -> "into " + a;
            case "p.i()V" -> "poster";
            case "p.c(La;)V" -> "watch " + a;
            case "p.c(III)V" -> "gathered " + a + "|" + b;
            case "x.a(ILa;)V" -> "minigame " + a + "|" + b;
            default -> null;
        };
        if (s != null) told.append(s.replace('\n', '~').replace(';', ',')).append(';');
        if (state != null && s != null && s.startsWith("window")) try { state.setInt(null, 5); } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
        if (hero == null) return;
        try {
            if (of.equals("p.h(II)V")) ask.invoke(hero, 9, null);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
}
