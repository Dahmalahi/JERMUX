import javax.microedition.midlet.*;
import javax.microedition.lcdui.*;
import java.util.*;

/**
 * JER MUX v1.4  --  J2ME + JERMER Language
 * Terminal UI with quick-keys, canvas support, VirtualFS
 * JERMER v1.4: Functions, For/While loops, Resources,
 *              Sprites, Collision, Sound, HTTP, Timers, AI proxy
 *
 * NEW in v1.4:
 *  - Storage path chooser on first install (auto-detect all roots)
 *  - pkg off install <file.pkg>  (offline local install)
 *  - CanvasTerminal launcher (graphical canvas menu)
 *  - AI via built-in proxy: http://api-dl-j2meuploader.ndukadavid70.workers.dev/api/ai/chatgpt?text=
 *  - JERMER v1.4 opcodes 82-110
 */
public class JerMux extends MIDlet implements CommandListener {

    // ================================================================
    // Display & Screens
    // ================================================================
    Display     display;
    Displayable mainScreen;

    TerminalForm mainForm;
    private TextBox cmdInput;

    // ================================================================
    // Commands
    // ================================================================
    private Command cmdExit  = new Command("Exit",  Command.EXIT,   0);
    private Command cmdRun   = new Command("Run",   Command.OK,     0);
    private Command cmdClear = new Command("Clear", Command.SCREEN, 1);
    private Command cmdBack  = new Command("Back",  Command.BACK,   0);

    // ================================================================
    // Constants — v1.4
    // ================================================================
    public static final String VERSION   = "1.4";
    // Legacy proxy (wget/curl fallback)
    public static final String PROXY     =
        "http://cf-proxy.ndukadavid70.workers.dev/?url=";
    // Built-in AI proxy — direct endpoint, no extra wrapping needed
    public static final String AI_PROXY  =
        "http://api-dl-j2meuploader.ndukadavid70.workers.dev/api/ai/chatgpt?text=";
    public static final String BASE_URL  = "http://jermux.free.nf/";
    public static final String REPO_JSON = BASE_URL + "repo.json";

    // ================================================================
    // State
    // ================================================================
    VirtualFS      vfs;
    private PackageManager pkgManager;
    JermerCompiler compiler;
    private AITerminal     aiTerminal;

    private long   bootTime;
    private int    sessionCount    = 1;
    private int    activeSession   = 0;
    private int    activeWorkspace = 0;
    private Vector bgTasks         = new Vector();
    String         currentUser     = "user";

    // ---- Active canvas -----------------------------------------------
    private JermerCanvas    activeCanvas         = null;
    private CanvasTerminal  canvasTerminal       = null;

    // ---- Storage path (chosen at install) ----------------------------
    // null = RMS-only mode (no JSR-75)
    private String installStoragePath = null;

    // ================================================================
    // History
    // ================================================================
    private Vector cmdHistory   = new Vector();
    private int    historyIndex = -1;

    // ================================================================
    // startApp
    // ================================================================
    public void startApp() {
        bootTime = System.currentTimeMillis();
        display  = Display.getDisplay(this);
        AppStorage.logBoot("INFO", "JER MUX v" + VERSION + " starting");

        if (!AppStorage.isInstalled()) {
            showStorageChooser();
        } else {
            String user = AppStorage.loadSetting("default_user");
            String pass = AppStorage.loadSetting("default_pass");
            if (user == null || user.length() == 0) user = "user";
            if (pass == null || pass.length() == 0) pass = "1234";
            installStoragePath = AppStorage.loadSetting("storage_path");
            currentUser = user;
            launchHome(user, pass);
        }
    }

    public void pauseApp() {}

    public void destroyApp(boolean u) {
        AppStorage.logBoot("INFO", "JER MUX shutdown");
        if (vfs != null) {
            vfs.closeAllHandles();
            vfs.saveToRMS();
        }
        notifyDestroyed();
    }

    // ================================================================
    // STEP 1 — Storage chooser (auto-detect all roots, ask user)
    // ================================================================
    private void showStorageChooser() {
        final Form form = new Form("JER MUX v" + VERSION + " — Storage Setup");
        form.append("Choose where to install JerMux folder:\n\n");

        // Detect available storage roots via FileSystem
        final Vector roots = new Vector();
        roots.addElement("(RMS only — no card)");  // index 0 = RMS-only
        try {
            FileSystem fs = FileSystem.getInstance();
            if (fs.isAvailable()) {
                String[] detected = fs.listRoots();
                for (int i = 0; i < detected.length; i++) {
                    roots.addElement(detected[i]);
                }
            }
        } catch (Exception e) { /* JSR-75 not available */ }

        final ChoiceGroup storageChoice = new ChoiceGroup(
            "Storage location:", ChoiceGroup.EXCLUSIVE);
        for (int i = 0; i < roots.size(); i++) {
            String label = (String) roots.elementAt(i);
            if (label.indexOf("TFCard") >= 0 || label.indexOf("tfcard") >= 0)
                label += " [TF Card - recommended]";
            else if (label.indexOf("SDCard") >= 0 || label.indexOf("Memory") >= 0)
                label += " [SD Card]";
            storageChoice.append(label, null);
        }
        storageChoice.setSelectedIndex(Math.min(1, roots.size() - 1), true);
        form.append(storageChoice);

        final Command cmdNext = new Command("Next", Command.OK, 0);
        form.addCommand(cmdNext);
        form.addCommand(cmdExit);
        form.setCommandListener(new CommandListener() {
            public void commandAction(Command c, Displayable d) {
                if (c.getCommandType() == Command.OK) {
                    int idx = storageChoice.getSelectedIndex();
                    String chosen = (String) roots.elementAt(idx);
                    // idx 0 = RMS-only
                    String storagePath = idx == 0 ? null : chosen;
                    showInstallScreen(storagePath);
                } else {
                    destroyApp(true);
                }
            }
        });
        display.setCurrent(form);
    }

    // ================================================================
    // STEP 2 — Username/password setup
    // ================================================================
    private void showInstallScreen(final String storagePath) {
        final Form installForm =
            new Form("JER MUX v" + VERSION + " Setup");

        String pathLabel = storagePath != null
            ? "Install path: " + storagePath + "JerMux/\n\n"
            : "Install: RMS (internal) mode\n\n";
        installForm.append(pathLabel);

        final TextField userField = new TextField(
            "Username:", "user", 32, TextField.ANY);
        final TextField passField = new TextField(
            "Password:", "1234", 32, TextField.PASSWORD);

        installForm.append(userField);
        installForm.append(passField);

        final Command cmdInstall =
            new Command("Install", Command.OK, 0);
        installForm.addCommand(cmdInstall);
        installForm.addCommand(cmdExit);
        installForm.setCommandListener(new CommandListener() {
            public void commandAction(Command c, Displayable d) {
                if (c.getCommandType() == Command.OK) {
                    String user = userField.getString().trim();
                    String pass = passField.getString().trim();
                    if (user.length() == 0) user = "user";
                    if (pass.length() == 0) pass = "1234";
                    finishInstall(user, pass, storagePath);
                } else {
                    destroyApp(true);
                }
            }
        });
        display.setCurrent(installForm);
    }

    public void finishInstall(String user, String pass,
                               String storagePath) {
        AppStorage.markInstalled();
        AppStorage.saveSetting("default_user", user);
        AppStorage.saveSetting("default_pass", pass);
        if (storagePath != null)
            AppStorage.saveSetting("storage_path", storagePath);
        installStoragePath = storagePath;
        currentUser = user;
        launchHome(user, pass);
    }

    // ================================================================
    // launchHome
    // ================================================================
    private void launchHome(String user, String pass) {
        vfs = new VirtualFS();
        // If JSR-75 storage was chosen, tell VFS to use it
        if (installStoragePath != null) {
            try { vfs.setJSR75Root(installStoragePath + "JerMux/"); }
            catch (Exception e) { /* fall back to RMS */ }
        }
        vfs.loadFromRMS();
        vfs.setHomeUser(user);

        // First-run default files
        if (vfs.readFile("/home/" + user + "/.profile") == null) {
            vfs.writeFile("/home/" + user + "/.profile",
                "# JerMux profile\n" +
                "export USER=" + user + "\n" +
                "export HOME=/home/" + user + "\n" +
                "export PATH=/bin:/usr/bin:/opt\n");

            vfs.writeFile("/home/" + user + "/readme.txt",
                "Welcome to JER MUX v" + VERSION + "!\n" +
                "Type 'help' for available commands.\n" +
                "Type 'jerm --version' to see JERMER version.\n" +
                "Type 'run hello' to run programs.\n" +
                "Type 'canvas' to open Canvas Launcher.\n" +
                "Type 'pkg off install <file.pkg>' for offline install.\n" +
                "Type 'ai <question>' to chat with AI.\n");

            // v1.4 hello demo
            String helloSrc =
                "# hello.jerm — JERMER v1.4\n" +
                "println \"Hello from JER MUX v1.4!\"\n" +
                "for i 1 5\n" +
                "  print \"Count: \"\n" +
                "  printv i\n" +
                "next i\n" +
                "println \"Done!\"\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/hello.jerm", helloSrc);

            // v1.4 canvas demo
            String canvasSrc =
                "# canvas_demo.jerm — JERMER v1.4\n" +
                "canvas on\n" +
                "setbg 0 0 20\n" +
                "clearscreen\n" +
                "setcolor 0 255 0\n" +
                "fillrect 10 10 100 50\n" +
                "setcolor 0 0 0\n" +
                "drawtext 18 30 \"JER MUX v1.4\"\n" +
                "setcolor 255 255 0\n" +
                "circle 64 90 22\n" +
                "setcolor 255 128 0\n" +
                "drawtext 10 120 \"Press key to exit\"\n" +
                "refresh\n" +
                "waitkey k\n" +
                "canvas off\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/canvas_demo.jerm", canvasSrc);

            // v1.4 function demo
            String funcSrc =
                "# func_demo.jerm — JERMER v1.4 functions\n" +
                "func greet name\n" +
                "  print \"Hello, \"\n" +
                "  printv name\n" +
                "  println \"!\"\n" +
                "endfunc\n" +
                "\n" +
                "func add a b\n" +
                "  let result = a + b\n" +
                "  return result\n" +
                "endfunc\n" +
                "\n" +
                "call greet \"World\"\n" +
                "call greet \"JerMux\"\n" +
                "let r = 0\n" +
                "call add 10 25\n" +
                "pop r\n" +
                "print \"10+25 = \"\n" +
                "printv r\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/func_demo.jerm", funcSrc);

            // v1.4 while/for demo
            String loopSrc =
                "# loops_demo.jerm — JERMER v1.4\n" +
                "println \"--- For loop ---\"\n" +
                "for i 1 5\n" +
                "  printv i\n" +
                "next i\n" +
                "\n" +
                "println \"--- While loop ---\"\n" +
                "let x = 10\n" +
                "while x > 0\n" +
                "  printv x\n" +
                "  let x = x - 3\n" +
                "endwhile\n" +
                "println \"Done!\"\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/loops_demo.jerm", loopSrc);

            // Auto-compile hello.jerm
            try {
                JermerCompiler comp = new JermerCompiler();
                comp.compile("hello", helloSrc);
                vfs.writeBinaryFile("/bin/hello.jbc", comp.getLastBytecode());
            } catch (Exception e) { /* non-fatal */ }

            vfs.saveToRMS();
        }

        pkgManager = new PackageManager(this);
        compiler   = new JermerCompiler();
        // Use the new AI proxy endpoint directly
        aiTerminal = new AITerminal(AI_PROXY);

        buildTerminalScreen(user);
    }

    // ================================================================
    // Terminal screen
    // ================================================================
    private void buildTerminalScreen(String user) {
        mainForm   = new TerminalForm(this, user);
        mainScreen = mainForm;
        display.setCurrent(mainForm);
    }

    public void printToTerminal(final String msg) {
        if (mainForm != null) mainForm.appendOutput(msg);
    }

    // ================================================================
    // Input box
    // ================================================================
    void showInputBox() {
        showInputBoxWith("");
    }

    void showInputBoxWith(String text) {
        String prompt = currentUser + "@jermux:"
            + (vfs != null ? vfs.getCurrentPath() : "~") + "$ ";

        cmdInput = new TextBox(prompt, text, 512, TextField.ANY);
        cmdInput.addCommand(cmdRun);
        cmdInput.addCommand(cmdBack);
        cmdInput.setCommandListener(this);
        display.setCurrent(cmdInput);
    }

    // ================================================================
    // CommandListener — Terminal Lock Mode
    // ================================================================
    public void commandAction(Command c, Displayable d) {
        if (c == cmdExit) {
            destroyApp(true);

        } else if (c == cmdRun) {
            final String cmd = cmdInput.getString().trim();

            if (cmd.length() > 0) {
                cmdHistory.addElement(cmd);
                if (cmdHistory.size() > 50)
                    cmdHistory.removeElementAt(0);
                historyIndex = -1;

                display.setCurrent(mainForm);

                mainForm.appendOutput(
                    currentUser + "@jermux:" +
                    vfs.getCurrentPath() + "$ " + cmd);

                new Thread() {
                    public void run() {
                        String result = executeCommand(cmd);
                        if (result != null && result.length() > 0)
                            mainForm.appendOutput(result);
                        mainForm.appendOutput(
                            currentUser + "@jermux:" +
                            vfs.getCurrentPath() + "$ ");
                    }
                }.start();

            } else {
                display.setCurrent(mainForm);
                mainForm.appendOutput(currentUser + "@jermux:"
                    + vfs.getCurrentPath() + "$ ");
            }

        } else if (c == cmdBack) {
            if (activeCanvas != null) {
                activeCanvas = null;
                compiler.setCanvas(null);
            }
            if (canvasTerminal != null) {
                canvasTerminal = null;
            }
            display.setCurrent(mainForm);

        } else if (c == cmdClear) {
            mainForm.clearOutput();
            mainForm.appendOutput("JER MUX v" + VERSION);
            mainForm.appendOutput(currentUser + "@jermux:"
                + vfs.getCurrentPath() + "$ ");
            display.setCurrent(mainForm);
        }
    }

    // ================================================================
    // executeCommand — main dispatcher
    // ================================================================
    String executeCommand(String cmd) {
        if (cmd == null || cmd.length() == 0) return "";

        // Semicolon-chained commands
        if (cmd.indexOf(';') >= 0) {
            String[] cmds = JerMux.split(cmd, ';');
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < cmds.length; i++) {
                String r = executeCommand(cmds[i].trim());
                if (r != null && r.length() > 0)
                    sb.append(r).append("\n");
            }
            return sb.toString().trim();
        }

        String[] parts = split(cmd, ' ');
        String   name  = parts[0].toLowerCase();

        // ================================================================
        // HELP — updated for v1.4
        // ================================================================
        if (name.equals("help")) {
            return "=== JER MUX v" + VERSION + " ===\n"
                 + "-- Navigation --\n"
                 + "  cd <dir>        change directory\n"
                 + "  ls [dir]        list files\n"
                 + "  pwd             print work dir\n"
                 + "  mkdir <dir>     make directory\n"
                 + "-- Files --\n"
                 + "  cat <file>      read file\n"
                 + "  write <f> <t>   write file\n"
                 + "  append <f> <t>  append to file\n"
                 + "  touch <file>    create empty\n"
                 + "  rm <file>       delete file\n"
                 + "  cp <s> <d>      copy file\n"
                 + "  mv <s> <d>      move/rename\n"
                 + "  find <n>        find files\n"
                 + "  df              filesystem info\n"
                 + "  stat <f>        file info\n"
                 + "  head/tail <f>   first/last lines\n"
                 + "  wc/grep <p> <f> count/search\n"
                 + "-- System --\n"
                 + "  echo/clear/ver  basic utils\n"
                 + "  whoami/uptime   user/time\n"
                 + "  env/uname       environment\n"
                 + "  neofetch        system banner\n"
                 + "  history/log     command history\n"
                 + "-- Packages --\n"
                 + "  pkg list        list installed\n"
                 + "  pkg install <n> online install\n"
                 + "  pkg off install <file.pkg>\n"
                 + "                  offline install\n"
                 + "  pkg remove <n>  remove pkg\n"
                 + "  pkg search <n>  search repo\n"
                 + "  pkg update <n>  check/upgrade\n"
                 + "  pkg upgrade     upgrade all\n"
                 + "  pkg info <n>    package details\n"
                 + "-- JERMER v1.4 --\n"
                 + "  jerm <file>     compile .jerm\n"
                 + "  run <n>         run program\n"
                 + "  canvas          Canvas Launcher\n"
                 + "  canvas off      close canvas\n"
                 + "  jerm --version  show version\n"
                 + "-- Tools --\n"
                 + "  ai <question>   ask AI (built-in)\n"
                 + "  wget <url>      download file\n"
                 + "  curl <url>      fetch URL\n"
                 + "  ping <host>     ping host\n"
                 + "  theme <0-2>     change theme\n"
                 + "  exit            quit\n"
                 + "\n"
                 + "TIP: quick-keys 1-5 or 'Type' button";
        }

        // ================================================================
        // SYSTEM
        // ================================================================

        if (name.equals("exit") || name.equals("quit")) {
            destroyApp(true); return "";
        }

        if (name.equals("echo")) {
            return cmd.length() > 5 ? cmd.substring(5) : "";
        }

        if (name.equals("clear") || name.equals("cls")) {
            mainForm.clearOutput();
            return "JER MUX v" + VERSION;
        }

        if (name.equals("ver") || name.equals("version")) {
            return "JER MUX v"  + VERSION + "\n"
                 + "JERMER Lang v1.4\n"
                 + "J2ME CLDC 1.1 / MIDP 2.0\n"
                 + "Opcodes: 0-110\n"
                 + "New v1.4: Functions, For/While,\n"
                 + "  Resources, HTTP, Timers, Sound\n"
                 + "Storage: " + (installStoragePath != null
                     ? installStoragePath : "RMS only") + "\n"
                 + "VirtualFS: "
                 + (vfs.isJSR75Available()
                     ? "JSR-75 + RMS" : "RMS only");
        }

        if (name.equals("whoami"))  return currentUser;

        if (name.equals("uptime")) {
            return "up " + AppStorage.formatUptime(
                System.currentTimeMillis() - bootTime);
        }

        if (name.equals("date")) {
            return AppStorage.formatTime(System.currentTimeMillis());
        }

        if (name.equals("uname")) {
            return "JerMux " + VERSION + " J2ME CLDC/MIDP arm JERMER-v1.4";
        }

        if (name.equals("env")) {
            return "USER="    + currentUser + "\n"
                 + "HOME="    + vfs.getHomeDir() + "\n"
                 + "PWD="     + vfs.getCurrentPath() + "\n"
                 + "PATH=/bin:/usr/bin:/opt\n"
                 + "VERSION=" + VERSION + "\n"
                 + "JERMER=1.4\n"
                 + "SHELL=jermux\n"
                 + "TERM=jermux-" + VERSION + "\n"
                 + "STORAGE=" + (installStoragePath != null
                     ? installStoragePath : "rms");
        }

        if (name.equals("history")) {
            if (cmdHistory.size() == 0) return "(no history)";
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < cmdHistory.size(); i++)
                sb.append("  ").append(i + 1)
                  .append("  ").append(cmdHistory.elementAt(i))
                  .append("\n");
            return sb.toString().trim();
        }

        if (name.equals("log"))     return AppStorage.readBootLog();
        if (name.equals("handles")) return "Open handles:\n" + vfs.listOpenHandles();

        // ================================================================
        // FILESYSTEM
        // ================================================================

        if (name.equals("pwd")) return vfs.getCurrentPath();

        if (name.equals("cd")) {
            String target = parts.length > 1 ? parts[1] : "~";
            if (target.equals("-")) target = vfs.getHomeDir();
            String resolved = vfs.resolvePath(target);
            String result   = vfs.setCurrentPath(resolved);
            mainForm.repaint();
            return result == null ? "" : "cd: not a directory: " + target;
        }

        if (name.equals("ls")) {
            String dir = parts.length > 1
                ? vfs.resolvePath(parts[1])
                : vfs.getCurrentPath();
            if (parts.length > 1 && parts[1].startsWith("-"))
                dir = vfs.getCurrentPath();
            boolean longFmt = cmd.indexOf("-l") >= 0;
            if (!vfs.isDir(dir))
                return "ls: not a directory: " + dir;
            String[] children = vfs.listChildren(dir);
            if (children.length == 0) return "(empty directory)";
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < children.length; i++) {
                if (vfs.isDir(children[i])) {
                    if (longFmt) sb.append("d  ").append(vfs.nameOf(children[i])).append("/\n");
                    else         sb.append(vfs.nameOf(children[i])).append("/  ");
                }
            }
            for (int i = 0; i < children.length; i++) {
                if (!vfs.isDir(children[i])) {
                    if (longFmt) sb.append("f  ").append(vfs.nameOf(children[i]))
                                   .append("  (").append(vfs.fileSize(children[i])).append(" B)\n");
                    else         sb.append(vfs.nameOf(children[i])).append("  ");
                }
            }
            return sb.toString().trim();
        }

        if (name.equals("cat")) {
            if (parts.length < 2) return "Usage: cat <file>";
            String p = vfs.resolvePath(parts[1]);
            if (!vfs.isFile(p)) return "cat: no such file: " + parts[1];
            String content = vfs.readFile(p);
            return content != null ? content : "(empty)";
        }

        if (name.equals("mkdir")) {
            if (parts.length < 2) return "Usage: mkdir <dir>";
            String p = vfs.resolvePath(parts[1]);
            vfs.createDir(p); vfs.saveToRMS();
            return "mkdir: " + p;
        }

        if (name.equals("touch")) {
            if (parts.length < 2) return "Usage: touch <file>";
            String p = vfs.resolvePath(parts[1]);
            if (!vfs.isFile(p)) { vfs.writeFile(p, ""); vfs.saveToRMS(); }
            return "";
        }

        if (name.equals("write")) {
            if (parts.length < 3) return "Usage: write <file> <content>";
            String p = vfs.resolvePath(parts[1]);
            int off = parts[0].length() + 1 + parts[1].length() + 1;
            String content = off < cmd.length() ? cmd.substring(off) : "";
            vfs.writeFile(p, content); vfs.saveToRMS();
            return "written: " + p;
        }

        if (name.equals("append")) {
            if (parts.length < 3) return "Usage: append <file> <content>";
            String p = vfs.resolvePath(parts[1]);
            int off = parts[0].length() + 1 + parts[1].length() + 1;
            String content = off < cmd.length() ? cmd.substring(off) : "";
            vfs.appendToFile(p, content); vfs.saveToRMS();
            return "appended: " + p;
        }

        if (name.equals("rm")) {
            if (parts.length < 2) return "Usage: rm <file>";
            String p = vfs.resolvePath(parts[1]);
            if (!vfs.isFile(p)) return "rm: no such file: " + parts[1];
            vfs.deleteFile(p); vfs.saveToRMS();
            return "rm: " + parts[1];
        }

        if (name.equals("cp")) {
            if (parts.length < 3) return "Usage: cp <src> <dest>";
            String src  = vfs.resolvePath(parts[1]);
            String dest = vfs.resolvePath(parts[2]);
            if (!vfs.isFile(src)) return "cp: no such file: " + parts[1];
            if (vfs.isDir(dest))  dest = dest + "/" + vfs.nameOf(src);
            vfs.copyNode(src, dest); vfs.saveToRMS();
            return "cp: " + src + " -> " + dest;
        }

        if (name.equals("mv")) {
            if (parts.length < 3) return "Usage: mv <src> <dest>";
            String src  = vfs.resolvePath(parts[1]);
            String dest = vfs.resolvePath(parts[2]);
            if (!vfs.isFile(src)) return "mv: no such file: " + parts[1];
            if (vfs.isDir(dest))  dest = dest + "/" + vfs.nameOf(src);
            boolean ok = vfs.copyNode(src, dest);
            if (ok) vfs.deleteFile(src);
            vfs.saveToRMS();
            return ok ? "mv: " + src + " -> " + dest : "mv: failed";
        }

        if (name.equals("find")) {
            if (parts.length < 2) return "Usage: find <n>";
            String[] result = vfs.findFiles(parts[1].toLowerCase());
            if (result.length == 0) return "find: no results for: " + parts[1];
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < result.length; i++)
                sb.append(result[i]).append("\n");
            return sb.toString().trim();
        }

        if (name.equals("df"))   return vfs.getStatus();

        if (name.equals("stat")) {
            if (parts.length < 2) return "Usage: stat <file>";
            String p = vfs.resolvePath(parts[1]);
            if (!vfs.isFile(p) && !vfs.isDir(p))
                return "stat: not found: " + parts[1];
            return "File: " + p + "\n"
                 + "Type: " + (vfs.isDir(p) ? "directory" : "file") + "\n"
                 + "Size: " + vfs.fileSize(p) + " bytes";
        }

        if (name.equals("head")) {
            if (parts.length < 2) return "Usage: head <file>";
            String content = vfs.readFile(vfs.resolvePath(parts[1]));
            if (content == null) return "head: not found: " + parts[1];
            String[] lines = split(content, '\n');
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < Math.min(lines.length, 10); i++)
                sb.append(lines[i]).append("\n");
            return sb.toString().trim();
        }

        if (name.equals("tail")) {
            if (parts.length < 2) return "Usage: tail <file>";
            String content = vfs.readFile(vfs.resolvePath(parts[1]));
            if (content == null) return "tail: not found: " + parts[1];
            String[] lines = split(content, '\n');
            StringBuffer sb = new StringBuffer();
            int start = Math.max(0, lines.length - 10);
            for (int i = start; i < lines.length; i++)
                sb.append(lines[i]).append("\n");
            return sb.toString().trim();
        }

        if (name.equals("wc")) {
            if (parts.length < 2) return "Usage: wc <file>";
            String content = vfs.readFile(vfs.resolvePath(parts[1]));
            if (content == null) return "wc: not found: " + parts[1];
            String[] lines = split(content, '\n');
            return lines.length + " lines  "
                 + split(content, ' ').length + " words  "
                 + content.length() + " chars";
        }

        if (name.equals("grep")) {
            if (parts.length < 3) return "Usage: grep <pattern> <file>";
            String pattern = parts[1].toLowerCase();
            String content = vfs.readFile(vfs.resolvePath(parts[2]));
            if (content == null) return "grep: not found: " + parts[2];
            String[] lines = split(content, '\n');
            StringBuffer sb = new StringBuffer();
            int found = 0;
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].toLowerCase().indexOf(pattern) >= 0) {
                    sb.append(lines[i]).append("\n"); found++;
                }
            }
            return found > 0 ? sb.toString().trim() : "grep: no match: " + pattern;
        }

        // ================================================================
        // PACKAGE MANAGER — v1.4 + offline install
        // ================================================================

        if (name.equals("pkg")) {
            if (parts.length < 2)
                return "Usage: pkg <install|remove|list|search|update|upgrade|info|off>\n"
                     + "  pkg off install <file.pkg>  -- offline install";
            String sub = parts[1].toLowerCase();

            // --- OFFLINE INSTALL ---
            // Syntax: pkg off install <file.pkg>
            if (sub.equals("off")) {
                if (parts.length < 4 || !parts[2].equalsIgnoreCase("install"))
                    return "Usage: pkg off install <file.pkg>\n"
                         + "Example: pkg off install /home/user/myapp.pkg";
                String pkgArg = parts[3];
                return offlineInstall(pkgArg);
            }

            if (sub.equals("list"))
                return "Installed packages:\n" + pkgManager.listInstalledFormatted();

            if (sub.equals("install")) {
                if (parts.length < 3) return "Usage: pkg install <n>";
                pkgManager.install(parts[2]);
                return "Fetching: " + parts[2] + "...";
            }

            if (sub.equals("remove")) {
                if (parts.length < 3) return "Usage: pkg remove <n>";
                boolean ok = pkgManager.remove(parts[2]);
                return ok ? "Removed: " + parts[2] : "Not found: " + parts[2];
            }

            if (sub.equals("search")) {
                String term = parts.length > 2 ? parts[2] : "";
                pkgManager.searchRepo(term);
                return "Searching repo...";
            }

            if (sub.equals("repo")) {
                pkgManager.listRepo(); return "Fetching repo...";
            }

            if (sub.equals("update")) {
                if (parts.length < 3) return "Usage: pkg update <n>";
                pkgManager.upgrade(parts[2]);
                return "Checking: " + parts[2] + "...";
            }

            if (sub.equals("upgrade")) {
                pkgManager.upgradeAll(); return "Checking all packages...";
            }

            if (sub.equals("info")) {
                if (parts.length < 3) return "Usage: pkg info <n>";
                return pkgManager.getPackageInfo(parts[2]);
            }

            if (sub.equals("cache")) {
                if (parts.length > 2 && parts[2].equals("clear")) {
                    pkgManager.clearRepoCache(); return "Repo cache cleared.";
                }
                return "Usage: pkg cache clear";
            }

            return "Unknown pkg command: " + sub;
        }

        // ================================================================
        // JERMER v1.4
        // ================================================================

        if (name.equals("jerm") && parts.length > 1
                && parts[1].equals("--version")) {
            return "JERMER Language v1.4\n"
                 + "JER MUX v" + VERSION + "\n"
                 + "Opcodes: 0-110\n"
                 + "New v1.4 features:\n"
                 + "  func/endfunc/return\n"
                 + "  for/next, while/endwhile\n"
                 + "  let x = expr (+ - * /)\n"
                 + "  loadimg, drawsprite, anim\n"
                 + "  playsound, loopsound\n"
                 + "  httpget, httppost\n"
                 + "  timer, ontimer\n"
                 + "  sin, cos, atan2\n"
                 + "  collide, trace, assert\n"
                 + "  savegame, loadgame";
        }

        if (name.equals("jerm")) {
            if (parts.length < 2)
                return "Usage:\n"
                     + "  jerm <file.jerm>   compile\n"
                     + "  jerm --version     version info";

            String arg = parts[1];
            String jermPath = findJermFile(arg);

            if (jermPath != null) {
                try {
                    String src      = vfs.readFile(jermPath);
                    String baseName = replaceStr(vfs.nameOf(jermPath), ".jerm", "");
                    String homeSrc  = vfs.getHomeDir() + "/" + baseName + ".jerm";
                    if (!vfs.isFile(homeSrc)) vfs.writeFile(homeSrc, src);

                    JermerCompiler comp = new JermerCompiler();
                    String compResult   = comp.compile(baseName, src);
                    String jbcPath      = "/bin/" + baseName + ".jbc";
                    vfs.writeBinaryFile(jbcPath, comp.getLastBytecode());
                    vfs.saveToRMS();

                    return compResult + "\n"
                         + "Source : " + homeSrc + "\n"
                         + "Binary : " + jbcPath + "\n"
                         + "Run    : run " + baseName;

                } catch (Exception e) {
                    return "jerm: compile error: " + e.getMessage();
                }
            }
            return "jerm: not found: " + arg;
        }

        if (name.equals("run")) {
            if (parts.length < 2)
                return "Usage:\n"
                     + "  run <n>        run /bin/name.jbc\n"
                     + "  run <name.jbc>  run bytecode\n"
                     + "  run <name.jerm> compile+run";

            String arg = parts[1];

            String jbcPath = findJbcFile(arg);
            if (jbcPath != null) {
                try {
                    String text = vfs.readFile(jbcPath);
                    if (text != null && text.length() > 0) {
                        String result = compiler.run(text);
                        return result.length() > 0 ? result : "(program completed)";
                    }
                    return "run: empty: " + jbcPath;
                } catch (Exception e) {
                    return "run: error: " + e.getMessage();
                }
            }

            String jermPath = findJermFile(arg);
            if (jermPath != null) {
                try {
                    String src      = vfs.readFile(jermPath);
                    String baseName = replaceStr(vfs.nameOf(jermPath), ".jerm", "");
                    String homeSrc  = vfs.getHomeDir() + "/" + baseName + ".jerm";
                    if (!vfs.isFile(homeSrc)) vfs.writeFile(homeSrc, src);

                    JermerCompiler comp = new JermerCompiler();
                    comp.compile(baseName, src);
                    vfs.writeBinaryFile("/bin/" + baseName + ".jbc",
                        comp.getLastBytecode());
                    vfs.saveToRMS();

                    String bcStr  = new String(comp.getLastBytecode(), "UTF-8");
                    String result = compiler.run(bcStr);
                    return result.length() > 0 ? result : "(program completed)";

                } catch (Exception e) {
                    return "run: error: " + e.getMessage();
                }
            }

            String noExt = "/bin/" + arg;
            if (vfs.isFile(noExt)) {
                try { return compiler.runSource(vfs.readFile(noExt)); }
                catch (Exception e) { return "run: error: " + e.getMessage(); }
            }

            return "run: not found: " + arg + "\n"
                 + "Sources : ls " + vfs.getHomeDir() + "\n"
                 + "Binaries: ls /bin";
        }

        // ================================================================
        // CANVAS v1.4 — with CanvasTerminal launcher
        // ================================================================

        if (name.equals("canvas") && parts.length > 1
                && parts[1].toLowerCase().equals("off")) {
            if (activeCanvas != null) {
                activeCanvas = null;
                compiler.setCanvas(null);
                display.setCurrent(mainScreen);
                return "Canvas closed.";
            }
            if (canvasTerminal != null) {
                canvasTerminal = null;
                display.setCurrent(mainScreen);
                return "Canvas launcher closed.";
            }
            return "canvas: not open";
        }

        if (name.equals("canvas")) {
            try {
                // Open the new graphical Canvas Launcher (v1.4)
                canvasTerminal = new CanvasTerminal(this);
                mainScreen     = mainForm;
                display.setCurrent(canvasTerminal);
                return "Canvas Launcher v1.4 opened.\nUse UP/DOWN + FIRE to run apps.\nBACK to return to terminal.";
            } catch (Exception e) {
                return "canvas: " + e.getMessage();
            }
        }

        // ================================================================
        // AI — using built-in proxy
        // ================================================================

        if (name.equals("ai") || name.equals("aichat")) {
            if (parts.length < 2)
                return "Usage: ai <question>";
            final String q = cmd.substring(name.length() + 1).trim();
            aiTerminal.askAsync(q, new AITerminal.AICallback() {
                public void onResult(String r) {
                    mainForm.appendOutput("AI> " + r);
                }
            });
            return "AI> asking... (proxy: api-dl-j2meuploader)";
        }

        // ================================================================
        // NETWORK TOOLS
        // ================================================================

        if (name.equals("wget")) {
            if (parts.length < 2) return "Usage: wget <url>";
            final String url  = parts[1];
            final String dest = vfs.getCurrentPath() + "/"
                + url.substring(url.lastIndexOf('/') + 1);
            new Thread() {
                public void run() {
                    try {
                        String result = NetworkTask.httpGetSync(PROXY + url);
                        if (result.startsWith("HTTP 200")) {
                            String content = result.substring(result.indexOf('\n') + 1);
                            vfs.writeFile(dest, content);
                            vfs.saveToRMS();
                            mainForm.appendOutput("Saved: " + dest);
                        } else {
                            mainForm.appendOutput("wget: failed " + url);
                        }
                    } catch (Exception e) {
                        mainForm.appendOutput("wget: " + e.getMessage());
                    }
                }
            }.start();
            return "wget: fetching " + url + "...";
        }

        if (name.equals("curl")) {
            if (parts.length < 2) return "Usage: curl <url>";
            return NetworkTask.httpGetSync(PROXY + parts[1]);
        }

        if (name.equals("ping")) {
            if (parts.length < 2) return "Usage: ping <host>";
            final String host  = parts[1];
            final int count    = parts.length > 2 ? safeInt(parts[2], 4) : 4;
            new Thread() {
                public void run() {
                    mainForm.appendOutput(NetworkTask.pingHost(host, count));
                }
            }.start();
            return "ping: " + host + " (" + count + " packets)...";
        }

        // ================================================================
        // THEME
        // ================================================================

        if (name.equals("theme")) {
            if (parts.length < 2)
                return ThemeManager.getInstance().listThemes();

            if (parts[1].equals("export")) {
                String exported  = ThemeManager.getInstance().exportTheme();
                String themePath = vfs.getHomeDir() + "/theme.cfg";
                vfs.writeFile(themePath, exported);
                return "Theme exported to: " + themePath;
            }

            if (parts[1].equals("load")) {
                if (parts.length < 3) return "Usage: theme load <file>";
                String content = vfs.readFile(vfs.resolvePath(parts[2]));
                if (content == null) return "theme: not found: " + parts[2];
                return ThemeManager.getInstance().applyFromFile(content);
            }

            try {
                int idx = Integer.parseInt(parts[1]);
                ThemeManager.getInstance().applyBuiltin(idx);
                mainForm.repaint();
                return "Theme: " + ThemeManager.getInstance().name;
            } catch (Exception e) {
                return "Usage: theme <0-2>";
            }
        }

        if (name.equals("neofetch")) {
            return "  _ ___ ____  __  __ _   ___  __\n"
                 + " | | __| __ \\|  \\/  | | | \\ \\/ /\n"
                 + " | | _||    /| |\\/| | |_| |>  < \n"
                 + " |_|___|_|\\_\\|_|  |_|\\___//_/\\_\\\n"
                 + "\n"
                 + "  OS:      JER MUX v" + VERSION + "\n"
                 + "  User:    " + currentUser + "\n"
                 + "  Home:    " + vfs.getHomeDir() + "\n"
                 + "  CWD:     " + vfs.getCurrentPath() + "\n"
                 + "  JERMER:  v1.4 (opcodes 0-110)\n"
                 + "  Storage: " + (installStoragePath != null
                     ? installStoragePath : "RMS") + "\n"
                 + "  FS:      " + (vfs.isJSR75Available()
                     ? "JSR-75 + RMS" : "RMS only") + "\n"
                 + "  Canvas:  " + (activeCanvas != null
                     ? "active" : canvasTerminal != null
                     ? "launcher" : "inactive") + "\n"
                 + "  AI:      api-dl-j2meuploader proxy\n"
                 + "  Uptime:  " + AppStorage.formatUptime(
                     System.currentTimeMillis() - bootTime) + "\n"
                 + "  VM:      J2ME CLDC 1.1 / MIDP 2.0\n"
                 + "  Shell:   JerMux v" + VERSION;
        }

        // ================================================================
        // Script execution from /bin, /opt
        // ================================================================

        String binPath = "/bin/" + name;
        if (vfs.isFile(binPath)) {
            try { return compiler.runSource(vfs.readFile(binPath)); }
            catch (Exception e) { return name + ": error: " + e.getMessage(); }
        }

        String jbcBin = "/bin/" + name + ".jbc";
        if (vfs.isFile(jbcBin)) {
            try {
                String text   = vfs.readFile(jbcBin);
                String result = compiler.run(text);
                return result.length() > 0 ? result : "(program completed)";
            } catch (Exception e) { return name + ": error: " + e.getMessage(); }
        }

        String optPath = "/opt/" + name;
        if (vfs.isFile(optPath)) {
            try { return compiler.runSource(vfs.readFile(optPath)); }
            catch (Exception e) { return name + ": error: " + e.getMessage(); }
        }

        return name + ": command not found\n"
             + "Type 'help' for available commands";
    }

    // ================================================================
    // Offline package install — pkg off install <path>
    // ================================================================
    private String offlineInstall(String pkgArg) {
        // Resolve path: bare name -> /home/user/<name>.pkg
        String pkgPath;
        if (pkgArg.startsWith("/")) {
            pkgPath = pkgArg;
        } else {
            // try as-is in current dir
            pkgPath = vfs.resolvePath(pkgArg);
            if (!vfs.isFile(pkgPath)) {
                // try home dir
                pkgPath = vfs.getHomeDir() + "/" + pkgArg;
                if (!vfs.isFile(pkgPath) && !pkgArg.endsWith(".pkg")) {
                    pkgPath = vfs.getHomeDir() + "/" + pkgArg + ".pkg";
                }
            }
        }

        if (!vfs.isFile(pkgPath))
            return "pkg off: file not found: " + pkgArg + "\n"
                 + "Put .pkg file in /home/user/ and try:\n"
                 + "  pkg off install " + pkgArg;

        try {
            // Read .pkg bytes from VFS
            byte[] pkgBytes = vfs.readBinaryFile(pkgPath);
            if (pkgBytes == null || pkgBytes.length == 0)
                return "pkg off: empty or unreadable: " + pkgPath;

            printToTerminal("pkg off: installing from " + pkgPath);
            printToTerminal("pkg off: " + pkgBytes.length + " bytes");

            // Delegate to PackageManager's offline installer
            final byte[] bytes = pkgBytes;
            final String path  = pkgPath;
            new Thread() {
                public void run() {
                    pkgManager.installOffline(bytes, path);
                }
            }.start();

            return "pkg off: extracting... (check log for progress)";

        } catch (Exception e) {
            return "pkg off: error: " + e.getMessage();
        }
    }

    // ================================================================
    // File finders
    // ================================================================

    private String findJermFile(String arg) {
        String withExt = arg.endsWith(".jerm") ? arg : arg + ".jerm";
        String p1 = vfs.resolvePath(arg);
        if (vfs.isFile(p1) && p1.endsWith(".jerm")) return p1;
        String p2 = vfs.resolvePath(withExt);
        if (vfs.isFile(p2)) return p2;
        String p3 = vfs.getHomeDir() + "/" + withExt;
        if (vfs.isFile(p3)) return p3;
        String p4 = "/bin/" + withExt;
        if (vfs.isFile(p4)) return p4;
        String p5 = vfs.getCurrentPath() + "/" + withExt;
        if (vfs.isFile(p5)) return p5;
        return null;
    }

    private String findJbcFile(String arg) {
        String withExt = arg.endsWith(".jbc") ? arg : arg + ".jbc";
        String p1 = vfs.resolvePath(arg);
        if (vfs.isFile(p1) && p1.endsWith(".jbc")) return p1;
        String p2 = vfs.resolvePath(withExt);
        if (vfs.isFile(p2)) return p2;
        String p3 = "/bin/" + withExt;
        if (vfs.isFile(p3)) return p3;
        String p4 = vfs.getCurrentPath() + "/" + withExt;
        if (vfs.isFile(p4)) return p4;
        return null;
    }

    // ================================================================
    // Canvas terminal accessor (used by CanvasTerminal)
    // ================================================================
    public void launchCanvasScript(final String src) {
        new Thread() {
            public void run() {
                try {
                    // Create fresh canvas for the script
                    JermerCanvas cv = new JermerCanvas(JerMux.this);
                    activeCanvas = cv;
                    compiler.setCanvas(cv);
                    display.setCurrent(cv);
                    String result = compiler.runSource(src);
                    if (result != null && result.length() > 0)
                        printToTerminal(result);
                } catch (Exception e) {
                    printToTerminal("canvas run: " + e.getMessage());
                }
            }
        }.start();
    }

    // ================================================================
    // Accessors
    // ================================================================
    String    getCurrentUser()    { return currentUser; }
    VirtualFS getVFS()            { return vfs;         }
    public Display getDisplay()   { return display;     }
    public long    getBootTime()  { return bootTime;    }
    public int  getSessionCount() { return sessionCount; }
    public PackageManager getPackageManager() { return pkgManager; }
    public int  getActiveSession()   { return activeSession;   }
    public int  getActiveWorkspace() { return activeWorkspace; }
    public JermerCompiler getCompiler() { return compiler; }

    public void showHome()     { display.setCurrent(mainForm); }
    public void showTerminal() { display.setCurrent(mainForm); }
    public void showDesktop()  { showHome(); }
    public void showMainMenu() { showHome(); }

    public void showFileBrowser() {
        Alert a = new Alert("Info", "Use 'ls' and 'cd' commands", null, AlertType.INFO);
        display.setCurrent(a, mainForm);
    }

    public void showPackageManager() { printToTerminal("pkg: type 'pkg list'"); }
    public void showAIChat()         { printToTerminal("ai: type 'ai <question>'"); }
    public void printToTerminal_safe(final String msg) { printToTerminal(msg); }

    public void showScript(String p, boolean c) {
        if (p == null) return;
        final String fp = p;
        new Thread() {
            public void run() {
                String src = vfs.readFile(fp);
                if (src == null) { printToTerminal("script: not found: " + fp); return; }
                try { printToTerminal(compiler.runSource(src)); }
                catch (Exception e) { printToTerminal("script: error: " + e.getMessage()); }
            }
        }.start();
    }

    public void addBgTask(String n)           { bgTasks.addElement(n); }
    public void openMediaFile(String url)     { printToTerminal("media: " + url); }
    public void showPowerRenameWithFiles(String n, String p) {
        printToTerminal("rename: use 'mv <src> <dest>'"); }
    public void showTool(int id) {
        switch (id) {
            case 1: showFileBrowser();    break;
            case 2: showPackageManager(); break;
            default: showTerminal();      break;
        }
    }

    // ================================================================
    // Static utilities
    // ================================================================

    public static String[] split(String s, char delim) {
        Vector v = new Vector();
        int start = 0;
        for (int i = 0; i <= s.length(); i++) {
            if (i == s.length() || s.charAt(i) == delim) {
                String part = s.substring(start, i).trim();
                if (part.length() > 0) v.addElement(part);
                start = i + 1;
            }
        }
        String[] arr = new String[v.size()];
        for (int i = 0; i < arr.length; i++)
            arr[i] = (String) v.elementAt(i);
        return arr;
    }

    public static String replaceStr(String s, String from, String to) {
        if (from == null || from.length() == 0) return s;
        StringBuffer sb = new StringBuffer();
        int i = 0;
        while (i <= s.length() - from.length()) {
            if (s.substring(i, i + from.length()).equals(from)) {
                sb.append(to); i += from.length();
            } else {
                sb.append(s.charAt(i++));
            }
        }
        sb.append(s.substring(i));
        return sb.toString();
    }

    public static String trim(String s) {
        if (s == null) return "";
        return s.trim();
    }

    private static int safeInt(String s, int def) {
        try { return Integer.parseInt(s); }
        catch (Exception e) { return def; }
    }
}

// ====================================================================
// TerminalForm — Canvas-based terminal UI (black + green theme)
// ====================================================================
class TerminalForm extends Canvas implements CommandListener {

    private static final int C_BG      = 0x000000;
    private static final int C_GREEN   = 0x00FF00;
    private static final int C_DKGREEN = 0x004400;
    private static final int C_LIME    = 0x00CC00;
    private static final int C_PROMPT  = 0x00FF44;
    private static final int C_BORDER  = 0x003300;
    private static final int C_BTN_BG  = 0x001A00;
    private static final int C_BTN_HL  = 0x005500;
    private static final int C_BTN_BR  = 0x007700;
    private static final int C_HEADER  = 0x001100;
    private static final int C_CURSOR  = 0x00FF00;
    private static final int C_AI      = 0x00FFCC;
    private static final int C_ERR     = 0xFF4444;
    private static final int C_INFO    = 0xFFFF00;
    private static final int C_DIR     = 0x00BFFF;
    private static final int C_COMPILE = 0x00FF88;
    private static final int C_CANVAS  = 0xFF88FF;

    private static final String[] QKEY_LABELS = {
        "help", "ls", "run", "pkg", "canvas"
    };
    private static final String[] QKEY_CMDS = {
        "help", "ls", "run ", "pkg list", "canvas"
    };
    private int selectedKey = 0;

    private StringBuffer outputBuffer = new StringBuffer();
    private String[]     outputLines  = new String[0];
    private int          scrollOffset = 0;

    private Font fontMono;
    private Font fontTiny;
    private int  lineH;
    private int  charW;

    private int screenW, screenH;
    private int headerH = 16;
    private int footerH = 38;
    private int outputH;
    private int btnW;

    private JerMux app;
    private String user;

    private Command cmdExit  = new Command("Exit",  Command.EXIT,   0);
    private Command cmdType  = new Command("Type",  Command.OK,     0);
    private Command cmdClear = new Command("Clear", Command.SCREEN, 1);

    private boolean cursorVisible = true;

    public TerminalForm(JerMux app, String user) {
        this.app  = app;
        this.user = user;

        setFullScreenMode(true);
        screenW = getWidth();
        screenH = getHeight();

        fontMono = Font.getFont(Font.FACE_MONOSPACE, Font.STYLE_BOLD,  Font.SIZE_SMALL);
        fontTiny = Font.getFont(Font.FACE_MONOSPACE, Font.STYLE_PLAIN, Font.SIZE_SMALL);

        lineH  = fontMono.getHeight() + 1;
        charW  = fontMono.charWidth('M');
        outputH = screenH - headerH - footerH;
        btnW    = screenW / QKEY_LABELS.length;

        addCommand(cmdExit);
        addCommand(cmdType);
        addCommand(cmdClear);
        setCommandListener(this);

        appendOutput("JER MUX v" + JerMux.VERSION);
        appendOutput("JERMER Language v1.4");
        appendOutput("Opcodes: 0-110");
        appendOutput("----------------------------");
        appendOutput("'help'      = commands list");
        appendOutput("'run hello' = run program");
        appendOutput("'canvas'    = Canvas Launcher");
        appendOutput("'ai <q>'    = built-in AI");
        appendOutput("[1-5]=key  FIRE=type  0=clear");
        appendOutput(user + "@jermux:~$ ");

        new Thread() {
            public void run() {
                while (true) {
                    try { Thread.sleep(600); } catch (Exception e) {}
                    cursorVisible = !cursorVisible;
                    repaint();
                }
            }
        }.start();
    }

    synchronized void appendOutput(String text) {
        if (text == null || text.length() == 0) return;
        String[] raw = JerMux.split(text, '\n');
        for (int i = 0; i < raw.length; i++)
            outputBuffer.append(raw[i]).append("\n");
        if (outputBuffer.length() > 8192)
            outputBuffer.delete(0, outputBuffer.length() - 8192);
        rebuildLines();
        int maxLines = outputH / lineH;
        if (outputLines.length > maxLines)
            scrollOffset = outputLines.length - maxLines;
        repaint();
    }

    synchronized void clearOutput() {
        outputBuffer = new StringBuffer();
        outputLines  = new String[0];
        scrollOffset = 0;
        repaint();
    }

    private void rebuildLines() {
        String   full    = outputBuffer.toString();
        String[] raw     = JerMux.split(full, '\n');
        int      maxChars = Math.max(10, (screenW - 6) / (charW > 0 ? charW : 6));
        Vector lines = new Vector();
        for (int i = 0; i < raw.length; i++) {
            String s = raw[i];
            if (s.length() == 0) { lines.addElement(""); continue; }
            while (s.length() > maxChars) {
                lines.addElement(s.substring(0, maxChars));
                s = s.substring(maxChars);
            }
            lines.addElement(s);
        }
        outputLines = new String[lines.size()];
        for (int i = 0; i < outputLines.length; i++)
            outputLines[i] = (String) lines.elementAt(i);
    }

    protected void paint(Graphics g) {
        screenW = getWidth();
        screenH = getHeight();
        outputH = screenH - headerH - footerH;
        btnW    = screenW / QKEY_LABELS.length;

        g.setColor(C_BG);
        g.fillRect(0, 0, screenW, screenH);

        // Header
        g.setColor(C_HEADER);
        g.fillRect(0, 0, screenW, headerH);
        g.setColor(C_GREEN);
        g.fillRect(0, 0, 3, headerH);
        g.setFont(fontTiny);
        VirtualFS vfs = app.getVFS();
        String cwd = vfs != null ? vfs.getCurrentPath() : "~";
        g.setColor(C_GREEN);
        g.drawString(" JerMux v" + JerMux.VERSION + " " + user + ":" + cwd,
            4, 1, Graphics.TOP | Graphics.LEFT);
        g.setColor(C_BORDER);
        g.drawLine(0, headerH - 1, screenW, headerH - 1);
        g.setColor(C_GREEN);
        g.drawLine(0, headerH - 1, screenW / 3, headerH - 1);

        // Output area
        g.setColor(C_BG);
        g.fillRect(0, headerH, screenW, outputH);

        int maxLines  = outputH / lineH;
        int startLine = scrollOffset;
        int endLine   = Math.min(outputLines.length, startLine + maxLines);

        g.setFont(fontMono);
        for (int i = startLine; i < endLine; i++) {
            String line = outputLines[i];
            int y       = headerH + (i - startLine) * lineH + 1;
            g.setColor(colorForLine(line));
            g.drawString(line, 2, y, Graphics.TOP | Graphics.LEFT);
        }

        // Cursor
        if (cursorVisible && endLine > startLine) {
            String lastLine = outputLines[endLine - 1];
            int lastY = headerH + (endLine - startLine - 1) * lineH + 1;
            int cx    = 2 + fontMono.stringWidth(lastLine);
            g.setColor(C_CURSOR);
            g.fillRect(cx, lastY, charW, lineH - 1);
        }

        // Scrollbar
        if (outputLines.length > maxLines) {
            int sbX = screenW - 3, sbH = outputH, sbY = headerH;
            int tH  = Math.max(4, sbH * maxLines / outputLines.length);
            int tY  = sbY + (outputLines.length > 0
                ? sbH * scrollOffset / outputLines.length : 0);
            g.setColor(C_BORDER); g.fillRect(sbX, sbY, 3, sbH);
            g.setColor(C_GREEN);  g.fillRect(sbX, tY,  3, tH);
        }

        g.setColor(C_BORDER);
        g.drawLine(0, headerH + outputH, screenW, headerH + outputH);

        // Footer
        int footerY = screenH - footerH;
        g.setColor(C_HEADER);
        g.fillRect(0, footerY, screenW, footerH);
        g.setColor(C_GREEN);
        g.drawLine(0, footerY, screenW / 2, footerY);
        g.setColor(C_BORDER);
        g.drawLine(screenW / 2, footerY, screenW, footerY);

        g.setFont(fontTiny);
        g.setColor(0x004400);
        g.drawString("1-5:key  L/R:nav  OK:type  U/D:scroll",
            2, footerY + 1, Graphics.TOP | Graphics.LEFT);

        int btnY = footerY + 12;
        int btnH = footerH - 14;

        for (int i = 0; i < QKEY_LABELS.length; i++) {
            int bx  = i * btnW;
            boolean sel = (i == selectedKey);

            g.setColor(sel ? C_BTN_HL : C_BTN_BG);
            g.fillRect(bx + 1, btnY, btnW - 2, btnH);
            g.setColor(sel ? C_GREEN : C_BTN_BR);
            g.drawRect(bx + 1, btnY, btnW - 2, btnH);

            if (i > 0) { g.setColor(C_BORDER); g.drawLine(bx, btnY, bx, btnY + btnH); }

            g.setFont(fontTiny);
            g.setColor(sel ? C_GREEN : 0x007700);
            g.drawString(QKEY_LABELS[i], bx + btnW / 2,
                btnY + (btnH - fontTiny.getHeight()) / 2,
                Graphics.TOP | Graphics.HCENTER);

            if (sel) {
                g.setColor(C_DKGREEN);
                g.drawString("[" + (i + 1) + "]", bx + 2, btnY + 1,
                    Graphics.TOP | Graphics.LEFT);
            }
        }
    }

    private int colorForLine(String line) {
        if (line == null || line.length() == 0) return C_LIME;
        if (line.startsWith(user + "@"))        return C_PROMPT;
        if (line.startsWith("JER MUX") || line.startsWith("JERMER")) return C_GREEN;
        if (line.startsWith("==="))             return C_GREEN;
        if (line.startsWith("  --"))            return C_DKGREEN;
        if (line.startsWith("AI>"))             return C_AI;
        if (line.indexOf("canvas") >= 0 || line.indexOf("Canvas") >= 0) return C_CANVAS;
        if (line.startsWith("Source :") || line.startsWith("Binary :")
            || line.startsWith("Run    :") || line.startsWith("Compiled")) return C_COMPILE;
        if (line.startsWith("ERR") || line.startsWith("error")
            || line.indexOf("not found") >= 0 || line.startsWith("pkg off: error")) return C_ERR;
        if (line.startsWith("wget:") || line.startsWith("Fetching")
            || line.startsWith("Saved:") || line.startsWith("[INFO]")) return C_INFO;
        if (line.endsWith("/"))  return C_DIR;
        if (line.startsWith("---")) return C_BORDER;
        if (line.startsWith("#")) return 0x666666;
        return C_LIME;
    }

    protected void keyPressed(int keyCode) {
        int action = 0;
        try { action = getGameAction(keyCode); } catch (Exception e) {}

        if (action == LEFT  || keyCode == -3) {
            selectedKey = (selectedKey - 1 + QKEY_LABELS.length) % QKEY_LABELS.length;
            repaint(); return;
        }
        if (action == RIGHT || keyCode == -4) {
            selectedKey = (selectedKey + 1) % QKEY_LABELS.length;
            repaint(); return;
        }
        if (action == FIRE  || keyCode == -5) {
            app.showInputBoxWith(QKEY_CMDS[selectedKey]); return;
        }
        if (action == UP    || keyCode == -1) {
            if (scrollOffset > 0) { scrollOffset -= 2; if (scrollOffset < 0) scrollOffset = 0; repaint(); }
            return;
        }
        if (action == DOWN  || keyCode == -2) {
            int maxLines  = outputH / lineH;
            int maxScroll = Math.max(0, outputLines.length - maxLines);
            if (scrollOffset < maxScroll) {
                scrollOffset = Math.min(scrollOffset + 2, maxScroll); repaint();
            }
            return;
        }
        if (keyCode >= '1' && keyCode <= '5') {
            int idx = keyCode - '1';
            if (idx < QKEY_LABELS.length) {
                selectedKey = idx; repaint();
                app.showInputBoxWith(QKEY_CMDS[idx]);
            }
            return;
        }
        if (keyCode == '0') {
            clearOutput();
            appendOutput("JER MUX v" + JerMux.VERSION);
            appendOutput(user + "@jermux:~$ ");
            return;
        }
        app.showInputBox();
    }

    public void commandAction(Command c, Displayable d) {
        if (c == cmdExit) {
            app.destroyApp(true);
        } else if (c == cmdType) {
            app.showInputBox();
        } else if (c == cmdClear) {
            clearOutput();
            appendOutput("JER MUX v" + JerMux.VERSION);
            VirtualFS vfs = app.getVFS();
            appendOutput(app.getCurrentUser() + "@jermux:"
                + (vfs != null ? vfs.getCurrentPath() : "~") + "$ ");
        }
    }
}

// ====================================================================
// CanvasTerminal — v1.4 Graphical Launcher
// Shows all canvas-capable .jerm/.jbc files with UP/DOWN + FIRE nav
// ====================================================================
class CanvasTerminal extends Canvas {

    private JerMux  app;
    private Vector  apps      = new Vector();
    private int     selected  = 0;
    private Font    font;
    private int     lineH;

    private static final int C_BG       = 0x000000;
    private static final int C_HEADER   = 0x003300;
    private static final int C_GREEN    = 0x00FF00;
    private static final int C_SEL_BG   = 0x005500;
    private static final int C_SEL_TEXT = 0x000000;
    private static final int C_LIST     = 0x00CC00;
    private static final int C_FOOTER   = 0x001A00;
    private static final int C_DIM      = 0x004400;

    public CanvasTerminal(JerMux app) {
        this.app = app;
        setFullScreenMode(true);
        font  = Font.getFont(Font.FACE_MONOSPACE, Font.STYLE_BOLD, Font.SIZE_SMALL);
        lineH = font.getHeight() + 4;
        scanCanvasApps();
    }

    private void scanCanvasApps() {
        apps.removeAllElements();
        VirtualFS vfs = app.getVFS();
        String homeDir = vfs.getHomeDir();

        // Scan home dir for .jerm files that contain "canvas on"
        String[] files = vfs.listChildren(homeDir);
        for (int i = 0; i < files.length; i++) {
            String f = vfs.nameOf(files[i]);
            if (f.endsWith(".jerm") || f.endsWith(".jbc")) {
                String src = vfs.readFile(files[i]);
                if (src != null
                    && src.toLowerCase().indexOf("canvas on") >= 0) {
                    apps.addElement(f);
                }
            }
        }

        // Also scan /bin for .jbc
        String[] binFiles = vfs.listChildren("/bin");
        for (int i = 0; i < binFiles.length; i++) {
            String f = vfs.nameOf(binFiles[i]);
            if (f.endsWith(".jbc")) {
                String src = vfs.readFile(binFiles[i]);
                if (src != null
                    && src.toLowerCase().indexOf("canvas on") >= 0) {
                    // Only add if not already in list (by name sans ext)
                    String base = JerMux.replaceStr(f, ".jbc", "");
                    boolean found = false;
                    for (int j = 0; j < apps.size(); j++) {
                        String a = JerMux.replaceStr(
                            (String) apps.elementAt(j), ".jerm", "");
                        if (a.equals(base)) { found = true; break; }
                    }
                    if (!found) apps.addElement(f);
                }
            }
        }

        // Fallback demos if nothing found
        if (apps.size() == 0) {
            apps.addElement("canvas_demo.jerm");
            apps.addElement("[no canvas apps — add .jerm with 'canvas on']");
        }
    }

    protected void paint(Graphics g) {
        int w = getWidth();
        int h = getHeight();

        // Background
        g.setColor(C_BG);
        g.fillRect(0, 0, w, h);

        // Header bar
        g.setColor(C_HEADER);
        g.fillRect(0, 0, w, 26);
        g.setColor(C_GREEN);
        g.fillRect(0, 0, w, 2);
        g.setFont(font);
        g.setColor(C_GREEN);
        g.drawString("JER MUX CANVAS v1.4", w / 2, 5,
            Graphics.TOP | Graphics.HCENTER);
        g.setColor(C_DIM);
        g.drawString("[Canvas Launcher]", w / 2, 5 + font.getHeight(),
            Graphics.TOP | Graphics.HCENTER);

        // Separator
        g.setColor(C_GREEN);
        g.drawLine(0, 26, w, 26);

        // App list
        int listY = 32;
        for (int i = 0; i < apps.size(); i++) {
            String entry = (String) apps.elementAt(i);
            // Strip extension for display
            String disp = entry;
            if (disp.endsWith(".jerm")) disp = disp.substring(0, disp.length() - 5);
            if (disp.endsWith(".jbc"))  disp = disp.substring(0, disp.length() - 4);

            int y = listY + i * lineH;
            if (i == selected) {
                g.setColor(C_SEL_BG);
                g.fillRect(4, y, w - 8, lineH - 1);
                g.setColor(C_GREEN);
                g.drawRect(4, y, w - 8, lineH - 1);
                g.setColor(C_GREEN);
            } else {
                g.setColor(C_LIST);
            }
            g.setFont(font);
            g.drawString((i == selected ? "> " : "  ") + disp,
                10, y + 2, Graphics.TOP | Graphics.LEFT);

            // Extension badge
            g.setColor(C_DIM);
            Font tiny = Font.getFont(Font.FACE_MONOSPACE,
                Font.STYLE_PLAIN, Font.SIZE_SMALL);
            g.setFont(tiny);
            String badge = entry.endsWith(".jbc") ? "[jbc]" : "[jerm]";
            g.drawString(badge, w - 4, y + 4, Graphics.TOP | Graphics.RIGHT);
        }

        // Footer
        int footH = 22;
        g.setColor(C_FOOTER);
        g.fillRect(0, h - footH, w, footH);
        g.setColor(C_GREEN);
        g.drawLine(0, h - footH, w, h - footH);
        g.setFont(Font.getFont(Font.FACE_MONOSPACE,
            Font.STYLE_PLAIN, Font.SIZE_SMALL));
        g.setColor(C_GREEN);
        g.drawString("UP/DOWN  FIRE=Run  BACK=Exit",
            w / 2, h - footH + 4, Graphics.TOP | Graphics.HCENTER);
    }

    protected void keyPressed(int keyCode) {
        int action = 0;
        try { action = getGameAction(keyCode); } catch (Exception e) {}

        if (action == UP || keyCode == -1) {
            if (selected > 0) { selected--; repaint(); }
        } else if (action == DOWN || keyCode == -2) {
            if (selected < apps.size() - 1) { selected++; repaint(); }
        } else if (action == FIRE || keyCode == -5) {
            String entry = (String) apps.elementAt(selected);
            if (entry.startsWith("[")) return; // placeholder
            app.printToTerminal("Launching: " + entry);
            launchSelected(entry);
        } else if (keyCode == -11 || action == Canvas.LEFT) {
            // BACK key (common keycodes: -11, or left softkey)
            app.showTerminal();
        }
    }

    private void launchSelected(final String filename) {
        new Thread() {
            public void run() {
                try {
                    VirtualFS vfs = app.getVFS();
                    String src = null;

                    // Try home dir first, then /bin
                    String p1 = vfs.getHomeDir() + "/" + filename;
                    if (vfs.isFile(p1)) {
                        src = vfs.readFile(p1);
                    } else {
                        String p2 = "/bin/" + filename;
                        if (vfs.isFile(p2)) src = vfs.readFile(p2);
                    }

                    if (src != null) {
                        app.launchCanvasScript(src);
                    } else {
                        app.printToTerminal("canvas: not found: " + filename);
                        app.showTerminal();
                    }
                } catch (Exception e) {
                    app.printToTerminal("canvas: " + e.getMessage());
                    app.showTerminal();
                }
            }
        }.start();
    }
}
