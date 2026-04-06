import javax.microedition.io.*;
import javax.microedition.io.file.*;
import javax.microedition.rms.*;
import java.io.*;
import java.util.*;

public class VirtualFS {

    private static final String RMS_FS   = "JerMuxFS";
    private static final String RMS_META = "JerMuxMeta";

    private String  jsr75Root = null;
    private boolean jsr75OK   = false;

    private Hashtable memFS     = new Hashtable();
    private Hashtable binaryFiles = new Hashtable();
    private String    homePath  = "/home/user";
    private String    cwd       = "/home/user";
    private Vector    knownDirs = new Vector();

    // ---- File handle state for fopen/fread/fwrite/fclose -----------
    // handle → path mapping
    private Hashtable fileHandles    = new Hashtable(); // String handle → String path
    // handle → mode ("r","w","a")
    private Hashtable fileModes      = new Hashtable(); // String handle → String mode
    // handle → read cursor position
    private Hashtable filePositions  = new Hashtable(); // String handle → Integer pos
    // handle → write buffer (for "w"/"a" before fclose flush)
    private Hashtable fileWriteBuffs = new Hashtable(); // String handle → StringBuffer

    public VirtualFS() {
        initDirs();
        detectJSR75();
        initBuiltinFiles();
    }

    // ================================================================
    // Init
    // ================================================================

    private void initDirs() {
        String[] dirs = {
            "/", "/bin", "/lib", "/res", "/res/icons",
            "/src", "/home", "/home/user",
            "/var", "/tmp", "/opt", "/usr", "/etc",
            "/usr/share", "/usr/share/doc"
        };
        for (int i = 0; i < dirs.length; i++)
            knownDirs.addElement(dirs[i]);
    }

    /**
     * Populate built-in reference files for JERMER v1.3.
     * Called once at construction — safe to call again (idempotent).
     */
    private void initBuiltinFiles() {
        // JERMER language reference
        writeFile("/home/user/jermer-ref.txt", buildJermerRef());

        // Basic motd
        writeFile("/etc/motd",
            "JER MUX — JERMER v1.3\n" +
            "Type 'help' for commands.\n" +
            "Type 'cat /home/user/jermer-ref.txt' for JERMER reference.\n");

        // Minimal /etc/passwd stub
        writeFile("/etc/passwd", "user:x:1000:1000:JerMux User:/home/user:/bin/sh\n");

        // Minimal /etc/hosts
        writeFile("/etc/hosts",
            "127.0.0.1   localhost\n" +
            "127.0.0.1   jermux.local\n");

        // /tmp placeholder
        writeFile("/tmp/.keep", "");
    }

    /**
     * Full JERMER v1.3 language reference document.
     */
    private String buildJermerRef() {
        return
        "================================================\n" +
        "  JERMER Language Reference — v1.3\n" +
        "  JER MUX Built-in Documentation\n" +
        "================================================\n" +
        "\n" +
        "OVERVIEW\n" +
        "--------\n" +
        "JERMER is a bytecode-compiled scripting language\n" +
        "for JER MUX. Scripts use extension .jerm and are\n" +
        "compiled to .jbc bytecode (opcodes 0-81).\n" +
        "\n" +
        "FEATURES\n" +
        "--------\n" +
        "  - Variables (string & numeric)\n" +
        "  - Arrays (fixed size)\n" +
        "  - Subroutines (call/return)\n" +
        "  - Canvas graphics (pixel-level)\n" +
        "  - File I/O (fopen/fread/fwrite/fclose)\n" +
        "  - Bit operations\n" +
        "  - Arithmetic & logic\n" +
        "  - Loops & conditionals\n" +
        "\n" +
        "================================================\n" +
        "  BASIC SYNTAX\n" +
        "================================================\n" +
        "\n" +
        "  # comment\n" +
        "  set <var> <value>     assign value to var\n" +
        "  print <var|\"str\">    print without newline\n" +
        "  println <var|\"str\">  print with newline\n" +
        "  printv <var>          print variable value\n" +
        "  input <var>           read user input\n" +
        "  end                   terminate program\n" +
        "\n" +
        "================================================\n" +
        "  ARITHMETIC\n" +
        "================================================\n" +
        "\n" +
        "  add  <dst> <a> <b>    dst = a + b\n" +
        "  sub  <dst> <a> <b>    dst = a - b\n" +
        "  mul  <dst> <a> <b>    dst = a * b\n" +
        "  div  <dst> <a> <b>    dst = a / b\n" +
        "  mod  <dst> <a> <b>    dst = a mod b\n" +
        "  inc  <var>            var = var + 1\n" +
        "  dec  <var>            var = var - 1\n" +
        "  neg  <dst> <src>      dst = -src\n" +
        "  abs  <dst> <src>      dst = |src|\n" +
        "\n" +
        "================================================\n" +
        "  BIT OPERATIONS\n" +
        "================================================\n" +
        "\n" +
        "  band <dst> <a> <b>    dst = a & b\n" +
        "  bor  <dst> <a> <b>    dst = a | b\n" +
        "  bxor <dst> <a> <b>    dst = a ^ b\n" +
        "  bnot <dst> <src>      dst = ~src\n" +
        "  shl  <dst> <a> <b>    dst = a << b\n" +
        "  shr  <dst> <a> <b>    dst = a >> b\n" +
        "\n" +
        "================================================\n" +
        "  CONDITIONALS & LOOPS\n" +
        "================================================\n" +
        "\n" +
        "  ifeq <a> <b> <label>  jump if a == b\n" +
        "  ifne <a> <b> <label>  jump if a != b\n" +
        "  iflt <a> <b> <label>  jump if a < b\n" +
        "  ifgt <a> <b> <label>  jump if a > b\n" +
        "  ifle <a> <b> <label>  jump if a <= b\n" +
        "  ifge <a> <b> <label>  jump if a >= b\n" +
        "  jump <label>          unconditional jump\n" +
        "  label <name>          define jump target\n" +
        "\n" +
        "  Example loop:\n" +
        "    set i 0\n" +
        "    label loop_start\n" +
        "    println i\n" +
        "    inc i\n" +
        "    iflt i 10 loop_start\n" +
        "    end\n" +
        "\n" +
        "================================================\n" +
        "  ARRAYS\n" +
        "================================================\n" +
        "\n" +
        "  array  <name> <size>       declare array\n" +
        "  setarr <name> <idx> <val>  arr[idx] = val\n" +
        "  getarr <dst>  <name> <idx> dst = arr[idx]\n" +
        "  arrlen <dst>  <name>       dst = length\n" +
        "\n" +
        "  Example:\n" +
        "    array data 5\n" +
        "    setarr data 0 42\n" +
        "    getarr r data 0\n" +
        "    println r\n" +
        "    arrlen len data\n" +
        "    printv len\n" +
        "    end\n" +
        "\n" +
        "================================================\n" +
        "  SUBROUTINES\n" +
        "================================================\n" +
        "\n" +
        "  sub    <name>   define subroutine\n" +
        "  endsub          end subroutine body\n" +
        "  call   <name>   call subroutine\n" +
        "  return          return from subroutine\n" +
        "\n" +
        "  Example:\n" +
        "    call greet\n" +
        "    end\n" +
        "    sub greet\n" +
        "      println \"Hello!\"\n" +
        "    endsub\n" +
        "\n" +
        "================================================\n" +
        "  FILE I/O\n" +
        "================================================\n" +
        "\n" +
        "  fopen  <handle> <path> <mode>\n" +
        "         mode: r=read  w=write  a=append\n" +
        "  fread  <var> <handle>   read next line\n" +
        "  fwrite <handle> <text>  write text\n" +
        "  fclose <handle>         close file\n" +
        "  feof   <var> <handle>   var=1 if end of file\n" +
        "\n" +
        "  Example:\n" +
        "    fopen f \"/tmp/test.txt\" w\n" +
        "    fwrite f \"Hello JERMER v1.3\\n\"\n" +
        "    fclose f\n" +
        "    fopen g \"/tmp/test.txt\" r\n" +
        "    fread line g\n" +
        "    println line\n" +
        "    fclose g\n" +
        "    end\n" +
        "\n" +
        "================================================\n" +
        "  CANVAS GRAPHICS\n" +
        "================================================\n" +
        "\n" +
        "  canvas on           open canvas screen\n" +
        "  canvas off          close canvas, return to shell\n" +
        "  setbg  <r> <g> <b>  set background color (0-255)\n" +
        "  setcolor <r> <g> <b> set draw color\n" +
        "  clearscreen         fill with background color\n" +
        "  refresh             flush buffer to display\n" +
        "\n" +
        "  --- Primitives ---\n" +
        "  setpixel <x> <y>              plot pixel\n" +
        "  drawline <x1> <y1> <x2> <y2> Bresenham line\n" +
        "  drawrect <x> <y> <w> <h>     hollow rect\n" +
        "  fillrect <x> <y> <w> <h>     solid rect\n" +
        "  circle   <cx> <cy> <r>       hollow circle\n" +
        "  fillcircle <cx> <cy> <r>     solid circle\n" +
        "  drawtri  <x1><y1><x2><y2><x3><y3>  triangle\n" +
        "  filltri  <x1><y1><x2><y2><x3><y3>  filled tri\n" +
        "\n" +
        "  --- Text ---\n" +
        "  drawtext <x> <y> <\"str\">    draw string (5x7 font)\n" +
        "\n" +
        "  --- Input ---\n" +
        "  waitkey <var>        wait for key press\n" +
        "  getkey  <var>        get key (non-blocking, -1 if none)\n" +
        "  getwidth  <var>      canvas width in pixels\n" +
        "  getheight <var>      canvas height in pixels\n" +
        "\n" +
        "  Example:\n" +
        "    canvas on\n" +
        "    setbg 0 0 0\n" +
        "    clearscreen\n" +
        "    setcolor 0 255 0\n" +
        "    fillrect 20 20 80 60\n" +
        "    setcolor 255 255 0\n" +
        "    drawtext 30 40 \"JERMER v1.3\"\n" +
        "    refresh\n" +
        "    waitkey k\n" +
        "    canvas off\n" +
        "    end\n" +
        "\n" +
        "================================================\n" +
        "  STRING OPERATIONS\n" +
        "================================================\n" +
        "\n" +
        "  concat <dst> <a> <b>    dst = a + b\n" +
        "  strlen <dst> <src>      dst = length of src\n" +
        "  substr <dst> <s> <i> <len>  substring\n" +
        "  charat <dst> <s> <i>    dst = char at index i\n" +
        "  strcmp <dst> <a> <b>    dst = 0 if equal\n" +
        "  upper  <dst> <src>      dst = uppercase\n" +
        "  lower  <dst> <src>      dst = lowercase\n" +
        "  trim   <dst> <src>      dst = trimmed\n" +
        "  indexof <dst> <s> <sub> dst = first index\n" +
        "\n" +
        "================================================\n" +
        "  MATH FUNCTIONS\n" +
        "================================================\n" +
        "\n" +
        "  pow   <dst> <base> <exp>  dst = base ^ exp\n" +
        "  sqrt  <dst> <src>         dst = sqrt(src)\n" +
        "  min   <dst> <a> <b>       dst = min(a,b)\n" +
        "  max   <dst> <a> <b>       dst = max(a,b)\n" +
        "  rand  <dst> <max>         dst = random 0..max-1\n" +
        "  floor <dst> <src>         dst = floor(src)\n" +
        "  ceil  <dst> <src>         dst = ceil(src)\n" +
        "\n" +
        "================================================\n" +
        "  SYSTEM\n" +
        "================================================\n" +
        "\n" +
        "  time  <var>        var = current ms timestamp\n" +
        "  sleep <ms>         pause execution\n" +
        "  exit  [code]       exit with code\n" +
        "  argv  <var> <i>    get argument i\n" +
        "  argc  <var>        get argument count\n" +
        "  shell <cmd>        run shell command\n" +
        "  env   <var> <key>  read environment variable\n" +
        "\n" +
        "================================================\n" +
        "  OPCODE TABLE (0-81)\n" +
        "================================================\n" +
        "\n" +
        "  0  NOP        1  PUSH      2  POP\n" +
        "  3  SET        4  ADD       5  SUB\n" +
        "  6  MUL        7  DIV       8  MOD\n" +
        "  9  INC        10 DEC       11 NEG\n" +
        "  12 ABS        13 IFEQ      14 IFNE\n" +
        "  15 IFLT       16 IFGT      17 IFLE\n" +
        "  18 IFGE       19 JUMP      20 LABEL\n" +
        "  21 CALL       22 RETURN    23 END\n" +
        "  24 PRINT      25 PRINTLN   26 PRINTV\n" +
        "  27 INPUT      28 CONCAT    29 STRLEN\n" +
        "  30 SUBSTR     31 CHARAT    32 STRCMP\n" +
        "  33 UPPER      34 LOWER     35 TRIM\n" +
        "  36 INDEXOF    37 ARRAY     38 SETARR\n" +
        "  39 GETARR     40 ARRLEN    41 FOPEN\n" +
        "  42 FREAD      43 FWRITE    44 FCLOSE\n" +
        "  45 FEOF       46 BAND      47 BOR\n" +
        "  48 BXOR       49 BNOT      50 SHL\n" +
        "  51 SHR        52 POW       53 SQRT\n" +
        "  54 MIN        55 MAX       56 RAND\n" +
        "  57 FLOOR      58 CEIL      59 TIME\n" +
        "  60 SLEEP      61 EXIT      62 ARGV\n" +
        "  63 ARGC       64 SHELL     65 ENV\n" +
        "  66 CANVAS_ON  67 CANVAS_OFF\n" +
        "  68 SETBG      69 SETCOLOR  70 CLEARSCR\n" +
        "  71 REFRESH    72 SETPIXEL  73 DRAWLINE\n" +
        "  74 DRAWRECT   75 FILLRECT  76 CIRCLE\n" +
        "  77 FILLCIRC   78 DRAWTEXT  79 WAITKEY\n" +
        "  80 GETKEY     81 SUB_DEF\n" +
        "\n" +
        "================================================\n" +
        "  COMPILE & RUN\n" +
        "================================================\n" +
        "\n" +
        "  jerm <file.jerm>   compile to .jbc\n" +
        "  run  <name>        run .jbc or .jerm directly\n" +
        "  jerm --version     show JERMER version info\n" +
        "\n" +
        "================================================\n" +
        "  END OF REFERENCE — JERMER v1.3\n" +
        "================================================\n";
    }
    // ================================================================
    // Modified detectJSR75() — Prioritizes TFCard/ (CLDC 1.1 compatible)
    // ================================================================
    private void detectJSR75() {
        try {
            Class.forName("javax.microedition.io.file.FileConnection");
            Enumeration roots = FileSystemRegistry.listRoots();

            // === PRIORITY 1: Look for TFCard specifically ===
            while (roots.hasMoreElements()) {
                String rootName = (String) roots.nextElement();
                String root = rootName.startsWith("file:///") 
                              ? rootName 
                              : "file:///" + rootName;

                // CLDC 1.1 compatible check for TFCard
                if (rootName.equalsIgnoreCase("TFCard/") || 
                    rootName.toLowerCase().indexOf("tfcard") >= 0 ||
                    root.toLowerCase().indexOf("tfcard") >= 0) {

                    jsr75Root = root;
                    jsr75OK = true;
                    System.out.println("VirtualFS: TFCard detected and used as root -> " + root);
                    createJerMuxStructure();
                    return;
                }
            }

            // === FALLBACK: Use first available root ===
            roots = FileSystemRegistry.listRoots(); // reset enumeration
            while (roots.hasMoreElements()) {
                String rootName = (String) roots.nextElement();
                String root = rootName.startsWith("file:///") 
                              ? rootName 
                              : "file:///" + rootName;

                FileConnection fc = (FileConnection) Connector.open(root, Connector.READ);
                if (fc.exists()) {
                    jsr75Root = root;
                    fc.close();
                    jsr75OK = true;
                    System.out.println("VirtualFS: Using fallback root -> " + root);
                    createJerMuxStructure();
                    return;
                }
                fc.close();
            }

        } catch (Exception e) {
            jsr75OK = false;
            System.out.println("VirtualFS: JSR-75 not available - " + e.getMessage());
        }
    }

    // ================================================================
    // Helper: Create JerMux folder structure under the chosen root
    // ================================================================
    private void createJerMuxStructure() {
        if (!jsr75OK || jsr75Root == null) return;

        String base = jsr75Root.endsWith("/") 
                      ? jsr75Root + "JerMux/" 
                      : jsr75Root + "/JerMux/";

        mkdirJSR75(base);
        mkdirJSR75(base + "bin/");
        mkdirJSR75(base + "lib/");
        mkdirJSR75(base + "res/");
        mkdirJSR75(base + "res/icons/");
        mkdirJSR75(base + "src/");
        mkdirJSR75(base + "home/");
        mkdirJSR75(base + "home/user/");
        mkdirJSR75(base + "var/");
        mkdirJSR75(base + "tmp/");
        mkdirJSR75(base + "opt/");
        mkdirJSR75(base + "etc/");
        
        System.out.println("VirtualFS: JerMux folder structure created under " + base);
    }
    private void mkdirJSR75(String url) {
        FileConnection fc = null;
        try {
            fc = (FileConnection)
                Connector.open(url, Connector.READ_WRITE);
            if (!fc.exists()) fc.mkdir();
        } catch (Exception e) {
        } finally {
            if (fc != null) try { fc.close(); } catch (Exception e2) {}
        }
    }

    // ================================================================
    // Home / CWD
    // ================================================================

    public void setHomeUser(String user) {
        homePath = "/home/" + user;
        cwd      = homePath;
        if (!knownDirs.contains(homePath))
            knownDirs.addElement(homePath);
        if (jsr75OK)
            mkdirJSR75(jsr75Root + "JerMux/home/" + user + "/");
    }

    public String getCurrentPath() { return cwd; }
    public String getHomeDir()     { return homePath; }

    public String setCurrentPath(String path) {
        String resolved = resolvePath(path);
        if (isDir(resolved)) { cwd = resolved; return cwd; }
        return null;
    }

    // ================================================================
    // Path utilities
    // ================================================================

    public String resolvePath(String path) {
        if (path == null || path.length() == 0) return cwd;
        if (path.equals("~"))  return homePath;
        if (path.equals("."))  return cwd;
        if (path.equals("..")) return parentOf(cwd);
        if (path.startsWith("~/"))
            path = homePath + path.substring(1);
        if (!path.startsWith("/"))
            path = cwd + "/" + path;
        while (path.indexOf("//") >= 0)
            path = JerMux.replaceStr(path, "//", "/");
        if (path.length() > 1 && path.endsWith("/"))
            path = path.substring(0, path.length() - 1);
        return path;
    }

    public String nameOf(String path) {
        if (path == null) return "";
        int sl = path.lastIndexOf('/');
        return sl < 0 ? path : path.substring(sl + 1);
    }

    private String parentOf(String path) {
        if (path == null || path.equals("/")) return "/";
        int sl = path.lastIndexOf('/');
        if (sl <= 0) return "/";
        return path.substring(0, sl);
    }

    // ================================================================
    // Directory ops
    // ================================================================

    public boolean isDir(String path) {
        if (path == null) return false;
        for (int i = 0; i < knownDirs.size(); i++)
            if (knownDirs.elementAt(i).equals(path)) return true;
        if (jsr75OK) {
            FileConnection fc = null;
            try {
                String url = toJSR75(path);
                if (!url.endsWith("/")) url += "/";
                fc = (FileConnection) Connector.open(url, Connector.READ);
                return fc.exists() && fc.isDirectory();
            } catch (Exception e) {
            } finally {
                if (fc != null) try { fc.close(); } catch (Exception e2) {}
            }
        }
        return false;
    }

    public boolean createDir(String path) {
        if (!knownDirs.contains(path))
            knownDirs.addElement(path);
        if (jsr75OK) {
            String url = toJSR75(path);
            if (!url.endsWith("/")) url += "/";
            mkdirJSR75(url);
        }
        return true;
    }

    public String[] listChildren(String dir) {
        Vector result = new Vector();
        String prefix = dir.endsWith("/") ? dir : dir + "/";

        // Known dirs
        for (int i = 0; i < knownDirs.size(); i++) {
            String k = (String) knownDirs.elementAt(i);
            if (k.startsWith(prefix)) {
                String rest = k.substring(prefix.length());
                if (rest.length() > 0 && rest.indexOf('/') < 0)
                    if (!result.contains(k)) result.addElement(k);
            }
        }

        // Memory files
        Enumeration keys = memFS.keys();
        while (keys.hasMoreElements()) {
            String k = (String) keys.nextElement();
            if (k.startsWith(prefix)) {
                String rest = k.substring(prefix.length());
                if (rest.length() > 0 && rest.indexOf('/') < 0)
                    if (!result.contains(k)) result.addElement(k);
            }
        }

        // JSR-75
        if (jsr75OK) {
            FileConnection fc = null;
            try {
                String url = toJSR75(dir);
                if (!url.endsWith("/")) url += "/";
                fc = (FileConnection) Connector.open(url, Connector.READ);
                if (fc.exists() && fc.isDirectory()) {
                    Enumeration entries = fc.list();
                    while (entries.hasMoreElements()) {
                        String n = (String) entries.nextElement();
                        if (n.endsWith("/")) n = n.substring(0, n.length() - 1);
                        String full = prefix + n;
                        if (!result.contains(full)) result.addElement(full);
                    }
                }
            } catch (Exception e) {
            } finally {
                if (fc != null) try { fc.close(); } catch (Exception e2) {}
            }
        }

        String[] arr = new String[result.size()];
        for (int i = 0; i < arr.length; i++)
            arr[i] = (String) result.elementAt(i);
        return arr;
    }

    // ================================================================
    // File ops — core
    // ================================================================

    public boolean isFile(String path) {
        if (path == null) return false;
        if (memFS.containsKey(path)) return true;
        if (jsr75OK) {
            FileConnection fc = null;
            try {
                fc = (FileConnection)
                    Connector.open(toJSR75(path), Connector.READ);
                return fc.exists() && !fc.isDirectory();
            } catch (Exception e) {
            } finally {
                if (fc != null) try { fc.close(); } catch (Exception e2) {}
            }
        }
        return false;
    }

    public String readFile(String path) {
        Object mem = memFS.get(path);
        if (mem instanceof String) return (String) mem;

        String rms = readRMS(path);
        if (rms != null) return rms;

        if (jsr75OK) {
            FileConnection fc = null;
            try {
                fc = (FileConnection)
                    Connector.open(toJSR75(path), Connector.READ);
                if (!fc.exists()) return null;
                InputStream is = fc.openInputStream();
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                byte[] buf = new byte[512]; int n;
                while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
                is.close();
                return new String(baos.toByteArray(), "UTF-8");
            } catch (Exception e) {
            } finally {
                if (fc != null) try { fc.close(); } catch (Exception e2) {}
            }
        }
        return null;
    }

    public void writeFile(String path, String content) {
        String parent = parentOf(path);
        if (!isDir(parent)) createDir(parent);
        memFS.put(path, content);
        if (jsr75OK) writeJSR75(toJSR75(path), content);
        writeRMS(path, content);
    }

    /**
     * Append content to a file (supports fopen mode "a").
     * If file does not exist, creates it.
     */
    public void appendToFile(String path, String content) {
        String existing = readFile(path);
        String newContent = (existing != null ? existing : "") + content;
        writeFile(path, newContent);
    }

    public void writeBinaryFile(String path, byte[] data) {
        memFS.put(path, data);
        if (jsr75OK) writeBinaryJSR75(toJSR75(path), data);
    }

    public boolean deleteFile(String path) {
        memFS.remove(path);
        deleteRMS(path);
        if (jsr75OK) {
            FileConnection fc = null;
            try {
                fc = (FileConnection)
                    Connector.open(toJSR75(path), Connector.READ_WRITE);
                if (fc.exists()) { fc.delete(); return true; }
            } catch (Exception e) {
            } finally {
                if (fc != null) try { fc.close(); } catch (Exception e2) {}
            }
        }
        return false;
    }

    public boolean copyNode(String src, String dest) {
        String content = readFile(src);
        if (content == null) return false;
        writeFile(dest, content);
        return true;
    }

    public long fileSize(String path) {
        Object mem = memFS.get(path);
        if (mem instanceof String) return ((String) mem).length();
        if (mem instanceof byte[]) return ((byte[]) mem).length;
        if (jsr75OK) {
            FileConnection fc = null;
            try {
                fc = (FileConnection)
                    Connector.open(toJSR75(path), Connector.READ);
                if (fc.exists()) return fc.fileSize();
            } catch (Exception e) {
            } finally {
                if (fc != null) try { fc.close(); } catch (Exception e2) {}
            }
        }
        return 0;
    }

    // ================================================================
    // File handle API — fopen / fread / fwrite / fclose / feof
    // ================================================================

    /**
     * fopen: open a file handle.
     * mode: "r" = read, "w" = write (truncate), "a" = append
     * Returns null on success, error string on failure.
     */
    public String fopen(String handle, String path, String mode) {
        if (handle == null || path == null || mode == null)
            return "fopen: null argument";
        if (fileHandles.containsKey(handle))
            return "fopen: handle already open: " + handle;

        String resolvedPath = resolvePath(path);

        if (mode.equals("r")) {
            // File must exist for reading
            if (!isFile(resolvedPath))
                return "fopen: no such file: " + resolvedPath;
            fileHandles.put(handle, resolvedPath);
            fileModes.put(handle, "r");
            filePositions.put(handle, new Integer(0));
        } else if (mode.equals("w")) {
            // Create/truncate for writing
            String parent = parentOf(resolvedPath);
            if (!isDir(parent)) createDir(parent);
            // Write empty to create/truncate
            writeFile(resolvedPath, "");
            fileHandles.put(handle, resolvedPath);
            fileModes.put(handle, "w");
            fileWriteBuffs.put(handle, new StringBuffer());
        } else if (mode.equals("a")) {
            // Append mode — create if missing
            String parent = parentOf(resolvedPath);
            if (!isDir(parent)) createDir(parent);
            if (!isFile(resolvedPath)) writeFile(resolvedPath, "");
            fileHandles.put(handle, resolvedPath);
            fileModes.put(handle, "a");
            fileWriteBuffs.put(handle, new StringBuffer());
        } else {
            return "fopen: unknown mode: " + mode;
        }
        return null; // success
    }

    /**
     * fread: read next line from a read-mode handle.
     * Returns the line (without trailing \n) or null at EOF.
     */
    public String fread(String handle) {
        if (!fileHandles.containsKey(handle))
            return null;
        String mode = (String) fileModes.get(handle);
        if (!"r".equals(mode)) return null;

        String path    = (String) fileHandles.get(handle);
        String content = readFile(path);
        if (content == null) return null;

        int pos = ((Integer) filePositions.get(handle)).intValue();
        if (pos >= content.length()) return null; // EOF

        // Find next newline from pos
        int nl = content.indexOf('\n', pos);
        String line;
        if (nl < 0) {
            // Last line, no newline
            line = content.substring(pos);
            filePositions.put(handle, new Integer(content.length()));
        } else {
            line = content.substring(pos, nl);
            filePositions.put(handle, new Integer(nl + 1));
        }
        return line;
    }

    /**
     * freadAll: read entire remaining content from a read-mode handle.
     */
    public String freadAll(String handle) {
        if (!fileHandles.containsKey(handle)) return null;
        String mode = (String) fileModes.get(handle);
        if (!"r".equals(mode)) return null;

        String path    = (String) fileHandles.get(handle);
        String content = readFile(path);
        if (content == null) return null;

        int pos = ((Integer) filePositions.get(handle)).intValue();
        if (pos >= content.length()) return null;

        String rest = content.substring(pos);
        filePositions.put(handle, new Integer(content.length()));
        return rest;
    }

    /**
     * fwrite: write text to a write/append-mode handle (buffered).
     * Returns null on success, error string on failure.
     */
    public String fwrite(String handle, String text) {
        if (!fileHandles.containsKey(handle))
            return "fwrite: handle not open: " + handle;
        String mode = (String) fileModes.get(handle);
        if (!"w".equals(mode) && !"a".equals(mode))
            return "fwrite: handle not writable: " + handle;

        StringBuffer buf = (StringBuffer) fileWriteBuffs.get(handle);
        if (buf == null) {
            buf = new StringBuffer();
            fileWriteBuffs.put(handle, buf);
        }
        // Unescape \n \t in the written text
        buf.append(unescapeString(text));
        return null; // success
    }

    /**
     * fclose: flush and close a file handle.
     * Returns null on success, error string on failure.
     */
    public String fclose(String handle) {
        if (!fileHandles.containsKey(handle))
            return "fclose: handle not open: " + handle;

        String mode = (String) fileModes.get(handle);
        String path = (String) fileHandles.get(handle);

        if ("w".equals(mode)) {
            StringBuffer buf = (StringBuffer) fileWriteBuffs.get(handle);
            String content = buf != null ? buf.toString() : "";
            writeFile(path, content);
        } else if ("a".equals(mode)) {
            StringBuffer buf = (StringBuffer) fileWriteBuffs.get(handle);
            String content = buf != null ? buf.toString() : "";
            appendToFile(path, content);
        }
        // "r" mode: nothing to flush

        // Clean up all handle state
        fileHandles.remove(handle);
        fileModes.remove(handle);
        filePositions.remove(handle);
        fileWriteBuffs.remove(handle);
        return null; // success
    }

    /**
     * feof: check if read handle is at end of file.
     * Returns true if at EOF or handle invalid.
     */
    public boolean feof(String handle) {
        if (!fileHandles.containsKey(handle)) return true;
        String mode = (String) fileModes.get(handle);
        if (!"r".equals(mode)) return true;

        String path    = (String) fileHandles.get(handle);
        String content = readFile(path);
        if (content == null) return true;

        int pos = ((Integer) filePositions.get(handle)).intValue();
        return pos >= content.length();
    }

    /**
     * fseek: reposition a read handle cursor.
     */
    public String fseek(String handle, int position) {
        if (!fileHandles.containsKey(handle))
            return "fseek: handle not open: " + handle;
        String mode = (String) fileModes.get(handle);
        if (!"r".equals(mode))
            return "fseek: handle not readable: " + handle;
        if (position < 0) position = 0;
        filePositions.put(handle, new Integer(position));
        return null;
    }

    /**
     * fpos: get current read cursor position.
     */
    public int fpos(String handle) {
        if (!fileHandles.containsKey(handle)) return -1;
        Integer pos = (Integer) filePositions.get(handle);
        return pos != null ? pos.intValue() : 0;
    }

    /**
     * closeAllHandles: emergency cleanup (called on program end/crash).
     */
    public void closeAllHandles() {
        // Flush all open write handles
        Enumeration keys = fileHandles.keys();
        Vector toClose = new Vector();
        while (keys.hasMoreElements())
            toClose.addElement(keys.nextElement());
        for (int i = 0; i < toClose.size(); i++)
            fclose((String) toClose.elementAt(i));
    }

    /**
     * listOpenHandles: debugging helper.
     */
    public String listOpenHandles() {
        if (fileHandles.size() == 0) return "(no open handles)";
        StringBuffer sb = new StringBuffer();
        Enumeration keys = fileHandles.keys();
        while (keys.hasMoreElements()) {
            String h = (String) keys.nextElement();
            sb.append("  ").append(h)
              .append(" [").append(fileModes.get(h)).append("] → ")
              .append(fileHandles.get(h)).append('\n');
        }
        return sb.toString().trim();
    }

    // ================================================================
    // Find files
    // ================================================================

    public String[] findFiles(String query) {
        Vector result = new Vector();
        query = query.toLowerCase();

        Enumeration keys = memFS.keys();
        while (keys.hasMoreElements()) {
            String path = (String) keys.nextElement();
            if (nameOf(path).toLowerCase().indexOf(query) >= 0)
                result.addElement(path);
        }

        for (int d = 0; d < knownDirs.size(); d++) {
            String   dir    = (String) knownDirs.elementAt(d);
            String[] childs = listChildren(dir);
            for (int i = 0; i < childs.length; i++) {
                if (nameOf(childs[i]).toLowerCase().indexOf(query) >= 0
                    && !result.contains(childs[i]))
                    result.addElement(childs[i]);
            }
        }

        String[] arr = new String[result.size()];
        for (int i = 0; i < arr.length; i++)
            arr[i] = (String) result.elementAt(i);
        return arr;
    }

    // ================================================================
    // RMS persistence
    // ================================================================

    public void saveToRMS() {
        Enumeration keys = memFS.keys();
        while (keys.hasMoreElements()) {
            String path = (String) keys.nextElement();
            Object val  = memFS.get(path);
            if (val instanceof String) writeRMS(path, (String) val);
        }
    }

    public void loadFromRMS() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RMS_FS, false);
            RecordEnumeration re = rs.enumerateRecords(null, null, false);
            while (re.hasNextElement()) {
                byte[] rec  = rs.getRecord(re.nextRecordId());
                String line = new String(rec, "UTF-8");
                int sep = line.indexOf('\n');
                if (sep < 0) continue;
                String path    = line.substring(0, sep);
                String content = line.substring(sep + 1);
                memFS.put(path, content);
            }
        } catch (Exception e) {
        } finally {
            if (rs != null) try { rs.closeRecordStore(); } catch (Exception e2) {}
        }
    }

    private void writeRMS(String path, String content) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RMS_FS, true);
            byte[] key = path.getBytes("UTF-8");
            RecordEnumeration re = rs.enumerateRecords(null, null, false);
            int foundId = -1;
            while (re.hasNextElement()) {
                int    id  = re.nextRecordId();
                byte[] rec = rs.getRecord(id);
                if (rec.length > key.length && rec[key.length] == '\n') {
                    boolean match = true;
                    for (int i = 0; i < key.length; i++)
                        if (rec[i] != key[i]) { match = false; break; }
                    if (match) { foundId = id; break; }
                }
            }
            String line = path + "\n" + content;
            byte[] data = line.getBytes("UTF-8");
            if (foundId >= 0) rs.setRecord(foundId, data, 0, data.length);
            else              rs.addRecord(data, 0, data.length);
        } catch (Exception e) {
        } finally {
            if (rs != null) try { rs.closeRecordStore(); } catch (Exception e2) {}
        }
    }

    private String readRMS(String path) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RMS_FS, false);
            byte[] key = path.getBytes("UTF-8");
            RecordEnumeration re = rs.enumerateRecords(null, null, false);
            while (re.hasNextElement()) {
                int    id  = re.nextRecordId();
                byte[] rec = rs.getRecord(id);
                if (rec.length > key.length && rec[key.length] == '\n') {
                    boolean match = true;
                    for (int i = 0; i < key.length; i++)
                        if (rec[i] != key[i]) { match = false; break; }
                    if (match) {
                        int start = key.length + 1;
                        return new String(rec, start, rec.length - start, "UTF-8");
                    }
                }
            }
        } catch (Exception e) {
        } finally {
            if (rs != null) try { rs.closeRecordStore(); } catch (Exception e2) {}
        }
        return null;
    }

    private void deleteRMS(String path) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RMS_FS, false);
            byte[] key = path.getBytes("UTF-8");
            RecordEnumeration re = rs.enumerateRecords(null, null, false);
            while (re.hasNextElement()) {
                int    id  = re.nextRecordId();
                byte[] rec = rs.getRecord(id);
                if (rec.length > key.length && rec[key.length] == '\n') {
                    boolean match = true;
                    for (int i = 0; i < key.length; i++)
                        if (rec[i] != key[i]) { match = false; break; }
                    if (match) { rs.deleteRecord(id); break; }
                }
            }
        } catch (Exception e) {
        } finally {
            if (rs != null) try { rs.closeRecordStore(); } catch (Exception e2) {}
        }
    }

    // ================================================================
    // JSR-75 helpers
    // ================================================================

    private String toJSR75(String path) {
        if (jsr75Root == null) return path;
        String base = jsr75Root + "JerMux";
        if (!path.startsWith("/")) path = "/" + path;
        return base + path;
    }

    private void writeJSR75(String url, String content) {
        FileConnection fc = null;
        try {
            fc = (FileConnection) Connector.open(url, Connector.READ_WRITE);
            if (!fc.exists()) fc.create(); else fc.truncate(0);
            OutputStream os = fc.openOutputStream();
            byte[] bytes = content.getBytes("UTF-8");
            os.write(bytes); os.flush(); os.close();
        } catch (Exception e) {
        } finally {
            if (fc != null) try { fc.close(); } catch (Exception e2) {}
        }
    }

    private void writeBinaryJSR75(String url, byte[] data) {
        FileConnection fc = null;
        try {
            fc = (FileConnection) Connector.open(url, Connector.READ_WRITE);
            if (!fc.exists()) fc.create(); else fc.truncate(0);
            OutputStream os = fc.openOutputStream();
            os.write(data); os.flush(); os.close();
        } catch (Exception e) {
        } finally {
            if (fc != null) try { fc.close(); } catch (Exception e2) {}
        }
    }

    // ================================================================
    // String unescape helper (for fwrite \n \t support)
    // ================================================================

    private String unescapeString(String s) {
        if (s == null) return "";
        StringBuffer sb = new StringBuffer();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(i + 1);
                switch (next) {
                    case 'n':  sb.append('\n'); i += 2; continue;
                    case 't':  sb.append('\t'); i += 2; continue;
                    case 'r':  sb.append('\r'); i += 2; continue;
                    case '\\': sb.append('\\'); i += 2; continue;
                    case '"':  sb.append('"');  i += 2; continue;
                    default:   sb.append(c);    i++;    continue;
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    // ================================================================
    // Status
    // ================================================================

    public String getStatus() {
        StringBuffer sb = new StringBuffer();
        sb.append("VirtualFS Status:\n");
        sb.append("  JSR-75  : ").append(jsr75OK ? "OK" : "N/A").append("\n");
        if (jsr75Root != null)
            sb.append("  Root    : ").append(jsr75Root).append("\n");
        sb.append("  CWD     : ").append(cwd).append("\n");
        sb.append("  Home    : ").append(homePath).append("\n");
        sb.append("  Files   : ").append(memFS.size()).append("\n");
        sb.append("  Dirs    : ").append(knownDirs.size()).append("\n");
        sb.append("  Handles : ").append(fileHandles.size());
        return sb.toString();
    }

    public String getRoot()              { return jsr75Root != null ? jsr75Root + "JerMux" : "/"; }
    public boolean isJSR75Available()   { return jsr75OK; }

    /**
     * Read a file's bytes (for binary/pkg files).
     * Falls back to reading as UTF-8 string and converting.
     */
        /**
     * Read a file as raw bytes (for binary files like images, .pkg, etc.)
     * Falls back gracefully to text → bytes conversion.
     */
    public byte[] readBinaryFile(String path) {
        // First check memory (if we ever store binary directly)
        Object mem = memFS.get(path);
        if (mem instanceof byte[]) {
            return (byte[]) mem;
        }

        // Try reading as text and convert to bytes
        String text = readFile(path);
        if (text != null) {
            try {
                return text.getBytes("UTF-8");
            } catch (Exception e) {
                return text.getBytes();   // fallback
            }
        }

        // Final fallback: try JSR-75 directly for binary files
        if (jsr75OK) {
            FileConnection fc = null;
            try {
                fc = (FileConnection) Connector.open(toJSR75(path), Connector.READ);
                if (fc.exists() && !fc.isDirectory()) {
                    InputStream is = fc.openInputStream();
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    byte[] buf = new byte[1024];
                    int n;
                    while ((n = is.read(buf)) != -1) {
                        baos.write(buf, 0, n);
                    }
                    is.close();
                    return baos.toByteArray();
                }
            } catch (Exception e) {
            } finally {
                if (fc != null) try { fc.close(); } catch (Exception ignored) {}
            }
        }

        return null; // not found
    }
    /**
     * Set a JSR-75 root path override (chosen at install time).
     * If the path is accessible, VirtualFS will use it for
     * persistent storage alongside RMS.
     */
    public void setJSR75Root(String rootPath) {
        if (rootPath == null) return;
        // Attempt to verify the path exists via JSR-75
        try {
            Class.forName("javax.microedition.io.file.FileConnection");
            javax.microedition.io.file.FileConnection fc =
                (javax.microedition.io.file.FileConnection)
                javax.microedition.io.Connector.open(rootPath,
                    javax.microedition.io.Connector.READ_WRITE);
            if (!fc.exists()) fc.mkdir();
            fc.close();
            jsr75Root  = rootPath;
            jsr75OK    = true;
        } catch (Exception e) {
            // JSR-75 not available or path invalid — silently ignore
        }
    }
}