import javax.microedition.rms.*;
import java.util.*;

/**
 * AppStorage - RMS-backed key/value store + boot log.
 * Used by InstallWizard, Shell, TerminalCanvas, JerMux.
 */
public class AppStorage {

    private static final String RMS_SETTINGS = "JerMuxSettings";
    private static final String RMS_BOOTLOG  = "JerMuxBootLog";
    private static final int    MAX_LOG      = 50;

    // ---- Install flag ---------------------------------------------------

    public static boolean isInstalled() {
        return "1".equals(loadSetting("installed"));
    }

    public static void markInstalled() {
        saveSetting("installed", "1");
    }

    // ---- Settings -------------------------------------------------------

    public static void saveSetting(String key, String value) {
        try {
            RecordStore rs = RecordStore.openRecordStore(RMS_SETTINGS, true);
            // Look for existing
            RecordEnumeration re = rs.enumerateRecords(null, null, false);
            int foundId = -1;
            while (re.hasNextElement()) {
                int id = re.nextRecordId();
                String rec = new String(rs.getRecord(id), "UTF-8");
                int eq = rec.indexOf('=');
                if (eq >= 0 && rec.substring(0, eq).equals(key)) {
                    foundId = id; break;
                }
            }
            byte[] data = (key + "=" + value).getBytes("UTF-8");
            if (foundId >= 0) rs.setRecord(foundId, data, 0, data.length);
            else              rs.addRecord(data, 0, data.length);
            rs.closeRecordStore();
        } catch (Exception e) { /* ignore */ }
    }

    public static String loadSetting(String key) {
        try {
            RecordStore rs = RecordStore.openRecordStore(RMS_SETTINGS, false);
            RecordEnumeration re = rs.enumerateRecords(null, null, false);
            while (re.hasNextElement()) {
                String rec = new String(rs.getRecord(re.nextRecordId()), "UTF-8");
                int eq = rec.indexOf('=');
                if (eq >= 0 && rec.substring(0, eq).equals(key)) {
                    rs.closeRecordStore();
                    return rec.substring(eq + 1);
                }
            }
            rs.closeRecordStore();
        } catch (Exception e) { /* not found */ }
        return null;
    }

    // ---- Boot log -------------------------------------------------------

    public static void logBoot(String level, String msg) {
        try {
            RecordStore rs = RecordStore.openRecordStore(RMS_BOOTLOG, true);
            // Trim if too long
            while (rs.getNumRecords() >= MAX_LOG) {
                RecordEnumeration re = rs.enumerateRecords(null, null, false);
                if (re.hasNextElement()) rs.deleteRecord(re.nextRecordId());
            }
            String entry = "[" + level + "] " + msg;
            byte[] data  = entry.getBytes("UTF-8");
            rs.addRecord(data, 0, data.length);
            rs.closeRecordStore();
        } catch (Exception e) { /* ignore */ }
    }

    public static String readBootLog() {
        StringBuffer sb = new StringBuffer();
        try {
            RecordStore rs = RecordStore.openRecordStore(RMS_BOOTLOG, false);
            RecordEnumeration re = rs.enumerateRecords(null, null, false);
            while (re.hasNextElement())
                sb.append(new String(rs.getRecord(re.nextRecordId()), "UTF-8"))
                  .append('\n');
            rs.closeRecordStore();
        } catch (Exception e) { /* ignore */ }
        return sb.toString().trim();
    }

    public static void clearBootLog() {
        try { RecordStore.deleteRecordStore(RMS_BOOTLOG); } catch (Exception e) {}
    }

    // ---- Time formatters ------------------------------------------------

    public static String formatTime(long millis) {
        long s     = millis / 1000;
        long mins  = s / 60;
        long hours = mins / 60;
        long days  = hours / 24;
        int  year  = (int)(1970 + days / 365);
        long h     = hours % 24;
        long m     = mins  % 60;
        long sec   = s     % 60;
        return year + "-XX-XX " + pad2((int)h) + ":" + pad2((int)m) + ":" + pad2((int)sec);
    }

    public static String formatHMS(long millis) {
        long s    = millis / 1000;
        long mins = s / 60;
        long h    = mins / 60;
        return pad2((int)(h % 24)) + ":" + pad2((int)(mins % 60)) + ":" + pad2((int)(s % 60));
    }

    public static String formatUptime(long ms) {
        long s    = ms / 1000;
        long mins = s / 60;
        long h    = mins / 60;
        long d    = h / 24;
        if (d > 0) return d + " days, " + (h % 24) + "h " + (mins % 60) + "m";
        if (h > 0) return h + ":" + pad2((int)(mins % 60)) + " hour(s)";
        return (mins % 60) + " min(s)";
    }

    private static String pad2(int n) { return n < 10 ? "0" + n : String.valueOf(n); }
}
