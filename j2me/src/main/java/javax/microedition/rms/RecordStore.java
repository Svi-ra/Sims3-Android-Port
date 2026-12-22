package javax.microedition.rms;

import j2me.Phone;
import java.io.*;
import java.util.*;

/** Record stores: the whole store is one blob in Host storage, rewritten on every change. */
public class RecordStore {
    private static final Map<String, RecordStore> OPEN = new HashMap<>();
    private static final int MAGIC = 0x524D5331; // RMS1
    private final String name;
    private final List<byte[]> records = new ArrayList<>();

    private RecordStore(String name) { this.name = name; }

    public static synchronized RecordStore openRecordStore(String name, boolean create) throws RecordStoreException {
        RecordStore s = OPEN.get(name);
        if (s != null) return s;
        s = new RecordStore(name);
        byte[] data = Phone.host.load(name);
        if (data != null) s.read(data);
        else if (!create) throw new RecordStoreNotFoundException();
        OPEN.put(name, s);
        return s;
    }
    private void read(byte[] data) throws RecordStoreException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            if (in.readInt() != MAGIC) throw new IOException("magic");
            for (int n = in.readInt(); n > 0; n--) { byte[] r = new byte[in.readInt()]; in.readFully(r); records.add(r); }
        } catch (IOException e) {
            Phone.host.log("record store " + name + " is damaged: " + e);
            throw new RecordStoreException();
        }
    }
    private void write() throws RecordStoreException {
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(b);
            out.writeInt(MAGIC);
            out.writeInt(records.size());
            for (byte[] r : records) { out.writeInt(r.length); out.write(r); }
            Phone.host.save(name, b.toByteArray());
        } catch (IOException | RuntimeException e) {
            Phone.host.log("cannot save " + name + ": " + e);
            throw new RecordStoreFullException();
        }
    }
    public void closeRecordStore() {}
    public synchronized int getNumRecords() { return records.size(); }
    public synchronized int addRecord(byte[] b, int off, int len) throws RecordStoreException {
        records.add(b == null ? new byte[0] : Arrays.copyOfRange(b, off, off + len));
        write();
        return records.size();
    }
    /** MIDP: an empty record is returned as null. */
    public synchronized byte[] getRecord(int id) throws RecordStoreException {
        if (id < 1 || id > records.size()) throw new RecordStoreException();
        byte[] b = records.get(id - 1);
        return b.length == 0 ? null : b.clone();
    }
    public synchronized void setRecord(int id, byte[] b, int off, int len) throws RecordStoreException {
        if (id < 1 || id > records.size()) throw new RecordStoreException();
        records.set(id - 1, Arrays.copyOfRange(b, off, off + len));
        write();
    }
}
