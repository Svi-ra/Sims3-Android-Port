import java.io.*;
import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Splits the original jar: java Patcher.java game.jar classes.jar resourcesDir
 * In the classes only calls to time, resources and gc are redirected to j2me.Phone. Needs JDK 24+.
 */
public class Patcher {
    static final ClassDesc PHONE = ClassDesc.of("j2me.Phone");
    static final Map<String, String[]> REDIRECT = Map.of(
        "java/lang/System.currentTimeMillis", new String[] {"now", "()J"},
        "java/lang/System.gc", new String[] {"gc", "()V"},
        "java/lang/Thread.sleep", new String[] {"sleep", "(J)V"},
        "java/lang/Class.getResourceAsStream", new String[] {"resource", "(Ljava/lang/Class;Ljava/lang/String;)Ljava/io/InputStream;"});

    public static void main(String[] a) throws Exception {
        Path res = Path.of(a[2]);
        Files.createDirectories(res);
        int calls[] = {0}, classes = 0, files = 0;
        ClassFile cf = ClassFile.of();
        try (ZipFile in = new ZipFile(a[0]); ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]))) {
            for (ZipEntry e : Collections.list(in.entries())) {
                if (e.isDirectory()) continue;
                byte[] b = in.getInputStream(e).readAllBytes();
                String n = e.getName();
                if (!n.endsWith(".class")) {
                    if (n.equals("META-INF/MANIFEST.MF")) n = "MANIFEST.MF"; else if (n.contains("/")) continue;
                    Files.write(res.resolve(n), b);
                    files++;
                    continue;
                }
                b = cf.transformClass(cf.parse(b), ClassTransform.transformingMethodBodies((cb, el) -> {
                    if (el instanceof InvokeInstruction i) {
                        String[] r = REDIRECT.get(i.owner().asInternalName() + "." + i.name().stringValue());
                        if (r != null) { cb.invokestatic(PHONE, r[0], MethodTypeDesc.ofDescriptor(r[1])); calls[0]++; return; }
                    }
                    cb.with(el);
                }));
                ZipEntry z = new ZipEntry(n);
                z.setTime(0);
                out.putNextEntry(z);
                out.write(b);
                classes++;
            }
        }
        System.out.println("patched " + classes + " classes, " + calls[0] + " calls, " + files + " resources");
    }
}
