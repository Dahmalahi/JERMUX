import javax.microedition.io.*;
import javax.microedition.io.file.*;
import javax.microedition.rms.*;
import java.io.*;
import java.util.*;

public class VirtualFS {

    private static final String RMS_FS   = "JerMuxFS";
    private static final String RMS_META = "JerMuxMeta";
    // Marker prefixed onto RMS-persisted content that is really raw bytes
    // (compiled .jbc, images, audio, etc.) so loadFromRMS() can restore it
    // as a byte[] instead of a String.  Unlikely to occur in real text.
    private static final String BIN_MARKER = "\u0000JMXBIN\u0000";

    private String  jsr75Root        = null;
    private boolean jsr75OK          = false;
    // User-specified custom install path (overrides auto-detection)
    private String  customInstallRoot = null;
    // All confirmed-writable roots (for multi-storage install)
    private Vector  allWritableRoots  = new Vector();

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
        loadCustomPath();   // load user-saved install path before probing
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
    // ================================================================
    // detectJSR75() — Advanced storage detection
    //   Priority order: TFCard > E:/ > SDCard/Memory card > first writable root
    //   Probes each root for read+write access before accepting it.
    // ================================================================
    private void detectJSR75() {
        try {
            Class.forName("javax.microedition.io.file.FileConnection");
        } catch (Exception e) {
            jsr75OK = false;
            AppStorage.logBoot("WARN", "JSR-75 not available: " + e.getMessage());
            return;
        }

        // Build candidate list: registry roots + known fallback roots
        Vector candidates = new Vector();
        try {
            Enumeration roots = FileSystemRegistry.listRoots();
            while (roots.hasMoreElements()) {
                String r = (String) roots.nextElement();
                if (!r.startsWith("file:///")) r = "file:///" + r;
                if (!r.endsWith("/")) r += "/";
                candidates.addElement(r);
            }
        } catch (Exception e) { /* registry unavailable */ }

        // Append known fallbacks that may not appear in registry
        // Covers TFCard, SD/MMC, Nokia E/C/D drives, Sony Ericsson,
        // Samsung, Motorola, MTK/itel/Tecno/Infinix internal and external paths
        String[] fallbacks = {
            // TF / micro-SD (MTK, itel, Tecno, Infinix, generic Chinese phones)
            "file:///TFCard/",        "file:///tfcard/",
            "file:///TF Card/",       "file:///tf card/",
            "file:///TFcard/",        "file:///tf_card/",
            "file:///MicroSD/",       "file:///microsd/",
            "file:///Micro SD/",      "file:///micro sd/",
            // Standard SD Card names
            "file:///SDCard/",        "file:///sdcard/",
            "file:///SD Card/",       "file:///sd card/",
            "file:///SD_Card/",       "file:///sd_card/",
            "file:///Memory card/",   "file:///memory card/",
            "file:///MemoryCard/",    "file:///memorycard/",
            "file:///ExternalMemory/","file:///externalmemory/",
            "file:///Card/",          "file:///card/",
            "file:///External/",      "file:///external/",
            "file:///removable/",     "file:///Removable/",
            "file:///storage/sdcard0/","file:///storage/sdcard1/",
            "file:///storage/external_sd/",
            "file:///storage/emulated/0/",
            // Nokia drive letters (E-series, N-series, Symbian)
            "file:///E:/", "file:///e:/",
            "file:///F:/", "file:///f:/",
            "file:///G:/", "file:///g:/",
            "file:///D:/", "file:///d:/",
            // Phone internal / C: drive (Nokia, Samsung, Motorola)
            "file:///Phone memory/",  "file:///phone memory/",
            "file:///Phone Memory/",
            "file:///Internal/",      "file:///internal/",
            "file:///InternalMemory/","file:///internalmemory/",
            "file:///Phone/",         "file:///phone/",
            "file:///C:/",            "file:///c:/",
            "file:///B:/",            "file:///b:/",
            // Sony Ericsson
            "file:///MemoryStick/",   "file:///memorystick/",
            "file:///Memory Stick/",
            // Generic fallback single-letter roots
            "file:///a/",  "file:///b/",
            // Root-level on some linux-based java ME stacks
            "file:///root/", "file:///data/",
        };
        for (int i = 0; i < fallbacks.length; i++) {
            boolean dup = false;
            for (int j = 0; j < candidates.size(); j++) {
                if (((String)candidates.elementAt(j))
                        .equalsIgnoreCase(fallbacks[i])) { dup = true; break; }
            }
            if (!dup) candidates.addElement(fallbacks[i]);
        }

        // If user specified a custom install path, try it first
        if (customInstallRoot != null && customInstallRoot.length() > 0) {
            String custom = customInstallRoot;
            if (!custom.endsWith("/")) custom += "/";
            if (probeRoot(custom)) {
                jsr75Root = custom;
                jsr75OK   = true;
                allWritableRoots.addElement(custom);
                AppStorage.logBoot("INFO", "Storage: custom=" + custom);
                createJerMuxStructure();
                return;
            } else {
                AppStorage.logBoot("WARN", "Custom path not accessible: " + custom);
            }
        }

        // Probe ALL candidates — collect every writable root
        String bestRoot  = null;
        int    bestScore = -1;

        for (int i = 0; i < candidates.size(); i++) {
            String root = (String) candidates.elementAt(i);
            if (probeRoot(root)) {
                // Track all writable roots for multi-storage install
                boolean dup = false;
                for (int j = 0; j < allWritableRoots.size(); j++) {
                    if (((String)allWritableRoots.elementAt(j))
                            .equalsIgnoreCase(root)) { dup = true; break; }
                }
                if (!dup) {
                    allWritableRoots.addElement(root);
                    AppStorage.logBoot("INFO", "Found writable: " + root);
                }
                int score = scoreRoot(root);
                if (score > bestScore) {
                    bestRoot  = root;
                    bestScore = score;
                }
            }
        }

        if (bestRoot != null) {
            jsr75Root = bestRoot;
            jsr75OK   = true;
            AppStorage.logBoot("INFO", "Primary storage: " + bestRoot
                + " (score=" + bestScore + ", total writable=" + allWritableRoots.size() + ")");
            createJerMuxStructure();
        } else {
            jsr75OK = false;
            AppStorage.logBoot("WARN", "No writable storage found — using RMS only");
        }
    }

    /**
     * Priority score for a storage root URL.
     * Higher score = more preferred for JerMux storage.
     * External removable media wins over internal memory.
     * Large-capacity paths win over small C: / phone memory.
     */
    private static int scoreRoot(String root) {
        String lo = root.toLowerCase();

        // TF Card / micro-SD (highest priority — most common on MTK/itel/Tecno)
        if (lo.indexOf("tfcard")      >= 0) return 100;
        if (lo.indexOf("tf card")     >= 0) return 100;
        if (lo.indexOf("tf_card")     >= 0) return 100;
        if (lo.indexOf("microsd")     >= 0) return 98;
        if (lo.indexOf("micro sd")    >= 0) return 98;
        if (lo.indexOf("micro_sd")    >= 0) return 98;

        // Standard SD card names
        if (lo.indexOf("sdcard")      >= 0) return 95;
        if (lo.indexOf("sd card")     >= 0) return 95;
        if (lo.indexOf("sd_card")     >= 0) return 95;
        if (lo.indexOf("external_sd") >= 0) return 95;

        // Generic removable / card names
        if (lo.indexOf("removable")   >= 0) return 90;
        if (lo.indexOf("memorycard")  >= 0) return 88;
        if (lo.indexOf("memory card") >= 0) return 88;
        if (lo.indexOf("externalmemory") >= 0) return 87;
        if (lo.indexOf("external")    >= 0) return 86;
        if (lo.indexOf("card")        >= 0) return 85;

        // Sony Ericsson Memory Stick
        if (lo.indexOf("memorystick") >= 0) return 83;
        if (lo.indexOf("memory stick")>= 0) return 83;

        // Nokia E: / F: / G: / D: drives (typically memory card on Symbian)
        if (lo.equals("file:///e:/") || lo.equals("file:///e/")) return 90;
        if (lo.equals("file:///f:/") || lo.equals("file:///f/")) return 88;
        if (lo.equals("file:///g:/") || lo.equals("file:///g/")) return 86;
        if (lo.equals("file:///d:/") || lo.equals("file:///d/")) return 75;

        // Android-style emulated / storage paths
        if (lo.indexOf("storage/sdcard1") >= 0) return 85;
        if (lo.indexOf("storage/external")>= 0) return 84;
        if (lo.indexOf("storage/sdcard0") >= 0) return 60;
        if (lo.indexOf("storage/emulated")>= 0) return 55;

        // Phone internal memory
        if (lo.indexOf("phone memory")  >= 0) return 50;
        if (lo.indexOf("phonememory")   >= 0) return 50;
        if (lo.indexOf("internalmemory")>= 0) return 48;
        if (lo.indexOf("internal")      >= 0) return 45;
        if (lo.indexOf("phone")         >= 0) return 45;

        // C: drive (Nokia internal, usually small)
        if (lo.equals("file:///c:/") || lo.equals("file:///c/")) return 30;

        // B: drive
        if (lo.equals("file:///b:/") || lo.equals("file:///b/")) return 20;

        // /data, /root — java-linux stacks
        if (lo.indexOf("/data/") >= 0) return 25;

        // Single-letter or unknown
        return 10;
    }

    /**
     * Probe a root: verify it exists and is writable by creating/deleting a
     * temporary probe file.  Read-only roots still pass (writable=false in
     * StorageInfo) so the user can see them in the chooser.
     * Returns true if the root is at least readable (exists).
     */
    private boolean probeRoot(String root) {
        FileConnection fc = null;
        try {
            fc = (FileConnection) Connector.open(root, Connector.READ_WRITE);
            if (!fc.exists()) { fc.close(); fc = null; return false; }

            // Optionally check free space: need at least 64 KB for JerMux
            try {
                long freeBytes = fc.availableSize();
                if (freeBytes >= 0 && freeBytes < 65536L) {
                    // Root exists but is nearly full — still usable, just low-score
                    AppStorage.logBoot("WARN", "Low space on " + root
                        + " (" + (freeBytes/1024) + "KB free)");
                }
            } catch (Exception ignored) {}

            fc.close(); fc = null;

            // Write-test: create and immediately delete a probe file
            String probe = root + ".jermux_probe";
            fc = (FileConnection) Connector.open(probe, Connector.READ_WRITE);
            if (!fc.exists()) fc.create();
            fc.delete();
            return true;   // writable
        } catch (Exception e) {
            // Could not write — but root may still exist (read-only card).
            // Return true so it shows in the chooser with [read-only] tag.
            // A second pass in probeStorageInfo will set writable=false.
            if (fc != null) try { fc.close(); fc = null; } catch (Exception e2) {}
            try {
                fc = (FileConnection) Connector.open(root, Connector.READ);
                boolean ex = fc.exists();
                return ex;
            } catch (Exception e3) {
                return false;
            }
        } finally {
            if (fc != null) try { fc.close(); } catch (Exception e2) {}
        }
    }

    /**
     * Advanced storage scan — returns StorageInfo[] for every accessible
     * root, sorted by priority score descending.  Used by the install UI.
     */
    public static StorageInfo[] scanAllStorage() {
        Vector results = new Vector();
        // Full candidate list — mirrors detectJSR75 fallbacks
        String[] candidates = {
            "file:///TFCard/",        "file:///tfcard/",
            "file:///TF Card/",       "file:///tf card/",
            "file:///TFcard/",        "file:///tf_card/",
            "file:///MicroSD/",       "file:///microsd/",
            "file:///Micro SD/",      "file:///micro sd/",
            "file:///SDCard/",        "file:///sdcard/",
            "file:///SD Card/",       "file:///sd card/",
            "file:///SD_Card/",       "file:///sd_card/",
            "file:///Memory card/",   "file:///memory card/",
            "file:///MemoryCard/",    "file:///memorycard/",
            "file:///ExternalMemory/","file:///externalmemory/",
            "file:///Card/",          "file:///card/",
            "file:///External/",      "file:///external/",
            "file:///removable/",     "file:///Removable/",
            "file:///storage/sdcard0/","file:///storage/sdcard1/",
            "file:///storage/external_sd/",
            "file:///storage/emulated/0/",
            "file:///E:/", "file:///e:/",
            "file:///F:/", "file:///f:/",
            "file:///G:/", "file:///g:/",
            "file:///D:/", "file:///d:/",
            "file:///Phone memory/",  "file:///phone memory/",
            "file:///Phone Memory/",
            "file:///Internal/",      "file:///internal/",
            "file:///InternalMemory/","file:///internalmemory/",
            "file:///Phone/",         "file:///phone/",
            "file:///C:/",            "file:///c:/",
            "file:///MemoryStick/",   "file:///memorystick/",
            "file:///Memory Stick/",
            "file:///B:/",            "file:///b:/",
            "file:///a/",
            "file:///root/",          "file:///data/",
        };

        // Merge with registry
        Vector all = new Vector();
        try {
            Enumeration roots = FileSystemRegistry.listRoots();
            while (roots.hasMoreElements()) {
                String r = (String) roots.nextElement();
                if (!r.startsWith("file:///")) r = "file:///" + r;
                if (!r.endsWith("/")) r += "/";
                all.addElement(r);
            }
        } catch (Exception e) {}
        for (int i = 0; i < candidates.length; i++) {
            boolean dup = false;
            for (int j = 0; j < all.size(); j++) {
                if (((String)all.elementAt(j)).equalsIgnoreCase(candidates[i])) {
                    dup = true; break;
                }
            }
            if (!dup) all.addElement(candidates[i]);
        }

        for (int i = 0; i < all.size(); i++) {
            String root = (String) all.elementAt(i);
            StorageInfo info = probeStorageInfo(root);
            if (info != null) results.addElement(info);
        }

        // Insertion-sort by score descending
        for (int i = 1; i < results.size(); i++) {
            StorageInfo key = (StorageInfo) results.elementAt(i);
            int j = i - 1;
            while (j >= 0 && ((StorageInfo)results.elementAt(j)).score < key.score) {
                results.setElementAt(results.elementAt(j), j + 1);
                j--;
            }
            results.setElementAt(key, j + 1);
        }

        StorageInfo[] arr = new StorageInfo[results.size()];
        for (int i = 0; i < results.size(); i++)
            arr[i] = (StorageInfo) results.elementAt(i);
        return arr;
    }

    /** Probe a single root and return its StorageInfo, or null if inaccessible. */
    private static StorageInfo probeStorageInfo(String root) {
        FileConnection fc = null;
        boolean exists   = false;
        boolean writable = false;
        long    freeKB   = -1;
        long    totalKB  = -1;

        try {
            fc = (FileConnection) Connector.open(root, Connector.READ_WRITE);
            exists = fc.exists();
            if (!exists) return null;
            try { freeKB  = fc.availableSize()  / 1024; } catch (Exception e) {}
            try { totalKB = fc.totalSize()       / 1024; } catch (Exception e) {}
            fc.close(); fc = null;

            // Write-test
            String probe = root + ".jermux_probe";
            fc = (FileConnection) Connector.open(probe, Connector.READ_WRITE);
            try {
                if (!fc.exists()) fc.create();
                fc.delete();
                writable = true;
            } catch (Exception e) { writable = false; }
        } catch (Exception e) {
            return null;
        } finally {
            if (fc != null) try { fc.close(); } catch (Exception e2) {}
        }

        int score = scoreRoot(root);
        if (!writable) score = Math.max(0, score - 60); // writable root is much preferred
        return new StorageInfo(root, exists, writable, freeKB, totalKB, score);
    }

    /** Storage metadata returned by scanAllStorage(). */
    public static class StorageInfo {
        public final String  root;
        public final boolean exists;
        public final boolean writable;
        public final long    freeKB;
        public final long    totalKB;
        public final int     score;

        public StorageInfo(String root, boolean exists, boolean writable,
                           long freeKB, long totalKB, int score) {
            this.root     = root;
            this.exists   = exists;
            this.writable = writable;
            this.freeKB   = freeKB;
            this.totalKB  = totalKB;
            this.score    = score;
        }

        /** Human-readable label for the UI chooser. */
        public String label() {
            String lo = root.toLowerCase();
            String name;
            if      (lo.indexOf("tfcard")        >= 0
                  || lo.indexOf("tf card")        >= 0
                  || lo.indexOf("tf_card")        >= 0) name = "TF Card";
            else if (lo.indexOf("microsd")        >= 0
                  || lo.indexOf("micro sd")       >= 0
                  || lo.indexOf("micro_sd")       >= 0) name = "Micro SD";
            else if (lo.indexOf("external_sd")   >= 0) name = "External SD";
            else if (lo.indexOf("sdcard")         >= 0
                  || lo.indexOf("sd card")        >= 0
                  || lo.indexOf("sd_card")        >= 0) name = "SD Card";
            else if (lo.indexOf("memorystick")    >= 0
                  || lo.indexOf("memory stick")   >= 0) name = "Memory Stick";
            else if (lo.indexOf("memorycard")     >= 0
                  || lo.indexOf("memory card")    >= 0) name = "Memory Card";
            else if (lo.indexOf("externalmemory") >= 0
                  || lo.indexOf("external memory")>= 0) name = "Ext. Memory";
            else if (lo.indexOf("removable")      >= 0) name = "Removable Card";
            else if (lo.indexOf("external")       >= 0) name = "External Storage";
            else if (lo.indexOf("card")           >= 0) name = "Card";
            else if (lo.indexOf("storage/sdcard1")>= 0) name = "SD Card (slot 2)";
            else if (lo.indexOf("storage/sdcard0")>= 0) name = "Internal SD";
            else if (lo.indexOf("storage/emulated")>=0) name = "Emulated Storage";
            else if (lo.indexOf("storage/external")>=0) name = "Ext. Storage";
            else if (lo.equals("file:///e:/")
                  || lo.equals("file:///e/"))           name = "E: Drive";
            else if (lo.equals("file:///f:/")
                  || lo.equals("file:///f/"))           name = "F: Drive";
            else if (lo.equals("file:///g:/")
                  || lo.equals("file:///g/"))           name = "G: Drive";
            else if (lo.equals("file:///d:/")
                  || lo.equals("file:///d/"))           name = "D: Drive";
            else if (lo.indexOf("phone memory")  >= 0
                  || lo.indexOf("phonememory")   >= 0)  name = "Phone Memory";
            else if (lo.indexOf("internalmemory")>= 0
                  || lo.indexOf("internal memory")>= 0) name = "Internal Memory";
            else if (lo.indexOf("internal")      >= 0) name = "Internal Storage";
            else if (lo.indexOf("phone")         >= 0) name = "Phone Storage";
            else if (lo.equals("file:///c:/")
                  || lo.equals("file:///c/"))           name = "C: Drive";
            else if (lo.equals("file:///b:/")
                  || lo.equals("file:///b/"))           name = "B: Drive";
            else if (lo.indexOf("/data/")         >= 0) name = "Data Partition";
            else if (lo.indexOf("/root/")         >= 0) name = "Root";
            else                                         name = root;

            StringBuffer sb = new StringBuffer(name);
            if (!writable) sb.append(" [read-only]");
            if (freeKB >= 0) {
                sb.append("  ");
                if      (freeKB >= 1024 * 1024) sb.append(freeKB / (1024*1024)).append("GB free");
                else if (freeKB >= 1024)         sb.append(freeKB / 1024).append("MB free");
                else                             sb.append(freeKB).append("KB free");
            }
            return sb.toString();
        }

        /** Short tag shown as recommended badge. */
        public String badge() {
            String lo = root.toLowerCase();
            if (lo.indexOf("tfcard")      >= 0
             || lo.indexOf("tf card")     >= 0
             || lo.indexOf("tf_card")     >= 0) return " [TF Card \u2605 recommended]";
            if (lo.indexOf("microsd")     >= 0
             || lo.indexOf("micro sd")    >= 0) return " [Micro SD \u2605 recommended]";
            if (lo.indexOf("external_sd") >= 0
             || lo.indexOf("sdcard")      >= 0
             || lo.indexOf("sd card")     >= 0) return " [SD Card \u2605 recommended]";
            if (lo.indexOf("memorystick") >= 0
             || lo.indexOf("memory stick")>= 0) return " [Memory Stick]";
            if (lo.indexOf("removable")   >= 0
             || lo.indexOf("external")    >= 0
             || lo.indexOf("card")        >= 0) return " [Removable media]";
            if (lo.equals("file:///e:/")
             || lo.equals("file:///e/"))        return " [E: Drive \u2605 recommended]";
            if (lo.equals("file:///f:/")
             || lo.equals("file:///f/"))        return " [F: Drive]";
            return "";
        }
    }

    // ================================================================
    // Helper: Create JerMux folder structure under the chosen root(s)
    // Also used by multi-storage install to mirror structure everywhere.
    // ================================================================
    private void createJerMuxStructure() {
        if (!jsr75OK || jsr75Root == null) return;
        createJerMuxStructureAt(jsr75Root);

        // Mirror structure to every other writable root
        for (int i = 0; i < allWritableRoots.size(); i++) {
            String r = (String) allWritableRoots.elementAt(i);
            if (!r.equalsIgnoreCase(jsr75Root)) {
                try { createJerMuxStructureAt(r); }
                catch (Exception e) { /* best-effort */ }
            }
        }
    }

    private void createJerMuxStructureAt(String root) {
        String base = root.endsWith("/") ? root + "JerMux/" : root + "/JerMux/";
        mkdirJSR75(base);
        mkdirJSR75(base + "bin/");
        mkdirJSR75(base + "lib/");
        mkdirJSR75(base + "res/");
        mkdirJSR75(base + "res/icons/");
        mkdirJSR75(base + "src/");
        mkdirJSR75(base + "home/");
        // BUGFIX: this used to always create "home/user/" regardless of
        // the username the person actually entered during setup, so a
        // stray /JerMux/home/user/ folder appeared even when e.g. "dash"
        // was chosen. The real per-user home directory is created by
        // setHomeUser(user) once the actual username is known.
        mkdirJSR75(base + "var/");
        mkdirJSR75(base + "tmp/");
        mkdirJSR75(base + "opt/");
        mkdirJSR75(base + "etc/");
        System.out.println("VirtualFS: structure created at " + base);
    }

    /**
     * Extract all lib/ entries from a parsed ZIP (Hashtable filename→byte[])
     * to the JSR-75 lib/ folder on EVERY writable storage root.
     * Called by PackageManager after parsing the .pkg ZIP.
     *
     * @param zipEntries  parsed ZIP entries (key=path inside zip, value=byte[])
     */
    public void extractLibsToStorage(Hashtable zipEntries) {
        if (zipEntries == null) return;
        // Collect lib entries: files whose zip path starts with "lib/" or "PKGBUILD/lib/"
        Enumeration keys = zipEntries.keys();
        Vector libFiles  = new Vector(); // StorageLib[]{zipKey, filename, bytes}
        while (keys.hasMoreElements()) {
            String zipKey = (String) keys.nextElement();
            String lk = zipKey.toLowerCase();
            if ((lk.startsWith("lib/") || lk.startsWith("pkgbuild/lib/"))
                    && !lk.endsWith("/")) {
                byte[] data = (byte[]) zipEntries.get(zipKey);
                if (data != null) {
                    String filename = zipKey.substring(zipKey.lastIndexOf('/') + 1);
                    libFiles.addElement(new String[]{zipKey, filename, null});
                    // We store bytes separately — put in array
                    libFiles.setElementAt(new Object[]{zipKey, filename, data},
                        libFiles.size() - 1);
                }
            }
        }
        if (libFiles.size() == 0) return;

        // Deploy to every known writable root
        Vector targets = new Vector();
        if (jsr75Root != null) targets.addElement(jsr75Root);
        for (int i = 0; i < allWritableRoots.size(); i++) {
            String r = (String) allWritableRoots.elementAt(i);
            boolean dup = false;
            for (int j = 0; j < targets.size(); j++)
                if (((String)targets.elementAt(j)).equalsIgnoreCase(r)) { dup=true; break; }
            if (!dup) targets.addElement(r);
        }

        for (int t = 0; t < targets.size(); t++) {
            String root = (String) targets.elementAt(t);
            String libDir = (root.endsWith("/") ? root : root + "/") + "JerMux/lib/";
            mkdirJSR75(libDir);
            for (int i = 0; i < libFiles.size(); i++) {
                Object[] entry = (Object[]) libFiles.elementAt(i);
                String   fname = (String) entry[1];
                byte[]   bytes = (byte[]) entry[2];
                String   dest  = libDir + fname;
                writeBinaryJSR75(dest, bytes);
                AppStorage.logBoot("INFO", "lib extract → " + dest
                    + " (" + bytes.length + " B)");
            }
            System.out.println("VirtualFS: extracted " + libFiles.size()
                + " lib file(s) to " + libDir);
        }

        // Also register in memFS + VFS lib path
        for (int i = 0; i < libFiles.size(); i++) {
            Object[] entry = (Object[]) libFiles.elementAt(i);
            String   fname = (String) entry[1];
            byte[]   bytes = (byte[]) entry[2];
            memFS.put("/lib/" + fname, bytes);
        }
    }

    /**
     * Set a custom install root path (e.g. user-entered "file:///MyCard/JerMux/").
     * Must be called BEFORE the VirtualFS constructor, or will trigger
     * a re-init of JSR-75.  Persisted via AppStorage key "custom_install_root".
     */
    public void setCustomInstallPath(String path) {
        if (path == null || path.length() == 0) return;
        // Normalize
        if (!path.startsWith("file:///")) {
            if (path.startsWith("/")) path = "file://" + path;
            else                      path = "file:///" + path;
        }
        if (!path.endsWith("/")) path += "/";
        customInstallRoot = path;
        AppStorage.saveSetting("custom_install_root", path);
        AppStorage.logBoot("INFO", "Custom install path set: " + path);
        // Re-probe with new path
        allWritableRoots.removeAllElements();
        jsr75OK   = false;
        jsr75Root = null;
        detectJSR75();
    }

    /** Load persisted custom path at construction time. */
    private void loadCustomPath() {
        String saved = AppStorage.loadSetting("custom_install_root");
        if (saved != null && saved.length() > 0) customInstallRoot = saved;
    }

    /**
     * Return all confirmed writable storage roots (for UI display).
     */
    public String[] getAllWritableRoots() {
        String[] arr = new String[allWritableRoots.size()];
        for (int i = 0; i < arr.length; i++)
            arr[i] = (String) allWritableRoots.elementAt(i);
        return arr;
    }

    /**
     * Install JerMux structure onto a specific additional root
     * (e.g. when user plugs in a second card).
     */
    public void installToRoot(String root) {
        if (root == null) return;
        if (!root.endsWith("/")) root += "/";
        if (probeRoot(root)) {
            boolean dup = false;
            for (int i = 0; i < allWritableRoots.size(); i++)
                if (((String)allWritableRoots.elementAt(i)).equalsIgnoreCase(root)) {
                    dup = true; break;
                }
            if (!dup) allWritableRoots.addElement(root);
            createJerMuxStructureAt(root);
        }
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
 
    /**
     * Check if a file or directory exists (used by fexists opcode)
     */
    public boolean exists(String path) {
        if (path == null) return false;
        
        String resolved = resolvePath(path);
        
        // Check in-memory filesystem
        if (memFS.containsKey(resolved)) return true;
        
        // Check known directories
        if (isDir(resolved)) return true;
        
        // Check if it's a file (memory or JSR-75)
        if (isFile(resolved)) return true;
        
        // Final check with JSR-75 for real files/directories
        if (jsr75OK) {
            FileConnection fc = null;
            try {
                String url = toJSR75(resolved);
                fc = (FileConnection) Connector.open(url, Connector.READ);
                return fc.exists();
            } catch (Exception e) {
                // silently fail
            } finally {
                if (fc != null) try { fc.close(); } catch (Exception ignored) {}
            }
        }
        
        return false;
    }
    public String readFile(String path) {
        Object mem = memFS.get(path);
        if (mem instanceof String) return (String) mem;
        // BUGFIX: writeBinaryFile() stores byte[] (used for compiled .jbc
        // bytecode and other assets). readFile() used to only recognise
        // String entries, so anything written with writeBinaryFile() was
        // invisible to readFile() -- e.g. "jerm hello.jerm" would compile
        // fine, but "run hello" (which reads the .jbc via readFile) would
        // fail with "not found" / empty content. Decode bytes as UTF-8
        // text so callers that expect bytecode/text keep working.
        if (mem instanceof byte[]) {
            try { return new String((byte[]) mem, "UTF-8"); }
            catch (Exception e) { /* fall through */ }
        }

        String rms = readRMS(path);
        if (rms != null) {
            if (rms.startsWith(BIN_MARKER)) {
                try {
                    byte[] data = rms.substring(BIN_MARKER.length()).getBytes("ISO-8859-1");
                    memFS.put(path, data);
                    return new String(data, "UTF-8");
                } catch (Exception e) { /* fall through */ }
            }
            return rms;
        }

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
        String parent = parentOf(path);
        if (!isDir(parent)) createDir(parent);
        memFS.put(path, data);
        if (jsr75OK) writeBinaryJSR75(toJSR75(path), data);
        // BUGFIX: also persist to RMS immediately (previously binary data
        // was only kept in the in-memory session cache + optional JSR-75
        // card, so it silently disappeared on restart in RMS-only mode).
        writeBinaryRMS(path, data);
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
            // BUGFIX: byte[] entries (compiled .jbc, images, audio, etc.)
            // were previously skipped entirely and never persisted, so
            // compiled programs / loaded assets vanished on app restart
            // whenever JSR-75 storage wasn't available (RMS-only mode) or
            // hadn't been reached yet.
            else if (val instanceof byte[]) writeBinaryRMS(path, (byte[]) val);
        }
    }

    /** Persist a byte[] entry to RMS, losslessly encoded via ISO-8859-1. */
    private void writeBinaryRMS(String path, byte[] data) {
        try {
            String encoded = BIN_MARKER + new String(data, "ISO-8859-1");
            writeRMS(path, encoded);
        } catch (Exception e) { /* ignore */ }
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
                // BUGFIX: restore binary content (compiled .jbc, images,
                // audio, etc.) as byte[] instead of String so it round-trips
                // correctly through writeBinaryFile()/readBinaryFile().
                if (content.startsWith(BIN_MARKER)) {
                    try {
                        byte[] data = content.substring(BIN_MARKER.length())
                            .getBytes("ISO-8859-1");
                        memFS.put(path, data);
                        continue;
                    } catch (Exception e) { /* fall through to text */ }
                }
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
        if (mem instanceof String) {
            try { return ((String) mem).getBytes("UTF-8"); }
            catch (Exception e) { return ((String) mem).getBytes(); }
        }

        // BUGFIX: this used to call readFile(path) here and re-encode the
        // returned String as UTF-8. That's lossless for genuine text, but
        // readFile() decodes RMS-persisted binary content (compiled .jbc,
        // images, audio -- anything saved via writeBinaryFile) by taking a
        // BIN_MARKER-prefixed ISO-8859-1 payload and returning it as a
        // "new String(bytes, UTF-8)" for legacy text callers. Re-encoding
        // *that* string back to UTF-8 is NOT a round trip for arbitrary
        // bytes (invalid UTF-8 sequences get silently replaced/merged), so
        // any binary asset reloaded from RMS on first access (e.g. a GIF
        // or PNG sprite after an app restart) came back corrupted. Query
        // RMS directly here instead, so the ISO-8859-1-encoded payload
        // written by writeBinaryRMS() round-trips losslessly.
        String rms = readRMS(path);
        if (rms != null) {
            if (rms.startsWith(BIN_MARKER)) {
                try {
                    byte[] data = rms.substring(BIN_MARKER.length()).getBytes("ISO-8859-1");
                    memFS.put(path, data);
                    return data;
                } catch (Exception e) { /* fall through */ }
            } else {
                try { return rms.getBytes("UTF-8"); }
                catch (Exception e) { return rms.getBytes(); }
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
     * Resolve and read an image/sprite asset (.gif/.png/.jpg) for the
     * JERMER image API (image_from_file / spriteimg). Tries the path
     * exactly as given first (resolved against cwd, same as any other
     * VFS path), then falls back to a small set of conventional asset
     * folders so scripts can just say "spriteimg 0 player.gif" without
     * spelling out a full path.
     *
     * @param path  path or bare filename, e.g. "player.gif" or "/res/player.gif"
     * @return raw file bytes, or null if not found anywhere
     */
    public byte[] readImageBytes(String path) {
        if (path == null || path.length() == 0) return null;

        String resolved = resolvePath(path);
        byte[] data = readBinaryFile(resolved);
        if (data != null) return data;

        // Not found at the literal/resolved path -- try common asset dirs.
        String base = nameOf(path);
        String[] tryDirs = {
            "/res/", "/res/img/", "/res/sprites/", "/res/icons/",
            homePath + "/res/", homePath + "/"
        };
        for (int i = 0; i < tryDirs.length; i++) {
            data = readBinaryFile(tryDirs[i] + base);
            if (data != null) return data;
        }
        return null;
    }

    /**
     * Set a JSR-75 root path override (chosen at install time).
     * If the path is accessible, VirtualFS will use it for
     * persistent storage alongside RMS.
     */
    /**
     * Set a JSR-75 root path chosen at install time (e.g. "file:///E:/").
     *
     * BUGFIX (nested JerMux/JerMux/JerMux folders): this must receive the
     * *bare* storage root, exactly like the auto-probe path in
     * detectJSR75() does. Every other method in this class (toJSR75(),
     * getRoot(), setHomeUser(), extractLibsToStorage(), etc.) already
     * appends "JerMux" itself when building the real on-disk path. The
     * caller used to pass "<root>JerMux/" *and* this method used to just
     * mkdir() that exact path without ever calling
     * createJerMuxStructureAt() — so bin/, lib/, home/, etc. were never
     * created at the real location, AND every subsequent path lookup
     * appended "JerMux" again on top of the already-included "JerMux/",
     * producing nested JerMux/JerMux/(JerMux) folders that then hid
     * lib files, save files, etc. from the app and from normal file
     * managers.
     */
    public void setJSR75Root(String rootPath) {
        if (rootPath == null || rootPath.length() == 0) return;
        if (!rootPath.endsWith("/")) rootPath += "/";
        try {
            Class.forName("javax.microedition.io.file.FileConnection");
            javax.microedition.io.file.FileConnection fc =
                (javax.microedition.io.file.FileConnection)
                javax.microedition.io.Connector.open(rootPath,
                    javax.microedition.io.Connector.READ_WRITE);
            boolean ok = fc.exists();
            if (!ok) { try { fc.mkdir(); ok = fc.exists(); } catch (Exception e2) {} }
            fc.close();
            if (!ok) return;

            jsr75Root = rootPath;
            jsr75OK   = true;

            boolean dup = false;
            for (int i = 0; i < allWritableRoots.size(); i++) {
                if (((String) allWritableRoots.elementAt(i))
                        .equalsIgnoreCase(rootPath)) { dup = true; break; }
            }
            if (!dup) allWritableRoots.addElement(rootPath);

            // Build bin/, lib/, res/, home/, etc. under <rootPath>JerMux/
            // exactly once — same helper the auto-probe path uses.
            createJerMuxStructureAt(jsr75Root);
            AppStorage.logBoot("INFO", "JSR-75 root set: " + jsr75Root);
        } catch (Exception e) {
            // JSR-75 not available or path invalid — silently ignore,
            // caller falls back to RMS-only mode.
        }
    }

    /** v1.6: Delete a directory and all its contents from the virtual FS */
    public void deleteDir(String path) {
        String prefix = path.endsWith("/") ? path : path + "/";
        // Remove all children from memFS
        Vector toRemove = new Vector();
        Enumeration keys = memFS.keys();
        while (keys.hasMoreElements()) {
            String key = (String) keys.nextElement();
            if (key.equals(path) || key.startsWith(prefix)) {
                toRemove.addElement(key);
            }
        }
        for (int i = 0; i < toRemove.size(); i++) {
            memFS.remove(toRemove.elementAt(i));
        }
        // Remove from knownDirs
        knownDirs.removeElement(path);
    }
}