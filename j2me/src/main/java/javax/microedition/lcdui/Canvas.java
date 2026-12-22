package javax.microedition.lcdui;

import j2me.Phone;

/**
 * The game keeps the Graphics it got in paint() and draws with it from its update tick, relying on the previous
 * content. So there is one persistent screen, and it is handed to the host only when a tick is over.
 */
public abstract class Canvas extends Displayable {
    private final Image screen = Image.createImage(Phone.W, Phone.H);
    private final Graphics graphics = screen.getGraphics();
    private volatile boolean dirty;

    protected Canvas() {}
    protected abstract void paint(Graphics g);
    protected void keyPressed(int k) {}
    protected void keyReleased(int k) {}
    protected void keyRepeated(int k) {}
    protected void pointerPressed(int x, int y) {}
    protected void pointerReleased(int x, int y) {}
    protected void pointerDragged(int x, int y) {}
    protected void hideNotify() {}
    protected void showNotify() {}
    public int getGameAction(int k) {
        switch (k) {
            case -1: case '2': return 1;
            case -3: case '4': return 2;
            case -4: case '6': return 5;
            case -2: case '8': return 6;
            case -5: case '5': return 8;
            default: return 0;
        }
    }
    public void setFullScreenMode(boolean on) {}
    public final void repaint() { dirty = true; }
    public final void serviceRepaints() {
        if (!dirty) return;
        dirty = false;
        Phone.host.present(screen.px);
        Phone.tick();
        graphics.setClip(0, 0, Phone.W, Phone.H);
        paint(graphics);
    }

    public final void press(int k) { keyPressed(k); }
    public final void release(int k) { keyReleased(k); }
    public final void repeat(int k) { keyRepeated(k); }
    public final void pointer(int action, int x, int y) {
        if (action == Phone.DOWN) pointerPressed(x, y); else if (action == Phone.UP) pointerReleased(x, y); else pointerDragged(x, y);
    }
    public final void hide() { hideNotify(); }
    public final void unhide() { showNotify(); }
}
