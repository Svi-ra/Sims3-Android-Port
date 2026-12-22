package oracle;

import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;

/**
 * Makes copies of four classes of the original whose methods that only show something write down what they were asked to show. With them the
 * rules can run without a screen, and nothing that was told is missed. args: classes of the original, directory for the copies
 */
public class News {
    private static final Map<String, List<String>> SHOW = Map.of(
        "p", List.of("c(I)V", "c(II)V", "b(II)V", "a(III)V", "a(BII)V", "e(I)V", "f(I)V", "g()V", "h(II)V", "r()V", "m(I)V", "b(I)V"),
        "r", List.of("o(I)V", "p(I)V", "F()V", "a(ILa;)V"), "h", List.of("a(II)Z"), "x", List.of("b(IIII)V"));
    static final StringBuilder told = new StringBuilder();
    static Method phrase;

    public static void main(String[] a) throws Exception {
        ClassFile cf = ClassFile.of(); Files.createDirectories(Path.of(a[1]));
        try (FileSystem jar = FileSystems.newFileSystem(Path.of(a[0]))) {
            for (var c : SHOW.entrySet()) {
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
        for (ClassDesc t : m.methodTypeSymbol().parameterList()) if (t.isPrimitive()) { b.iload(at++); n++; }
        while (n++ < 4) b.iconst_0();
        b.invokestatic(ClassDesc.of("oracle.News"), "tell", MethodTypeDesc.ofDescriptor("(Ljava/lang/String;IIII)V"));
        if (m.methodTypeSymbol().returnType().descriptorString().equals("Z")) b.iconst_0().ireturn(); else b.return_();
    }

    private static String text(int id) { try { return phrase.invoke(null, id).toString(); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e.getCause()); } }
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
            case "x.b(IIII)V" -> "married " + b;
            default -> null;
        };
        if (s != null) told.append(s.replace('\n', '~').replace(';', ',')).append(';');
    }
}
