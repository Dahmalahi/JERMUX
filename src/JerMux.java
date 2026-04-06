import javax.microedition.midlet.*;
import javax.microedition.lcdui.*;
import java.util.*;

/**
 * JER MUX v1.3  --  J2ME + JERMER Language
 * Terminal UI with quick-keys, canvas support, VirtualFS
 * JERMER v1.3: Arrays, Subroutines, Canvas, Files, Bit ops
 */
public class JerMux extends MIDlet implements CommandListener {

    // ================================================================
    // Display & Screens
    // ================================================================
    Display     display;
    Displayable mainScreen;   // kept for canvas goBack()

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
    // Constants
    // ================================================================
    public static final String VERSION   = "1.3";
    public static final String PROXY     =
        "http://cf-proxy.ndukadavid70.workers.dev/?url=";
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

    // ---- Active canvas (null when not in canvas mode) ----------------
    private JermerCanvas activeCanvas = null;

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
        AppStorage.logBoot("INFO",
            "JER MUX v" + VERSION + " starting");

        if (!AppStorage.isInstalled()) {
            showInstallScreen();
        } else {
            String user = AppStorage.loadSetting("default_user");
            String pass = AppStorage.loadSetting("default_pass");
            if (user == null || user.length() == 0) user = "user";
            if (pass == null || pass.length() == 0) pass = "1234";
            currentUser = user;
            launchHome(user, pass);
        }
    }

    public void pauseApp() {}

    public void destroyApp(boolean u) {
        AppStorage.logBoot("INFO", "JER MUX shutdown");
        if (vfs != null) {
            vfs.closeAllHandles(); // flush any open file handles
            vfs.saveToRMS();
        }
        notifyDestroyed();
    }

    // ================================================================
    // Install screen
    // ================================================================
    private void showInstallScreen() {
        final Form installForm =
            new Form("JER MUX v" + VERSION + " Setup");
        installForm.append("Welcome to JER MUX!\n\n");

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
                    finishInstall(user, pass);
                } else {
                    destroyApp(true);
                }
            }
        });
        display.setCurrent(installForm);
    }

    public void finishInstall(String user, String pass) {
        AppStorage.markInstalled();
        AppStorage.saveSetting("default_user", user);
        AppStorage.saveSetting("default_pass", pass);
        currentUser = user;
        launchHome(user, pass);
    }

    // ================================================================
    // launchHome
    // ================================================================
    private void launchHome(String user, String pass) {
        vfs = new VirtualFS();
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
                "Type 'ls' to list files.\n" +
                "Type 'pkg install hello' to install.\n" +
                "Type 'run hello' to run programs.\n" +
                "Type 'canvas' to open canvas mode.\n" +
                "Type 'cat jermer-ref.txt' for language ref.\n");

            // Default hello.jerm — v1.3 syntax
            String helloSrc =
                "# hello.jerm — JERMER v1.3\n" +
                "println \"Hello from JER MUX v1.3!\"\n" +
                "set i 3\n" +
                "label loop\n" +
                "print \"Count: \"\n" +
                "printv i\n" +
                "dec i\n" +
                "ifgt i 0 loop\n" +
                "println \"Done!\"\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/hello.jerm", helloSrc);

            // Default canvas demo — v1.3
            String canvasSrc =
                "# canvas_demo.jerm — JERMER v1.3 canvas\n" +
                "canvas on\n" +
                "setbg 0 0 0\n" +
                "clearscreen\n" +
                "setcolor 0 255 0\n" +
                "fillrect 10 10 100 60\n" +
                "setcolor 0 0 0\n" +
                "drawtext 18 35 \"JER MUX v1.3\"\n" +
                "setcolor 255 255 0\n" +
                "circle 64 80 20\n" +
                "refresh\n" +
                "waitkey k\n" +
                "canvas off\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/canvas_demo.jerm",
                canvasSrc);

            // Default array demo
            String arraySrc =
                "# array_demo.jerm — JERMER v1.3 arrays\n" +
                "array data 5\n" +
                "setarr data 0 42\n" +
                "setarr data 1 100\n" +
                "setarr data 2 7\n" +
                "getarr r data 0\n" +
                "print \"data[0]= \"\n" +
                "printv r\n" +
                "arrlen len data\n" +
                "print \"Length: \"\n" +
                "printv len\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/array_demo.jerm",
                arraySrc);

            // Default file I/O demo
            String fileSrc =
                "# file_demo.jerm — JERMER v1.3 file I/O\n" +
                "fopen f \"/tmp/test.txt\" w\n" +
                "fwrite f \"Hello from JERMER v1.3\\n\"\n" +
                "fwrite f \"Line 2\\n\"\n" +
                "fclose f\n" +
                "fopen g \"/tmp/test.txt\" r\n" +
                "fread line g\n" +
                "println line\n" +
                "fclose g\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/file_demo.jerm",
                fileSrc);

            // Auto-compile hello.jerm
            try {
                JermerCompiler comp = new JermerCompiler();
                comp.compile("hello", helloSrc);
                vfs.writeBinaryFile("/bin/hello.jbc",
                    comp.getLastBytecode());
            } catch (Exception e) { /* non-fatal */ }

            vfs.saveToRMS();
        }

        pkgManager = new PackageManager(this);
        compiler   = new JermerCompiler();
        aiTerminal = new AITerminal(PROXY);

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
    void showInputBox() { showInputBoxWith(""); }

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
    // CommandListener
    // ================================================================
    public void commandAction(Command c, Displayable d) {
        if (c == cmdExit) {
            destroyApp(true);

        } else if (c == cmdRun) {
            final String cmd = cmdInput.getString().trim();
            cmdInput.setString("");

            if (cmd.length() > 0) {
                cmdHistory.addElement(cmd);
                if (cmdHistory.size() > 50)
                    cmdHistory.removeElementAt(0);
                historyIndex = -1;

                mainForm.appendOutput(
                    currentUser + "@jermux:" +
                    vfs.getCurrentPath() + "$ " + cmd);

                new Thread() {
                    public void run() {
                        String result = executeCommand(cmd);
                        if (result != null && result.length() > 0)
                            mainForm.appendOutput(result);
                        // Refresh prompt with updated cwd
                        String prompt = currentUser + "@jermux:"
                            + vfs.getCurrentPath() + "$ ";
                        cmdInput = new TextBox(
                            prompt, "", 512, TextField.ANY);
                        cmdInput.addCommand(cmdRun);
                        cmdInput.addCommand(cmdBack);
                        cmdInput.setCommandListener(JerMux.this);
                        display.setCurrent(cmdInput);
                    }
                }.start();

            } else {
                mainForm.appendOutput(currentUser + "@jermux:"
                    + vfs.getCurrentPath() + "$ ");
                display.setCurrent(cmdInput);
            }

        } else if (c == cmdBack) {
            // If canvas is active, close it
            if (activeCanvas != null) {
                activeCanvas = null;
                compiler.setCanvas(null);
            }
            display.setCurrent(mainForm);

        } else if (c == cmdClear) {
            mainForm.clearOutput();
            mainForm.appendOutput("JER MUX v" + VERSION);
            showInputBox();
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
        // HELP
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
                 + "  find <name>     find files\n"
                 + "  df              filesystem info\n"
                 + "  stat <f>        file info\n"
                 + "  head <f>        first 10 lines\n"
                 + "  tail <f>        last 10 lines\n"
                 + "  wc <f>          word count\n"
                 + "  grep <p> <f>    search in file\n"
                 + "-- System --\n"
                 + "  echo <text>     print text\n"
                 + "  clear           clear screen\n"
                 + "  ver             version info\n"
                 + "  whoami          current user\n"
                 + "  uptime          system uptime\n"
                 + "  env             environment\n"
                 + "  uname           system info\n"
                 + "  neofetch        system banner\n"
                 + "  history         cmd history\n"
                 + "  log             boot log\n"
                 + "  handles         open file handles\n"
                 + "-- Packages --\n"
                 + "  pkg list        list installed\n"
                 + "  pkg install <n> install pkg\n"
                 + "  pkg remove <n>  remove pkg\n"
                 + "  pkg search <n>  search repo\n"
                 + "  pkg update <n>  check/upgrade pkg\n"
                 + "  pkg upgrade     upgrade all\n"
                 + "  pkg info <n>    package details\n"
                 + "  pkg cache clear clear repo cache\n"
                 + "-- JERMER v1.3 --\n"
                 + "  jerm <file>     compile .jerm\n"
                 + "  run <name>      run program (.jbc or .jerm)\n"
                 + "  canvas          open graphical canvas\n"
                 + "  canvas off      close canvas\n"
                 + "  jerm --version  show JERMER version\n"
                 + "-- Tools --\n"
                 + "  ai <question>   ask AI\n"
                 + "  theme <0-2>     change theme\n"
                 + "  theme export    export theme\n"
                 + "  wget <url>      download file\n"
                 + "  curl <url>      fetch URL\n"
                 + "  ping <host>     ping host\n"
                 + "  exit            quit";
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
            mainForm.clearOutput(); return "";
        }

        if (name.equals("ver") || name.equals("version")) {
            return "JER MUX v"  + VERSION + "\n"
                 + "JERMER Lang v1.3\n"
                 + "J2ME CLDC 1.1 / MIDP 2.0\n"
                 + "Opcodes: 0-81\n"
                 + "Features: Arrays, Subroutines, Canvas,\n"
                 + "          Files, Bit ops, Strings\n"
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
            return AppStorage.formatTime(
                System.currentTimeMillis());
        }

        if (name.equals("uname")) {
            return "JerMux " + VERSION
                 + " J2ME CLDC/MIDP arm JERMER-v1.3";
        }

        if (name.equals("env")) {
            return "USER="    + currentUser + "\n"
                 + "HOME="    + vfs.getHomeDir() + "\n"
                 + "PWD="     + vfs.getCurrentPath() + "\n"
                 + "PATH=/bin:/usr/bin:/opt\n"
                 + "VERSION=" + VERSION + "\n"
                 + "JERMER=1.3\n"
                 + "SHELL=jermux\n"
                 + "TERM=jermux-" + VERSION;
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

        if (name.equals("log")) {
            return AppStorage.readBootLog();
        }

        // ---- handles: show open file handles ----
        if (name.equals("handles")) {
            return "Open handles:\n" + vfs.listOpenHandles();
        }

        // ================================================================
        // FILESYSTEM
        // ================================================================

        if (name.equals("pwd")) {
            return vfs.getCurrentPath();
        }

        if (name.equals("cd")) {
            String target = parts.length > 1 ? parts[1] : "~";
            if (target.equals("-")) target = vfs.getHomeDir();
            String resolved = vfs.resolvePath(target);
            String result   = vfs.setCurrentPath(resolved);
            return result == null
                ? "cd: not a directory: " + target : "";
        }

        if (name.equals("ls")) {
            String dir = parts.length > 1
                ? vfs.resolvePath(parts[1])
                : vfs.getCurrentPath();
            // Handle flags like -l
            if (parts.length > 1 && parts[1].startsWith("-"))
                dir = vfs.getCurrentPath();
            boolean longFmt = cmd.indexOf("-l") >= 0;
            if (!vfs.isDir(dir))
                return "ls: not a directory: " + dir;
            String[] children = vfs.listChildren(dir);
            if (children.length == 0)
                return "(empty directory)";
            StringBuffer sb = new StringBuffer();
            // Dirs first
            for (int i = 0; i < children.length; i++) {
                if (vfs.isDir(children[i])) {
                    if (longFmt)
                        sb.append("d  ").append(vfs.nameOf(children[i]))
                          .append("/\n");
                    else
                        sb.append(vfs.nameOf(children[i])).append("/  ");
                }
            }
            // Then files
            for (int i = 0; i < children.length; i++) {
                if (!vfs.isDir(children[i])) {
                    if (longFmt)
                        sb.append("f  ")
                          .append(vfs.nameOf(children[i]))
                          .append("  (")
                          .append(vfs.fileSize(children[i]))
                          .append(" B)\n");
                    else
                        sb.append(vfs.nameOf(children[i])).append("  ");
                }
            }
            return sb.toString().trim();
        }

        if (name.equals("cat")) {
            if (parts.length < 2) return "Usage: cat <file>";
            String p = vfs.resolvePath(parts[1]);
            if (!vfs.isFile(p))
                return "cat: no such file: " + parts[1];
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
            if (parts.length < 3)
                return "Usage: write <file> <content>";
            String p   = vfs.resolvePath(parts[1]);
            int    off = parts[0].length() + 1 + parts[1].length() + 1;
            String content = off < cmd.length()
                ? cmd.substring(off) : "";
            vfs.writeFile(p, content); vfs.saveToRMS();
            return "written: " + p;
        }

        // ---- append ----
        if (name.equals("append")) {
            if (parts.length < 3)
                return "Usage: append <file> <content>";
            String p   = vfs.resolvePath(parts[1]);
            int    off = parts[0].length() + 1 + parts[1].length() + 1;
            String content = off < cmd.length()
                ? cmd.substring(off) : "";
            vfs.appendToFile(p, content); vfs.saveToRMS();
            return "appended: " + p;
        }

        if (name.equals("rm")) {
            if (parts.length < 2) return "Usage: rm <file>";
            String p = vfs.resolvePath(parts[1]);
            if (!vfs.isFile(p))
                return "rm: no such file: " + parts[1];
            vfs.deleteFile(p); return "";
        }

        if (name.equals("cp")) {
            if (parts.length < 3)
                return "Usage: cp <src> <dest>";
            String src  = vfs.resolvePath(parts[1]);
            String dest = vfs.resolvePath(parts[2]);
            if (!vfs.isFile(src))
                return "cp: no such file: " + parts[1];
            if (vfs.isDir(dest))
                dest = dest + "/" + vfs.nameOf(src);
            vfs.copyNode(src, dest); vfs.saveToRMS();
            return "cp: " + src + " -> " + dest;
        }

        if (name.equals("mv")) {
            if (parts.length < 3)
                return "Usage: mv <src> <dest>";
            String src  = vfs.resolvePath(parts[1]);
            String dest = vfs.resolvePath(parts[2]);
            if (!vfs.isFile(src))
                return "mv: no such file: " + parts[1];
            if (vfs.isDir(dest))
                dest = dest + "/" + vfs.nameOf(src);
            boolean ok = vfs.copyNode(src, dest);
            if (ok) vfs.deleteFile(src);
            vfs.saveToRMS();
            return ok ? "mv: " + src + " -> " + dest : "mv: failed";
        }

        if (name.equals("find")) {
            if (parts.length < 2) return "Usage: find <name>";
            String[] result = vfs.findFiles(parts[1].toLowerCase());
            if (result.length == 0)
                return "find: no results for: " + parts[1];
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < result.length; i++)
                sb.append(result[i]).append("\n");
            return sb.toString().trim();
        }

        if (name.equals("df")) { return vfs.getStatus(); }

        if (name.equals("stat")) {
            if (parts.length < 2) return "Usage: stat <file>";
            String p = vfs.resolvePath(parts[1]);
            if (!vfs.isFile(p) && !vfs.isDir(p))
                return "stat: not found: " + parts[1];
            return "File: " + p + "\n"
                 + "Type: " + (vfs.isDir(p)
                     ? "directory" : "file") + "\n"
                 + "Size: " + vfs.fileSize(p) + " bytes";
        }

        if (name.equals("head")) {
            if (parts.length < 2) return "Usage: head <file>";
            String p = vfs.resolvePath(parts[1]);
            String content = vfs.readFile(p);
            if (content == null)
                return "head: not found: " + parts[1];
            String[] lines = split(content, '\n');
            StringBuffer sb = new StringBuffer();
            int max = Math.min(lines.length, 10);
            for (int i = 0; i < max; i++)
                sb.append(lines[i]).append("\n");
            return sb.toString().trim();
        }

        // ---- tail ----
        if (name.equals("tail")) {
            if (parts.length < 2) return "Usage: tail <file>";
            String p = vfs.resolvePath(parts[1]);
            String content = vfs.readFile(p);
            if (content == null)
                return "tail: not found: " + parts[1];
            String[] lines = split(content, '\n');
            StringBuffer sb = new StringBuffer();
            int start = Math.max(0, lines.length - 10);
            for (int i = start; i < lines.length; i++)
                sb.append(lines[i]).append("\n");
            return sb.toString().trim();
        }

        if (name.equals("wc")) {
            if (parts.length < 2) return "Usage: wc <file>";
            String p = vfs.resolvePath(parts[1]);
            String content = vfs.readFile(p);
            if (content == null)
                return "wc: not found: " + parts[1];
            String[] lines = split(content, '\n');
            int words = split(content, ' ').length;
            return lines.length + " lines  "
                 + words + " words  "
                 + content.length() + " chars  "
                 + vfs.nameOf(p);
        }

        // ---- grep ----
        if (name.equals("grep")) {
            if (parts.length < 3)
                return "Usage: grep <pattern> <file>";
            String pattern = parts[1].toLowerCase();
            String p       = vfs.resolvePath(parts[2]);
            String content = vfs.readFile(p);
            if (content == null)
                return "grep: not found: " + parts[2];
            String[] lines = split(content, '\n');
            StringBuffer sb = new StringBuffer();
            int found = 0;
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].toLowerCase().indexOf(pattern) >= 0) {
                    sb.append(lines[i]).append("\n");
                    found++;
                }
            }
            return found > 0
                ? sb.toString().trim()
                : "grep: no match for: " + pattern;
        }

        // ================================================================
        // PACKAGE MANAGER
        // ================================================================

        if (name.equals("pkg")) {
            if (parts.length < 2)
                return "Usage: pkg <install|remove|list|search|update|upgrade|info|cache>";
            String sub = parts[1].toLowerCase();

            if (sub.equals("list")) {
                return "Installed packages:\n"
                    + pkgManager.listInstalledFormatted();
            }

            if (sub.equals("install")) {
                if (parts.length < 3)
                    return "Usage: pkg install <name>";
                pkgManager.install(parts[2]);
                return "Fetching: " + parts[2] + "...";
            }

            if (sub.equals("remove")) {
                if (parts.length < 3)
                    return "Usage: pkg remove <name>";
                boolean ok = pkgManager.remove(parts[2]);
                return ok ? "Removed: " + parts[2]
                          : "Not found: " + parts[2];
            }

            if (sub.equals("search")) {
                String term = parts.length > 2 ? parts[2] : "";
                pkgManager.searchRepo(term);
                return "Searching repo...";
            }

            if (sub.equals("repo")) {
                pkgManager.listRepo();
                return "Fetching repo...";
            }

            if (sub.equals("update")) {
                if (parts.length < 3)
                    return "Usage: pkg update <name>";
                pkgManager.upgrade(parts[2]);
                return "Checking: " + parts[2] + "...";
            }

            if (sub.equals("upgrade")) {
                pkgManager.upgradeAll();
                return "Checking all packages...";
            }

            if (sub.equals("info")) {
                if (parts.length < 3)
                    return "Usage: pkg info <name>";
                return pkgManager.getPackageInfo(parts[2]);
            }

            if (sub.equals("cache")) {
                if (parts.length > 2
                    && parts[2].equals("clear")) {
                    pkgManager.clearRepoCache();
                    return "Repo cache cleared.";
                }
                return "Usage: pkg cache clear";
            }

            return "Unknown pkg command: " + sub;
        }

        // ================================================================
        // JERMER v1.3
        // ================================================================

        // ---- jerm --version ----
        if (name.equals("jerm") && parts.length > 1
                && parts[1].equals("--version")) {
            return "JERMER Language v1.3 (DASH ANIMATION V2)\n"
                 + "JER MUX v" + VERSION + "\n"
                 + "Opcodes: 0-81\n"
                 + "Features: Arrays, Subroutines, Canvas,"
                 + " Files, Bit ops";
        }

        // ---- jerm <file|code> ----
        if (name.equals("jerm")) {
            if (parts.length < 2)
                return "Usage:\n"
                     + "  jerm <file.jerm>   compile\n"
                     + "  jerm <name>        compile from home\n"
                     + "  jerm --version     version info\n"
                     + "Example: jerm hello.jerm";

            String arg = parts[1];
            String jermPath = findJermFile(arg);

            if (jermPath != null) {
                try {
                    String src = vfs.readFile(jermPath);
                    String baseName = replaceStr(
                        vfs.nameOf(jermPath), ".jerm", "");

                    String homeSrc = vfs.getHomeDir()
                        + "/" + baseName + ".jerm";
                    if (!vfs.isFile(homeSrc))
                        vfs.writeFile(homeSrc, src);

                    JermerCompiler comp = new JermerCompiler();
                    String compResult = comp.compile(baseName, src);

                    String jbcPath = "/bin/" + baseName + ".jbc";
                    vfs.writeBinaryFile(jbcPath,
                        comp.getLastBytecode());
                    vfs.saveToRMS();

                    return compResult + "\n"
                         + "Source : " + homeSrc + "\n"
                         + "Binary : " + jbcPath + "\n"
                         + "Run    : run " + baseName;

                } catch (Exception e) {
                    return "jerm: compile error: " + e.getMessage();
                }
            }

            // Inline code
            String code = cmd.length() > parts[0].length() + 1
                ? cmd.substring(parts[0].length() + 1).trim()
                : "";
            if (code.length() == 0)
                return "jerm: not found: " + arg;
            try {
                return compiler.runSource(code);
            } catch (Exception e) {
                return "jerm: " + e.getMessage();
            }
        }

        // ---- run <name|file> ----
        if (name.equals("run")) {
            if (parts.length < 2)
                return "Usage:\n"
                     + "  run <name>       run /bin/name.jbc\n"
                     + "  run <name.jbc>   run bytecode\n"
                     + "  run <name.jerm>  compile+run\n"
                     + "Examples:\n"
                     + "  run hello\n"
                     + "  run canvas_demo\n"
                     + "  run array_demo";

            String arg = parts[1];

            // Try .jbc first
            String jbcPath = findJbcFile(arg);
            if (jbcPath != null) {
                try {
                    byte[] bc = null;
                    // Check if stored as binary
                    String text = vfs.readFile(jbcPath);
                    if (text != null && text.length() > 0) {
                        String result = compiler.run(text);
                        return result.length() > 0
                            ? result : "(program completed)";
                    }
                    return "run: empty: " + jbcPath;
                } catch (Exception e) {
                    return "run: error: " + e.getMessage();
                }
            }

            // Try .jerm (compile + run)
            String jermPath = findJermFile(arg);
            if (jermPath != null) {
                try {
                    String src = vfs.readFile(jermPath);
                    String baseName = replaceStr(
                        vfs.nameOf(jermPath), ".jerm", "");

                    String homeSrc = vfs.getHomeDir()
                        + "/" + baseName + ".jerm";
                    if (!vfs.isFile(homeSrc))
                        vfs.writeFile(homeSrc, src);

                    JermerCompiler comp = new JermerCompiler();
                    comp.compile(baseName, src);
                    String jbcOut = "/bin/" + baseName + ".jbc";
                    vfs.writeBinaryFile(jbcOut,
                        comp.getLastBytecode());
                    vfs.saveToRMS();

                    String bcStr = new String(
                        comp.getLastBytecode(), "UTF-8");
                    String result = compiler.run(bcStr);
                    return result.length() > 0
                        ? result : "(program completed)";

                } catch (Exception e) {
                    return "run: error: " + e.getMessage();
                }
            }

            // Try /bin/<name> no extension
            String noExt = "/bin/" + arg;
            if (vfs.isFile(noExt)) {
                try {
                    return compiler.runSource(vfs.readFile(noExt));
                } catch (Exception e) {
                    return "run: error: " + e.getMessage();
                }
            }

            return "run: not found: " + arg + "\n"
                 + "Sources : ls " + vfs.getHomeDir() + "\n"
                 + "Binaries: ls /bin";
        }

        // ================================================================
        // CANVAS v1.3
        // ================================================================

        // ---- canvas off ----
        if (name.equals("canvas") && parts.length > 1
                && parts[1].toLowerCase().equals("off")) {
            if (activeCanvas != null) {
                activeCanvas = null;
                compiler.setCanvas(null);
                display.setCurrent(mainScreen);
                return "Canvas closed.";
            }
            return "canvas: not open";
        }

        // ---- canvas (open) ----
        if (name.equals("canvas")) {
            try {
                JermerCanvas cv = new JermerCanvas(this);
                activeCanvas = cv;
                compiler.setCanvas(cv);
                mainScreen = mainForm; // save for goBack()
                display.setCurrent(cv);
                return "Canvas opened.\n"
                     + "Width : " + cv.getwidth() + "\n"
                     + "Height: " + cv.getheight() + "\n"
                     + "Use 'canvas off' or Back to close.";
            } catch (Exception e) {
                return "canvas: " + e.getMessage();
            }
        }

        // ================================================================
        // TOOLS
        // ================================================================

        // ---- ai ----
        if (name.equals("ai") || name.equals("aichat")) {
            if (parts.length < 2)
                return "Usage: ai <question>";
            final String q = cmd.substring(name.length() + 1).trim();
            aiTerminal.askAsync(q, new AITerminal.AICallback() {
                public void onResult(String r) {
                    mainForm.appendOutput("AI> " + r);
                }
            });
            return "AI> thinking...";
        }

        // ---- wget ----
        if (name.equals("wget")) {
            if (parts.length < 2) return "Usage: wget <url>";
            final String url  = parts[1];
            final String dest = vfs.getCurrentPath() + "/"
                + url.substring(url.lastIndexOf('/') + 1);
            new Thread() {
                public void run() {
                    try {
                        String result = NetworkTask.httpGetSync(
                            JerMux.PROXY + url);
                        if (result.startsWith("HTTP 200")) {
                            String content = result.substring(
                                result.indexOf('\n') + 1);
                            vfs.writeFile(dest, content);
                            vfs.saveToRMS();
                            mainForm.appendOutput("Saved: " + dest);
                        } else {
                            mainForm.appendOutput(
                                "wget: failed " + url);
                        }
                    } catch (Exception e) {
                        mainForm.appendOutput(
                            "wget: " + e.getMessage());
                    }
                }
            }.start();
            return "wget: fetching " + url + "...";
        }

        // ---- curl ----
        if (name.equals("curl")) {
            if (parts.length < 2) return "Usage: curl <url>";
            return NetworkTask.httpGetSync(PROXY + parts[1]);
        }

        // ---- ping ----
        if (name.equals("ping")) {
            if (parts.length < 2) return "Usage: ping <host>";
            final String host = parts[1];
            final int count   = parts.length > 2
                ? safeInt(parts[2], 4) : 4;
            new Thread() {
                public void run() {
                    String r = NetworkTask.pingHost(host, count);
                    mainForm.appendOutput(r);
                }
            }.start();
            return "ping: " + host + " (" + count + " packets)...";
        }

        // ---- theme ----
        if (name.equals("theme")) {
            if (parts.length < 2)
                return ThemeManager.getInstance().listThemes();

            if (parts[1].equals("export")) {
                String exported =
                    ThemeManager.getInstance().exportTheme();
                String themePath = vfs.getHomeDir() + "/theme.cfg";
                vfs.writeFile(themePath, exported);
                return "Theme exported to: " + themePath;
            }

            if (parts[1].equals("load")) {
                if (parts.length < 3)
                    return "Usage: theme load <file>";
                String p = vfs.resolvePath(parts[2]);
                String content = vfs.readFile(p);
                if (content == null)
                    return "theme: not found: " + parts[2];
                return ThemeManager.getInstance()
                    .applyFromFile(content);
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

        // ---- neofetch ----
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
                 + "  JERMER:  v1.3 (opcodes 0-81)\n"
                 + "  FS:      "
                 + (vfs.isJSR75Available()
                     ? "JSR-75 + RMS" : "RMS only") + "\n"
                 + "  Canvas:  "
                 + (activeCanvas != null
                     ? activeCanvas.toString() : "inactive") + "\n"
                 + "  Uptime:  " + AppStorage.formatUptime(
                     System.currentTimeMillis() - bootTime) + "\n"
                 + "  VM:      J2ME CLDC 1.1 / MIDP 2.0\n"
                 + "  Shell:   JerMux v" + VERSION;
        }

        // ================================================================
        // Script execution from /bin and /opt
        // ================================================================

        String binPath = "/bin/" + name;
        if (vfs.isFile(binPath)) {
            try {
                String src = vfs.readFile(binPath);
                return compiler.runSource(src);
            } catch (Exception e) {
                return name + ": error: " + e.getMessage();
            }
        }

        // Try .jbc in /bin
        String jbcBin = "/bin/" + name + ".jbc";
        if (vfs.isFile(jbcBin)) {
            try {
                String text = vfs.readFile(jbcBin);
                String result = compiler.run(text);
                return result.length() > 0
                    ? result : "(program completed)";
            } catch (Exception e) {
                return name + ": error: " + e.getMessage();
            }
        }

        String optPath = "/opt/" + name;
        if (vfs.isFile(optPath)) {
            try {
                return compiler.runSource(vfs.readFile(optPath));
            } catch (Exception e) {
                return name + ": error: " + e.getMessage();
            }
        }

        return name + ": command not found\n"
             + "Type 'help' for available commands";
    }

    // ================================================================
    // File finders
    // ================================================================

    private String findJermFile(String arg) {
        String withExt = arg.endsWith(".jerm")
            ? arg : arg + ".jerm";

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
        String withExt = arg.endsWith(".jbc")
            ? arg : arg + ".jbc";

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

    public void showHome()     { display.setCurrent(mainForm); }
    public void showTerminal() { showInputBox(); }
    public void showDesktop()  { showHome(); }
    public void showMainMenu() { showHome(); }

    public void showFileBrowser() {
        Alert a = new Alert("Info",
            "Use 'ls' and 'cd' commands",
            null, AlertType.INFO);
        display.setCurrent(a, mainForm);
    }

    public void showPackageManager() {
        printToTerminal("pkg: type 'pkg list'");
        showInputBox();
    }

    public void showAIChat() {
        printToTerminal("ai: type 'ai <question>'");
        showInputBox();
    }

    public void printToTerminal_safe(final String msg) {
        printToTerminal(msg);
    }

    public void showScript(String p, boolean c) {
        if (p == null) return;
        final String fp = p;
        new Thread() {
            public void run() {
                String src = vfs.readFile(fp);
                if (src == null) {
                    printToTerminal("script: not found: " + fp);
                    return;
                }
                try {
                    printToTerminal(compiler.runSource(src));
                } catch (Exception e) {
                    printToTerminal(
                        "script: error: " + e.getMessage());
                }
            }
        }.start();
    }

    public void addBgTask(String n) { bgTasks.addElement(n); }

    public void openMediaFile(String url) {
        printToTerminal("media: " + url);
        showInputBox();
    }

    public void showPowerRenameWithFiles(String n, String p) {
        printToTerminal("rename: use 'mv <src> <dest>'");
        showInputBox();
    }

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

    public static String replaceStr(String s,
            String from, String to) {
        if (from == null || from.length() == 0) return s;
        StringBuffer sb = new StringBuffer();
        int i = 0;
        while (i <= s.length() - from.length()) {
            if (s.substring(i, i + from.length()).equals(from)) {
                sb.append(to);
                i += from.length();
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

    // ---- Colors ------------------------------------------------------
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
    private static final int C_CANVAS  = 0xFF88FF; // canvas msgs

    // ---- Quick-keys v1.3 --------------------------------------------
    private static final String[] QKEY_LABELS = {
        "help", "ls", "run", "pkg", "canvas"
    };
    private static final String[] QKEY_CMDS = {
        "help",
        "ls",
        "run ",
        "pkg list",
        "canvas"
    };
    private int selectedKey = 0;

    // ---- Output buffer -----------------------------------------------
    private StringBuffer outputBuffer = new StringBuffer();
    private String[]     outputLines  = new String[0];
    private int          scrollOffset = 0;

    // ---- Font --------------------------------------------------------
    private Font fontMono;
    private Font fontTiny;
    private int  lineH;
    private int  charW;

    // ---- Layout ------------------------------------------------------
    private int screenW, screenH;
    private int headerH = 16;
    private int footerH = 38;
    private int outputH;
    private int btnW;

    // ---- Refs --------------------------------------------------------
    private JerMux app;
    private String user;

    // ---- Commands ----------------------------------------------------
    private Command cmdExit  = new Command("Exit",  Command.EXIT,   0);
    private Command cmdType  = new Command("Type",  Command.OK,     0);
    private Command cmdClear = new Command("Clear", Command.SCREEN, 1);

    // ---- Cursor blink ------------------------------------------------
    private boolean cursorVisible = true;

    public TerminalForm(JerMux app, String user) {
        this.app  = app;
        this.user = user;

        setFullScreenMode(true);
        screenW = getWidth();
        screenH = getHeight();

        fontMono = Font.getFont(Font.FACE_MONOSPACE,
            Font.STYLE_BOLD,  Font.SIZE_SMALL);
        fontTiny = Font.getFont(Font.FACE_MONOSPACE,
            Font.STYLE_PLAIN, Font.SIZE_SMALL);

        lineH = fontMono.getHeight() + 1;
        charW = fontMono.charWidth('M');
        outputH = screenH - headerH - footerH;
        btnW    = screenW / QKEY_LABELS.length;

        addCommand(cmdExit);
        addCommand(cmdType);
        addCommand(cmdClear);
        setCommandListener(this);

        // Boot messages
        appendOutput("JER MUX v" + JerMux.VERSION);
        appendOutput("JERMER Language v1.3");
        appendOutput("Opcodes: 0-81");
        appendOutput("----------------------------");
        appendOutput("'help'   = commands");
        appendOutput("'run hello' = run program");
        appendOutput("'canvas' = open canvas mode");
        appendOutput("[1-5]=key  FIRE=type  0=clear");

        // Cursor blink thread
        new Thread() {
            public void run() {
                while (true) {
                    try { Thread.sleep(600); }
                    catch (Exception e) {}
                    cursorVisible = !cursorVisible;
                    repaint();
                }
            }
        }.start();
    }

    // ---- Output management ------------------------------------------
    synchronized void appendOutput(String text) {
        if (text == null || text.length() == 0) return;
        String[] raw = JerMux.split(text, '\n');
        for (int i = 0; i < raw.length; i++)
            outputBuffer.append(raw[i]).append("\n");
        // Trim buffer to 8KB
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
        String   full = outputBuffer.toString();
        String[] raw  = JerMux.split(full, '\n');
        int maxChars  = Math.max(10,
            (screenW - 6) / (charW > 0 ? charW : 6));
        Vector lines = new Vector();
        for (int i = 0; i < raw.length; i++) {
            String s = raw[i];
            if (s.length() == 0) {
                lines.addElement(""); continue;
            }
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

    // ---- Paint -------------------------------------------------------
    protected void paint(Graphics g) {
        screenW = getWidth();
        screenH = getHeight();
        outputH = screenH - headerH - footerH;
        btnW    = screenW / QKEY_LABELS.length;

        // Background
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
        g.drawString(" JerMux v" + JerMux.VERSION
            + " " + user + ":" + cwd,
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
        int endLine   = Math.min(outputLines.length,
                                  startLine + maxLines);

        g.setFont(fontMono);
        for (int i = startLine; i < endLine; i++) {
            String line = outputLines[i];
            int y = headerH + (i - startLine) * lineH + 1;
            int color = colorForLine(line);
            g.setColor(color);
            g.drawString(line, 2, y,
                Graphics.TOP | Graphics.LEFT);
        }

        // Cursor
        if (cursorVisible && endLine > startLine) {
            String lastLine = outputLines[endLine - 1];
            int lastY = headerH +
                (endLine - startLine - 1) * lineH + 1;
            int cx = 2 + fontMono.stringWidth(lastLine);
            g.setColor(C_CURSOR);
            g.fillRect(cx, lastY, charW, lineH - 1);
        }

        // Scrollbar
        if (outputLines.length > maxLines) {
            int sbX = screenW - 3;
            int sbH = outputH;
            int sbY = headerH;
            int tH  = Math.max(4,
                sbH * maxLines / outputLines.length);
            int tY  = sbY + (outputLines.length > 0
                ? sbH * scrollOffset / outputLines.length
                : 0);
            g.setColor(C_BORDER);
            g.fillRect(sbX, sbY, 3, sbH);
            g.setColor(C_GREEN);
            g.fillRect(sbX, tY, 3, tH);
        }

        // Output border
        g.setColor(C_BORDER);
        g.drawLine(0, headerH + outputH,
            screenW, headerH + outputH);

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
        g.drawString(
            "1-5:key  L/R:nav  OK:type  U/D:scroll",
            2, footerY + 1,
            Graphics.TOP | Graphics.LEFT);

        // Quick-key buttons
        int btnY = footerY + 12;
        int btnH = footerH - 14;

        for (int i = 0; i < QKEY_LABELS.length; i++) {
            int bx  = i * btnW;
            boolean sel = (i == selectedKey);

            g.setColor(sel ? C_BTN_HL : C_BTN_BG);
            g.fillRect(bx + 1, btnY, btnW - 2, btnH);
            g.setColor(sel ? C_GREEN : C_BTN_BR);
            g.drawRect(bx + 1, btnY, btnW - 2, btnH);

            if (i > 0) {
                g.setColor(C_BORDER);
                g.drawLine(bx, btnY, bx, btnY + btnH);
            }

            g.setFont(fontTiny);
            g.setColor(sel ? C_GREEN : 0x007700);
            g.drawString(QKEY_LABELS[i],
                bx + btnW / 2,
                btnY + (btnH - fontTiny.getHeight()) / 2,
                Graphics.TOP | Graphics.HCENTER);

            if (sel) {
                g.setColor(C_DKGREEN);
                g.drawString("[" + (i + 1) + "]",
                    bx + 2, btnY + 1,
                    Graphics.TOP | Graphics.LEFT);
            }
        }
    }

    // ---- Color coding for output lines --------------------------------
    private int colorForLine(String line) {
        if (line == null || line.length() == 0) return C_LIME;
        if (line.startsWith(user + "@"))       return C_PROMPT;
        if (line.startsWith("JER MUX")
            || line.startsWith("JERMER"))       return C_GREEN;
        if (line.startsWith("==="))            return C_GREEN;
        if (line.startsWith("  --"))           return C_DKGREEN;
        if (line.startsWith("AI>"))            return C_AI;
        if (line.startsWith("Canvas")
            || line.startsWith("canvas")
            || line.indexOf("canvas") >= 0
               && line.indexOf("Canvas") >= 0) return C_CANVAS;
        if (line.startsWith("Source :")
            || line.startsWith("Binary :")
            || line.startsWith("Run    :")
            || line.startsWith("Compiled"))    return C_COMPILE;
        if (line.startsWith("ERR")
            || line.startsWith("error")
            || line.indexOf("not found") >= 0) return C_ERR;
        if (line.startsWith("wget:")
            || line.startsWith("Fetching")
            || line.startsWith("Saved:")
            || line.startsWith("[INFO]"))      return C_INFO;
        if (line.endsWith("/"))                return C_DIR;
        if (line.startsWith("---"))            return C_BORDER;
        if (line.startsWith("#"))              return 0x666666;
        return C_LIME;
    }

    // ---- Key handling -----------------------------------------------
    protected void keyPressed(int keyCode) {
        int action = 0;
        try { action = getGameAction(keyCode); }
        catch (Exception e) {}

        if (action == LEFT  || keyCode == -3) {
            selectedKey = (selectedKey - 1 + QKEY_LABELS.length)
                % QKEY_LABELS.length;
            repaint(); return;
        }
        if (action == RIGHT || keyCode == -4) {
            selectedKey = (selectedKey + 1) % QKEY_LABELS.length;
            repaint(); return;
        }
        if (action == FIRE  || keyCode == -5) {
            app.showInputBoxWith(QKEY_CMDS[selectedKey]);
            return;
        }
        if (action == UP    || keyCode == -1) {
            if (scrollOffset > 0) {
                scrollOffset -= 2;
                if (scrollOffset < 0) scrollOffset = 0;
                repaint();
            }
            return;
        }
        if (action == DOWN  || keyCode == -2) {
            int maxLines  = outputH / lineH;
            int maxScroll = Math.max(0,
                outputLines.length - maxLines);
            if (scrollOffset < maxScroll) {
                scrollOffset = Math.min(
                    scrollOffset + 2, maxScroll);
                repaint();
            }
            return;
        }
        // Number keys 1-5
        if (keyCode >= '1' && keyCode <= '5') {
            int idx = keyCode - '1';
            if (idx < QKEY_LABELS.length) {
                selectedKey = idx;
                repaint();
                app.showInputBoxWith(QKEY_CMDS[idx]);
            }
            return;
        }
        // 0 = clear
        if (keyCode == '0') {
            clearOutput();
            appendOutput("JER MUX v" + JerMux.VERSION);
            return;
        }
        app.showInputBox();
    }

    // ---- CommandListener --------------------------------------------
    public void commandAction(Command c, Displayable d) {
        if (c == cmdExit) {
            app.destroyApp(true);
        } else if (c == cmdType) {
            app.showInputBox();
        } else if (c == cmdClear) {
            clearOutput();
            appendOutput("JER MUX v" + JerMux.VERSION);
            appendOutput(app.getCurrentUser()
                + "@jermux:~$ ");
        }
    }
}