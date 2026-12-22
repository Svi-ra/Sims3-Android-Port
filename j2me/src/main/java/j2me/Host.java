package j2me;

import java.io.InputStream;

/** Everything the emulated phone needs from the real device. One implementation per platform. */
public interface Host {
    long now();
    void sleep(long ms) throws InterruptedException;
    /** Resource of the game jar by absolute name, e.g. "/head.bfc"; null when missing. */
    InputStream resource(String name);
    String appProperty(String key);
    /** A finished frame, Phone.W x Phone.H, 0xAARRGGBB. The array is reused: copy it before returning. */
    void present(int[] pixels);
    /** Returns a player for the sound data or null when it cannot be played. */
    javax.microedition.media.Player createPlayer(byte[] data, String type);
    void vibrate(int ms);
    /** Persistent storage of record stores. load returns null when absent. */
    byte[] load(String name);
    void save(String name, byte[] data);
    /** The game asked to exit. */
    void exit();
    void log(String message);
}
