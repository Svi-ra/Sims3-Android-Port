package javax.microedition.midlet;

import j2me.Phone;

public abstract class MIDlet {
    protected abstract void startApp();
    protected abstract void pauseApp();
    protected abstract void destroyApp(boolean unconditional);
    public final String getAppProperty(String key) { return Phone.host.appProperty(key); }
    public final void notifyDestroyed() { Phone.host.exit(); }
    /** Opening web pages of the long closed EA mobile portal makes no sense. */
    public final boolean platformRequest(String url) { Phone.host.log("platformRequest ignored: " + url); return false; }
}
