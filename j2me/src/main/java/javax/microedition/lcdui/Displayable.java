package javax.microedition.lcdui;

import j2me.Phone;

public abstract class Displayable {
    public int getWidth() { return Phone.W; }
    public int getHeight() { return Phone.H; }
}
