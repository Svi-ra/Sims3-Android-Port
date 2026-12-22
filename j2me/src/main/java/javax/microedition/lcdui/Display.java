package javax.microedition.lcdui;

import j2me.Phone;
import javax.microedition.midlet.MIDlet;

public class Display {
    private static final Display INSTANCE = new Display();
    public static volatile Displayable current;
    public static Display getDisplay(MIDlet m) { return INSTANCE; }
    public void setCurrent(Displayable d) { current = d; }
    public boolean vibrate(int ms) { Phone.host.vibrate(ms); return true; }
}
