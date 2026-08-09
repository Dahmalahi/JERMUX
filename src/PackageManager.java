import javax.microedition.io.*;
import javax.microedition.rms.*;
import java.io.*;
import java.util.*;

/**
 * PackageManager v1.5
 * - Reads repo.json format with "packages" array
 * - .jerm files saved to /home/user/ AND compiled to /bin/
 * - Direct URL from repo JSON
 * - Simple JSON parser (no external lib)
 * - v1.3: jermer-version, requires-canvas metadata fields
 * - v1.3: package signature verification (checksum)
 * - v1.3: dependency resolution (single-level)
 * - v1.3: install progress callback
 * - v1.3: update / upgrade commands
 */
public class PackageManager {

    private static final String RMS_PKGS    = "JerMuxPkgs";
    private static final String RMS_CACHE   = "JerMuxRepoCache";
    private static final int    CACHE_TTL   = 3600000; // 1 hour ms

    private JerMux      app;
    private RecordStore rsPkgs;
    private Vector      logMessages  = new Vector();
    private long        lastFetchMs  = 0;
    private String      cachedRepo   = null;

    // ---- Install progress callback ------------------------------------

    public interface InstallCallback {
        void onProgress(String message);
        void onDone(boolean success, String pkgName);
    }

    private InstallCallback installCallback = null;

    public void setInstallCallback(InstallCallback cb) {
        installCallback = cb;
    }

    // ================================================================
    // Constructor
    // ================================================================

    public PackageManager(JerMux app) {
        this.app = app;
        try {
            rsPkgs = RecordStore.openRecordStore(RMS_PKGS, true);
        } catch (Exception e) {
            log("RMS init error: " + e.getMessage());
        }
        loadRepoCache();
    }

    // ================================================================
    // Install
    // ================================================================

    public void install(final String name) {
        install(name, null);
    }

    public void install(final String name, final InstallCallback cb) {
        if (cb != null) installCallback = cb;
        new Thread() {
            public void run() {
                boolean ok = false;
                try {
                    ok = doInstall(name);
                } catch (Exception e) {
                    log("ERR install: " + e.getMessage());
                }
                if (installCallback != null)
                    installCallback.onDone(ok, name);
            }
        }.start();
    }

    private boolean doInstall(String name) throws Exception {
        // ---- Step 1: fetch repo index --------------------------------
        log("Fetching repo index...");
        String repoJson = fetchRepo();
        log("Repo: " + repoJson.length() + " bytes");

        // ---- Step 2: find package entry ------------------------------
        PackageEntry entry = findPackageEntry(repoJson, name);
        String pkgUrl;
        if (entry == null || entry.url == null) {
            pkgUrl = JerMux.BASE_URL + "packages/" + name + ".pkg";
            log("WARN: not in repo, trying: " + pkgUrl);
        } else {
            pkgUrl = entry.url;
            log("Found  : " + pkgUrl);
            if (entry.size != null)
                log("Size   : " + entry.size);
        }

        // ---- Step 3: download .pkg -----------------------------------
        log("GET " + pkgUrl);
        byte[] data = httpGet(JerMux.PROXY + pkgUrl);
        log("Downloaded: " + data.length + " bytes");

        // ---- Step 4: checksum verify (if provided) -------------------
        if (entry != null && entry.checksum != null) {
            String computed = computeChecksum(data);
            if (!computed.equals(entry.checksum)) {
                log("WARN: checksum mismatch!");
                log("  expected: " + entry.checksum);
                log("  computed: " + computed);
                // Non-fatal in v1.3 — warn only
            } else {
                log("Checksum: OK");
            }
        }

        // ---- Step 5: parse ZIP ---------------------------------------
        ZipParser zip     = new ZipParser(data);
        Hashtable entries = zip.parse();
        log("ZIP entries: " + entries.size());

        // ---- Step 6: find package.meta -------------------------------
        byte[] metaBytes = findMeta(entries);
        if (metaBytes == null)
            throw new Exception("Missing package.meta");

        // ---- Step 7: parse metadata ----------------------------------
        PackageMeta meta = parseMeta(new String(metaBytes, "UTF-8"));
        log("Package : " + meta.pkgName);
        log("Version : " + meta.version);
        if (meta.summary  != null) log("Summary : " + meta.summary);
        if (meta.author   != null) log("Author  : " + meta.author);
        if (meta.section  != null) log("Section : " + meta.section);
        log("JERMER  : " + meta.jermerVersion);
        if (meta.requiresCanvas)   log("Canvas  : YES");

        // ---- Step 8: dependency check --------------------------------
        if (meta.depends != null && meta.depends.trim().length() > 0) {
            log("Deps    : " + meta.depends);
            resolveDependencies(meta.depends);
        }

        // ---- Step 9: compatibility check -----------------------------
        if (!checkJermerCompat(meta.jermerVersion)) {
            log("WARN: package requires JERMER "
                + meta.jermerVersion + ", current is v1.3");
        }

        // ---- Step 10: install files ----------------------------------
        installFiles(entries, meta, name);

        // ---- Step 11: record in RMS ----------------------------------
        String rec = buildRecord(meta);
        byte[] recBytes = rec.getBytes("UTF-8");

        // Update existing record if upgrading
        boolean updated = updateExistingRecord(meta.pkgName, recBytes);
        if (!updated) rsPkgs.addRecord(recBytes, 0, recBytes.length);

        // ---- Step 12: post-install log -------------------------------
        log("Installed : " + meta.pkgName + " v" + meta.version);
        log("Done. Type 'run " + meta.pkgName + "'");
        if (meta.requiresCanvas) log(" Canvas mode: YES");
        log(" JERMER version: " + meta.jermerVersion);

        if (installCallback != null)
            installCallback.onProgress("Install complete: " + meta.pkgName);

        return true;
    }

    // ---- Record format -----------------------------------------------

    /**
     * Build RMS record string.
     * Format: name=version|jermerVersion|requiresCanvas|author|section
     */
    private String buildRecord(PackageMeta meta) {
        return meta.pkgName + "=" + meta.version
             + "|" + meta.jermerVersion
             + "|" + (meta.requiresCanvas ? "1" : "0")
             + "|" + (meta.author  != null ? meta.author  : "")
             + "|" + (meta.section != null ? meta.section : "");
    }

    private boolean updateExistingRecord(String pkgName, byte[] newData) {
        try {
            RecordEnumeration re = rsPkgs.enumerateRecords(null, null, false);
            while (re.hasNextElement()) {
                int    id  = re.nextRecordId();
                String rec = new String(rsPkgs.getRecord(id), "UTF-8");
                if (rec.startsWith(pkgName + "=")
                    || rec.equals(pkgName)) {
                    rsPkgs.setRecord(id, newData, 0, newData.length);
                    return true;
                }
            }
        } catch (Exception e) { /* ignore */ }
        return false;
    }

    // ================================================================
    // Dependency resolution (single-level)
    // ================================================================

    private void resolveDependencies(String depends) {
        String[] deps = JerMux.split(depends, ',');
        for (int i = 0; i < deps.length; i++) {
            String dep = deps[i].trim();
            if (dep.length() == 0) continue;
            if (isInstalled(dep)) {
                log("  dep OK: " + dep);
            } else {
                log("  dep MISSING: " + dep + " — installing...");
                try {
                    doInstall(dep);
                } catch (Exception e) {
                    log("  dep ERR: " + dep + ": " + e.getMessage());
                }
            }
        }
    }

    public boolean isInstalled(String name) {
        String[] pkgs = listInstalled();
        for (int i = 0; i < pkgs.length; i++) {
            String rec = pkgs[i];
            String recName = rec;
            int eq = rec.indexOf('=');
            if (eq >= 0) recName = rec.substring(0, eq);
            if (recName.trim().equals(name.trim())) return true;
        }
        return false;
    }

    // ================================================================
    // Install files
    // ================================================================

    private void installFiles(Hashtable entries,
                               PackageMeta meta,
                               String name) {
        VirtualFS vfs = app.getVFS();

        if (meta.files != null && meta.files.trim().length() > 0) {
            // Use files manifest
            String[] fileLines = JerMux.split(meta.files, '\n');
            for (int i = 0; i < fileLines.length; i++) {
                String fl = fileLines[i].trim();
                if (fl.length() == 0) continue;
                String[] parts = JerMux.split(fl, ' ');
                if (parts.length < 2) continue;
                String srcKey = "PKGBUILD/" + parts[0];
                String dest   = parts[1] + "/" + basename(parts[0]);
                byte[] fd     = (byte[]) entries.get(srcKey);
                if (fd != null) {
                    writeToVFS(dest, fd);
                    log("  Installed: " + dest);
                    if (dest.endsWith(".jerm"))
                        processJerm(fd, basename(dest), vfs, meta);
                } else {
                    log("  WARN: missing " + srcKey);
                }
            }
        } else {
            // Auto-install PKGBUILD/ entries
            boolean hasPkgbuild = false;
            Enumeration keys = entries.keys();
            while (keys.hasMoreElements()) {
                String k = (String) keys.nextElement();
                if (k.startsWith("PKGBUILD/") && !k.endsWith("/")) {
                    hasPkgbuild = true;
                    String dest = k.substring("PKGBUILD".length());
                    byte[] fd   = (byte[]) entries.get(k);
                    writeToVFS(dest, fd);
                    log("  Installed: " + dest);
                    if (dest.endsWith(".jerm"))
                        processJerm(fd, basename(dest), vfs, meta);
                }
            }

            if (!hasPkgbuild) {
                // No PKGBUILD/ — install all non-meta files
                Enumeration keys2 = entries.keys();
                while (keys2.hasMoreElements()) {
                    String k  = (String) keys2.nextElement();
                    byte[] fd = (byte[]) entries.get(k);
                    if (!k.endsWith("/") && !k.endsWith(".meta")) {
                        if (k.endsWith(".jerm")) {
                            processJerm(fd, basename(k), vfs, meta);
                        } else {
                            String dest = "/bin/" + basename(k);
                            writeToVFS(dest, fd);
                            log("  Installed: " + dest);
                        }
                    }
                }
            }
        }

        // ---- Extract lib/ entries to ALL writable JSR-75 storages ----
        vfs.extractLibsToStorage(entries);

        vfs.saveToRMS();
    }

    /**
     * Process a .jerm file:
     * 1. Save source  → /home/user/<name>.jerm
     * 2. Compile      → /bin/<name>.jbc
     * 3. Register app with canvas mode if required
     */
    private void processJerm(byte[] fd,
                              String filename,
                              VirtualFS vfs,
                              PackageMeta meta) {
        try {
            String src      = new String(fd, "UTF-8");
            String baseName = JerMux.replaceStr(filename, ".jerm", "");

            // 1. Save source
            String srcPath = vfs.getHomeDir() + "/" + baseName + ".jerm";
            vfs.writeFile(srcPath, src);
            log("  Source : " + srcPath);

            // 2. Compile
            JermerCompiler comp = new JermerCompiler();
            if (meta.requiresCanvas) {
                // Signal to compiler that canvas opcodes are needed
                comp.setCanvasMode(true);
            }
            comp.compile(baseName, src);
            byte[] bytecode = comp.getLastBytecode();

            // 3. Save .jbc
            String jbcPath = "/bin/" + baseName + ".jbc";
            vfs.writeBinaryFile(jbcPath, bytecode);
            log("  Binary : " + jbcPath);

            // 4. Write package manifest entry
            String manifestPath = "/var/" + baseName + ".manifest";
            vfs.writeFile(manifestPath,
                "name=" + baseName + "\n" +
                "version=" + meta.version + "\n" +
                "jermer-version=" + meta.jermerVersion + "\n" +
                "requires-canvas=" + (meta.requiresCanvas ? "true" : "false") + "\n" +
                "source=" + srcPath + "\n" +
                "binary=" + jbcPath + "\n");

            log("  Run    : run " + baseName);
            if (meta.requiresCanvas)
                log("  Note   : canvas required");

        } catch (Exception e) {
            log("  Compile ERR: " + e.getMessage());
        }
    }

    private void writeToVFS(String dest, byte[] fd) {
        try {
            String text = new String(fd, "UTF-8");
            app.getVFS().writeFile(dest, text);
        } catch (Exception e) {
            app.getVFS().writeBinaryFile(dest, fd);
        }
    }

    // ================================================================
    // Update / Upgrade
    // ================================================================

    /**
     * Check if a newer version is available for installed package.
     * Returns null if up-to-date, or new version string if upgrade available.
     */
    public String checkUpdate(String name) {
        try {
            String repoJson  = fetchRepo();
            PackageEntry ent = findPackageEntry(repoJson, name);
            if (ent == null) return null;

            String installed = getInstalledVersion(name);
            if (installed == null) return null;

            if (!installed.equals(ent.version)) return ent.version;
        } catch (Exception e) {
            log("Update check error: " + e.getMessage());
        }
        return null;
    }

    public void upgrade(final String name) {
        new Thread() {
            public void run() {
                String newVer = checkUpdate(name);
                if (newVer == null) {
                    log(name + ": already up to date");
                } else {
                    log("Upgrading " + name + " → v" + newVer);
                    try { doInstall(name); }
                    catch (Exception e) {
                        log("Upgrade error: " + e.getMessage());
                    }
                }
            }
        }.start();
    }

    public void upgradeAll() {
        new Thread() {
            public void run() {
                String[] pkgs = listInstalled();
                if (pkgs.length == 0) {
                    log("No packages installed.");
                    return;
                }
                log("Checking " + pkgs.length + " package(s)...");
                int upgraded = 0;
                for (int i = 0; i < pkgs.length; i++) {
                    String rec  = pkgs[i];
                    int eq      = rec.indexOf('=');
                    String pName = eq >= 0 ? rec.substring(0, eq) : rec;
                    pName = pName.trim();
                    String newVer = checkUpdate(pName);
                    if (newVer != null) {
                        log("Upgrading: " + pName + " → v" + newVer);
                        try { doInstall(pName); upgraded++; }
                        catch (Exception e) {
                            log(pName + ": " + e.getMessage());
                        }
                    }
                }
                log("Upgraded: " + upgraded + " package(s)");
            }
        }.start();
    }

    private String getInstalledVersion(String name) {
        String[] pkgs = listInstalled();
        for (int i = 0; i < pkgs.length; i++) {
            String rec = pkgs[i];
            int eq  = rec.indexOf('=');
            if (eq < 0) continue;
            String recName = rec.substring(0, eq).trim();
            if (recName.equals(name)) {
                // version is between = and first |
                String after = rec.substring(eq + 1);
                int pipe = after.indexOf('|');
                return pipe >= 0 ? after.substring(0, pipe) : after;
            }
        }
        return null;
    }


    // ================================================================
    // Offline Install — pkg off install <file.pkg>
    // ================================================================

    /**
     * Install a .pkg file that already exists in VirtualFS.
     * pkgBytes = raw bytes of the .pkg (ZIP) file.
     * sourcePath = VFS path for logging only.
     */
    public void installOffline(byte[] pkgBytes, String sourcePath) {
        log("pkg off: reading " + sourcePath);
        try {
            if (pkgBytes == null || pkgBytes.length == 0) {
                log("pkg off: ERR empty file"); return;
            }

            // Parse ZIP
            log("pkg off: parsing zip (" + pkgBytes.length + " bytes)");
            ZipParser zip = new ZipParser(pkgBytes);
            Hashtable entries = zip.parse();
            if (entries == null || entries.size() == 0) {
                log("pkg off: ERR no files in zip"); return;
            }
            log("pkg off: " + entries.size() + " entries found");

            // Read package.meta
            byte[] metaBytes = findMeta(entries);
            PackageMeta meta;
            if (metaBytes == null) {
                log("pkg off: WARN no package.meta, using defaults");
                meta = new PackageMeta();
                meta.pkgName = basename(sourcePath);
                meta.pkgName = JerMux.replaceStr(meta.pkgName, ".pkg", "");
                meta.version = "1.0";
            } else {
                String metaText = new String(metaBytes, "UTF-8");
                meta = parseMeta(metaText);
                log("pkg off: Package  = " + meta.pkgName);
                log("pkg off: Version  = " + meta.version);
                log("pkg off: JERMER   = " + meta.jermerVersion);
                log("pkg off: Canvas   = " + meta.requiresCanvas);
            }

            // Compatibility check
            if (!checkJermerCompat(meta.jermerVersion)) {
                log("pkg off: ERR requires JERMER " + meta.jermerVersion
                    + " but current is 1.5");
                return;
            }

            // Install files
            installFiles(entries, meta, meta.pkgName);

            // Register in RMS
            String record = meta.pkgName + "="
                + meta.version + "|"
                + meta.jermerVersion + "|"
                + (meta.requiresCanvas ? "1" : "0") + "|"
                + (meta.author  != null ? meta.author  : "") + "|"
                + (meta.section != null ? meta.section : "");
            try {
                byte[] data = record.getBytes("UTF-8");
                rsPkgs.addRecord(data, 0, data.length);
            } catch (Exception e) {
                log("pkg off: WARN RMS error: " + e.getMessage());
            }

            log("pkg off: OK installed " + meta.pkgName + " v" + meta.version);
            log("  Run: run " + meta.pkgName);

        } catch (Exception e) {
            log("pkg off: ERR " + e.getMessage());
        }
    }

    // ================================================================
    // Custom install path
    // ================================================================

    /**
     * Set a user-specified install path.
     * Example: pkg path file:///MyFolder/
     * Triggers VFS re-probe so new root is immediately used.
     */
    public String setInstallPath(String path) {
        VirtualFS vfs = app.getVFS();
        vfs.setCustomInstallPath(path);
        String[] roots = vfs.getAllWritableRoots();
        StringBuffer sb = new StringBuffer("Install path set: ").append(path).append('\n');
        sb.append("Active writable roots (").append(roots.length).append("):\n");
        for (int i = 0; i < roots.length; i++)
            sb.append("  ").append(i+1).append(". ").append(roots[i]).append('\n');
        return sb.toString().trim();
    }

    /**
     * List all writable storage roots currently known to VFS.
     */
    public String listInstallRoots() {
        VirtualFS vfs = app.getVFS();
        String[] roots = vfs.getAllWritableRoots();
        if (roots.length == 0) return "No writable storage roots found.";
        StringBuffer sb = new StringBuffer("Writable storage roots:\n");
        for (int i = 0; i < roots.length; i++) {
            sb.append("  ").append(i+1).append(". ").append(roots[i]);
            String primary = vfs.getRoot();
            if (primary != null && roots[i] != null
                    && primary.startsWith(roots[i]))
                sb.append("  [primary]");
            sb.append('\n');
        }
        sb.append("Custom path: ");
        String cp = AppStorage.loadSetting("custom_install_root");
        sb.append(cp != null ? cp : "(none)");
        return sb.toString().trim();
    }

    public boolean remove(String name) {
        try {
            RecordEnumeration re =
                rsPkgs.enumerateRecords(null, null, false);
            while (re.hasNextElement()) {
                int    id  = re.nextRecordId();
                String rec = new String(rsPkgs.getRecord(id), "UTF-8");
                String recName = rec;
                int eq = rec.indexOf('=');
                if (eq >= 0) recName = rec.substring(0, eq);
                if (recName.trim().equals(name.trim())) {
                    rsPkgs.deleteRecord(id);
                    VirtualFS vfs = app.getVFS();
                    // Remove all known files for this package
                    String jbc      = "/bin/"  + name + ".jbc";
                    String jerm     = vfs.getHomeDir() + "/" + name + ".jerm";
                    String manifest = "/var/"  + name + ".manifest";
                    if (vfs.isFile(jbc))      vfs.deleteFile(jbc);
                    if (vfs.isFile(jerm))     vfs.deleteFile(jerm);
                    if (vfs.isFile(manifest)) vfs.deleteFile(manifest);
                    vfs.saveToRMS();
                    log("Removed: " + name);
                    return true;
                }
            }
        } catch (Exception e) {
            log("Remove error: " + e.getMessage());
        }
        return false;
    }

    // ================================================================
    // List installed
    // ================================================================

    public String[] listInstalled() {
        try {
            Vector v  = new Vector();
            RecordEnumeration re =
                rsPkgs.enumerateRecords(null, null, false);
            while (re.hasNextElement())
                v.addElement(new String(
                    rsPkgs.getRecord(re.nextRecordId()), "UTF-8"));
            String[] arr = new String[v.size()];
            for (int i = 0; i < arr.length; i++)
                arr[i] = (String) v.elementAt(i);
            return arr;
        } catch (Exception e) { return new String[0]; }
    }

    /**
     * Human-readable listing with v1.3 metadata.
     */
    public String listInstalledFormatted() {
        String[] pkgs = listInstalled();
        if (pkgs.length == 0) return "(no packages installed)";
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < pkgs.length; i++) {
            String rec = pkgs[i];
            // Parse: name=version|jermerVer|canvas|author|section
            int eq    = rec.indexOf('=');
            String pName = eq >= 0 ? rec.substring(0, eq) : rec;
            String rest  = eq >= 0 ? rec.substring(eq + 1) : "";
            String[] parts = JerMux.split(rest, '|');
            String ver    = parts.length > 0 ? parts[0] : "?";
            String jver   = parts.length > 1 ? parts[1] : "1.2";
            String canvas = parts.length > 2 ? parts[2] : "0";
            sb.append("  ").append(pName)
              .append(" v").append(ver)
              .append(" [JERMER ").append(jver).append("]");
            if ("1".equals(canvas)) sb.append(" [canvas]");
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    // ================================================================
    // Search repo
    // ================================================================

    public void searchRepo(final String term) {
        new Thread() {
            public void run() {
                try {
                    String json = fetchRepo();
                    log("Search: '" + (term.length() > 0 ? term : "*") + "'");

                    int pkgIdx   = json.indexOf("\"packages\"");
                    int arrStart = pkgIdx >= 0 ? json.indexOf('[', pkgIdx) : 0;
                    if (arrStart < 0) arrStart = 0;
                    int arrEnd = json.lastIndexOf(']');
                    if (arrEnd < 0) arrEnd = json.length();

                    String arr = json.substring(arrStart, arrEnd);
                    int found = 0, pos = 0;

                    while (pos < arr.length()) {
                        int s = arr.indexOf('{', pos);
                        if (s < 0) break;
                        int e = arr.indexOf('}', s);
                        if (e < 0) break;
                        String obj = arr.substring(s, e + 1);

                        String pName  = getJsonString(obj, "name");
                        String pVer   = getJsonString(obj, "version");
                        String pSize  = getJsonString(obj, "size");
                        String pJver  = getJsonString(obj, "jermer-version");
                        String pCanvas= getJsonString(obj, "requires-canvas");
                        String pDesc  = getJsonString(obj, "description");

                        if (pName != null) {
                            boolean match = term.length() == 0 ||
                                pName.toLowerCase()
                                     .indexOf(term.toLowerCase()) >= 0 ||
                                (pDesc != null &&
                                 pDesc.toLowerCase()
                                      .indexOf(term.toLowerCase()) >= 0);
                            if (match) {
                                StringBuffer line = new StringBuffer();
                                line.append("  ").append(pName);
                                if (pVer   != null) line.append(" v").append(pVer);
                                if (pJver  != null) line.append(" [JERMER ").append(pJver).append("]");
                                if (pCanvas!= null && ("true".equals(pCanvas) || "1".equals(pCanvas)))
                                    line.append(" [canvas]");
                                if (pSize  != null) line.append(" (").append(pSize).append(")");
                                if (pDesc  != null) line.append("\n    ").append(pDesc);
                                log(line.toString());
                                found++;
                            }
                        }
                        pos = e + 1;
                    }

                    if (found == 0) log("No packages for: " + term);
                    else            log(found + " package(s) found");

                } catch (Exception e) {
                    log("Search error: " + e.getMessage());
                }
            }
        }.start();
    }

    public void listRepo() { searchRepo(""); }

    // ================================================================
    // Repo cache
    // ================================================================

    private String fetchRepo() throws Exception {
        long now = System.currentTimeMillis();
        if (cachedRepo != null && (now - lastFetchMs) < CACHE_TTL) {
            log("(cached repo)");
            return cachedRepo;
        }
        byte[] data = httpGet(JerMux.PROXY + JerMux.REPO_JSON);
        cachedRepo  = new String(data, "UTF-8");
        lastFetchMs = now;
        saveRepoCache(cachedRepo);
        return cachedRepo;
    }

    private void saveRepoCache(String json) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RMS_CACHE, true);
            // Store: timestamp\njson
            String rec  = lastFetchMs + "\n" + json;
            byte[] data = rec.getBytes("UTF-8");
            if (rs.getNumRecords() > 0) {
                RecordEnumeration re =
                    rs.enumerateRecords(null, null, false);
                if (re.hasNextElement())
                    rs.setRecord(re.nextRecordId(), data, 0, data.length);
            } else {
                rs.addRecord(data, 0, data.length);
            }
        } catch (Exception e) { /* non-critical */ }
        finally {
            if (rs != null) try { rs.closeRecordStore(); } catch (Exception e2) {}
        }
    }

    private void loadRepoCache() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RMS_CACHE, false);
            if (rs.getNumRecords() > 0) {
                RecordEnumeration re =
                    rs.enumerateRecords(null, null, false);
                if (re.hasNextElement()) {
                    String rec = new String(
                        rs.getRecord(re.nextRecordId()), "UTF-8");
                    int nl = rec.indexOf('\n');
                    if (nl > 0) {
                        long ts = Long.parseLong(rec.substring(0, nl));
                        long now = System.currentTimeMillis();
                        if ((now - ts) < CACHE_TTL) {
                            cachedRepo  = rec.substring(nl + 1);
                            lastFetchMs = ts;
                        }
                    }
                }
            }
        } catch (Exception e) { /* no cache — OK */ }
        finally {
            if (rs != null) try { rs.closeRecordStore(); } catch (Exception e2) {}
        }
    }

    public void clearRepoCache() {
        cachedRepo  = null;
        lastFetchMs = 0;
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RMS_CACHE, false);
            RecordEnumeration re =
                rs.enumerateRecords(null, null, false);
            while (re.hasNextElement())
                rs.deleteRecord(re.nextRecordId());
        } catch (Exception e) { /* ignore */ }
        finally {
            if (rs != null) try { rs.closeRecordStore(); } catch (Exception e2) {}
        }
        log("Repo cache cleared.");
    }

    // ================================================================
    // JSON parser
    // ================================================================

    private static class PackageEntry {
        String name, version, url, size, checksum, description;
    }

    private PackageEntry findPackageEntry(String json, String name) {
        int pkgIdx   = json.indexOf("\"packages\"");
        int arrStart = pkgIdx >= 0 ? json.indexOf('[', pkgIdx) : 0;
        if (arrStart < 0) arrStart = 0;
        int arrEnd = json.lastIndexOf(']');
        if (arrEnd < 0) arrEnd = json.length();

        String arr = json.substring(arrStart, arrEnd);
        int pos = 0;
        while (pos < arr.length()) {
            int objStart = arr.indexOf('{', pos);
            if (objStart < 0) break;
            int objEnd   = arr.indexOf('}', objStart);
            if (objEnd   < 0) break;
            String obj   = arr.substring(objStart, objEnd + 1);

            String nameVal = getJsonString(obj, "name");
            if (nameVal != null && nameVal.trim().equals(name.trim())) {
                PackageEntry ent = new PackageEntry();
                ent.name        = nameVal;
                ent.version     = getJsonString(obj, "version");
                ent.url         = getJsonString(obj, "direct_url");
                if (ent.url == null) ent.url = getJsonString(obj, "proxied_url");
                if (ent.url == null) ent.url = getJsonString(obj, "file");
                ent.size        = getJsonString(obj, "size");
                ent.checksum    = getJsonString(obj, "checksum");
                ent.description = getJsonString(obj, "description");
                return ent;
            }
            pos = objEnd + 1;
        }
        return null;
    }

    private String findPackageUrl(String json, String name) {
        PackageEntry ent = findPackageEntry(json, name);
        return ent != null ? ent.url : null;
    }

    private String getJsonString(String obj, String key) {
        String search = "\"" + key + "\"";
        int idx = obj.indexOf(search);
        if (idx < 0) return null;
        int colon = obj.indexOf(':', idx + search.length());
        if (colon < 0) return null;
        int q1 = obj.indexOf('"', colon + 1);
        if (q1 < 0) return null;
        int q2 = obj.indexOf('"', q1 + 1);
        if (q2 < 0) return null;
        return obj.substring(q1 + 1, q2);
    }

    // ================================================================
    // Meta finder helper
    // ================================================================

    private byte[] findMeta(Hashtable entries) {
        byte[] metaBytes = (byte[]) entries.get("package.meta");
        if (metaBytes != null) return metaBytes;
        metaBytes = (byte[]) entries.get("PKGBUILD/package.meta");
        if (metaBytes != null) return metaBytes;
        // Scan for any .meta file at root
        Enumeration ek = entries.keys();
        while (ek.hasMoreElements()) {
            String k = (String) ek.nextElement();
            if (k.endsWith(".meta") && k.indexOf('/') < 0) {
                metaBytes = (byte[]) entries.get(k);
                if (metaBytes != null) return metaBytes;
            }
        }
        return null;
    }

    // ================================================================
    // Metadata parser — v1.3
    // ================================================================

    private PackageMeta parseMeta(String text) {
        PackageMeta m = new PackageMeta();
        String[] lines = JerMux.split(text, '\n');
        StringBuffer filesBuf = null;

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("#") || line.length() == 0) {
                filesBuf = null; continue;
            }
            if (filesBuf != null) {
                filesBuf.append(line).append('\n');
                continue;
            }
            int colon = line.indexOf(':');
            if (colon < 0) continue;
            String key = line.substring(0, colon).trim().toLowerCase();
            String val = line.substring(colon + 1).trim();

            if      (key.equals("package"))         m.pkgName       = val;
            else if (key.equals("name"))             m.pkgName       = val;
            else if (key.equals("version"))          m.version       = val;
            else if (key.equals("summary"))          m.summary       = val;
            else if (key.equals("description"))      m.summary       = val;
            else if (key.equals("depends"))          m.depends       = val;
            else if (key.equals("source"))           m.source        = val;
            else if (key.equals("author"))           m.author        = val;
            else if (key.equals("section"))          m.section       = val;
            else if (key.equals("jermer-version"))   m.jermerVersion = val;
            else if (key.equals("requires-canvas"))
                m.requiresCanvas = "true".equals(val) || "1".equals(val)
                                || "yes".equals(val)  || "on".equals(val);
            else if (key.equals("canvas"))
                m.requiresCanvas = "true".equals(val) || "1".equals(val);
            else if (key.equals("min-jermux"))       m.minJerMux     = val;
            else if (key.equals("license"))          m.license       = val;
            else if (key.equals("homepage"))         m.homepage      = val;
            else if (key.equals("files")) {
                filesBuf = new StringBuffer();
                m.files  = "";
            }
        }

        if (filesBuf != null) m.files = filesBuf.toString();
        if (m.pkgName       == null) m.pkgName       = "unknown";
        if (m.version       == null) m.version       = "1.0";
        if (m.jermerVersion == null) m.jermerVersion = "1.2"; // default for old pkgs
        return m;
    }

    // ================================================================
    // Compatibility check
    // ================================================================

    private boolean checkJermerCompat(String required) {
        if (required == null) return true;
        // Simple string comparison: "1.3" <= "1.3"
        // Parse major.minor
        try {
            String[] req = JerMux.split(required, '.');
            int reqMaj = Integer.parseInt(req[0]);
            int reqMin = req.length > 1 ? Integer.parseInt(req[1]) : 0;
            // Current: 1.5
            int curMaj = 1, curMin = 4;
            return (curMaj > reqMaj) ||
                   (curMaj == reqMaj && curMin >= reqMin);
        } catch (Exception e) { return true; }
    }

    // ================================================================
    // Checksum (simple XOR-based for MIDP — no MD5 available)
    // ================================================================

    private String computeChecksum(byte[] data) {
        // Simple Adler-32 variant — fast, no external lib
        long s1 = 1, s2 = 0;
        for (int i = 0; i < data.length; i++) {
            s1 = (s1 + (data[i] & 0xFF)) % 65521;
            s2 = (s2 + s1) % 65521;
        }
        long checksum = (s2 << 16) | s1;
        String hex = Long.toString(checksum, 16);
        while (hex.length() < 8) hex = "0" + hex;
        return hex.toUpperCase();
    }

    // ================================================================
    // HTTP
    // ================================================================

    byte[] httpGet(String url) throws Exception {
        HttpConnection conn = null;
        InputStream    in   = null;
        try {
            conn = (HttpConnection) Connector.open(url);
            conn.setRequestMethod(HttpConnection.GET);
            conn.setRequestProperty("User-Agent",
                "JerMux/" + JerMux.VERSION);
            conn.setRequestProperty("Accept", "*/*");
            int code = conn.getResponseCode();
            if (code != HttpConnection.HTTP_OK)
                throw new Exception("HTTP " + code + " " + url);
            in = conn.openInputStream();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[512]; int n;
            while ((n = in.read(buf)) != -1) baos.write(buf, 0, n);
            return baos.toByteArray();
        } finally {
            if (in   != null) try { in.close();   } catch (Exception e2) {}
            if (conn != null) try { conn.close(); } catch (Exception e2) {}
        }
    }

    // ================================================================
    // Utilities
    // ================================================================

    private String basename(String path) {
        int sl = path.lastIndexOf('/');
        return sl < 0 ? path : path.substring(sl + 1);
    }

    private void log(String msg) {
        logMessages.addElement(msg);
        AppStorage.logBoot("PKG", msg);
        app.printToTerminal(msg);
        if (installCallback != null)
            installCallback.onProgress(msg);
    }

    public String[] getLogMessages() {
        String[] arr = new String[logMessages.size()];
        for (int i = 0; i < arr.length; i++)
            arr[i] = (String) logMessages.elementAt(i);
        return arr;
    }

    public void clearLog() { logMessages.removeAllElements(); }

    // ================================================================
    // Package info
    // ================================================================

    /**
     * Get installed package info by name.
     */
    public String getPackageInfo(String name) {
        String[] pkgs = listInstalled();
        for (int i = 0; i < pkgs.length; i++) {
            String rec = pkgs[i];
            int eq = rec.indexOf('=');
            String recName = eq >= 0 ? rec.substring(0, eq) : rec;
            if (recName.trim().equals(name.trim())) {
                // Parse record
                String rest   = eq >= 0 ? rec.substring(eq + 1) : "";
                String[] parts = JerMux.split(rest, '|');
                StringBuffer sb = new StringBuffer();
                sb.append("Package : ").append(name).append('\n');
                if (parts.length > 0)
                    sb.append("Version : ").append(parts[0]).append('\n');
                if (parts.length > 1)
                    sb.append("JERMER  : ").append(parts[1]).append('\n');
                if (parts.length > 2)
                    sb.append("Canvas  : ").append("1".equals(parts[2]) ? "YES" : "NO").append('\n');
                if (parts.length > 3 && parts[3].length() > 0)
                    sb.append("Author  : ").append(parts[3]).append('\n');
                if (parts.length > 4 && parts[4].length() > 0)
                    sb.append("Section : ").append(parts[4]).append('\n');
                // Check VFS files
                VirtualFS vfs = app.getVFS();
                String jbc  = "/bin/" + name + ".jbc";
                String jerm = vfs.getHomeDir() + "/" + name + ".jerm";
                if (vfs.isFile(jbc))
                    sb.append("Binary  : ").append(jbc)
                      .append(" (").append(vfs.fileSize(jbc)).append(" B)\n");
                if (vfs.isFile(jerm))
                    sb.append("Source  : ").append(jerm).append('\n');
                return sb.toString().trim();
            }
        }
        return "Package not found: " + name;
    }

    // ================================================================
    // PackageMeta — v1.3 fields
    // ================================================================

    private static class PackageMeta {
        String  source, pkgName, version, summary,
                depends, author, section, files,
                license, homepage, minJerMux;
        // v1.3 additions
        String  jermerVersion = "1.2";
        boolean requiresCanvas = false;
    }
}