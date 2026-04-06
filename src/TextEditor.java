import javax.microedition.lcdui.*;
import javax.microedition.rms.*;

/**
 * TextEditor
 * A simple full-screen text editor using J2ME TextBox.
 * Backed by RecordStore so files persist across sessions.
 */
public class TextEditor extends TextBox {

    private String   filename;
    private RecordStore rs;

    private static final String STORE = "JerMuxEditor";

    public TextEditor(String content, String filename) {
        super("Edit: " + filename, content, 4096, TextField.ANY);
        this.filename = filename;
        try {
            rs = RecordStore.openRecordStore(STORE, true);
        } catch (Exception e) { /* continue without persistence */ }
    }

    public String getFilename() { return filename; }

    /** Save current text back to the virtual filesystem via RecordStore. */
    public void save() {
        String content = getString();
        if (rs == null) return;
        try {
            byte[] key  = ("file=" + filename).getBytes("UTF-8");
            byte[] data = content.getBytes("UTF-8");
            byte[] rec  = new byte[key.length + 1 + data.length];
            System.arraycopy(key,  0, rec, 0,             key.length);
            rec[key.length] = '\n';
            System.arraycopy(data, 0, rec, key.length + 1, data.length);

            // Update existing or add new
            RecordEnumeration re = rs.enumerateRecords(null, null, false);
            int foundId = -1;
            while (re.hasNextElement()) {
                int id = re.nextRecordId();
                byte[] existing = rs.getRecord(id);
                if (startsWith(existing, key)) { foundId = id; break; }
            }
            if (foundId >= 0) rs.setRecord(foundId, rec, 0, rec.length);
            else              rs.addRecord(rec, 0, rec.length);
        } catch (Exception e) { /* ignore */ }
    }

    /** Load a file from the editor's RecordStore. Returns null if not found. */
    public static String load(String filename) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(STORE, false);
            byte[] key = ("file=" + filename).getBytes("UTF-8");
            RecordEnumeration re = rs.enumerateRecords(null, null, false);
            while (re.hasNextElement()) {
                int id = re.nextRecordId();
                byte[] rec = rs.getRecord(id);
                if (startsWith(rec, key)) {
                    int start = key.length + 1;
                    return new String(rec, start, rec.length - start, "UTF-8");
                }
            }
        } catch (Exception e) { /* not found */ }
        finally {
            if (rs != null) try { rs.closeRecordStore(); } catch (Exception e2) {}
        }
        return null;
    }

    private static boolean startsWith(byte[] arr, byte[] prefix) {
        if (arr.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++)
            if (arr[i] != prefix[i]) return false;
        return true;
    }
}
