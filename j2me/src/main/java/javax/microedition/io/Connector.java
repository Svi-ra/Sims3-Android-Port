package javax.microedition.io;

/** The game servers are gone: the network is always unavailable. */
public class Connector {
    public static Connection open(String url) throws java.io.IOException { throw new ConnectionNotFoundException(); }
}
