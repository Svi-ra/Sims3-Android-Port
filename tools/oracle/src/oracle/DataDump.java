package oracle;

import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.Arrays;
import sims3.GameState;

/** Every table that the original reads from simsdata.bin, for CoreCheck.kt: one line for one field, in the order of the file. */
class DataDump {
    private static final String[] FIELDS = {
        "h short[]", "a int[][]", "b int[][]", "c int[][]", "a short[][]", "c short[][]", "i short[]", "j short[]",
        "k short[]", "d byte[]", "l short[]", "m short[]", "n short[]", "o short[]", "b short[][]", "d short[][]",
        "e short[][]", "f short[][]", "g short[][]", "a byte[][][]", "i int", "a short[]", "b short[]", "r short[]",
        "s short[]", "t short[]", "u short[]", "o int", "v short[]", "f int[]", "g int[]", "w short[]",
        "h int[]", "x short[]", "y short[]", "p int", "c short[]", "i int[]", "g byte[]", "a byte[]",
        "b byte[][]", "d int[][]", "c byte[][]", "d byte[][]", "e byte[][]", "e int[][]", "d short[]", "z short[]",
        "q int", "A short[]", "h byte[]", "B short[]", "C short[]", "f byte[][]", "g byte[][]", "h short[][]",
        "r int", "D short[]", "i byte[]", "h byte[][]", "E short[]", "j byte[]", "k byte[]", "b byte[]",
        "l byte[]", "i byte[][]", "j byte[][]", "s int", "k byte[][]", "F short[]", "t int", "e short[]",
        "G short[]", "a int[]", "f short[]", "a byte[][]", "l byte[][]", "m byte[][]", "f int[][]", "i short[][]",
        "n byte[][]", "o byte[][]", "p byte[][]", "q byte[][]", "j short[][]", "H short[]", "m byte[]", "n byte[]",
        "o byte[]", "I short[]", "p byte[]", "J short[]", "q byte[]", "K short[]", "r byte[]", "L short[]",
        "M short[]", "N short[]", "O short[]", "P short[]", "Q short[]", "k short[][]"};
    static void write(GameState s, Path out) throws Exception {
        Object j = s.player();
        GameState.method(s.j, "i", void.class).invoke(j); // reads the file anew, a game may have changed the first person
        try (PrintWriter w = new PrintWriter(out.resolve("data.txt").toFile())) {
            for (String f : FIELDS) {
                String[] p = f.split(" ");
                Class<?> type = int.class; String t = p[1];
                if (t.contains("[")) {
                    type = t.startsWith("byte") ? byte.class : t.startsWith("short") ? short.class : int.class;
                    for (int n = t.length() - t.replace("[", "").length(); n > 0; n--) type = type.arrayType();
                }
                String v = Arrays.deepToString(new Object[] {GameState.field(s.j, p[0], type).get(j)}).replace(" ", "");
                w.println(p[0] + " " + t + " " + v.substring(1, v.length() - 1));
            }
        }
    }
}
