import javax.microedition.midlet.*;
import javax.microedition.lcdui.*;
import javax.microedition.rms.*;
import java.util.*;

/**
 * JER MUX v2.2 "Phoenix"  --  J2ME + JERMER Language
 * Terminal UI with quick-keys, canvas support, VirtualFS
 * JERMER v2.2: Full backward-compat with v1.1–v1.6.1
 *
 * NEW in v2.0:
 *  - uninstall command (full wipe: RMS + JSR-75 storage)
 *  - sysinfo command
 *  - pkg clean command
 *  - persistent command history saved to RMS
 *  - import keyword (alias for use in JERMER)
 *  - updated help, neofetch, version strings
 *  - JERMER v2.0 opcodes 241-260 (try/catch, local, foreach, switch, interpolation)
 *  - MAX_STEPS raised to 2 billion
 *
 * NEW in v2.2:
 *  - real PNG/JPEG/GIF image decoding for sprites and canvas (ImageAssetJ2ME)
 *  - JERMER v2.2 opcodes 261-265 (image introspection: width/height/frames/animated/set_frame)
 *  - MAX_STEPS raised to 1 trillion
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
    // Constants — v1.5
    // ================================================================
    public static final String VERSION   = "2.2";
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
    private static final String RMS_HISTORY_KEY = "cmd_history";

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
        saveHistory();
        if (vfs != null) {
            vfs.closeAllHandles();
            vfs.saveToRMS();
        }
        notifyDestroyed();
    }

    // ================================================================
    // STEP 1a — "Detecting storage…" splash, then run scan in background
    // ================================================================
    private void showStorageChooser() {
        // Show a "detecting…" screen immediately while we probe storage
        final Form detecting = new Form("JER MUX v" + VERSION + " — Setup");
        detecting.append("Detecting storage...\n\nPlease wait.");
        display.setCurrent(detecting);

        // Run detection on a background thread so the UI stays responsive
        new Thread() {
            public void run() {
                // RMS-only entry always at index 0
                final Vector roots  = new Vector();   // raw root URLs (null = RMS only)
                final Vector labels = new Vector();   // display labels

                roots.addElement(null);
                labels.addElement("(RMS only — internal, no card)");

                // Advanced scan
                VirtualFS.StorageInfo[] infos = new VirtualFS.StorageInfo[0];
                try {
                    infos = VirtualFS.scanAllStorage();
                } catch (Exception e) { /* JSR-75 unavailable */ }

                int bestWritableIdx = 0; // default to RMS-only
                for (int i = 0; i < infos.length; i++) {
                    VirtualFS.StorageInfo info = infos[i];
                    roots.addElement(info.root);
                    labels.addElement(info.label() + info.badge());
                    // Pick first writable entry as default selection
                    if (info.writable && bestWritableIdx == 0)
                        bestWritableIdx = roots.size() - 1;
                }

                final int defaultIdx = bestWritableIdx;

                // Switch back to UI thread
                display.callSerially(new Runnable() {
                    public void run() {
                        showStorageChooserUI(roots, labels, defaultIdx);
                    }
                });
            }
        }.start();
    }

    // ================================================================
    // STEP 1b — Storage chooser UI (populated after scan)
    // ================================================================
    private void showStorageChooserUI(final Vector roots,
                                      final Vector labels,
                                      int defaultIdx) {
        final Form form = new Form("JER MUX v" + VERSION + " — Storage Setup");

        // Header summary
        int writableCount = 0;
        for (int i = 1; i < roots.size(); i++) {
            if (roots.elementAt(i) != null) writableCount++;
        }
        String summary = (roots.size() - 1) + " location(s) found";
        if (writableCount == 0) summary += "\nNo writable card detected.";
        form.append(summary + "\n\n");

        final ChoiceGroup storageChoice = new ChoiceGroup(
            "Install location:", ChoiceGroup.EXCLUSIVE);
        for (int i = 0; i < labels.size(); i++) {
            storageChoice.append((String) labels.elementAt(i), null);
        }
        storageChoice.setSelectedIndex(
            Math.max(0, Math.min(defaultIdx, labels.size() - 1)), true);
        form.append(storageChoice);

        // Info note
        form.append("\nTF Card or E: drive recommended.\n"
                  + "RMS mode works without a card.\n");

        final Command cmdNext   = new Command("Next",   Command.OK,   0);
        final Command cmdRescan = new Command("Rescan", Command.ITEM, 1);
        form.addCommand(cmdNext);
        form.addCommand(cmdRescan);
        form.addCommand(cmdExit);
        form.setCommandListener(new CommandListener() {
            public void commandAction(Command c, Displayable d) {
                if (c == cmdRescan) {
                    showStorageChooser(); // re-run scan
                    return;
                }
                if (c.getCommandType() == Command.OK) {
                    int idx = storageChoice.getSelectedIndex();
                    String chosen = (String) roots.elementAt(idx);
                    // chosen == null means RMS-only
                    showInstallScreen(chosen);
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
        // v1.6: initialise VFS early so installAlchemyLibraries can use it
        vfs = new VirtualFS();
        if (installStoragePath != null) {
            // BUGFIX: do NOT append "JerMux/" here — VirtualFS.setJSR75Root()
            // (and every other VirtualFS path helper) already appends the
            // "JerMux" folder itself. Appending it twice caused nested
            // JerMux/JerMux/JerMux folders on the card that were hidden to
            // normal file managers and broke lib/bin file lookups.
            try { vfs.setJSR75Root(installStoragePath); }
            catch (Exception e) {}
        }
        vfs.loadFromRMS();
        vfs.setHomeUser(user);
        // Auto-install Alchemy libraries on first run, and re-run on any
        // LIBS_VERSION bump so devices that installed under an older build
        // (stub-only .eh, or before .so extraction existed at all) get
        // upgraded instead of being skipped forever by a one-shot flag.
        if (!LIBS_VERSION.equals(AppStorage.loadSetting("libs_installed"))) {
            installAlchemyLibraries();
        }
        launchHome(user, pass);
    }

    // ================================================================
    // launchHome
    // ================================================================
    private void launchHome(String user, String pass) {
        vfs = new VirtualFS();
        // If JSR-75 storage was chosen, tell VFS to use it
        // BUGFIX: pass the bare root only — see finishInstall() for details.
        if (installStoragePath != null) {
            try { vfs.setJSR75Root(installStoragePath); }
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
                "Welcome to JER MUX v" + VERSION + " (Phoenix)!\n" +
                "Type 'help' for available commands.\n" +
                "Type 'jerm --version' to see JERMER version.\n" +
                "Type 'run hello' to run programs.\n" +
                "Type 'canvas' to open Canvas Launcher.\n" +
                "Type 'pkg off install <file.pkg>' for offline install.\n" +
                "Type 'ai <question>' to chat with AI.\n" +
                "Type 'uninstall' to fully remove JerMux.\n" +
                "Type 'sysinfo' for device/storage info.\n");

            // v2.0 hello demo
            String helloSrc =
                "# hello.jerm — JERMER v2.0\n" +
                "println \"Hello from JER MUX v2.0 Phoenix!\"\n" +
                "for i 1 5\n" +
                "  print \"Count: \"\n" +
                "  printv i\n" +
                "next i\n" +
                "println \"Done!\"\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/hello.jerm", helloSrc);

            // v2.0 canvas demo
            String canvasSrc =
                "# canvas_demo.jerm — JERMER v2.0\n" +
                "canvas on\n" +
                "setbg 0 0 20\n" +
                "clearscreen\n" +
                "setcolor 0 255 0\n" +
                "fillrect 10 10 100 50\n" +
                "setcolor 0 0 0\n" +
                "drawtext 18 30 \"JER MUX v2.2\"\n" +
                "setcolor 255 255 0\n" +
                "circle 64 90 22\n" +
                "setcolor 255 128 0\n" +
                "drawtext 10 120 \"Press key to exit\"\n" +
                "refresh\n" +
                "waitkey k\n" +
                "canvas off\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/canvas_demo.jerm", canvasSrc);

            // v1.5 function demo
            String funcSrc =
                "# func_demo.jerm — JERMER v2.2 functions\n" +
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

            // v1.5 loops demo
            String loopSrc =
                "# loops_demo.jerm — JERMER v2.2\n" +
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

            // v1.6 canvas v1.6 API demo
            String canvas16Src =
                "# canvas16_demo.jerm — JERMER v2.2 canvas API\n" +
                "use \"canvas.eh\"\n" +
                "canvas create\n" +
                "canvas show\n" +
                "let px = 60\n" +
                "let py = 80\n" +
                "let speed = 4\n" +
                "gamemode on\n" +
                "framerate 30\n" +
                "gameloop \"update\"\n" +
                "\n" +
                "func update\n" +
                "  gamekey k\n" +
                "  ifeq k -3 \"goLeft\"\n" +
                "  ifeq k -4 \"goRight\"\n" +
                "  ifeq k -1 \"goUp\"\n" +
                "  ifeq k -2 \"goDown\"\n" +
                "  goto \"draw\"\n" +
                "  :goLeft\n" +
                "  sub px speed\n" +
                "  goto \"draw\"\n" +
                "  :goRight\n" +
                "  add px speed\n" +
                "  goto \"draw\"\n" +
                "  :goUp\n" +
                "  sub py speed\n" +
                "  goto \"draw\"\n" +
                "  :goDown\n" +
                "  add py speed\n" +
                "  :draw\n" +
                "  canvas clear\n" +
                "  color 0 0 40\n" +
                "  fillrect 0 0 240 320\n" +
                "  color 0 255 0\n" +
                "  fillcircle px py 10\n" +
                "  color 255 255 255\n" +
                "  text \"JERMER v2.2\" 60 10\n" +
                "  canvas refresh\n" +
                "endfunc\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/canvas16_demo.jerm", canvas16Src);

            // v1.6 movement demo
            String movSrc =
                "# movement_demo.jerm — JERMER v2.2 setmov\n" +
                "use \"canvas.eh\"\n" +
                "canvas create\n" +
                "canvas show\n" +
                "sprite 1 50 80 16 16\n" +
                "spritecolor 1 0 255 0\n" +
                "setmov 1 platform\n" +
                "setspeed 1 5\n" +
                "setgrav 1 1\n" +
                "sprite 2 150 60 12 12\n" +
                "spritecolor 2 255 0 0\n" +
                "setmov 2 bounce\n" +
                "setspeed 2 3\n" +
                "sprite 3 0 200 240 10\n" +
                "spritecolor 3 100 100 200\n" +
                "gamemode on\n" +
                "framerate 30\n" +
                "gameloop \"update\"\n" +
                "\n" +
                "func update\n" +
                "  canvas clear\n" +
                "  color 255 255 255\n" +
                "  text \"setmov demo\" 60 5\n" +
                "  canvas refresh\n" +
                "endfunc\n" +
                "end\n";
            vfs.writeFile("/home/" + user + "/movement_demo.jerm", movSrc);

            // Auto-compile hello.jerm and canvas16_demo.jerm
            try {
                JermerCompiler comp = new JermerCompiler();
                comp.compile("hello", helloSrc);
                vfs.writeBinaryFile("/bin/hello.jbc", comp.getLastBytecode());
                comp.compile("canvas16_demo", canvas16Src);
                vfs.writeBinaryFile("/bin/canvas16_demo.jbc", comp.getLastBytecode());
            } catch (Exception e) { /* non-fatal */ }

            // Install Alchemy libs on first run / on LIBS_VERSION bump
            if (!LIBS_VERSION.equals(AppStorage.loadSetting("libs_installed"))) {
                installAlchemyLibraries();
            }

            vfs.saveToRMS();
        }

        // Restore active theme
        String savedTheme = AppStorage.loadSetting("active_theme");
        if (savedTheme != null && savedTheme.length() > 0) {
            try {
                int idx = Integer.parseInt(savedTheme);
                ThemeManager.getInstance().applyBuiltin(idx);
            } catch (Exception e) { /* named theme — applied later via theme load */ }
        }

        pkgManager = new PackageManager(this);
        compiler   = new JermerCompiler();
        // BUGFIX (v2.2): this was never called anywhere, so compiler.vfs
        // was always null -- fopen/fread/fwrite/savegame/loadgame (which
        // all gate on "if (vfs != null)") silently did nothing, and the
        // new real image/GIF loading (image_from_file, spriteimg) has no
        // way to read asset bytes without it either.
        compiler.setVFS(vfs);
        // Use the new AI proxy endpoint directly
        aiTerminal = new AITerminal(AI_PROXY);

        // v2.0: load persistent command history from RMS
        loadHistory();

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
                if (cmdHistory.size() > MAX_HISTORY)
                    cmdHistory.removeElementAt(0);
                historyIndex = -1;
                saveHistory();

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
        // HELP — updated for v1.5
        // ================================================================
        if (name.equals("help")) {
            return "=== JER MUX v" + VERSION + " (Phoenix) ===\n"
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
                 + "  sysinfo         device/storage info\n"
                 + "  history         command history\n"
                 + "  log             boot log\n"
                 + "  libs            list installed .eh/.so libs\n"
                 + "  libs reinstall  re-extract libs from JAR\n"
                 + "  uninstall       full wipe (RMS+storage)\n"
                 + "-- Packages --\n"
                 + "  pkg list        list installed\n"
                 + "  pkg install <n> online install\n"
                 + "  pkg off install <file.pkg>\n"
                 + "                  offline install\n"
                 + "  pkg remove <n>  remove pkg\n"
                 + "  pkg search <n>  search repo\n"
                 + "  pkg update <n>  check/upgrade\n"
                 + "  pkg upgrade     upgrade all\n"
                 + "  pkg clean       clear cache\n"
                 + "  pkg info <n>    package details\n"
                 + "-- JERMER v2.0 --\n"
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
                 + "-- Themes --\n"
                 + "  theme list      list themes\n"
                 + "  theme install <n> apply theme\n"
                 + "  theme remove <n>  remove theme\n"
                 + "  theme export    export current\n"
                 + "  theme create <n> new theme\n"
                 + "  theme info      current info\n"
                 + "-- Tools v2.0 --\n"
                 + "  calc            calculator\n"
                 + "  notes           note-taking\n"
                 + "  edit <file>     text editor\n"
                 + "  fm              file manager\n"
                 + "  storage info    storage usage\n"
                 + "  storage clean   clean temp files\n"
                 + "  exit            quit\n"
                 + "\n"
                 + "Quick keys: 1-4,6-9=cmds  0=clear  #=help  *=canvas\n"
                 + "Call button = confirm/run command";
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
            return "JER MUX v"  + VERSION + " \"Phoenix\"\n"
                 + "JERMER Lang v2.2\n"
                 + "J2ME CLDC 1.1 / MIDP 2.0\n"
                 + "Opcodes: 0-265\n"
                 + "New v2.2: real PNG/JPEG/GIF decoding\n"
                 + "  for sprites and canvas images,\n"
                 + "  1 trillion step budget\n"
                 + "Backward-compat: v1.1-v1.6.1 (opcodes 0-240)\n"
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
            return "JerMux " + VERSION + " J2ME CLDC/MIDP arm JERMER-v2.0";
        }

        if (name.equals("env")) {
            return "USER="    + currentUser + "\n"
                 + "HOME="    + vfs.getHomeDir() + "\n"
                 + "PWD="     + vfs.getCurrentPath() + "\n"
                 + "PATH=/bin:/usr/bin:/opt\n"
                 + "VERSION=" + VERSION + "\n"
                 + "JERMER=2.0\n"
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

        // ================================================================
        // v2.0 NEW COMMANDS
        // ================================================================

        if (name.equals("sysinfo")) {
            Runtime rt = Runtime.getRuntime();
            long freeMem  = rt.freeMemory();
            long totalMem = rt.totalMemory();
            long usedMem  = totalMem - freeMem;
            return "=== JER MUX v" + VERSION + " System Info ===\n"
                 + "Device:   J2ME CLDC 1.1 / MIDP 2.0\n"
                 + "User:     " + currentUser + "\n"
                 + "Home:     " + vfs.getHomeDir() + "\n"
                 + "Storage:  " + (installStoragePath != null
                     ? installStoragePath : "RMS only") + "\n"
                 + "FS:       " + (vfs.isJSR75Available()
                     ? "JSR-75 + RMS" : "RMS only") + "\n"
                 + "Heap:     " + (usedMem/1024) + " KB used / "
                                + (totalMem/1024) + " KB total\n"
                 + "FreeHeap: " + (freeMem/1024) + " KB\n"
                 + "Uptime:   " + AppStorage.formatUptime(
                     System.currentTimeMillis() - bootTime) + "\n"
                 + "JERMER:   v2.2 (opcodes 0-265)\n"
                 + "Canvas:   " + (activeCanvas != null
                     ? "active" : canvasTerminal != null
                     ? "launcher" : "inactive") + "\n"
                 + "Theme:    " + ThemeManager.getInstance().name + "\n"
                 + vfs.getStatus();
        }

        if (name.equals("storage")) {
            String sub2 = parts.length > 1 ? parts[1].toLowerCase() : "";
            if (sub2.equals("info"))
                return vfs.getStatus() + "\n"
                     + "Storage: " + (installStoragePath != null
                         ? installStoragePath : "RMS only");
            if (sub2.equals("clean")) {
                // Remove /tmp if it exists
                if (vfs.isDir("/tmp")) vfs.deleteDir("/tmp");
                vfs.saveToRMS();
                return "storage: temp files cleaned.";
            }
            return "Usage: storage <info|clean>";
        }

        if (name.equals("uninstall")) {
            boolean confirm = parts.length > 1
                && parts[1].equalsIgnoreCase("confirm");
            if (!confirm)
                return "WARNING: This will delete ALL JerMux data!\n"
                     + "  - All RMS records\n"
                     + "  - All VFS files\n"
                     + "  - JSR-75 /JerMux/ folder (if present)\n"
                     + "To confirm: uninstall confirm";
            return doUninstall();
        }

        if (name.equals("log"))     return AppStorage.readBootLog();
        if (name.equals("handles")) return "Open handles:\n" + vfs.listOpenHandles();

        if (name.equals("libs")) {
            boolean force = parts.length > 1 && parts[1].equalsIgnoreCase("reinstall");
            if (force) {
                installAlchemyLibraries();
                return "libs: reinstall triggered — see 'libs' for current state.";
            }
            return listInstalledLibs();
        }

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
        // PACKAGE MANAGER — v1.5 + offline install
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

            if (sub.equals("clean")) {
                pkgManager.clearRepoCache();
                // Remove /tmp/pkg_* temp files
                String[] tmpFiles = vfs.findFiles("pkg_");
                for (int i = 0; i < tmpFiles.length; i++) {
                    if (tmpFiles[i].startsWith("/tmp/")) vfs.deleteFile(tmpFiles[i]);
                }
                vfs.saveToRMS();
                return "pkg: cache and temp files cleaned.";
            }

            return "Unknown pkg command: " + sub;
        }

        // ================================================================
        // JERMER v2.2
        // ================================================================

        if (name.equals("jerm") && parts.length > 1
                && parts[1].equals("--version")) {
            return "JERMER Language v2.2\n"
                 + "JER MUX v" + VERSION + " \"Phoenix\"\n"
                 + "Opcodes: 0-265\n"
                 + "Backward-compat: v1.1-v1.6.1 (0-240)\n"
                 + "v2.0 NEW features:\n"
                 + "  import \"lib.eh\" (alias for use)\n"
                 + "  try/catch basic error handling\n"
                 + "  local <var> = <val> (func-scoped vars)\n"
                 + "  foreach <var> <array> ... endforeach\n"
                 + "  switch <var>; case <val> ... endswitch\n"
                 + "  String interpolation: \"Score: {score}\"\n"
                 + "  return <value> syntax improvement\n"
                 + "  1 TRILLION step budget\n"
                 + "  Particles cap: 512\n"
                 + "Compile: jerm file.jerm\n"
                 + "Run:     run file  or  run file.jbc";
        }

        // jerm compile <file> — explicit compile subcommand
        if (name.equals("jerm") && parts.length > 1
                && parts[1].equalsIgnoreCase("compile")) {
            if (parts.length < 3)
                return "Usage: jerm compile <file.jerm>";
            String arg = parts[2];
            String jermPath = findJermFile(arg);
            if (jermPath == null) return "jerm: not found: " + arg;
            try {
                String src      = vfs.readFile(jermPath);
                String baseName = replaceStr(vfs.nameOf(jermPath), ".jerm", "");
                JermerCompiler comp = new JermerCompiler();
                String compResult   = comp.compile(baseName, src);
                String jbcPath      = "/bin/" + baseName + ".jbc";
                vfs.writeBinaryFile(jbcPath, comp.getLastBytecode());
                vfs.saveToRMS();
                return compResult + "\n"
                     + "Source: " + jermPath + "\n"
                     + "Output: " + jbcPath + "\n"
                     + "Run:    run " + baseName;
            } catch (Exception e) {
                return "jerm compile: error: " + e.getMessage();
            }
        }

        if (name.equals("jerm")) {
            if (parts.length < 2)
                return "Usage:\n"
                     + "  jerm <file.jerm>      compile\n"
                     + "  jerm compile <file>   compile only\n"
                     + "  jerm --version        version info";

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

            // ---- .jbc (pre-compiled bytecode) -------------------------
            String jbcPath = findJbcFile(arg);
            if (jbcPath != null) {
                try {
                    String text = vfs.readFile(jbcPath);
                    if (text == null || text.length() == 0)
                        return "run: empty: " + jbcPath;
                    // Bytecode: check for canvas opcodes by looking for
                    // opcode 59 (OP_CANVAS), 84 (WHILE used in game loops),
                    // or opcode numbers used by canvas/gamemode commands.
                    if (bytecodeNeedsCanvas(text)) {
                        // Re-read the .jerm source if available for launchCanvasScript
                        String jermPath2 = replaceStr(jbcPath, ".jbc", ".jerm");
                        String src2 = vfs.isFile(jermPath2) ? vfs.readFile(jermPath2) : null;
                        if (src2 == null) {
                            // No source — run the bytecode directly on a canvas
                            launchCanvasBytecode(text);
                        } else {
                            launchCanvasScript(src2);
                        }
                        return "";
                    }
                    String result = compiler.run(text);
                    return result.length() > 0 ? result : "(program completed)";
                } catch (Exception e) {
                    return "run: error: " + e.getMessage();
                }
            }

            // ---- .jerm (source) ----------------------------------------
            String jermPath = findJermFile(arg);
            if (jermPath != null) {
                try {
                    String src      = vfs.readFile(jermPath);
                    String baseName = replaceStr(vfs.nameOf(jermPath), ".jerm", "");

                    // Save copy to home if missing
                    String homeSrc = vfs.getHomeDir() + "/" + baseName + ".jerm";
                    if (!vfs.isFile(homeSrc)) vfs.writeFile(homeSrc, src);

                    // Canvas detection — route to graphical launcher
                    if (JermerCompiler.sourceNeedsCanvas(src)) {
                        launchCanvasScript(src);
                        return "";
                    }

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
        // CANVAS v1.5 — with CanvasTerminal launcher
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
                // Open the new graphical Canvas Launcher (v1.5)
                canvasTerminal = new CanvasTerminal(this);
                mainScreen     = mainForm;
                display.setCurrent(canvasTerminal);
                return "Canvas Launcher v2.0 opened.\nUse UP/DOWN + FIRE to run apps.\nBACK to return to terminal.";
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
                return ThemeManager.getInstance().listThemes()
                     + "\nUsage: theme <install|remove|list|export|load|create|info>";

            String tsub = parts[1].toLowerCase();

            if (tsub.equals("list"))
                return ThemeManager.getInstance().listThemes();

            if (tsub.equals("info"))
                return "Current theme: " + ThemeManager.getInstance().name
                     + "\nAvailable built-in: default, dark, hacker, retro, light"
                     + "\nCustom themes in: /themes/";

            if (tsub.equals("export")) {
                String exported  = ThemeManager.getInstance().exportTheme();
                String themePath = vfs.getHomeDir() + "/theme_" + ThemeManager.getInstance().name + ".cfg";
                vfs.writeFile(themePath, exported);
                return "Theme exported to: " + themePath;
            }

            if (tsub.equals("load")) {
                if (parts.length < 3) return "Usage: theme load <file>";
                String content = vfs.readFile(vfs.resolvePath(parts[2]));
                if (content == null) return "theme: not found: " + parts[2];
                String result = ThemeManager.getInstance().applyFromFile(content);
                mainForm.repaint();
                return result;
            }

            if (tsub.equals("install")) {
                if (parts.length < 3) return "Usage: theme install <name|number>";
                String tname = parts[2];
                try {
                    int idx = Integer.parseInt(tname);
                    ThemeManager.getInstance().applyBuiltin(idx);
                    mainForm.repaint();
                    AppStorage.saveSetting("active_theme", ThemeManager.getInstance().name);
                    return "Theme installed: " + ThemeManager.getInstance().name;
                } catch (NumberFormatException nfe) {
                    // Try by name
                    // BUGFIX: virtual VFS path — was "/JerMux/themes/..."
                    // which double-counted the JerMux folder on disk.
                    String themePath = "/themes/" + tname + "/theme.cfg";
                    String content = vfs.readFile(themePath);
                    if (content != null) {
                        ThemeManager.getInstance().applyFromFile(content);
                        mainForm.repaint();
                        AppStorage.saveSetting("active_theme", tname);
                        return "Theme installed: " + tname;
                    }
                    // Try built-in names
                    String[] names = {"default","dark","hacker","retro","light","solarized","nord"};
                    for (int ti = 0; ti < names.length; ti++) {
                        if (names[ti].equalsIgnoreCase(tname)) {
                            ThemeManager.getInstance().applyBuiltin(ti);
                            mainForm.repaint();
                            AppStorage.saveSetting("active_theme", tname);
                            return "Theme installed: " + tname;
                        }
                    }
                    return "theme: not found: " + tname + "\nUse 'theme list' to see options";
                }
            }

            if (tsub.equals("remove")) {
                if (parts.length < 3) return "Usage: theme remove <name>";
                String tname = parts[2];
                // Remove custom theme directory
                String themePath = "/themes/" + tname;
                if (vfs.isDir(themePath)) {
                    vfs.deleteDir(themePath);
                    vfs.saveToRMS();
                    // Reset to default if active
                    String active = AppStorage.loadSetting("active_theme");
                    if (tname.equals(active)) {
                        ThemeManager.getInstance().applyBuiltin(0);
                        mainForm.repaint();
                        AppStorage.saveSetting("active_theme", "default");
                        return "Theme removed: " + tname + " (reset to default)";
                    }
                    return "Theme removed: " + tname;
                }
                return "theme remove: not found: " + tname + "\n(built-in themes cannot be removed)";
            }

            if (tsub.equals("create")) {
                if (parts.length < 3) return "Usage: theme create <name>";
                String tname = parts[2];
                String themeDir  = "/themes/" + tname + "/";
                vfs.createDir(themeDir);
                // Generate template theme.cfg
                String template =
                    "# JERMER v1.6 Theme: " + tname + "\n" +
                    "# Edit the values below and run: theme load " + themeDir + "theme.cfg\n" +
                    "name=" + tname + "\n" +
                    "version=1.0\n" +
                    "bg_r=0\nbg_g=0\nbg_b=0\n" +
                    "fg_r=0\nfg_g=255\nfg_b=0\n" +
                    "accent_r=0\naccent_g=200\naccent_b=255\n" +
                    "prompt_r=0\nprompt_g=255\nprompt_b=68\n" +
                    "header_bg=0x001100\n" +
                    "# Use 'theme load " + themeDir + "theme.cfg' to apply\n" +
                    "# Use 'pkg build " + tname + "' to package as .pkg for sharing\n";
                vfs.writeFile(themeDir + "theme.cfg", template);
                vfs.saveToRMS();
                return "Theme template created: " + themeDir + "theme.cfg\n"
                     + "Edit it, then run: theme load " + themeDir + "theme.cfg\n"
                     + "Share it:          pkg build " + tname;
            }

            // Fallback: numeric index
            try {
                int idx = Integer.parseInt(tsub);
                ThemeManager.getInstance().applyBuiltin(idx);
                mainForm.repaint();
                return "Theme: " + ThemeManager.getInstance().name;
            } catch (Exception e) {
                return "Usage: theme <install|remove|list|export|load|create|info|0-6>";
            }
        }

        // ================================================================
        // PRODUCTIVITY TOOLS v1.6
        // ================================================================

        if (name.equals("calc")) {
            return runCalculator(parts);
        }

        if (name.equals("notes")) {
            return runNotes(parts, cmd);
        }

        if (name.equals("edit")) {
            if (parts.length < 2) return "Usage: edit <file>";
            String p = vfs.resolvePath(parts[1]);
            String content = vfs.isFile(p) ? vfs.readFile(p) : "";
            if (content == null) content = "";
            // Show the file in terminal, instruct how to write
            return "=== edit: " + p + " ===\n"
                 + (content.length() > 0 ? content + "\n---\n" : "(empty file)\n")
                 + "To write: write " + parts[1] + " <content>\n"
                 + "To append: append " + parts[1] + " <text>\n"
                 + "To view: cat " + parts[1];
        }

        if (name.equals("fm")) {
            return runFileManager(vfs.getCurrentPath());
        }

        if (name.equals("neofetch")) {
            return "  _ ___ ____  __  __ _   ___  __\n"
                 + " | | __| __ \\|  \\/  | | | \\ \\/ /\n"
                 + " | | _||    /| |\\/| | |_| |>  < \n"
                 + " |_|___|_|\\_\\|_|  |_|\\___//_/\\_\\\n"
                 + "\n"
                 + "  OS:      JER MUX v" + VERSION + " \"Phoenix\"\n"
                 + "  User:    " + currentUser + "\n"
                 + "  Home:    " + vfs.getHomeDir() + "\n"
                 + "  CWD:     " + vfs.getCurrentPath() + "\n"
                 + "  JERMER:  v2.2 (opcodes 0-265)\n"
                 + "  Storage: " + (installStoragePath != null
                     ? installStoragePath : "RMS") + "\n"
                 + "  FS:      " + (vfs.isJSR75Available()
                     ? "JSR-75 + RMS" : "RMS only") + "\n"
                 + "  Canvas:  " + (activeCanvas != null
                     ? "active" : canvasTerminal != null
                     ? "launcher" : "inactive") + "\n"
                 + "  Theme:   " + ThemeManager.getInstance().name + "\n"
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
    // ================================================================
    // Productivity Tools v1.6
    // ================================================================

    /** Inline calculator — handles basic expressions */
    private String runCalculator(String[] parts) {
        if (parts.length < 2) {
            return "=== JerMux Calc v1.6 ===\n"
                 + "Usage: calc <expr>\n"
                 + "Examples:\n"
                 + "  calc 2+2        -> 4\n"
                 + "  calc 10*5-3     -> 47\n"
                 + "  calc 100/4      -> 25\n"
                 + "  calc 2^8        -> 256\n"
                 + "  calc sqrt 16    -> 4\n"
                 + "  calc hex 255    -> 0xFF\n"
                 + "  calc bin 10     -> 0b1010";
        }
        try {
            String expr = parts[1].toLowerCase();
            // Special ops
            if (expr.equals("hex") && parts.length > 2) {
                int v = Integer.parseInt(parts[2]);
                return "0x" + Integer.toHexString(v).toUpperCase();
            }
            if (expr.equals("bin") && parts.length > 2) {
                int v = Integer.parseInt(parts[2]);
                return "0b" + Integer.toBinaryString(v);
            }
            if (expr.equals("sqrt") && parts.length > 2) {
                double v = Double.parseDouble(parts[2]);
                return String.valueOf((int)Math.sqrt(v));
            }
            if (expr.equals("sin") && parts.length > 2) {
                double v = Double.parseDouble(parts[2]);
                return String.valueOf((int)(Math.sin(Math.toRadians(v)) * 1000)) + " (x1000)";
            }
            if (expr.equals("cos") && parts.length > 2) {
                double v = Double.parseDouble(parts[2]);
                return String.valueOf((int)(Math.cos(Math.toRadians(v)) * 1000)) + " (x1000)";
            }
            // Build full expression from remaining tokens
            StringBuffer sb = new StringBuffer();
            for (int i = 1; i < parts.length; i++) sb.append(parts[i]);
            String e = replaceAll(sb.toString(), "^", "**");
            // Simple left-to-right evaluator (no precedence — for phone simplicity)
            return String.valueOf(evalSimple(e));
        } catch (Exception ex) {
            return "calc: error: " + ex.getMessage();
        }
    }

    /** Very simple integer expression evaluator */
    private long evalSimple(String expr) {
        expr = expr.trim();
        // Handle ** (power) first
        int pi = indexOfStr(expr, "**");
        if (pi > 0) {
            long base = evalSimple(expr.substring(0, pi));
            long exp  = evalSimple(expr.substring(pi + 2));
            long r = 1;
            for (long i = 0; i < exp; i++) r *= base;
            return r;
        }
        // +/-
        for (int i = expr.length()-1; i > 0; i--) {
            char c = expr.charAt(i);
            if (c == '+') return evalSimple(expr.substring(0,i)) + evalSimple(expr.substring(i+1));
            if (c == '-' && i > 0 && expr.charAt(i-1) != '*' && expr.charAt(i-1) != '/')
                return evalSimple(expr.substring(0,i)) - evalSimple(expr.substring(i+1));
        }
        // */
        for (int i = expr.length()-1; i > 0; i--) {
            char c = expr.charAt(i);
            if (c == '*') return evalSimple(expr.substring(0,i)) * evalSimple(expr.substring(i+1));
            if (c == '/') { long d = evalSimple(expr.substring(i+1)); return d==0?0:evalSimple(expr.substring(0,i))/d; }
            if (c == '%') { long d = evalSimple(expr.substring(i+1)); return d==0?0:evalSimple(expr.substring(0,i))%d; }
        }
        // Handle hex 0x prefix
        if (expr.startsWith("0x") || expr.startsWith("0X"))
            return Long.parseLong(expr.substring(2), 16);
        if (expr.startsWith("0b") || expr.startsWith("0B"))
            return Long.parseLong(expr.substring(2), 2);
        return Long.parseLong(expr.trim());
    }

    /** CLDC 1.1-safe: replace all occurrences of 'from' with 'to' in 's' */
    private static String replaceAll(String s, String from, String to) {
        if (s == null || from == null || from.length() == 0) return s;
        StringBuffer sb = new StringBuffer();
        int fromLen = from.length();
        int start = 0, idx;
        while ((idx = indexOfStr(s, from, start)) >= 0) {
            sb.append(s.substring(start, idx));
            sb.append(to);
            start = idx + fromLen;
        }
        sb.append(s.substring(start));
        return sb.toString();
    }

    /** CLDC 1.1-safe: lastIndexOf(String) — find last occurrence of 'sub' in 's' */
    private static int indexOfStr(String s, String sub) {
        if (s == null || sub == null) return -1;
        int result = -1, start = 0, idx;
        while ((idx = indexOfStr(s, sub, start)) >= 0) {
            result = idx;
            start = idx + 1;
        }
        return result;
    }

    /** CLDC 1.1-safe: indexOf(String, fromIndex) */
    private static int indexOfStr(String s, String sub, int fromIndex) {
        if (s == null || sub == null) return -1;
        int sLen = s.length(), subLen = sub.length();
        if (subLen == 0) return fromIndex;
        outer:
        for (int i = fromIndex; i <= sLen - subLen; i++) {
            for (int j = 0; j < subLen; j++) {
                if (s.charAt(i + j) != sub.charAt(j)) continue outer;
            }
            return i;
        }
        return -1;
    }

    /** Notes mini-app */
    private String runNotes(String[] parts, String fullCmd) {
        String notesFile = vfs.getHomeDir() + "/.notes.txt";
        if (parts.length < 2) {
            // Show notes
            String content = vfs.readFile(notesFile);
            if (content == null || content.trim().length() == 0)
                return "=== Notes (empty) ===\n"
                     + "Usage:\n"
                     + "  notes add <text>    add note\n"
                     + "  notes list          show all\n"
                     + "  notes clear         delete all\n"
                     + "  notes del <n>       delete #n";
            return "=== Notes ===\n" + content.trim();
        }
        String sub = parts[1].toLowerCase();
        if (sub.equals("list")) {
            String content = vfs.readFile(notesFile);
            if (content == null || content.trim().length() == 0) return "(no notes)";
            String[] lines = split(content, '\n');
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < lines.length; i++)
                sb.append((i+1)).append(". ").append(lines[i]).append("\n");
            return sb.toString().trim();
        }
        if (sub.equals("add")) {
            if (fullCmd.length() <= 10) return "Usage: notes add <text>";
            int off = fullCmd.indexOf("add ") + 4;
            if (off < 4) return "Usage: notes add <text>";
            String note = fullCmd.substring(off).trim();
            String ts   = AppStorage.formatHMS(System.currentTimeMillis());
            vfs.appendToFile(notesFile, "[" + ts + "] " + note + "\n");
            vfs.saveToRMS();
            return "Note saved.";
        }
        if (sub.equals("clear")) {
            vfs.writeFile(notesFile, "");
            vfs.saveToRMS();
            return "Notes cleared.";
        }
        if (sub.equals("del") && parts.length > 2) {
            try {
                int n = Integer.parseInt(parts[2]) - 1;
                String content = vfs.readFile(notesFile);
                if (content == null) return "No notes.";
                String[] lines = split(content, '\n');
                if (n < 0 || n >= lines.length) return "notes: invalid #" + (n+1);
                StringBuffer sb = new StringBuffer();
                for (int i = 0; i < lines.length; i++)
                    if (i != n) sb.append(lines[i]).append("\n");
                vfs.writeFile(notesFile, sb.toString());
                vfs.saveToRMS();
                return "Note " + (n+1) + " deleted.";
            } catch (Exception e) { return "Usage: notes del <number>"; }
        }
        return "Usage: notes [add|list|clear|del]";
    }

    /** Simple file manager listing */
    private String runFileManager(String dir) {
        if (!vfs.isDir(dir)) return "fm: not a directory: " + dir;
        String[] children = vfs.listChildren(dir);
        StringBuffer sb = new StringBuffer();
        sb.append("=== fm: ").append(dir).append(" ===\n");
        int dirs = 0, files = 0;
        for (int i = 0; i < children.length; i++) {
            String n = vfs.nameOf(children[i]);
            if (vfs.isDir(children[i])) {
                sb.append("[D] ").append(n).append("/\n"); dirs++;
            } else {
                long sz = vfs.fileSize(children[i]);
                sb.append("[F] ").append(n)
                  .append("  ").append(FileSystem.formatSize(sz)).append("\n");
                files++;
            }
        }
        sb.append("---\n").append(dirs).append(" dirs, ").append(files).append(" files\n");
        sb.append("cd <dir>  cat <file>  rm <file>  cp <src> <dst>  mv <src> <dst>");
        return sb.toString();
    }

    // v2.2: bump whenever the bundled /res/lib/ file set changes, so a
    // device that already ran installAlchemyLibraries() under an older
    // build (stub-only .eh text, or no .so files at all -- the .so
    // extraction did not exist before v2.2) still gets upgraded instead
    // of being skipped forever by the old "libs_installed" one-shot flag.
    private static final String LIBS_VERSION = "2.2.0";

    /**
     * Auto-install the real Alchemy-OS-compatible library files that ship
     * inside the JAR at /res/lib/ (both the .eh interface-header sources
     * AND the compiled .so bytecode libraries) into the VirtualFS /lib/
     * folder (which VirtualFS.toJSR75() maps to "<storage>/JerMux/lib/"
     * on the real card, or into RMS in RMS-only mode).
     *
     * BUGFIX (v2.2): this used to only look for .eh files and, worse,
     * always read them through "new String(bytes, UTF-8)" before writing
     * them with vfs.writeFile(). That is lossless for the plain-text .eh
     * headers, but the .so files are compiled Alchemy bytecode (they start
     * with the binary magic 0xC0 0xDE 0x02 0x01 and contain raw 0x00-0xFF
     * bytes throughout) -- decoding them as UTF-8 and re-encoding as a
     * Java String silently mangles/replaces invalid byte sequences, so
     * every .so that got routed through that path came out corrupted and
     * unusable even though "pkg" reported it as installed. .so files are
     * NOT text and were not even in the file list before, so on-disk
     * libui.1.so / libcore.3.1.so / libcoree.3.1.so / libdialog.1.so /
     * libfiletype.1.so / libpkg.1.so etc. were simply never extracted at
     * all. Both problems are fixed below: .so bytes are copied verbatim
     * with vfs.writeBinaryFile() (no String round-trip), and the .so
     * filenames are now included in the install list.
     *
     * BUGFIX: this is a VirtualFS *virtual* path, and VirtualFS already
     * maps every virtual path under the real "<root>/JerMux/" folder
     * (see VirtualFS.toJSR75()). Using "/JerMux/lib/" here therefore
     * resolved on disk to ".../JerMux/JerMux/lib/", which combined with
     * the setJSR75Root() double-append bug produced a third nested
     * JerMux folder — exactly the "JerMux>JerMux>JerMux>lib" folder
     * structure that hid libraries from the compiler.
     */
    private void installAlchemyLibraries() {
        String libDir = "/lib/";
        vfs.createDir(libDir);

        // Text interface-header libraries (Alchemy OS "*.eh" sources).
        // This list matches the actual /res/lib/*.eh set shipped in the
        // project resources -- dl.eh, func.eh, i18n.eh and process.eh were
        // missing from the old hard-coded list and so were never installed
        // even when the real files were sitting right there in the JAR.
        String[] ehFiles = {
            "builtin.eh", "canvas.eh", "connection.eh", "dataio.eh",
            "dict.eh", "dl.eh", "error.eh", "font.eh", "form.eh",
            "func.eh", "graphics.eh", "i18n.eh", "image.eh", "io.eh",
            "list.eh", "math.eh", "pipe.eh", "process.eh", "rnd.eh",
            "stdscreens.eh", "strbuf.eh", "string.eh", "sys.eh",
            "textio.eh", "time.eh", "ui.eh", "ui_edit.eh", "ui_types.eh",
            // Optional/legacy extras — installed as stubs if not bundled,
            // harmless either way since 'use' never parses .eh content.
            "color.eh", "net/http.eh", "net/socket.eh", "media.eh",
            "dialog.eh", "comm.eh"
        };

        // Compiled Alchemy bytecode libraries ("*.so"). These are BINARY —
        // never pass them through a String. Matches /res/lib/*.so.
        String[] soFiles = {
            "libcore.so", "libcore.3.so", "libcore.3.0.so", "libcore.3.1.so",
            "libcoree.so", "libcoree.3.so", "libcoree.3.0.so", "libcoree.3.1.so",
            "libui.so", "libui.1.so",
            "libdialog.1.so", "libfiletype.1.so", "libpkg.1.so"
        };

        int installedText = 0, installedBin = 0, missingBin = 0, missingEh = 0;

        for (int i = 0; i < ehFiles.length; i++) {
            String fn   = ehFiles[i];
            String dest = libDir + fn;
            int slash = fn.lastIndexOf('/');
            if (slash > 0) vfs.createDir(libDir + fn.substring(0, slash));

            byte[] raw = readJarResource(fn);
            if (raw != null) {
                // Overwrite unconditionally: a re-run after a version bump
                // should replace an old stub with the real bundled file.
                try {
                    vfs.writeFile(dest, new String(raw, "UTF-8"));
                    installedText++;
                } catch (Exception e) { /* skip on decode failure */ }
                continue;
            }
            missingEh++;
            if (vfs.isFile(dest)) continue; // real/stub already present, resource missing this run
            // No bundled resource found anywhere we looked -- write a
            // plain-ASCII stub header so 'use' has something to point at
            // (JERMER's 'use' never parses .eh content anyway; it's a
            // documentation/compatibility marker, not a real link target).
            // BUGFIX: this used to contain an em-dash (U+2014). J2ME
            // TextBox/RMS text pipelines on some phones don't round-trip
            // non-ASCII UTF-8 cleanly end-to-end (readFile()/writeFile()
            // both assume UTF-8, but if anything in the chain -- the
            // device's default charset, a mis-set locale, etc. -- treats
            // the bytes as ISO-8859-1/CP1252 at any point, a 3-byte UTF-8
            // em-dash decodes into the 3 mangled characters OK instead
            // of "--". Plain ASCII never has this failure mode, so the
            // generated stub text below uses only ASCII characters.
            String stub = "# " + fn + " -- JERMER v2.2 Alchemy OS library\n"
                        + "# Auto-stub. Real file not found in the JAR.\n"
                        + "# Tried: " + RESOURCE_SEARCH_HINT + fn + "\n"
                        + "# Place the real file there and run: libs reinstall\n";
            vfs.writeFile(dest, stub);
            installedText++;
        }

        for (int i = 0; i < soFiles.length; i++) {
            String fn   = soFiles[i];
            String dest = libDir + fn;

            byte[] raw = readJarResource(fn);
            if (raw != null && raw.length > 0) {
                // Verbatim binary copy — no text conversion of any kind.
                vfs.writeBinaryFile(dest, raw);
                installedBin++;
            } else if (!vfs.isFile(dest)) {
                // Do NOT fabricate a fake .so: an invented text stub would
                // fail to parse as Alchemy bytecode and would be worse than
                // simply not having the file. Just note it's missing.
                missingBin++;
                AppStorage.logBoot("WARN", "lib: .so not bundled: " + fn);
            }
        }

        int installed = installedText + installedBin;
        int missingTotal = missingEh + missingBin;
        if (installed > 0) {
            vfs.saveToRMS();
            AppStorage.saveSetting("libs_installed", LIBS_VERSION);
        }
        AppStorage.logBoot("INFO", "lib: " + installedText + " .eh + "
            + installedBin + " .so installed to " + libDir);
        if (missingTotal == ehFiles.length + soFiles.length) {
            // Every single file missed on every candidate path — almost
            // certainly means the JAR simply does not contain a res/lib/
            // folder at all (build/packaging issue), not a per-file typo.
            // Surface this loudly instead of leaving 41 quiet stub writes.
            AppStorage.logBoot("WARN", "lib: 0/" + (ehFiles.length + soFiles.length)
                + " resources found under any of: " + RESOURCE_SEARCH_PATHS
                + " -- the res/lib/ folder is likely missing from the built JAR.");
        } else if (missingTotal > 0) {
            AppStorage.logBoot("INFO", "lib: " + missingTotal
                + " file(s) not found as JAR resources (see stubs / .so warnings above).");
        }
    }

    // Search prefixes tried by readJarResource(), in order, kept here as a
    // single source of truth so the stub text and the "0 found" warning
    // above always describe exactly what the code actually tried.
    private static final String[] RESOURCE_SEARCH_PREFIXES = {
        "/res/lib/", "res/lib/", "/lib/", "lib/", "/res/", "res/", "/", ""
    };
    private static final String RESOURCE_SEARCH_HINT = "/res/lib/";
    private static final String RESOURCE_SEARCH_PATHS =
        "/res/lib/, res/lib/, /lib/, lib/, /res/, res/, / and bare classpath root";

    /**
     * Read a resource file's raw bytes from the JAR, trying every prefix in
     * RESOURCE_SEARCH_PREFIXES in order (both leading-slash "absolute from
     * JAR root" form and the leading-slash-free form some MIDP
     * implementations require for getResourceAsStream()). Returns null
     * (never a partially-read buffer) if the resource does not exist under
     * ANY of those prefixes or an I/O error occurs mid-read.
     */
    private byte[] readJarResource(String name) {
        for (int i = 0; i < RESOURCE_SEARCH_PREFIXES.length; i++) {
            java.io.InputStream is = null;
            try {
                is = getClass().getResourceAsStream(RESOURCE_SEARCH_PREFIXES[i] + name);
                if (is == null) continue;
                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[512];
                int n;
                while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
                byte[] result = baos.toByteArray();
                if (result.length > 0) return result;
                // A zero-length stream is suspicious (some MIDP builds
                // return an empty, non-null stream for a directory or a
                // packaging placeholder) -- keep trying other prefixes
                // rather than accepting bogus empty content.
            } catch (Exception e) {
                // try next prefix
            } finally {
                if (is != null) try { is.close(); } catch (Exception e2) {}
            }
        }
        return null;
    }

    /**
     * "libs" command — lists what's actually sitting in /lib/ right now
     * (post-extraction), split into .eh / .so, flagging stub .eh files
     * (real Alchemy .eh files never start with "#") and reporting each
     * .so's byte size so a 0-byte or missing binary is obvious at a
     * glance instead of only showing up as a silent runtime failure.
     */
    private String listInstalledLibs() {
        String libDir = "/lib/";
        if (!vfs.isDir(libDir)) return "libs: /lib/ not present — run: libs reinstall";
        String[] children = vfs.listChildren(libDir);
        Vector ehList = new Vector(), soList = new Vector(), otherList = new Vector();
        for (int i = 0; i < children.length; i++) {
            String n = vfs.nameOf(children[i]);
            if (vfs.isDir(children[i])) continue;
            if (n.endsWith(".eh")) ehList.addElement(children[i]);
            else if (n.endsWith(".so")) soList.addElement(children[i]);
            else otherList.addElement(children[i]);
        }
        StringBuffer sb = new StringBuffer();
        sb.append("=== /lib/ (").append(LIBS_VERSION).append(") ===\n");
        sb.append(".eh headers: ").append(ehList.size()).append("\n");
        int stubs = 0;
        for (int i = 0; i < ehList.size(); i++) {
            String p = (String) ehList.elementAt(i);
            String c = vfs.readFile(p);
            boolean isStub = c != null && c.startsWith("# " + vfs.nameOf(p));
            if (isStub) stubs++;
        }
        if (stubs > 0)
            sb.append("  (").append(stubs).append(" are auto-stubs — real .eh not bundled)\n");
        sb.append(".so libraries: ").append(soList.size()).append("\n");
        for (int i = 0; i < soList.size(); i++) {
            String p = (String) soList.elementAt(i);
            long sz = vfs.fileSize(p);
            sb.append("  ").append(vfs.nameOf(p)).append("  (")
              .append(sz).append(" B)")
              .append(sz == 0 ? "  [EMPTY]" : "").append("\n");
        }
        if (otherList.size() > 0) sb.append("other files: ").append(otherList.size()).append("\n");
        if (stubs == ehList.size() && soList.size() == 0 && ehList.size() > 0) {
            sb.append("\nALL libs are stubs and NO .so files exist --\n")
              .append("the JAR almost certainly has no res/lib/ folder bundled.\n")
              .append("Paths tried: ").append(RESOURCE_SEARCH_PATHS).append("\n");
        }
        sb.append("Use 'libs reinstall' to re-extract from the JAR.");
        return sb.toString();
    }

    // ================================================================
    // v2.0 — Uninstaller
    // ================================================================
    private String doUninstall() {
        StringBuffer log = new StringBuffer();
        log.append("uninstall: starting...\n");

        // 1. Delete JSR-75 /JerMux/ folder
        if (installStoragePath != null) {
            try {
                String jmDir = installStoragePath + "JerMux/";
                FileSystem fs = FileSystem.getInstance();
                if (fs.isAvailable()) {
                    // List and delete recursively via VFS deleteDir
                    vfs.deleteDir("/");     // wipe all VFS nodes
                    log.append("uninstall: VFS nodes cleared\n");
                }
            } catch (Exception e) {
                log.append("uninstall: JSR-75 err: " + e.getMessage() + "\n");
            }
        }

        // 2. Delete all known RMS stores
        String[] stores = {
            "JerMuxFS", "JerMuxSettings", "JerMuxBootLog",
            "JerMuxPkgs", "JerMuxEditor", "JerMuxHistory"
        };
        for (int i = 0; i < stores.length; i++) {
            try {
                javax.microedition.rms.RecordStore.deleteRecordStore(stores[i]);
                log.append("uninstall: deleted " + stores[i] + "\n");
            } catch (Exception e) { /* not present — ignore */ }
        }

        // 3. Clear in-memory state
        cmdHistory.removeAllElements();
        vfs = null;
        compiler = null;
        pkgManager = null;
        aiTerminal = null;
        activeCanvas = null;
        canvasTerminal = null;
        installStoragePath = null;

        log.append("uninstall: complete.\n");
        log.append("Restart the app to reinstall.");

        // Schedule app exit after showing result
        new Thread() {
            public void run() {
                try { Thread.sleep(2500); } catch (Exception e) {}
                notifyDestroyed();
            }
        }.start();

        return log.toString().trim();
    }

    // ================================================================
    // v2.0 — Persistent command history (RMS-backed)
    // ================================================================
    private static final String RMS_HISTORY = "JerMuxHistory";
    private static final int    MAX_HISTORY = 50;

    private void saveHistory() {
        try {
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < cmdHistory.size(); i++) {
                sb.append(cmdHistory.elementAt(i));
                if (i < cmdHistory.size() - 1) sb.append('\n');
            }
            AppStorage.saveSetting(RMS_HISTORY_KEY, sb.toString());
        } catch (Exception e) { /* ignore */ }
    }

    private void loadHistory() {
        try {
            String saved = AppStorage.loadSetting(RMS_HISTORY_KEY);
            if (saved == null || saved.length() == 0) return;
            String[] lines = split(saved, '\n');
            cmdHistory.removeAllElements();
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].length() > 0)
                    cmdHistory.addElement(lines[i]);
            }
        } catch (Exception e) { /* ignore */ }
    }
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
                    JermerCanvas cv = new JermerCanvas(JerMux.this);
                    activeCanvas = cv;

                    JerMuxGameEngine ge = new JerMuxGameEngine(cv, compiler);
                    cv.setGameEngine(ge);
                    compiler.setGameEngine(ge);
                    compiler.setCanvas(cv);
                    compiler.clearPersistentVars();   // reset state from any previous run

                    display.setCurrent(cv);           // show canvas BEFORE compile+run

                    compiler.compile("script.jerm", src);
                    final byte[] bc = compiler.getLastBytecode();
                    if (bc == null) {
                        printToTerminal("canvas: compile error");
                        display.setCurrent(mainForm);
                        return;
                    }
                    final String bytecodeStr = new String(bc, "UTF-8");

                    // Initial pass: registers funcs, creates sprites, activates game engine
                    compiler.run(bytecodeStr);

                    // Native game loop
                    if (ge.isActive() && ge.getLoopFunctionName() != null) {
                        while (ge.isActive()) {
                            ge.update(bytecodeStr);
                            try {
                                compiler.callFunction(ge.getLoopFunctionName(), bytecodeStr);
                            } catch (Exception e) {
                                ge.setActive(false);
                                break;
                            }
                        }
                    }

                    // Return to terminal when canvas session ends
                    display.setCurrent(mainForm);
                    printToTerminal("[canvas] Done.");
                } catch (Exception e) {
                    printToTerminal("canvas run: " + e.getMessage());
                    display.setCurrent(mainForm);
                }
            }
        }.start();
    }

    /**
     * Check compiled bytecode for canvas-related opcodes.
     * Looks for OP_CANVAS(59), OP_GAMEMODE(130), OP_GAMELOOP(132),
     * OP_CANVAS_CREATE / OP_CANVAS_SHOW (221-240 range), or
     * the "canvas.eh" use marker that the compiler bakes in.
     */
    boolean bytecodeNeedsCanvas(String bytecode) {
        if (bytecode == null) return false;
        String[] lines = split(bytecode, '\n');
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0) continue;
            int pipe = line.indexOf('|');
            if (pipe < 0) continue;
            try {
                int op = Integer.parseInt(line.substring(0, pipe).trim());
                // OP_CANVAS=59, OP_GAMEMODE=130, OP_FRAMERATE=131,
                // OP_GAMELOOP=132, OP_CANVASEXITMENU=221 .. OP_SCREENBRIGHT=240
                if (op == 59 || (op >= 130 && op <= 132) || (op >= 161 && op <= 240))
                    return true;
            } catch (NumberFormatException e) { /* skip */ }
        }
        return false;
    }

    /**
     * Launch a canvas session using pre-compiled bytecode directly
     * (no source available to re-compile).
     */
    public void launchCanvasBytecode(final String bytecodeStr) {
        new Thread() {
            public void run() {
                try {
                    JermerCanvas cv = new JermerCanvas(JerMux.this);
                    activeCanvas = cv;

                    JerMuxGameEngine ge = new JerMuxGameEngine(cv, compiler);
                    cv.setGameEngine(ge);
                    compiler.setGameEngine(ge);
                    compiler.setCanvas(cv);
                    compiler.clearPersistentVars();   // reset state from any previous run

                    // CRITICAL: for .jbc files compile() was never called, so
                    // canvasLibraryUsed and gameloopFuncName are still null/false.
                    // Scan the bytecode now to set them before run().
                    compiler.scanBytecodeForCanvas(bytecodeStr);

                    display.setCurrent(cv);           // show canvas BEFORE run

                    // Initial pass: activates game engine, registers functions
                    compiler.run(bytecodeStr);

                    // Native game loop
                    if (ge.isActive() && ge.getLoopFunctionName() != null) {
                        while (ge.isActive()) {
                            ge.update(bytecodeStr);
                            try {
                                compiler.callFunction(ge.getLoopFunctionName(), bytecodeStr);
                            } catch (Exception e2) {
                                ge.setActive(false);
                                break;
                            }
                        }
                    }

                    // Return to terminal when canvas session ends
                    display.setCurrent(mainForm);
                    printToTerminal("[canvas] Done.");
                } catch (Exception e) {
                    printToTerminal("canvas run: " + e.getMessage());
                    display.setCurrent(mainForm);
                }
            }
        }.start();
    }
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

    // ------------------------------------------------------------------
    // v2.2: re-skinned to match the real Termux app's look instead of a
    // "hacker green on black" theme -- plain black background, light-gray
    // default text (Termux's actual default foreground), a normal
    // green-user/blue-path bash-style prompt, and a muted dark-gray
    // toolbar + extra-keys row instead of a neon green frame.
    // ------------------------------------------------------------------
    private static final int C_BG      = 0x000000;   // pure black, like Termux
    private static final int C_FG      = 0xE0E0E0;   // Termux's default light-gray text
    private static final int C_DIM     = 0x888888;   // dim/comment text
    private static final int C_GREEN   = 0x4CE666;   // bash-prompt username green
    private static final int C_PROMPT  = 0x4CE666;   // alias, kept for callers below
    private static final int C_BORDER  = 0x2A2A2A;   // subtle divider, not a neon frame
    private static final int C_BTN_BG  = 0x1A1A1A;   // extra-keys row key background
    private static final int C_BTN_HL  = 0x3A3A3A;   // selected key background
    private static final int C_BTN_BR  = 0x333333;   // key border
    private static final int C_HEADER  = 0x121212;   // toolbar / session-bar gray
    private static final int C_CURSOR  = 0xE0E0E0;   // cursor matches default fg, not neon
    private static final int C_AI      = 0x8BE9FD;   // cyan
    private static final int C_ERR     = 0xFF5C5C;   // red
    private static final int C_INFO    = 0xF1C40F;   // yellow
    private static final int C_DIR     = 0x5BA7F7;   // blue (directories, bash-ls style)
    private static final int C_COMPILE = 0x50FA7B;   // green (success/compiled)
    private static final int C_CANVAS  = 0xBD93F9;   // magenta/purple
    private static final int C_DKGREEN = 0x2E8B4F;   // dim green, for sub-notes / hints

    // v1.6: 8 quick-keys mapped to 1-4, 6-9 (5=unused, # and * reserved)
    private static final String[] QKEY_LABELS = {
        "help", "ls", "run", "pkg", "theme", "canvas", "calc", "notes"
    };
    private static final String[] QKEY_CMDS = {
        "help", "ls", "run ", "pkg list", "theme list", "canvas", "calc ", "notes"
    };
    // Key index -> physical key: 0=1,1=2,2=3,3=4,4=6,5=7,6=8,7=9 (skip 5)
    private static final int[] QKEY_KEYCODES = { '1','2','3','4','6','7','8','9' };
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
        appendOutput("JERMER Language v2.2");
        appendOutput("Opcodes: 0-265 / 1T steps");
        appendOutput("----------------------------");
        appendOutput("'help'      = commands list");
        appendOutput("'run hello' = run program");
        appendOutput("'canvas'    = Canvas Launcher");
        appendOutput("'ai <q>'    = built-in AI");
        appendOutput("1-4,6-9=key  FIRE=type  0=clear  #=help  *=canvas");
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

        // Header — Termux-style dark session bar (no neon accent stripe;
        // a small drawer glyph + session title in plain white/gray, like
        // the real app's top bar instead of a "hacker" green frame).
        g.setColor(C_HEADER);
        g.fillRect(0, 0, screenW, headerH);
        g.setFont(fontTiny);
        VirtualFS vfs = app.getVFS();
        String cwd = vfs != null ? vfs.getCurrentPath() : "~";
        g.setColor(C_FG);
        g.drawString("=  " + user + ":" + cwd, 4, 1, Graphics.TOP | Graphics.LEFT);
        g.setColor(C_BORDER);
        g.drawLine(0, headerH - 1, screenW, headerH - 1);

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
            g.setColor(C_DIM);    g.fillRect(sbX, tY,  3, tH);
        }

        g.setColor(C_BORDER);
        g.drawLine(0, headerH + outputH, screenW, headerH + outputH);

        // Footer — Termux "extra keys" row style: flat dark-gray toolbar,
        // no green frame lines, keys separated by thin gray dividers,
        // selection shown as a lighter gray key instead of a neon outline.
        int footerY = screenH - footerH;
        g.setColor(C_HEADER);
        g.fillRect(0, footerY, screenW, footerH);
        g.setColor(C_BORDER);
        g.drawLine(0, footerY, screenW, footerY);

        g.setFont(fontTiny);
        g.setColor(C_DIM);
        g.drawString("1-4,6-9:key  L/R:nav  OK:type  U/D:scroll",
            2, footerY + 1, Graphics.TOP | Graphics.LEFT);

        int btnY = footerY + 12;
        int btnH = footerH - 14;

        for (int i = 0; i < QKEY_LABELS.length; i++) {
            int bx  = i * btnW;
            boolean sel = (i == selectedKey);

            g.setColor(sel ? C_BTN_HL : C_BTN_BG);
            g.fillRect(bx + 1, btnY, btnW - 2, btnH);
            if (sel) {
                g.setColor(C_BTN_BR);
                g.drawRect(bx + 1, btnY, btnW - 2, btnH);
            }

            if (i > 0) { g.setColor(C_BORDER); g.drawLine(bx, btnY, bx, btnY + btnH); }

            g.setFont(fontTiny);
            g.setColor(sel ? C_FG : C_DIM);
            g.drawString(QKEY_LABELS[i], bx + btnW / 2,
                btnY + (btnH - fontTiny.getHeight()) / 2,
                Graphics.TOP | Graphics.HCENTER);

            if (sel) {
                g.setColor(C_DIM);
                g.drawString("[" + (i + 1) + "]", bx + 2, btnY + 1,
                    Graphics.TOP | Graphics.LEFT);
            }
        }
    }

    private int colorForLine(String line) {
        if (line == null || line.length() == 0) return C_FG;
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
        if (line.startsWith("#")) return C_DIM;
        return C_FG;
    }

    // --------------------------------------------------------
    // BUGFIX (touchscreen support): the terminal was 100% keypad-driven
    // (keyPressed only). On touch-only devices such as the Nokia 5230
    // (S60v5, no physical D-pad/number keys) there was no way to press
    // any of the on-screen quick-key buttons, scroll, or open the text
    // input box at all — the app was effectively unusable. This adds
    // pointer/tap handling that mirrors the existing key handling.
    // --------------------------------------------------------
    protected void pointerPressed(int x, int y) {
        int footerY = screenH - footerH;
        int btnY    = footerY + 12;
        int btnH    = footerH - 14;

        // Tap on a footer quick-key button
        if (y >= btnY && y <= btnY + btnH) {
            int idx = x / Math.max(1, btnW);
            if (idx >= 0 && idx < QKEY_LABELS.length) {
                selectedKey = idx;
                repaint();
                app.showInputBoxWith(QKEY_CMDS[idx]);
            }
            return;
        }

        // Tap on the thin footer hint strip (above the buttons) — open
        // the free-form input box, same as the "Type" soft-key command.
        if (y >= footerY && y < btnY) {
            app.showInputBox();
            return;
        }

        // Tap on the header bar — quick way to start typing a command.
        if (y < headerH) {
            app.showInputBox();
            return;
        }

        // Tap in the output/scrollback area:
        //  - near the very top edge  -> scroll up
        //  - near the very bottom edge -> scroll down
        //  - anywhere else -> open the input box (tap-to-type)
        int edge = Math.max(8, lineH);
        if (y < headerH + edge) {
            if (scrollOffset > 0) { scrollOffset -= 2; if (scrollOffset < 0) scrollOffset = 0; repaint(); }
            return;
        }
        if (y > headerH + outputH - edge) {
            int maxLines  = outputH / lineH;
            int maxScroll = Math.max(0, outputLines.length - maxLines);
            if (scrollOffset < maxScroll) { scrollOffset = Math.min(scrollOffset + 2, maxScroll); repaint(); }
            return;
        }
        app.showInputBox();
    }

    protected void pointerDragged(int x, int y) {
        // Drag up/down anywhere in the output area to scroll.
        if (y >= headerH && y <= headerH + outputH) {
            int maxLines  = outputH / lineH;
            int maxScroll = Math.max(0, outputLines.length - maxLines);
            int rel       = y - headerH;
            int target    = maxScroll - (rel * maxScroll / Math.max(1, outputH));
            if (target < 0) target = 0;
            if (target > maxScroll) target = maxScroll;
            if (target != scrollOffset) { scrollOffset = target; repaint(); }
        }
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
        // v1.6: keys 1-4 and 6-9 map to quick-keys (5 is unused / fire)
        for (int qi = 0; qi < QKEY_KEYCODES.length; qi++) {
            if (keyCode == QKEY_KEYCODES[qi]) {
                selectedKey = qi; repaint();
                app.showInputBoxWith(QKEY_CMDS[qi]);
                return;
            }
        }
        if (keyCode == '0') {
            clearOutput();
            appendOutput("JER MUX v" + JerMux.VERSION);
            appendOutput(user + "@jermux:~$ ");
            return;
        }
        // # = help shortcut
        if (keyCode == '#' || keyCode == 35) {
            app.showInputBoxWith("help");
            return;
        }
        // * = canvas shortcut
        if (keyCode == '*' || keyCode == 42) {
            app.showInputBoxWith("canvas");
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
// CanvasTerminal — v1.5 Graphical Launcher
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

        // Scan home dir for .jerm files that use any canvas feature
        String[] files = vfs.listChildren(homeDir);
        for (int i = 0; i < files.length; i++) {
            String f = vfs.nameOf(files[i]);
            if (f.endsWith(".jerm")) {
                String src = vfs.readFile(files[i]);
                if (src != null && JermerCompiler.sourceNeedsCanvas(src)) {
                    apps.addElement(f);
                }
            }
        }

        // Also scan /bin for .jbc compiled canvas scripts
        String[] binFiles = vfs.listChildren("/bin");
        for (int i = 0; i < binFiles.length; i++) {
            String f = vfs.nameOf(binFiles[i]);
            if (f.endsWith(".jbc")) {
                String src = vfs.readFile(binFiles[i]);
                if (src != null && app.bytecodeNeedsCanvas(src)) {
                    // Only add if not already listed (by basename)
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
            apps.addElement("[no canvas apps — add .jerm with 'canvas on' or 'use \"canvas.eh\"']");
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
        g.drawString("JER MUX CANVAS v2.0", w / 2, 5,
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

    // BUGFIX (touchscreen support): the canvas launcher had no pointer
    // handling at all, so on touch-only phones the list could not be
    // browsed or launched by tapping. Tap an entry to select+launch it;
    // tap the header or footer bar to go back to the terminal.
    protected void pointerPressed(int x, int y) {
        int w = getWidth();
        int h = getHeight();
        int footH = 22;

        if (y < 26 || y >= h - footH) {
            app.showTerminal();
            return;
        }

        int listY = 32;
        int idx = (y - listY) / Math.max(1, lineH);
        if (idx >= 0 && idx < apps.size()) {
            if (idx == selected) {
                String entry = (String) apps.elementAt(idx);
                if (entry.startsWith("[")) return; // placeholder
                app.printToTerminal("Launching: " + entry);
                launchSelected(entry);
            } else {
                selected = idx;
                repaint();
            }
        }
    }

    private void launchSelected(final String filename) {
        new Thread() {
            public void run() {
                try {
                    VirtualFS vfs = app.getVFS();

                    // Try home dir first, then /bin
                    String p1 = vfs.getHomeDir() + "/" + filename;
                    String p2 = "/bin/" + filename;
                    String path = vfs.isFile(p1) ? p1
                                : vfs.isFile(p2) ? p2 : null;

                    if (path == null) {
                        app.printToTerminal("canvas: not found: " + filename);
                        app.showTerminal();
                        return;
                    }

                    String content = vfs.readFile(path);
                    if (content == null) {
                        app.printToTerminal("canvas: empty: " + filename);
                        app.showTerminal();
                        return;
                    }

                    if (filename.endsWith(".jbc")) {
                        // Pre-compiled bytecode — launch directly
                        app.launchCanvasBytecode(content);
                    } else {
                        // Source (.jerm or other) — compile + launch
                        app.launchCanvasScript(content);
                    }
                } catch (Exception e) {
                    app.printToTerminal("canvas: " + e.getMessage());
                    app.showTerminal();
                }
            }
        }.start();
    }
}