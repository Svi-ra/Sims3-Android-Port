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
 * and trips that come of it are only written down. args: classes of the original, directory for the copies, [deeds or screens]
 */
public class News {
    private static final Map<String, List<String>> SHOW = Map.of(
        "p", List.of("c(I)V", "c(II)V", "b(II)V", "a(III)V", "a(BII)V", "e(I)V", "f(I)V", "g()V", "h(II)V", "r()V", "m(I)V", "b(I)V"),
        "r", List.of("o(I)V", "p(I)V", "F()V", "a(ILa;)V"), "h", List.of("a(II)Z"), "x", List.of("b(IIII)V"));
    private static final Map<String, List<String>> SHOW_DEEDS = Map.of(
        "p", List.of("c(I)V", "c(II)V", "b(II)V", "a(III)V", "a(BII)V", "e(I)V", "f(I)V", "h(II)V", "r()V", "m(I)V", "b(I)V",
            "f(II)V", "i(II)V", "t()V", "f(La;)V", "h()V", "q()V", "j()V", "a(La;)V", "i()V", "m()V", "c(La;)V", "s()V", "g(I)V", "c(III)V", "a(ILr;La;)V"),
        "h", List.of("a(II)Z"), "x", List.of("b(IIII)V", "a(ILa;)V"), "y", List.of("b()V"));
    /** Everything about windows is real, only the place behind them is not drawn. */
    private static final Map<String, List<String>> SHOW_SCREENS = Map.of(
        "p", List.of("c(I)V", "c(II)V", "b(II)V", "a(BII)V", "e(I)V", "f(I)V", "h(II)V", "r()V", "m(I)V", "c()V"),
        "r", List.of("o(I)V", "p(I)V", "F()V", "a(ILa;)V"), "h", List.of("a(II)Z"), "x", List.of("b(IIII)V"));
    /** The player in a place, who takes part in what is told. */
    static Object hero; static Method ask, invited; static java.lang.reflect.Field type, id;
    static final StringBuilder told = new StringBuilder();
    static Method phrase;

    public static void main(String[] a) throws Exception {
        boolean deeds = a.length > 2 && a[2].equals("deeds"), screens = a.length > 2 && a[2].equals("screens"); if (deeds) for (Path old : new Path[] {Path.of(a[1], "r.class")}) Files.deleteIfExists(old);
        ClassFile cf = ClassFile.of(); Files.createDirectories(Path.of(a[1]));
        try (FileSystem jar = FileSystems.newFileSystem(Path.of(a[0]))) {
            for (var c : (deeds ? SHOW_DEEDS : screens ? SHOW_SCREENS : SHOW).entrySet()) {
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
            case "p.c(II)V" -> "line " + text(a);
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
            case "h.a(II)Z" -> "sound " + a;
            case "x.b(IIII)V" -> a == 9 ? "memory " + b : "married " + b;
            case "p.f(II)V" -> "job " + a + "|" + b;
            case "p.i(II)V" -> "phone " + a + "|" + b;
            case "p.t()V" -> "catalogue";
            case "p.f(La;)V" -> "shop " + a;
            case "p.h()V" -> "town";
            case "p.q()V" -> "quit";
            case "p.j()V" -> "skip";
            case "p.a(La;)V" -> "into " + a;
            case "p.i()V" -> "poster";
            case "p.c(La;)V" -> "watch " + a;
            case "p.g(I)V" -> "knock " + a;
            case "p.c(III)V" -> "gathered " + a + "|" + b;
            case "p.a(ILr;La;)V" -> "seen " + a + "|" + b + "|" + c;
            case "x.a(ILa;)V" -> "minigame " + a + "|" + b;
            case "y.b()V" -> "fill";
            default -> null;
        };
        if (s != null) told.append(s.replace('\n', '~').replace(';', ',')).append(';');
        if (hero == null) return;
        try {
            if (of.equals("p.h(II)V")) ask.invoke(hero, 9, null);
            if (of.equals("p.a(ILr;La;)V") && a == 23) invited.invoke(GameState.get(GameState.field(Class.forName("u"), "a", Class.forName("j")), null), 0, 1);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
}
