package javax.microedition.lcdui;

/** System font. Only the licence screen uses it, and that screen is off in this jar; the game has its own fonts. */
public final class Font {
    static final Font DEFAULT = new Font();
    public int getHeight() { return 14; }
    public int charWidth(char c) { return 7; }
}
