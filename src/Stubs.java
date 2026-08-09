import java.util.*;
import javax.microedition.io.*;
import javax.microedition.lcdui.*;
import java.io.*;

// ============================================================
// AppManager - installed-app registry (simplified)
// ============================================================
class AppManager {
    private Vector apps = new Vector();

    public AppManager() {
        addDefaultApp("calculator", "1.0", "jermer");
        addDefaultApp("notepad", "1.0", "sh");
    }

    private void addDefaultApp(String name, String version, String lang) {
        AppEntry e = new AppEntry();
        e.name        = name;
        e.version     = version;
        e.author      = "system";
        e.lang        = lang;
        e.entryPoint  = "/bin/" + name;
        e.path        = "/bin/" + name;
        e.description = "(default app)";
        e.canvasMode  = false;
        apps.addElement(e);
    }

    public void scanApps() {}

    public int    getAppCount() { return apps.size(); }
    public Vector getAppList()  { return apps; }

    public String listApps() {
        if (apps.size() == 0) return "(no apps installed)";
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < apps.size(); i++) {
            AppEntry a = (AppEntry) apps.elementAt(i);
            sb.append("  ").append(a.name)
              .append(" [").append(a.lang).append("]\n");
        }
        return sb.toString().trim();
    }

    public AppEntry findApp(String name) {
        for (int i = 0; i < apps.size(); i++) {
            AppEntry a = (AppEntry) apps.elementAt(i);
            if (a.name.equals(name) || a.name.startsWith(name)) return a;
        }
        return null;
    }

    public String installScript(String filePath, String appName) {
        AppEntry e = new AppEntry();
        e.name        = appName;
        e.version     = "1.0";
        e.author      = "user";
        e.lang        = "sh";
        e.entryPoint  = filePath;
        e.path        = filePath;
        e.description = "(user script)";
        e.canvasMode  = false;
        apps.addElement(e);
        return "Installed: " + appName;
    }

    public String launchApp(AppEntry app) {
        return "(launched: " + app.name + ")";
    }

    public static class AppEntry {
        public String  name, version, author, lang, entryPoint, path, description;
        public boolean canvasMode;
    }
}

// ============================================================
// AITerminal - AI query stub
// ============================================================
class AITerminal {
    public interface AICallback { void onResult(String response); }

    private String proxy;
    private Vector history = new Vector();

    public AITerminal(String proxy) { this.proxy = proxy; }

    public void askAsync(final String question, final AICallback cb) {
        new Thread() {
            public void run() { cb.onResult(ask(question)); }
        }.start();
    }

    private String ask(String question) {
        try {
            // v1.4: proxy IS the full endpoint:
            //   http://api-dl-j2meuploader.ndukadavid70.workers.dev/api/ai/chatgpt?text=
            // Just append URL-encoded question directly.
            String url = proxy + urlEncode(question);
            HttpConnection conn = (HttpConnection) Connector.open(url);
            conn.setRequestMethod(HttpConnection.GET);
            conn.setRequestProperty("User-Agent", "JerMux/1.5");
            int code = conn.getResponseCode();
            if (code == 200) {
                InputStream in = conn.openInputStream();
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                byte[] buf = new byte[512]; int n;
                while ((n = in.read(buf)) != -1) baos.write(buf, 0, n);
                in.close(); conn.close();
                history.addElement("Q: " + question);
                String resp = new String(baos.toByteArray(), "UTF-8").trim();
                // Try to extract "response" field if JSON returned
                resp = extractAIResponse(resp);
                history.addElement("A: " + resp);
                return resp;
            }
            conn.close();
        } catch (Exception e) { /* fall through */ }
        return "(AI unavailable: check network)";
    }

    /**
     * Lightweight JSON field extractor for the AI response.
     * Handles: {"response":"..."}  or  {"text":"..."}  or raw text.
     */
    private String extractAIResponse(String raw) {
        if (raw == null || raw.length() == 0) return "(empty)";
        // Try "response" key
        String r = jsonStr(raw, "response");
        if (r != null) return r;
        // Try "text" key
        r = jsonStr(raw, "text");
        if (r != null) return r;
        // Try "answer" key
        r = jsonStr(raw, "answer");
        if (r != null) return r;
        // Return raw if not JSON or no known key
        return raw.length() > 500 ? raw.substring(0, 500) + "..." : raw;
    }

    private String jsonStr(String json, String key) {
        String search = "\"" + key + "\"";
        int idx = json.indexOf(search);
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + search.length());
        if (colon < 0) return null;
        int q1 = json.indexOf('"', colon + 1);
        if (q1 < 0) return null;
        int q2 = q1 + 1;
        while (q2 < json.length()) {
            if (json.charAt(q2) == '"' && json.charAt(q2-1) != '\\') break;
            q2++;
        }
        if (q2 >= json.length()) return null;
        return json.substring(q1 + 1, q2);
    }

    public void   reset()      { history.removeAllElements(); }
    public String getHistory() {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < history.size(); i++)
            sb.append(history.elementAt(i)).append('\n');
        return sb.toString().trim();
    }

    private String urlEncode(String s) {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c>='a'&&c<='z')||(c>='A'&&c<='Z')||
                (c>='0'&&c<='9')||c=='-'||c=='_'||c=='.'||c=='~') {
                sb.append(c);
            } else {
                sb.append('%');
                int v = (int) c;
                sb.append("0123456789ABCDEF".charAt((v >> 4) & 0xf));
                sb.append("0123456789ABCDEF".charAt(v & 0xf));
            }
        }
        return sb.toString();
    }
}

// ============================================================
// ThemeManager - color themes
// ============================================================
class ThemeManager {
    public int BG, FG, PROMPT, ACCENT, HEADER, INPUT_BG, CURSOR,
               ERROR, WARNING, GREY, SCROLLBAR, DIR_COLOR;
    public String name;

    private static ThemeManager instance;

    public static ThemeManager getInstance() {
        if (instance == null) {
            instance = new ThemeManager();
            instance.applyBuiltin(0);
        }
        return instance;
    }

    public void applyBuiltin(int idx) {
        switch (idx % 3) {
            case 0:
                BG=0x000000; FG=0x00FF00; PROMPT=0x00FF00; ACCENT=0x00BFFF;
                HEADER=0x001100; INPUT_BG=0x001800; CURSOR=0x00FF00;
                ERROR=0xFF4444; WARNING=0xFFAA00; GREY=0x666666;
                SCROLLBAR=0x004400; DIR_COLOR=0x00BFFF; name="classic"; break;
            case 1:
                BG=0x0A0600; FG=0xFFAA00; PROMPT=0xFFCC00; ACCENT=0xFF8800;
                HEADER=0x1A0F00; INPUT_BG=0x100800; CURSOR=0xFFCC00;
                ERROR=0xFF2222; WARNING=0xFFFF00; GREY=0x665533;
                SCROLLBAR=0x331A00; DIR_COLOR=0xFF8800; name="amber"; break;
            case 2:
                BG=0x000D1A; FG=0xE6EDF3; PROMPT=0x00BFFF; ACCENT=0x0078D4;
                HEADER=0x0D1117; INPUT_BG=0x0A1020; CURSOR=0x0078D4;
                ERROR=0xFF7B72; WARNING=0xFFD700; GREY=0x6E7681;
                SCROLLBAR=0x1C2128; DIR_COLOR=0xFFD700; name="hacker"; break;
        }
    }

    public String listThemes() {
        return "Themes:\n  0  classic  (green/black)\n" +
               "  1  amber   (retro amber)\n  2  hacker  (blue/dark)\n" +
               "Usage: theme <N>";
    }

    public String applyFromFile(String content) {
        String[] lines = JerMux.split(content, '\n');
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("#") || line.length() == 0) continue;
            int eq = line.indexOf('=');
            if (eq < 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            try {
                int color = (int) Long.parseLong(
                    v.startsWith("0x") ? v.substring(2) : v, 16);
                if      (k.equals("BG"))     BG     = color;
                else if (k.equals("FG"))     FG     = color;
                else if (k.equals("PROMPT")) PROMPT = color;
                else if (k.equals("ACCENT")) ACCENT = color;
                else if (k.equals("ERROR"))  ERROR  = color;
            } catch (Exception e) { /* ignore */ }
        }
        name = "custom";
        return "Theme applied from file.";
    }

    public String exportTheme() {
        return "# JER MUX theme\nBG=0x"    + hex(BG)      +
               "\nFG=0x"    + hex(FG)      + "\nPROMPT=0x" + hex(PROMPT) +
               "\nACCENT=0x"+ hex(ACCENT)  + "\nERROR=0x"  + hex(ERROR)  +
               "\nWARNING=0x"+ hex(WARNING) + "\nGREY=0x"   + hex(GREY)   + "\n";
    }

    private String hex(int c) {
        String h = Integer.toHexString(c & 0xFFFFFF);
        while (h.length() < 6) h = "0" + h;
        return h.toUpperCase();
    }

    public static int blendColor(int c1, int c2, int alpha) {
        int r = ((c1>>16&0xFF)*alpha + (c2>>16&0xFF)*(100-alpha)) / 100;
        int g = ((c1>> 8&0xFF)*alpha + (c2>> 8&0xFF)*(100-alpha)) / 100;
        int b = ((c1    &0xFF)*alpha + (c2    &0xFF)*(100-alpha)) / 100;
        return (r<<16)|(g<<8)|b;
    }
}

// ============================================================
// ScriptEngine - multi-language runner stub
// ============================================================
class ScriptEngine {

    public ScriptEngine() {}

    public String runSh(String src, String name) {
        if (src == null) return "";
        return "(Shell script executed: " + name + ")";
    }

    public String runLua(String src, String name) {
        if (src == null) return "";
        StringBuffer out = new StringBuffer();
        String[] lines = JerMux.split(src, '\n');
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("--") || line.length() == 0) continue;
            if (line.startsWith("print(") && line.endsWith(")")) {
                String arg = line.substring(6, line.length() - 1).trim();
                if (arg.startsWith("\"") || arg.startsWith("'"))
                    arg = arg.substring(1, arg.length() - 1);
                out.append(arg).append('\n');
            }
        }
        return out.toString().trim().length() > 0
            ? out.toString().trim()
            : "(Lua script ran: " + name + ")";
    }

    public String runBsh(String src, String name) { return runSh(src, name); }
    public String run(String path) { return "(Script execution: " + path + ")"; }
}

// ============================================================
// NetworkTask - HTTP get/post/ping/download
// ============================================================
class NetworkTask {

    public static String httpGetSync(String url) {
        try {
            HttpConnection conn = (HttpConnection) Connector.open(url);
            conn.setRequestMethod(HttpConnection.GET);
            conn.setRequestProperty("User-Agent", "JerMux/" + JerMux.VERSION);
            int code = conn.getResponseCode();
            InputStream in = conn.openInputStream();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[512]; int n;
            while ((n = in.read(buf)) != -1) baos.write(buf, 0, n);
            in.close(); conn.close();
            return "HTTP " + code + "\n" + new String(baos.toByteArray(), "UTF-8");
        } catch (Exception e) { return "curl: error: " + e.getMessage(); }
    }

    public static String httpPostSync(String url, String data) {
        try {
            HttpConnection conn = (HttpConnection) Connector.open(url);
            conn.setRequestMethod(HttpConnection.POST);
            conn.setRequestProperty("Content-Type",
                "application/x-www-form-urlencoded");
            conn.setRequestProperty("User-Agent", "JerMux/" + JerMux.VERSION);
            byte[] postBytes = data.getBytes("UTF-8");
            conn.setRequestProperty("Content-Length",
                String.valueOf(postBytes.length));
            OutputStream os = conn.openOutputStream();
            os.write(postBytes); os.close();
            int code = conn.getResponseCode();
            InputStream in = conn.openInputStream();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[512]; int n;
            while ((n = in.read(buf)) != -1) baos.write(buf, 0, n);
            in.close(); conn.close();
            return "HTTP " + code + "\n" + new String(baos.toByteArray(), "UTF-8");
        } catch (Exception e) { return "curl: post error: " + e.getMessage(); }
    }

    public static String pingHost(String host, int count) {
        StringBuffer sb = new StringBuffer("PING ").append(host).append("\n");
        for (int i = 0; i < count; i++) {
            long t = System.currentTimeMillis();
            try {
                HttpConnection c = (HttpConnection)
                    Connector.open("http://" + host + "/");
                c.setRequestMethod(HttpConnection.HEAD);
                c.getResponseCode();
                long rtt = System.currentTimeMillis() - t;
                c.close();
                sb.append("Reply from ").append(host)
                  .append(": time=").append(rtt).append("ms\n");
            } catch (Exception e) {
                sb.append("Request timeout for ").append(host).append("\n");
            }
        }
        return sb.toString().trim();
    }

    public static String downloadToFS(String url) {
        try {
            HttpConnection conn = (HttpConnection) Connector.open(url);
            conn.setRequestMethod(HttpConnection.GET);
            int code = conn.getResponseCode();
            if (code != 200) { conn.close(); return "wget: HTTP " + code; }
            String filename = url;
            int sl = filename.lastIndexOf('/');
            if (sl >= 0) filename = filename.substring(sl + 1);
            if (filename.length() == 0) filename = "index.html";
            InputStream in = conn.openInputStream();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[512]; int n;
            while ((n = in.read(buf)) != -1) baos.write(buf, 0, n);
            in.close(); conn.close();
            return "Downloaded: " + filename + " (" + baos.size() + " bytes)";
        } catch (Exception e) { return "wget: error: " + e.getMessage(); }
    }
}

// ============================================================
// JSR75Storage - JSR-75 FileConnection helper
// ============================================================
class JSR75Storage {
    private static String installRoot = null;

    public static void   setInstallRoot(String r) { installRoot = r; }
    public static String getInstallRoot()          { return installRoot; }

    public static boolean isAvailable() {
        try {
            Class.forName("javax.microedition.io.file.FileConnection");
            return true;
        } catch (Exception e) { return false; }
    }

    public static String[] listRoots() {
        try {
            java.util.Enumeration e =
                javax.microedition.io.file.FileSystemRegistry.listRoots();
            Vector v = new Vector();
            while (e.hasMoreElements()) {
                String root = (String) e.nextElement();
                if (!root.startsWith("file:")) root = "file:///" + root;
                v.addElement(root);
            }
            String[] arr = new String[v.size()];
            for (int i = 0; i < v.size(); i++) arr[i] = (String) v.elementAt(i);
            return arr;
        } catch (Exception e) { return new String[0]; }
    }

    public static long getAvailableSpace(String root) {
        try {
            javax.microedition.io.file.FileConnection fc =
                (javax.microedition.io.file.FileConnection)
                Connector.open(root, Connector.READ);
            long space = fc.availableSize(); fc.close(); return space;
        } catch (Exception e) { return -1; }
    }

    public static boolean exists(String url) {
        try {
            javax.microedition.io.file.FileConnection fc =
                (javax.microedition.io.file.FileConnection)
                Connector.open(url, Connector.READ);
            boolean ex = fc.exists(); fc.close(); return ex;
        } catch (Exception e) { return false; }
    }

    public static String mkdirs(String url) {
        try {
            javax.microedition.io.file.FileConnection fc =
                (javax.microedition.io.file.FileConnection)
                Connector.open(url, Connector.READ_WRITE);
            if (!fc.exists()) fc.mkdir(); fc.close(); return null;
        } catch (Exception e) { return e.getMessage(); }
    }

    public static String readTextFile(String url) {
        try {
            javax.microedition.io.file.FileConnection fc =
                (javax.microedition.io.file.FileConnection)
                Connector.open(url, Connector.READ);
            if (!fc.exists()) { fc.close(); return null; }
            InputStream is = fc.openInputStream();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[512]; int n;
            while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
            is.close(); fc.close();
            return new String(baos.toByteArray(), "UTF-8");
        } catch (Exception e) { return null; }
    }

    public static String writeFile(String url, String content) {
        try {
            javax.microedition.io.file.FileConnection fc =
                (javax.microedition.io.file.FileConnection)
                Connector.open(url, Connector.READ_WRITE);
            if (!fc.exists()) fc.create(); else fc.truncate(0);
            OutputStream os = fc.openOutputStream();
            byte[] bytes = content.getBytes("UTF-8");
            os.write(bytes); os.flush(); os.close(); fc.close();
            return null;
        } catch (Exception e) { return e.getMessage(); }
    }

    public static String getStatus() {
        if (!isAvailable()) return "JSR-75: Not available on this device.";
        String[] roots = listRoots();
        StringBuffer sb = new StringBuffer("JSR-75: Available\nRoots:\n");
        for (int i = 0; i < roots.length; i++) {
            long free = getAvailableSpace(roots[i]);
            sb.append("  ").append(roots[i]);
            if (free >= 0) sb.append(" (").append(free/1024).append(" KB free)");
            sb.append('\n');
        }
        if (installRoot != null) sb.append("Install: ").append(installRoot);
        return sb.toString().trim();
    }

    public static String getRootsInfo()                         { return getStatus(); }
    public static String installToPath(String url, String user) {
        return "(install from " + url + " for " + user + " -- not implemented)";
    }
}

// ============================================================
// JermerCanvas - Graphical canvas for JERMER v1.5
// Full pixel-buffer canvas for Nokia S40 / MIDP 2.0
// ============================================================
class JermerCanvas extends Canvas {

    // --------------------------------------------------------
    // Font bitmap 5x7 — ASCII 32..126
    // Each char = 5 columns of 7 bits (bit0 = top row)
    // --------------------------------------------------------
    private static final byte[][] FONT = {
        {0x00,0x00,0x00,0x00,0x00}, // 32 SPACE
        {0x00,0x00,0x5F,0x00,0x00}, // 33 !
        {0x00,0x07,0x00,0x07,0x00}, // 34 "
        {0x14,0x7F,0x14,0x7F,0x14}, // 35 #
        {0x24,0x2A,0x7F,0x2A,0x12}, // 36 $
        {0x23,0x13,0x08,0x64,0x62}, // 37 %
        {0x36,0x49,0x55,0x22,0x50}, // 38 &
        {0x00,0x05,0x03,0x00,0x00}, // 39 '
        {0x00,0x1C,0x22,0x41,0x00}, // 40 (
        {0x00,0x41,0x22,0x1C,0x00}, // 41 )
        {0x14,0x08,0x3E,0x08,0x14}, // 42 *
        {0x08,0x08,0x3E,0x08,0x08}, // 43 +
        {0x00,0x50,0x30,0x00,0x00}, // 44 ,
        {0x08,0x08,0x08,0x08,0x08}, // 45 -
        {0x00,0x60,0x60,0x00,0x00}, // 46 .
        {0x20,0x10,0x08,0x04,0x02}, // 47 /
        {0x3E,0x51,0x49,0x45,0x3E}, // 48 0
        {0x00,0x42,0x7F,0x40,0x00}, // 49 1
        {0x42,0x61,0x51,0x49,0x46}, // 50 2
        {0x21,0x41,0x45,0x4B,0x31}, // 51 3
        {0x18,0x14,0x12,0x7F,0x10}, // 52 4
        {0x27,0x45,0x45,0x45,0x39}, // 53 5
        {0x3C,0x4A,0x49,0x49,0x30}, // 54 6
        {0x01,0x71,0x09,0x05,0x03}, // 55 7
        {0x36,0x49,0x49,0x49,0x36}, // 56 8
        {0x06,0x49,0x49,0x29,0x1E}, // 57 9
        {0x00,0x36,0x36,0x00,0x00}, // 58 :
        {0x00,0x56,0x36,0x00,0x00}, // 59 ;
        {0x08,0x14,0x22,0x41,0x00}, // 60 <
        {0x14,0x14,0x14,0x14,0x14}, // 61 =
        {0x00,0x41,0x22,0x14,0x08}, // 62 >
        {0x02,0x01,0x51,0x09,0x06}, // 63 ?
        {0x32,0x49,0x79,0x41,0x3E}, // 64 @
        {0x7E,0x11,0x11,0x11,0x7E}, // 65 A
        {0x7F,0x49,0x49,0x49,0x36}, // 66 B
        {0x3E,0x41,0x41,0x41,0x22}, // 67 C
        {0x7F,0x41,0x41,0x22,0x1C}, // 68 D
        {0x7F,0x49,0x49,0x49,0x41}, // 69 E
        {0x7F,0x09,0x09,0x09,0x01}, // 70 F
        {0x3E,0x41,0x49,0x49,0x7A}, // 71 G
        {0x7F,0x08,0x08,0x08,0x7F}, // 72 H
        {0x00,0x41,0x7F,0x41,0x00}, // 73 I
        {0x20,0x40,0x41,0x3F,0x01}, // 74 J
        {0x7F,0x08,0x14,0x22,0x41}, // 75 K
        {0x7F,0x40,0x40,0x40,0x40}, // 76 L
        {0x7F,0x02,0x0C,0x02,0x7F}, // 77 M
        {0x7F,0x04,0x08,0x10,0x7F}, // 78 N
        {0x3E,0x41,0x41,0x41,0x3E}, // 79 O
        {0x7F,0x09,0x09,0x09,0x06}, // 80 P
        {0x3E,0x41,0x51,0x21,0x5E}, // 81 Q
        {0x7F,0x09,0x19,0x29,0x46}, // 82 R
        {0x46,0x49,0x49,0x49,0x31}, // 83 S
        {0x01,0x01,0x7F,0x01,0x01}, // 84 T
        {0x3F,0x40,0x40,0x40,0x3F}, // 85 U
        {0x1F,0x20,0x40,0x20,0x1F}, // 86 V
        {0x3F,0x40,0x38,0x40,0x3F}, // 87 W
        {0x63,0x14,0x08,0x14,0x63}, // 88 X
        {0x07,0x08,0x70,0x08,0x07}, // 89 Y
        {0x61,0x51,0x49,0x45,0x43}, // 90 Z
        {0x00,0x7F,0x41,0x41,0x00}, // 91 [
        {0x02,0x04,0x08,0x10,0x20}, // 92 backslash
        {0x00,0x41,0x41,0x7F,0x00}, // 93 ]
        {0x04,0x02,0x01,0x02,0x04}, // 94 ^
        {0x40,0x40,0x40,0x40,0x40}, // 95 _
        {0x00,0x01,0x02,0x04,0x00}, // 96 `
        {0x20,0x54,0x54,0x54,0x78}, // 97  a
        {0x7F,0x48,0x44,0x44,0x38}, // 98  b
        {0x38,0x44,0x44,0x44,0x20}, // 99  c
        {0x38,0x44,0x44,0x48,0x7F}, // 100 d
        {0x38,0x54,0x54,0x54,0x18}, // 101 e
        {0x08,0x7E,0x09,0x01,0x02}, // 102 f
        {0x0C,0x52,0x52,0x52,0x3E}, // 103 g
        {0x7F,0x08,0x04,0x04,0x78}, // 104 h
        {0x00,0x44,0x7D,0x40,0x00}, // 105 i
        {0x20,0x40,0x44,0x3D,0x00}, // 106 j
        {0x7F,0x10,0x28,0x44,0x00}, // 107 k
        {0x00,0x41,0x7F,0x40,0x00}, // 108 l
        {0x7C,0x04,0x18,0x04,0x78}, // 109 m
        {0x7C,0x08,0x04,0x04,0x78}, // 110 n
        {0x38,0x44,0x44,0x44,0x38}, // 111 o
        {0x7C,0x14,0x14,0x14,0x08}, // 112 p
        {0x08,0x14,0x14,0x18,0x7C}, // 113 q
        {0x7C,0x08,0x04,0x04,0x08}, // 114 r
        {0x48,0x54,0x54,0x54,0x20}, // 115 s
        {0x04,0x3F,0x44,0x40,0x20}, // 116 t
        {0x3C,0x40,0x40,0x20,0x7C}, // 117 u
        {0x1C,0x20,0x40,0x20,0x1C}, // 118 v
        {0x3C,0x40,0x30,0x40,0x3C}, // 119 w
        {0x44,0x28,0x10,0x28,0x44}, // 120 x
        {0x0C,0x50,0x50,0x50,0x3C}, // 121 y
        {0x44,0x64,0x54,0x4C,0x44}, // 122 z
        {0x00,0x08,0x36,0x41,0x00}, // 123 {
        {0x00,0x00,0x7F,0x00,0x00}, // 124 |
        {0x00,0x41,0x36,0x08,0x00}, // 125 }
        {0x10,0x08,0x08,0x10,0x08}, // 126 ~
    };

    // --------------------------------------------------------
    // State
    // --------------------------------------------------------
    private int[]   pixels;
    private int     width, height;
    private int     currentColor = 0x00FF00;  // default green
    private int     bgColor      = 0x000000;  // default black
    private int     lastKey      = 0;   // 0 = no key pressed (was -1 = KEY_UP, caused spurious input)
    private boolean keyReady     = false;
    private Object  mux;  // JerMux reference (typed as Object to avoid circular)

    // ---- v1.5 Game Engine reference --------------------------
    private JerMuxGameEngine gameEngine;

    // ---- v1.5 Timer support ----------------------------------
    // Timers: id -> fire-time in ms (index 0..9)
    private static final int MAX_TIMERS = 10;
    private long[]    timerFireAt = new long[MAX_TIMERS];
    private boolean[] timerActive = new boolean[MAX_TIMERS];

    // --------------------------------------------------------
    // Constructor
    // --------------------------------------------------------
    public JermerCanvas(Object muxRef) {
        mux = muxRef;
        setFullScreenMode(true);
        width  = getWidth();
        height = getHeight();
        // Guard: minimum size
        if (width  <= 0) width  = 128;
        if (height <= 0) height = 128;
        pixels = new int[width * height];
        // Fill black
        for (int i = 0; i < pixels.length; i++) pixels[i] = 0xFF000000;
    }

    // --------------------------------------------------------
    // Core paint — flush pixel buffer to screen
    // --------------------------------------------------------
    protected void paint(Graphics g) {
        g.drawRGB(pixels, 0, width, 0, 0, width, height, false);
    }

    // --------------------------------------------------------
    // Keyboard
    // --------------------------------------------------------
    /** Set game engine reference — enables v1.5 native input routing */
    public void setGameEngine(JerMuxGameEngine engine) {
        this.gameEngine = engine;
    }

    protected synchronized void keyPressed(int keyCode) {
        lastKey  = keyCode;
        keyReady = true;
        if (gameEngine != null) gameEngine.onKeyEvent(keyCode, true);
        notifyAll();
    }

    protected synchronized void keyReleased(int keyCode) {
        if (gameEngine != null) gameEngine.onKeyEvent(keyCode, false);
    }

    // MIDP 2.0 pointer events (touch/stylus)
    protected void pointerPressed(int x, int y) {
        if (gameEngine != null) gameEngine.onPointerEvent(x, y, true);
    }

    protected void pointerDragged(int x, int y) {
        if (gameEngine != null) gameEngine.onPointerEvent(x, y, false);
    }

    protected void pointerReleased(int x, int y) {
        if (gameEngine != null) gameEngine.onPointerEvent(x, y, false);
    }

    // ---- Timer support (v1.4 ontimer / v1.5 game ticks) -----

    /** Set timer id to fire after delayMs milliseconds */
    public void setTimer(int id, int delayMs) {
        if (id < 0 || id >= MAX_TIMERS) return;
        timerFireAt[id] = System.currentTimeMillis() + delayMs;
        timerActive[id] = true;
    }

    /** Returns true (and resets) if timer id has fired */
    public boolean isTimerFired(int id) {
        if (id < 0 || id >= MAX_TIMERS || !timerActive[id]) return false;
        if (System.currentTimeMillis() >= timerFireAt[id]) {
            timerActive[id] = false;
            return true;
        }
        return false;
    }

    // --------------------------------------------------------
    // setPixel — with clipping
    // --------------------------------------------------------
    public void setPixel(int x, int y, int color) {
        if (x < 0 || x >= width || y < 0 || y >= height) return;
        pixels[y * width + x] = 0xFF000000 | (color & 0xFFFFFF);
    }

    // --------------------------------------------------------
    // setPixel with explicit alpha (internal use)
    // --------------------------------------------------------
    private void plot(int x, int y) {
        setPixel(x, y, currentColor);
    }

    // --------------------------------------------------------
    // drawLine — Bresenham (all 8 octants)
    // --------------------------------------------------------
    public void drawLine(int x1, int y1, int x2, int y2, int color) {
        int savedColor = currentColor;
        currentColor = color;
        int dx =  Math.abs(x2 - x1);
        int dy =  Math.abs(y2 - y1);
        int sx = (x1 < x2) ? 1 : -1;
        int sy = (y1 < y2) ? 1 : -1;
        int err = dx - dy;
        while (true) {
            plot(x1, y1);
            if (x1 == x2 && y1 == y2) break;
            int e2 = err << 1;
            if (e2 > -dy) { err -= dy; x1 += sx; }
            if (e2 <  dx) { err += dx; y1 += sy; }
        }
        currentColor = savedColor;
    }

    // --------------------------------------------------------
    // drawRect — hollow rectangle
    // --------------------------------------------------------
    public void drawRect(int x, int y, int w, int h, int color) {
        drawLine(x,         y,         x + w - 1, y,         color);
        drawLine(x + w - 1, y,         x + w - 1, y + h - 1, color);
        drawLine(x,         y + h - 1, x + w - 1, y + h - 1, color);
        drawLine(x,         y,         x,         y + h - 1, color);
    }

    // --------------------------------------------------------
    // fillRect — solid rectangle
    // --------------------------------------------------------
    public void fillRect(int x, int y, int w, int h, int color) {
        int x2 = x + w;
        int y2 = y + h;
        for (int row = y; row < y2; row++)
            for (int col = x; col < x2; col++)
                setPixel(col, row, color);
    }

    // --------------------------------------------------------
    // circle — Midpoint circle (hollow, 8 octants)
    // --------------------------------------------------------
    public void circle(int cx, int cy, int r, int color) {
        int x = 0, y = r;
        int d = 3 - 2 * r;
        plotCirclePoints(cx, cy, x, y, color);
        while (y >= x) {
            x++;
            if (d > 0) { y--; d = d + 4*(x-y) + 10; }
            else         {      d = d + 4*x + 6;      }
            plotCirclePoints(cx, cy, x, y, color);
        }
    }

    private void plotCirclePoints(int cx, int cy, int x, int y, int color) {
        setPixel(cx+x, cy+y, color); setPixel(cx-x, cy+y, color);
        setPixel(cx+x, cy-y, color); setPixel(cx-x, cy-y, color);
        setPixel(cx+y, cy+x, color); setPixel(cx-y, cy+x, color);
        setPixel(cx+y, cy-x, color); setPixel(cx-y, cy-x, color);
    }

    // --------------------------------------------------------
    // fillCircle — scanline fill using midpoint
    // --------------------------------------------------------
    public void fillCircle(int cx, int cy, int r, int color) {
        int x = 0, y = r;
        int d = 3 - 2 * r;
        fillCircleScanlines(cx, cy, x, y, color);
        while (y >= x) {
            x++;
            if (d > 0) { y--; d = d + 4*(x-y) + 10; }
            else         {      d = d + 4*x + 6;      }
            fillCircleScanlines(cx, cy, x, y, color);
        }
    }

    private void fillCircleScanlines(int cx, int cy, int x, int y, int color) {
        // Horizontal spans for all 4 quadrant pairs
        hLine(cx - x, cx + x, cy + y, color);
        hLine(cx - x, cx + x, cy - y, color);
        hLine(cx - y, cx + y, cy + x, color);
        hLine(cx - y, cx + y, cy - x, color);
    }

    private void hLine(int x1, int x2, int y, int color) {
        if (x1 > x2) { int t = x1; x1 = x2; x2 = t; }
        for (int x = x1; x <= x2; x++) setPixel(x, y, color);
    }

    // --------------------------------------------------------
    // drawText — 5x7 bitmap font, 1px spacing
    // --------------------------------------------------------
    public void drawText(int x, int y, String text, int color) {
        if (text == null) return;
        int cx = x;
        for (int i = 0; i < text.length(); i++) {
            int ch = (int) text.charAt(i);
            if (ch >= 32 && ch <= 126) {
                byte[] glyph = FONT[ch - 32];
                for (int col = 0; col < 5; col++) {
                    int bits = glyph[col] & 0xFF;
                    for (int row = 0; row < 7; row++) {
                        if ((bits & (1 << row)) != 0)
                            setPixel(cx + col, y + row, color);
                    }
                }
            }
            cx += 6; // 5 cols + 1 spacing
        }
    }

    // --------------------------------------------------------
    // Color helpers (called by interpreter opcodes)
    // --------------------------------------------------------
    public void setColor(int r, int g, int b) {
        currentColor = ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public void setBg(int r, int g, int b) {
        bgColor = ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public void clearScreen() {
        fillRect(0, 0, width, height, bgColor);
    }

    // --------------------------------------------------------
    // Size accessors
    // --------------------------------------------------------
    public int getwidth()  { return width;  }
    public int getheight() { return height; }

    // --------------------------------------------------------
    // Key input
    // --------------------------------------------------------
    public int getkey() {
        int k = lastKey;
        lastKey  = 0;
        keyReady = false;
        return k;
    }

    public synchronized int waitkey() {
        keyReady = false;
        while (!keyReady) {
            try { wait(500); } catch (InterruptedException e) { break; }
        }
        int k = lastKey;
        lastKey  = 0;
        keyReady = false;
        return k;
    }

    // --------------------------------------------------------
    // refresh — flush pixel buffer to display
    // --------------------------------------------------------
    public void refresh() {
        repaint();
        serviceRepaints();
    }

    // --------------------------------------------------------
    // goBack — restore shell screen
    // --------------------------------------------------------
    public void goBack() {
        try {
            // Direct cast — avoids java.lang.reflect (not in CLDC 1.1)
            if (mux instanceof JerMux) {
                JerMux j = (JerMux) mux;
                j.display.setCurrent(j.mainScreen);
            }
        } catch (Exception e) { /* ignore on devices without display access */ }
    }

    // --------------------------------------------------------
    // setCanvasVisible — show/hide canvas via display
    // (MIDP Canvas has no setVisible; we switch display here)
    // --------------------------------------------------------
    public void setCanvasVisible(boolean on) {
        try {
            if (mux instanceof JerMux) {
                JerMux j = (JerMux) mux;
                if (on) j.display.setCurrent(this);
                else    j.display.setCurrent(j.mainScreen);
            }
        } catch (Exception e) {}
    }

    // --------------------------------------------------------
    // currentColor-using wrappers (called by JermerCompiler)
    // These delegate to the full-signature methods using the
    // stored currentColor so the compiler need not pass color.
    // --------------------------------------------------------
    public void drawRectC(int x, int y, int w, int h) {
        drawRect(x, y, w, h, currentColor);
    }

    public void fillRectC(int x, int y, int w, int h) {
        fillRect(x, y, w, h, currentColor);
    }

    public void drawTextC(int x, int y, String text) {
        drawText(x, y, text, currentColor);
    }

    public void drawLineC(int x1, int y1, int x2, int y2) {
        drawLine(x1, y1, x2, y2, currentColor);
    }

    public void setPixelC(int x, int y) {
        setPixel(x, y, currentColor);
    }

    /** circleC — hollow or filled, using currentColor */
    public void circleC(int cx, int cy, int r, boolean filled) {
        if (filled) fillCircle(cx, cy, r, currentColor);
        else        circle(cx, cy, r, currentColor);
    }

    // --------------------------------------------------------
    // drawImage — real ARGB blit (replaces the old opaque-only placeholder)
    // --------------------------------------------------------
    /**
     * Backward-compatible opaque blit (kept for any existing callers that
     * built plain RGB buffers with no transparency in mind).
     */
    public void drawImageRGB(int[] rgb, int srcW, int srcH, int dx, int dy) {
        drawImageRGB(rgb, srcW, srcH, dx, dy, false, 255);
    }

    /**
     * Blit a decoded ARGB pixel buffer (as returned by
     * ImageAssetJ2ME.getFrameRGB()) into the pixel-buffer canvas, honoring
     * per-pixel alpha (fully transparent pixels are skipped, partially
     * transparent ones are alpha-blended against whatever is already on
     * screen) plus an optional horizontal flip and a whole-sprite alpha
     * multiplier (0-255, sprite.alpha).
     */
    public void drawImageRGB(int[] rgb, int srcW, int srcH, int dx, int dy,
                              boolean flipH, int spriteAlpha) {
        if (rgb == null) return;
        if (spriteAlpha < 0) spriteAlpha = 0;
        if (spriteAlpha > 255) spriteAlpha = 255;

        for (int row = 0; row < srcH; row++) {
            int py = dy + row;
            if (py < 0 || py >= height) continue;
            int rowBase = row * srcW;
            for (int col = 0; col < srcW; col++) {
                int px = rgb[rowBase + col];
                int a = (px >>> 24) & 0xFF;
                if (a == 0) continue; // fully transparent source pixel

                int pxOut = flipH ? (dx + srcW - 1 - col) : (dx + col);
                if (pxOut < 0 || pxOut >= width) continue;

                if (spriteAlpha < 255) a = (a * spriteAlpha) / 255;
                if (a <= 0) continue;

                int idx = py * width + pxOut;
                if (a >= 255) {
                    pixels[idx] = 0xFF000000 | (px & 0xFFFFFF);
                } else {
                    int bg = pixels[idx];
                    int nr = alphaBlend((px >> 16) & 0xFF, (bg >> 16) & 0xFF, a);
                    int ng = alphaBlend((px >> 8)  & 0xFF, (bg >> 8)  & 0xFF, a);
                    int nb = alphaBlend( px        & 0xFF,  bg        & 0xFF, a);
                    pixels[idx] = 0xFF000000 | (nr << 16) | (ng << 8) | nb;
                }
            }
        }
    }

    private static int alphaBlend(int fg, int bg, int a) {
        return (fg * a + bg * (255 - a)) / 255;
    }

    // --------------------------------------------------------
    // fillTriangle — rasterizer (bonus primitive)
    // --------------------------------------------------------
    public void fillTriangle(int x1, int y1, int x2, int y2,
                             int x3, int y3, int color) {
        // Sort vertices by y
        if (y1 > y2) { int t=x1;x1=x2;x2=t; t=y1;y1=y2;y2=t; }
        if (y1 > y3) { int t=x1;x1=x3;x3=t; t=y1;y1=y3;y3=t; }
        if (y2 > y3) { int t=x2;x2=x3;x3=t; t=y2;y2=y3;y3=t; }
        // Flat-bottom triangle
        if (y2 == y3) {
            fillFlatTriangle(x1,y1,x2,y2,x3,y3,color);
        } else if (y1 == y2) {
            fillFlatTriangle(x3,y3,x1,y1,x2,y2,color);
        } else {
            // Split into flat-bottom + flat-top
            int x4 = x1 + (y2 - y1) * (x3 - x1) / (y3 - y1);
            int y4 = y2;
            fillFlatTriangle(x1,y1,x2,y2,x4,y4,color);
            fillFlatTriangle(x3,y3,x2,y2,x4,y4,color);
        }
    }

    private void fillFlatTriangle(int x1,int y1,int x2,int y2,int x3,int y3,int color) {
        boolean down = (y2 >= y1);
        int yStart = down ? y1 : y2;
        int yEnd   = down ? y2 : y1;
        for (int y = yStart; y <= yEnd; y++) {
            float t = (yEnd == yStart) ? 0f : (float)(y-yStart)/(yEnd-yStart);
            int xa = (int)(x1 + t * (x2 - x1));
            int xb = (int)(x1 + t * (x3 - x1));
            hLine(xa, xb, y, color);
        }
    }

    // --------------------------------------------------------
    // getPixel — read back buffer
    // --------------------------------------------------------
    public int getPixel(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) return 0;
        return pixels[y * width + x] & 0xFFFFFF;
    }

    // --------------------------------------------------------
    // v1.6 Extended drawing methods
    // --------------------------------------------------------

    /** Draw a single pixel using currentColor */
    public void drawPixelC(int x, int y) {
        setPixel(x, y, currentColor);
    }

    /** Filled circle alias using currentColor */
    public void fillCircleC(int cx, int cy, int r) {
        fillCircle(cx, cy, r, currentColor);
    }

    /** Set alpha (0=transparent, 255=opaque) — stored for future blending */
    private int currentAlpha = 255;
    public void setAlpha(int alpha) {
        currentAlpha = (alpha < 0) ? 0 : (alpha > 255) ? 255 : alpha;
    }

    /** Set line width hint (best-effort; draws thicker lines via offsets) */
    private int lineWidthHint = 1;
    public void setLineWidth(int w) {
        lineWidthHint = (w < 1) ? 1 : (w > 8) ? 8 : w;
    }

    /** setVisible — v1.6 alias for setCanvasVisible */
    public void setVisible(boolean on) {
        setCanvasVisible(on);
    }

    /** flashScreen — white flash overlay effect */
    public void flashScreen(int durationMs) {
        int prev = currentColor;
        setColor(255, 255, 255);
        fillRect(0, 0, width, height, currentColor);
        refresh();
        try { Thread.sleep(Math.min(durationMs, 300)); } catch (Exception e) {}
        setColor((prev >> 16) & 0xFF, (prev >> 8) & 0xFF, prev & 0xFF);
        clearScreen();
    }

    /** flashColor — colored flash effect */
    public void flashColor(int r, int g, int b, int durationMs) {
        int prev = currentColor;
        setColor(r, g, b);
        fillRect(0, 0, width, height, currentColor);
        refresh();
        try { Thread.sleep(Math.min(durationMs, 300)); } catch (Exception e) {}
        setColor((prev >> 16) & 0xFF, (prev >> 8) & 0xFF, prev & 0xFF);
        clearScreen();
    }

    // --------------------------------------------------------
    // String version info
    // --------------------------------------------------------
    public String toString() {
        return "JermerCanvas " + width + "x" + height +
               " [" + (pixels.length * 4 / 1024) + " KB] v2.0";
    }

    // --------------------------------------------------------
    // v1.6.1 stub methods — called by JermerCompiler v1.6.1
    // These provide API compatibility; implementations are
    // graceful no-ops or simple inline versions where possible.
    // --------------------------------------------------------

    /**
     * setTitle — no-op on JermerCanvas (raw pixel buffer has no title bar).
     * Accepted for Alchemy OS compatibility (systitle keyword).
     */
    public void setTitle(String title) {
        // No window title API in J2ME Canvas. Intentional no-op.
    }

    /**
     * waitForKey — blocking key read alias (same as waitkey).
     * Added for Alchemy OS canvas.read_key() compatibility.
     */
    public synchronized int waitForKey() {
        return waitkey();
    }

    /**
     * getStringWidth — pixel width of text using the 5x7 bitmap font.
     * Each character is 5px wide + 1px spacing = 6px per char.
     */
    public int getStringWidth(String text, int fontHint) {
        if (text == null) return 0;
        return text.length() * 6;
    }

    /**
     * getFontHeight — height of the 5x7 bitmap font.
     * Returns 7 for all fontHint values (only one font available).
     */
    public int getFontHeight(int fontHint) {
        return 7;
    }

    /**
     * setFont — no-op. JermerCanvas uses a fixed 5x7 bitmap font.
     * Accepted for Alchemy OS font.eh / fontstyle compatibility.
     */
    public void setFont(int face, int style, int size) {
        // Single bitmap font; no runtime font switching available.
    }

    /**
     * drawImage — draw a pre-loaded RGB pixel buffer at (dx, dy).
     * This overload accepts a path string; actual loading is handled
     * externally (e.g. by VirtualFS image loader). If the path has not
     * been resolved to an int[] buffer, this is a no-op.
     */
    public void drawImage(String pathOrHandle, int dx, int dy) {
        // Image loading from VFS is handled by JerMux; this is a safe no-op
        // when called directly with an unresolved path string.
    }

    /**
     * drawRoundRect — rounded rectangle outline.
     * Degrades to a standard rectangle (arcw/arch ignored on this canvas).
     */
    public void drawRoundRect(int x, int y, int w, int h, int arcW, int arcH) {
        drawRectC(x, y, w, h);
    }

    /**
     * fillRoundRect — filled rounded rectangle.
     * Degrades to a standard filled rectangle (arcw/arch ignored).
     */
    public void fillRoundRect(int x, int y, int w, int h, int arcW, int arcH) {
        fillRectC(x, y, w, h);
    }

    /**
     * showMsgBox — draw an inline message dialog on the canvas and wait for a key.
     * Renders a simple box with title + message text using the bitmap font.
     */
    public void showMsgBox(String title, String text) {
        int bx = 10, by = height/2 - 20, bw = width - 20, bh = 40;
        fillRect(bx, by, bw, bh, 0x222222);
        drawRect(bx, by, bw, bh, 0xFFFFFF);
        drawText(bx + 4, by + 4,  title != null ? title : "", 0xFFFF00);
        drawText(bx + 4, by + 14, text  != null ? text  : "", 0xFFFFFF);
        drawText(bx + 4, by + 28, "Press any key",            0x888888);
        refresh();
        waitkey();
    }

    /**
     * showListBox — inline list selection UI on the canvas.
     * Navigate with up/down (game-mapped -1/-2), confirm with fire (-5), # (35), or 0 (48).
     * Returns the 0-based index of the selected item.
     */
    public int showListBox(String[] items) {
        if (items == null || items.length == 0) return 0;
        int sel = 0;
        boolean done = false;
        while (!done) {
            fillRect(0, 0, width, height, 0x111111);
            drawText(2, 2, "Select:", 0xFFFF00);
            for (int i = 0; i < items.length; i++) {
                int ly    = 12 + i * 10;
                int textC = (i == sel) ? 0x000000 : 0xCCCCCC;
                int bgC   = (i == sel) ? 0x0088FF : 0x111111;
                fillRect(2, ly - 1, width - 4, 9, bgC);
                drawText(4, ly, items[i] != null ? items[i] : "", textC);
            }
            refresh();
            int k = waitkey();
            if      (k == -1 || k == -3) { if (sel > 0) sel--; }
            else if (k == -2 || k == -4) { if (sel < items.length - 1) sel++; }
            else if (k == -5 || k == 35 || k == 53 || k == 48) done = true;
        }
        return sel;
    }

    /**
     * showEditBox — inline text input prompt.
     * On J2ME feature phones without a MIDP TextBox available here,
     * returns the defaultValue immediately. A full implementation would
     * push a TextBox to the Display from JerMux.
     */
    public String showEditBox(String prompt, String defaultValue) {
        // Simple canvas prompt display
        fillRect(10, height/2 - 15, width - 20, 30, 0x222222);
        drawRect(10, height/2 - 15, width - 20, 30, 0xFFFFFF);
        drawText(14, height/2 - 12, prompt       != null ? prompt       : "", 0xFFFF00);
        drawText(14, height/2 - 2,  defaultValue != null ? defaultValue : "", 0xFFFFFF);
        refresh();
        // Returns default immediately — TextBox input would require Display switch
        return defaultValue != null ? defaultValue : "";
    }
}