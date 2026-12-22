package javax.microedition.media;

import j2me.Phone;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class Manager {
    public static String[] getSupportedContentTypes(String protocol) { return new String[] {"audio/midi", "audio/x-wav"}; }
    public static Player createPlayer(InputStream in, String type) throws IOException, MediaException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        Player p = Phone.host.createPlayer(out.toByteArray(), type);
        if (p == null) throw new MediaException(type);
        return p;
    }
}
