import java.util.*;

/**
 * JermerCompiler v1.4
 * JERMER Language - JER MUX Built-in Scripting
 *
 * Backward compatible: opcodes 0-81 = v1.3
 * New opcodes 82-110 = v1.4:
 *   82  FOR        for i = start to end
 *   83  NEXT       next i (end of for loop)
 *   84  WHILE      while <condition>
 *   85  ENDWHILE   endwhile
 *   86  FUNC       func name [params...]
 *   87  ENDFUNC    endfunc
 *   88  FUNCRETURN return val
 *   89  LETEXPR    let x = expr (supports + - * /)
 *   90  LOADIMG    loadimg id "file.png"
 *   91  DRAWSPRITE drawsprite id x y [frame]
 *   92  ANIM       anim id speed f0 f1 f2...
 *   93  COLLIDE    collide r id1 id2
 *   94  PLAYSOUND  playsound "file.wav"
 *   95  LOOPSOUND  loopsound "file.wav"
 *   96  STOPSOUND  stopsound
 *   97  HTTPGET    httpget r "url"
 *   98  HTTPPOST   httppost r "url" "body"
 *   99  TIMER      timer id ms
 *  100  ONTIMER    ontimer id "label"
 *  101  SIN        sin r angle   (integer degrees, * 1000)
 *  102  COS        cos r angle
 *  103  ATAN2      atan2 r y x
 *  104  TRACE      trace "msg"
 *  105  SAVEGAME   savegame "slot"
 *  106  LOADGAME   loadgame "slot"
 *  107  IFGT       ifgt v1 v2 label  (shorthand)
 *  108  IFLT       iflt v1 v2 label
 *  109  IFEQ       ifeq v1 v2 label
 *  110  IFNE       ifne v1 v2 label
 */
public class JermerCompiler {

    // ---- Opcodes v1.1 (0-12) --------------------------------
    private static final int OP_PRINT   = 0;
    private static final int OP_PRINTLN = 1;
    private static final int OP_LET     = 2;
    private static final int OP_ADD     = 3;
    private static final int OP_SUB     = 4;
    private static final int OP_IF      = 5;
    private static final int OP_GOTO    = 6;
    private static final int OP_LABEL   = 7;
    private static final int OP_INPUT   = 8;
    private static final int OP_END     = 9;
    private static final int OP_MUL     = 10;
    private static final int OP_DIV     = 11;
    private static final int OP_PRINTV  = 12;

    // ---- Opcodes v1.2 (13-24) --------------------------------
    private static final int OP_MOD     = 13;
    private static final int OP_NEG     = 14;
    private static final int OP_ABS     = 15;
    private static final int OP_INC     = 16;
    private static final int OP_DEC     = 17;
    private static final int OP_RAND    = 18;
    private static final int OP_STRCAT  = 19;
    private static final int OP_STRLEN  = 20;
    private static final int OP_STRCMP  = 21;
    private static final int OP_NOT     = 22;
    private static final int OP_MAX     = 23;
    private static final int OP_MIN     = 24;

    // ---- Opcodes v1.3 Arrays (25-30) -------------------------
    private static final int OP_ARRAY   = 25;
    private static final int OP_SETARR  = 26;
    private static final int OP_GETARR  = 27;
    private static final int OP_ARRLEN  = 28;
    private static final int OP_PUSHARR = 29;
    private static final int OP_POPARR  = 30;

    // ---- Opcodes v1.3 Call/Return (31-34) --------------------
    private static final int OP_CALL    = 31;
    private static final int OP_RETURN  = 32;
    private static final int OP_PUSH    = 33;
    private static final int OP_POP     = 34;

    // ---- Opcodes v1.3 Strings (35-45) ------------------------
    private static final int OP_SUBSTR     = 35;
    private static final int OP_INDEXOF    = 36;
    private static final int OP_TOUPPER    = 37;
    private static final int OP_TOLOWER    = 38;
    private static final int OP_TRIM2      = 39;
    private static final int OP_TOSTR      = 40;
    private static final int OP_TOINT      = 41;
    private static final int OP_REPLACE    = 42;
    private static final int OP_SPLIT      = 43;
    private static final int OP_STARTSWITH = 44;
    private static final int OP_ENDSWITH   = 45;

    // ---- Opcodes v1.3 Math (46-55) ---------------------------
    private static final int OP_POW    = 46;
    private static final int OP_SQRT   = 47;
    private static final int OP_CLAMP  = 48;
    private static final int OP_SIGN   = 49;
    private static final int OP_BITAND = 50;
    private static final int OP_BITOR  = 51;
    private static final int OP_BITXOR = 52;
    private static final int OP_BITNOT = 53;
    private static final int OP_SHL    = 54;
    private static final int OP_SHR    = 55;

    // ---- Opcodes v1.3 System (56-58) -------------------------
    private static final int OP_GETTIME = 56;
    private static final int OP_DELAY   = 57;
    private static final int OP_ASSERT  = 58;

    // ---- Opcodes v1.3 Canvas (59-75) -------------------------
    private static final int OP_CANVAS     = 59;
    private static final int OP_SETCOLOR   = 60;
    private static final int OP_SETBG      = 61;
    private static final int OP_CLEARSCR   = 62;
    private static final int OP_DRAWRECT   = 63;
    private static final int OP_FILLRECT   = 64;
    private static final int OP_DRAWTEXT   = 65;
    private static final int OP_DRAWLINE   = 66;
    private static final int OP_SETPIXEL   = 67;
    private static final int OP_CIRCLE     = 68;
    private static final int OP_REFRESH    = 69;
    private static final int OP_GETWIDTH   = 70;
    private static final int OP_GETHEIGHT  = 71;
    private static final int OP_GETKEY     = 72;
    private static final int OP_WAITKEY    = 73;
    private static final int OP_DELAY_MS   = 74;
    private static final int OP_FILLCIRCLE = 75;

    // ---- Opcodes v1.3 Files (76-81) --------------------------
    private static final int OP_FOPEN   = 76;
    private static final int OP_FREAD   = 77;
    private static final int OP_FWRITE  = 78;
    private static final int OP_FCLOSE  = 79;
    private static final int OP_FEXISTS = 80;
    private static final int OP_FSIZE   = 81;

    // ---- Opcodes v1.4 Control Flow (82-89) -------------------
    private static final int OP_FOR        = 82;
    private static final int OP_NEXT       = 83;
    private static final int OP_WHILE      = 84;
    private static final int OP_ENDWHILE   = 85;
    private static final int OP_FUNC       = 86;
    private static final int OP_ENDFUNC    = 87;
    private static final int OP_FUNCRETURN = 88;
    private static final int OP_LETEXPR    = 89;

    // ---- Opcodes v1.4 Graphics/Sound (90-96) -----------------
    private static final int OP_LOADIMG    = 90;
    private static final int OP_DRAWSPRITE = 91;
    private static final int OP_ANIM       = 92;
    private static final int OP_COLLIDE    = 93;
    private static final int OP_PLAYSOUND  = 94;
    private static final int OP_LOOPSOUND  = 95;
    private static final int OP_STOPSOUND  = 96;

    // ---- Opcodes v1.4 Network (97-98) -----------------------
    private static final int OP_HTTPGET  = 97;
    private static final int OP_HTTPPOST = 98;

    // ---- Opcodes v1.4 Misc (99-110) -------------------------
    private static final int OP_TIMER    = 99;
    private static final int OP_ONTIMER  = 100;
    private static final int OP_SIN      = 101;
    private static final int OP_COS      = 102;
    private static final int OP_ATAN2    = 103;
    private static final int OP_TRACE    = 104;
    private static final int OP_SAVEGAME = 105;
    private static final int OP_LOADGAME = 106;
    private static final int OP_IFGT     = 107;
    private static final int OP_IFLT     = 108;
    private static final int OP_IFEQ     = 109;
    private static final int OP_IFNE     = 110;

    // ---- Constants -------------------------------------------
    private static final int MAX_STEPS = 250000; // v1.4: increased for games

    // ---- State -----------------------------------------------
    private byte[]      lastBytecode;
    private VirtualFS   vfs;
    private JermerCanvas canvasRef;

    // ---- LCG Random ------------------------------------------
    private static long randSeed =
        System.currentTimeMillis();

    private static int nextRand(int max) {
        if (max <= 0) return 0;
        randSeed = randSeed * 1664525L + 1013904223L;
        int v = (int)((randSeed >>> 1) & 0x7FFFFFFF);
        return v % max;
    }

    // ---- Constructors ----------------------------------------
    public JermerCompiler() {}

    public JermerCompiler(VirtualFS vfs) {
        this.vfs = vfs;
    }

    public void setCanvas(JermerCanvas canvas) {
        this.canvasRef = canvas;
    }

    public void setCanvasMode(boolean enabled) {
        // Canvas capability is determined at runtime by setCanvas().
        // This flag is accepted for API compatibility but has no effect.
    }

    public void setVFS(VirtualFS vfs) {
        this.vfs = vfs;
    }

    // ==========================================================
    // Public API
    // ==========================================================

    public String compile(String name, String src)
            throws Exception {
        Vector ins = parseSource(src);
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < ins.size(); i++)
            sb.append(
                ((Instruction)ins.elementAt(i))
                .serialize()).append('\n');
        lastBytecode =
            sb.toString().getBytes("UTF-8");
        return "Compiled " + ins.size()
             + " instructions -> "
             + JerMux.replaceStr(
                 name, ".jerm", ".jbc");
    }

    public String runSource(String src)
            throws Exception {
        Vector ins = parseSource(src);
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < ins.size(); i++)
            sb.append(
                ((Instruction)ins.elementAt(i))
                .serialize()).append('\n');
        lastBytecode =
            sb.toString().getBytes("UTF-8");
        return run(sb.toString());
    }

    public byte[] getLastBytecode() {
        return lastBytecode;
    }

    // ==========================================================
    // Run
    // ==========================================================

    public String run(String bytecodeStr)
            throws Exception {
        Vector    ins         = loadBytecode(bytecodeStr);
        Hashtable vars        = new Hashtable();
        Hashtable labels      = new Hashtable();
        Hashtable arrays      = new Hashtable();
        Hashtable fileHandles = new Hashtable();
        Vector    stack       = new Vector();
        Vector    callStack   = new Vector();
        StringBuffer out      = new StringBuffer();

        // Pre-scan labels
        for (int i = 0; i < ins.size(); i++) {
            Instruction in =
                (Instruction) ins.elementAt(i);
            if (in.op == OP_LABEL)
                labels.put(in.a, new Integer(i));
        }

        int ip       = 0;
        int maxSteps = MAX_STEPS;

        while (ip < ins.size() && maxSteps-- > 0) {
            Instruction in =
                (Instruction) ins.elementAt(ip);

            switch (in.op) {

                // ==========================================
                // v1.1
                // ==========================================

                case OP_PRINT:
                    out.append(
                        resolveStr(in.a, vars));
                    break;

                case OP_PRINTLN:
                    out.append(
                        resolveStr(in.a, vars))
                       .append('\n');
                    break;

                case OP_PRINTV:
                    out.append(getVar(in.a, vars))
                       .append('\n');
                    break;

                case OP_LET:
                    vars.put(in.a,
                        resolveStr(in.b, vars));
                    break;

                case OP_ADD:
                    vars.put(in.a, String.valueOf(
                        getIntVar(in.a, vars)
                        + parseInt(in.b, vars)));
                    break;

                case OP_SUB:
                    vars.put(in.a, String.valueOf(
                        getIntVar(in.a, vars)
                        - parseInt(in.b, vars)));
                    break;

                case OP_MUL:
                    vars.put(in.a, String.valueOf(
                        getIntVar(in.a, vars)
                        * parseInt(in.b, vars)));
                    break;

                case OP_DIV: {
                    int d = parseInt(in.b, vars);
                    if (d == 0) throw new Exception(
                        "Division by zero at ip=" + ip);
                    vars.put(in.a, String.valueOf(
                        getIntVar(in.a, vars) / d));
                    break;
                }

                case OP_IF: {
                    if (evalCondition(in.a, vars)) {
                        Integer idx =
                            (Integer) labels.get(in.b);
                        if (idx == null)
                            throw new Exception(
                                "Undefined label: "
                                + in.b);
                        ip = idx.intValue();
                        continue;
                    }
                    break;
                }

                case OP_GOTO: {
                    Integer idx =
                        (Integer) labels.get(in.a);
                    if (idx == null)
                        throw new Exception(
                            "Undefined label: " + in.a);
                    ip = idx.intValue();
                    continue;
                }

                case OP_LABEL:
                    break;

                case OP_INPUT:
                    if (!vars.containsKey(in.a))
                        vars.put(in.a, "");
                    break;

                case OP_END:
                    ip = ins.size();
                    continue;

                // ==========================================
                // v1.2
                // ==========================================

                case OP_MOD: {
                    int d2 = parseInt(in.b, vars);
                    if (d2 == 0) throw new Exception(
                        "Modulo by zero");
                    vars.put(in.a, String.valueOf(
                        getIntVar(in.a, vars) % d2));
                    break;
                }

                case OP_NEG:
                    vars.put(in.a, String.valueOf(
                        -getIntVar(in.a, vars)));
                    break;

                case OP_ABS: {
                    int v = getIntVar(in.a, vars);
                    vars.put(in.a, String.valueOf(
                        v < 0 ? -v : v));
                    break;
                }

                case OP_INC:
                    vars.put(in.a, String.valueOf(
                        getIntVar(in.a, vars) + 1));
                    break;

                case OP_DEC:
                    vars.put(in.a, String.valueOf(
                        getIntVar(in.a, vars) - 1));
                    break;

                case OP_RAND:
                    vars.put(in.a, String.valueOf(
                        nextRand(
                            parseInt(in.b, vars))));
                    break;

                case OP_STRCAT: {
                    String cur = getVar(in.a, vars);
                    vars.put(in.a,
                        cur + resolveStr(in.b, vars));
                    break;
                }

                case OP_STRLEN:
                    vars.put(in.a, String.valueOf(
                        resolveStr(in.b, vars)
                        .length()));
                    break;

                case OP_STRCMP: {
                    String[] p =
                        JerMux.split(in.b, ' ');
                    String sa = p.length > 0
                        ? resolveStr(p[0], vars) : "";
                    String sb2 = p.length > 1
                        ? resolveStr(p[1], vars) : "";
                    int cmp = sa.compareTo(sb2);
                    vars.put(in.a, String.valueOf(
                        cmp < 0 ? -1
                        : cmp > 0 ? 1 : 0));
                    break;
                }

                case OP_NOT: {
                    int v = getIntVar(in.a, vars);
                    vars.put(in.a, String.valueOf(
                        v == 0 ? 1 : 0));
                    break;
                }

                case OP_MAX: {
                    int va = getIntVar(in.a, vars);
                    int vb = parseInt(in.b, vars);
                    vars.put(in.a, String.valueOf(
                        va > vb ? va : vb));
                    break;
                }

                case OP_MIN: {
                    int va = getIntVar(in.a, vars);
                    int vb = parseInt(in.b, vars);
                    vars.put(in.a, String.valueOf(
                        va < vb ? va : vb));
                    break;
                }

                // ==========================================
                // v1.3 Arrays
                // ==========================================

                case OP_ARRAY: {
                    int size = parseInt(in.b, vars);
                    if (size < 0) size = 0;
                    String[] arr = new String[size];
                    for (int x = 0; x < size; x++)
                        arr[x] = "0";
                    arrays.put(in.a, arr);
                    break;
                }

                case OP_SETARR: {
                    // a = "arrname idx"  b = val
                    String[] p =
                        JerMux.split(in.a, ' ');
                    if (p.length < 2) break;
                    String[] arr =
                        (String[]) arrays.get(p[0]);
                    if (arr == null) break;
                    int idx = parseInt(p[1], vars);
                    if (idx >= 0 && idx < arr.length)
                        arr[idx] =
                            resolveStr(in.b, vars);
                    break;
                }

                case OP_GETARR: {
                    // a = result  b = "arrname idx"
                    String[] p =
                        JerMux.split(in.b, ' ');
                    if (p.length < 2) {
                        vars.put(in.a, "0"); break;
                    }
                    String[] arr =
                        (String[]) arrays.get(p[0]);
                    if (arr == null) {
                        vars.put(in.a, "0"); break;
                    }
                    int idx = parseInt(p[1], vars);
                    vars.put(in.a,
                        (idx >= 0 && idx < arr.length)
                        ? arr[idx] : "0");
                    break;
                }

                case OP_ARRLEN: {
                    String[] arr =
                        (String[]) arrays.get(in.b);
                    vars.put(in.a,
                        arr == null ? "0"
                        : String.valueOf(arr.length));
                    break;
                }

                case OP_PUSHARR: {
                    String[] arr =
                        (String[]) arrays.get(in.a);
                    if (arr == null) break;
                    String[] newArr =
                        new String[arr.length + 1];
                    System.arraycopy(
                        arr, 0, newArr, 0, arr.length);
                    newArr[arr.length] =
                        resolveStr(in.b, vars);
                    arrays.put(in.a, newArr);
                    break;
                }

                case OP_POPARR: {
                    // a = result var  b = arrname
                    String[] arr =
                        (String[]) arrays.get(in.b);
                    if (arr == null
                        || arr.length == 0) {
                        vars.put(in.a, "0"); break;
                    }
                    vars.put(in.a,
                        arr[arr.length - 1]);
                    String[] newArr =
                        new String[arr.length - 1];
                    System.arraycopy(
                        arr, 0, newArr,
                        0, arr.length - 1);
                    arrays.put(in.b, newArr);
                    break;
                }

                // ==========================================
                // v1.3 Call / Return
                // ==========================================

                case OP_CALL: {
                    Integer idx =
                        (Integer) labels.get(in.a);
                    if (idx == null)
                        throw new Exception(
                            "Undefined label: " + in.a);
                    callStack.addElement(
                        new Integer(ip + 1));
                    ip = idx.intValue();
                    continue;
                }

                case OP_RETURN: {
                    if (callStack.size() == 0)
                        throw new Exception(
                            "return: empty call stack");
                    int ret = ((Integer) callStack
                        .elementAt(
                            callStack.size() - 1))
                        .intValue();
                    callStack.removeElementAt(
                        callStack.size() - 1);
                    ip = ret;
                    continue;
                }

                case OP_PUSH:
                    stack.addElement(
                        resolveStr(in.a, vars));
                    break;

                case OP_POP: {
                    if (stack.size() == 0) {
                        vars.put(in.a, "0"); break;
                    }
                    vars.put(in.a, (String)
                        stack.elementAt(
                            stack.size() - 1));
                    stack.removeElementAt(
                        stack.size() - 1);
                    break;
                }

                // ==========================================
                // v1.3 Strings
                // ==========================================

                case OP_SUBSTR: {
                    // a=result  b="src i len"
                    String[] p =
                        JerMux.split(in.b, ' ');
                    if (p.length < 3) {
                        vars.put(in.a, ""); break;
                    }
                    String s =
                        resolveStr(p[0], vars);
                    int i2  = parseInt(p[1], vars);
                    int len = parseInt(p[2], vars);
                    if (i2 < 0) i2 = 0;
                    if (i2 > s.length())
                        i2 = s.length();
                    int end2 = i2 + len;
                    if (end2 > s.length())
                        end2 = s.length();
                    vars.put(in.a,
                        s.substring(i2, end2));
                    break;
                }

                case OP_INDEXOF: {
                    // a=result  b="src find"
                    String[] p =
                        JerMux.split(in.b, ' ');
                    if (p.length < 2) {
                        vars.put(in.a, "-1");
                        break;
                    }
                    String s =
                        resolveStr(p[0], vars);
                    String f =
                        resolveStr(p[1], vars);
                    vars.put(in.a,
                        String.valueOf(
                            s.indexOf(f)));
                    break;
                }

                case OP_TOUPPER:
                    vars.put(in.a,
                        resolveStr(in.b, vars)
                        .toUpperCase());
                    break;

                case OP_TOLOWER:
                    vars.put(in.a,
                        resolveStr(in.b, vars)
                        .toLowerCase());
                    break;

                case OP_TRIM2:
                    vars.put(in.a,
                        resolveStr(in.b, vars)
                        .trim());
                    break;

                case OP_TOSTR:
                    vars.put(in.a,
                        String.valueOf(
                            parseInt(in.b, vars)));
                    break;

                case OP_TOINT:
                    try {
                        vars.put(in.a,
                            String.valueOf(
                                Integer.parseInt(
                                    resolveStr(
                                        in.b, vars)
                                    .trim())));
                    } catch (Exception e) {
                        vars.put(in.a, "0");
                    }
                    break;

                case OP_REPLACE: {
                    // a=result  b="src from to"
                    String[] p =
                        JerMux.split(in.b, ' ');
                    String s = p.length > 0
                        ? resolveStr(p[0], vars) : "";
                    String from = p.length > 1
                        ? resolveStr(p[1], vars) : "";
                    String to = p.length > 2
                        ? resolveStr(p[2], vars) : "";
                    vars.put(in.a,
                        JerMux.replaceStr(s, from, to));
                    break;
                }

                case OP_SPLIT: {
                    // a=result  b="src delim idx"
                    String[] p =
                        JerMux.split(in.b, ' ');
                    if (p.length < 3) {
                        vars.put(in.a, ""); break;
                    }
                    String s =
                        resolveStr(p[0], vars);
                    String delim =
                        resolveStr(p[1], vars);
                    int idx = parseInt(p[2], vars);
                    if (delim.length() == 0) {
                        vars.put(in.a, s); break;
                    }
                    String[] parts = JerMux.split(
                        s, delim.charAt(0));
                    vars.put(in.a,
                        (idx >= 0
                         && idx < parts.length)
                        ? parts[idx] : "");
                    break;
                }

                case OP_STARTSWITH: {
                    String s = getVar(in.a, vars);
                    String p =
                        resolveStr(in.b, vars);
                    vars.put(in.a,
                        s.startsWith(p) ? "1" : "0");
                    break;
                }

                case OP_ENDSWITH: {
                    String s = getVar(in.a, vars);
                    String p =
                        resolveStr(in.b, vars);
                    vars.put(in.a,
                        s.endsWith(p) ? "1" : "0");
                    break;
                }

                // ==========================================
                // v1.3 Math
                // ==========================================

                case OP_POW: {
                    // a=result  b="x n"
                    String[] p =
                        JerMux.split(in.b, ' ');
                    int base = p.length > 0
                        ? parseInt(p[0], vars) : 0;
                    int exp  = p.length > 1
                        ? parseInt(p[1], vars) : 0;
                    int res  = 1;
                    for (int x = 0; x < exp; x++)
                        res *= base;
                    vars.put(in.a,
                        String.valueOf(res));
                    break;
                }

                case OP_SQRT: {
                    int x = parseInt(in.b, vars);
                    if (x < 0) x = 0;
                    vars.put(in.a,
                        String.valueOf(
                            (int) Math.sqrt(x)));
                    break;
                }

                case OP_CLAMP: {
                    // a=var  b="min max"
                    String[] p =
                        JerMux.split(in.b, ' ');
                    int v  = getIntVar(in.a, vars);
                    int mn = p.length > 0
                        ? parseInt(p[0], vars) : v;
                    int mx = p.length > 1
                        ? parseInt(p[1], vars) : v;
                    if (v < mn) v = mn;
                    if (v > mx) v = mx;
                    vars.put(in.a,
                        String.valueOf(v));
                    break;
                }

                case OP_SIGN: {
                    int x = parseInt(in.b, vars);
                    vars.put(in.a, String.valueOf(
                        x < 0 ? -1
                        : x > 0 ? 1 : 0));
                    break;
                }

                case OP_BITAND: {
                    String[] p =
                        JerMux.split(in.b, ' ');
                    int a = p.length > 0
                        ? parseInt(p[0], vars) : 0;
                    int b = p.length > 1
                        ? parseInt(p[1], vars) : 0;
                    vars.put(in.a,
                        String.valueOf(a & b));
                    break;
                }

                case OP_BITOR: {
                    String[] p =
                        JerMux.split(in.b, ' ');
                    int a = p.length > 0
                        ? parseInt(p[0], vars) : 0;
                    int b = p.length > 1
                        ? parseInt(p[1], vars) : 0;
                    vars.put(in.a,
                        String.valueOf(a | b));
                    break;
                }

                case OP_BITXOR: {
                    String[] p =
                        JerMux.split(in.b, ' ');
                    int a = p.length > 0
                        ? parseInt(p[0], vars) : 0;
                    int b = p.length > 1
                        ? parseInt(p[1], vars) : 0;
                    vars.put(in.a,
                        String.valueOf(a ^ b));
                    break;
                }

                case OP_BITNOT:
                    vars.put(in.a,
                        String.valueOf(
                            ~parseInt(in.b, vars)));
                    break;

                case OP_SHL: {
                    String[] p =
                        JerMux.split(in.b, ' ');
                    int a = p.length > 0
                        ? parseInt(p[0], vars) : 0;
                    int n = p.length > 1
                        ? parseInt(p[1], vars) : 0;
                    vars.put(in.a,
                        String.valueOf(a << n));
                    break;
                }

                case OP_SHR: {
                    String[] p =
                        JerMux.split(in.b, ' ');
                    int a = p.length > 0
                        ? parseInt(p[0], vars) : 0;
                    int n = p.length > 1
                        ? parseInt(p[1], vars) : 0;
                    vars.put(in.a,
                        String.valueOf(a >> n));
                    break;
                }

                // ==========================================
                // v1.3 System
                // ==========================================

                case OP_GETTIME:
                    vars.put(in.a, String.valueOf(
                        System.currentTimeMillis()));
                    break;

                case OP_DELAY:
                case OP_DELAY_MS: {
                    int ms = parseInt(in.a, vars);
                    if (ms > 0 && ms < 10000) {
                        try { Thread.sleep(ms); }
                        catch (Exception e) {}
                    }
                    break;
                }

                case OP_ASSERT:
                    if (!evalCondition(in.a, vars))
                        throw new Exception(
                            "assert failed: " + in.a);
                    break;

                // ==========================================
                // v1.3 Canvas
                // ==========================================

                case OP_CANVAS: {
                    boolean on =
                        !in.a.equalsIgnoreCase("off");
                    if (canvasRef != null)
                        canvasRef.setCanvasVisible(on);
                    break;
                }

                case OP_SETCOLOR: {
                    if (canvasRef == null) break;
                    String[] p =
                        JerMux.split(in.a, ' ');
                    canvasRef.setColor(
                        p.length > 0
                            ? parseInt(p[0], vars) : 0,
                        p.length > 1
                            ? parseInt(p[1], vars) : 0,
                        p.length > 2
                            ? parseInt(p[2], vars) : 0);
                    break;
                }

                case OP_SETBG: {
                    if (canvasRef == null) break;
                    String[] p =
                        JerMux.split(in.a, ' ');
                    canvasRef.setBg(
                        p.length > 0
                            ? parseInt(p[0], vars) : 0,
                        p.length > 1
                            ? parseInt(p[1], vars) : 0,
                        p.length > 2
                            ? parseInt(p[2], vars) : 0);
                    break;
                }

                case OP_CLEARSCR:
                    if (canvasRef != null)
                        canvasRef.clearScreen();
                    break;

                case OP_DRAWRECT: {
                    if (canvasRef == null) break;
                    String[] p =
                        JerMux.split(in.a, ' ');
                    canvasRef.drawRectC(
                        p.length > 0
                            ? parseInt(p[0], vars) : 0,
                        p.length > 1
                            ? parseInt(p[1], vars) : 0,
                        p.length > 2
                            ? parseInt(p[2], vars) : 0,
                        p.length > 3
                            ? parseInt(p[3], vars) : 0);
                    break;
                }

                case OP_FILLRECT: {
                    if (canvasRef == null) break;
                    String[] p =
                        JerMux.split(in.a, ' ');
                    canvasRef.fillRectC(
                        p.length > 0
                            ? parseInt(p[0], vars) : 0,
                        p.length > 1
                            ? parseInt(p[1], vars) : 0,
                        p.length > 2
                            ? parseInt(p[2], vars) : 0,
                        p.length > 3
                            ? parseInt(p[3], vars) : 0);
                    break;
                }

                case OP_DRAWTEXT: {
                    if (canvasRef == null) break;
                    String[] p =
                        JerMux.split(in.a, ' ');
                    canvasRef.drawTextC(
                        p.length > 0
                            ? parseInt(p[0], vars) : 0,
                        p.length > 1
                            ? parseInt(p[1], vars) : 0,
                        resolveStr(in.b, vars));
                    break;
                }

                case OP_DRAWLINE: {
                    if (canvasRef == null) break;
                    String[] p =
                        JerMux.split(in.a, ' ');
                    canvasRef.drawLineC(
                        p.length > 0
                            ? parseInt(p[0], vars) : 0,
                        p.length > 1
                            ? parseInt(p[1], vars) : 0,
                        p.length > 2
                            ? parseInt(p[2], vars) : 0,
                        p.length > 3
                            ? parseInt(p[3], vars) : 0);
                    break;
                }

                case OP_SETPIXEL: {
                    if (canvasRef == null) break;
                    String[] p =
                        JerMux.split(in.a, ' ');
                    canvasRef.setPixelC(
                        p.length > 0
                            ? parseInt(p[0], vars) : 0,
                        p.length > 1
                            ? parseInt(p[1], vars) : 0);
                    break;
                }

                case OP_CIRCLE: {
                    if (canvasRef == null) break;
                    String[] p =
                        JerMux.split(in.a, ' ');
                    canvasRef.circleC(
                        p.length > 0
                            ? parseInt(p[0], vars) : 0,
                        p.length > 1
                            ? parseInt(p[1], vars) : 0,
                        p.length > 2
                            ? parseInt(p[2], vars) : 0,
                        false);
                    break;
                }

                case OP_FILLCIRCLE: {
                    if (canvasRef == null) break;
                    String[] p =
                        JerMux.split(in.a, ' ');
                    canvasRef.circleC(
                        p.length > 0
                            ? parseInt(p[0], vars) : 0,
                        p.length > 1
                            ? parseInt(p[1], vars) : 0,
                        p.length > 2
                            ? parseInt(p[2], vars) : 0,
                        true);
                    break;
                }

                case OP_REFRESH:
                    if (canvasRef != null)
                        canvasRef.refresh();
                    break;

                case OP_GETWIDTH:
                    vars.put(in.a,
                        canvasRef != null
                        ? String.valueOf(
                            canvasRef.getwidth())
                        : "128");
                    break;

                case OP_GETHEIGHT:
                    vars.put(in.a,
                        canvasRef != null
                        ? String.valueOf(
                            canvasRef.getheight())
                        : "128");
                    break;

                case OP_GETKEY:
                    vars.put(in.a,
                        canvasRef != null
                        ? String.valueOf(
                            canvasRef.getkey())
                        : "0");
                    break;

                case OP_WAITKEY:
                    vars.put(in.a,
                        canvasRef != null
                        ? String.valueOf(
                            canvasRef.waitkey())
                        : "0");
                    break;

                // ==========================================
                // v1.3 Files
                // ==========================================

                case OP_FOPEN: {
                    // a=handle  b="path mode"
                    if (vfs == null) break;
                    String[] p =
                        JerMux.split(in.b, ' ');
                    String path = p.length > 0
                        ? resolveStr(p[0], vars) : "";
                    String mode = p.length > 1
                        ? p[1] : "r";
                    fileHandles.put(in.a,
                        new FileHandle(
                            path, mode, vfs));
                    break;
                }

                case OP_FREAD: {
                    // a=result  b=handle
                    FileHandle fh = (FileHandle)
                        fileHandles.get(in.b);
                    vars.put(in.a,
                        fh != null
                        ? fh.readLine() : "");
                    break;
                }

                case OP_FWRITE: {
                    // a=handle  b=text
                    FileHandle fh = (FileHandle)
                        fileHandles.get(in.a);
                    if (fh != null)
                        fh.write(
                            resolveStr(in.b, vars));
                    break;
                }

                case OP_FCLOSE: {
                    FileHandle fh = (FileHandle)
                        fileHandles.get(in.a);
                    if (fh != null) {
                        fh.close();
                        fileHandles.remove(in.a);
                    }
                    break;
                }

                case OP_FEXISTS: {
                    // a=result  b=path
                    if (vfs == null) {
                        vars.put(in.a, "0"); break;
                    }
                    String path =
                        resolveStr(in.b, vars);
                    vars.put(in.a,
                        vfs.isFile(
                            vfs.resolvePath(path))
                        ? "1" : "0");
                    break;
                }

                case OP_FSIZE: {
                    // a=result  b=path
                    if (vfs == null) {
                        vars.put(in.a, "0"); break;
                    }
                    String path =
                        resolveStr(in.b, vars);
                    vars.put(in.a,
                        String.valueOf(
                            vfs.fileSize(
                                vfs.resolvePath(
                                    path))));
                    break;
                }

                // ==========================================
                // v1.4 Control Flow
                // ==========================================

                case OP_LETEXPR: {
                    // a=varname  b=expression string
                    // Supports: val, val op val (+ - * /)
                    String expr = in.b;
                    // Try to evaluate simple binary expr
                    int result = evalExpr(expr, vars);
                    vars.put(in.a, String.valueOf(result));
                    break;
                }

                case OP_FOR: {
                    // a="varname start end"  b=loop-end-ip placeholder
                    // At runtime: push loop state onto forStack
                    // We encode: a = "var start end"
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length < 3) break;
                    String varName = p[0];
                    int start = parseInt(p[1], vars);
                    int end   = parseInt(p[2], vars);
                    vars.put(varName, String.valueOf(start));
                    // Push (var, end, ip+1 = body start) onto for stack
                    // stored in callStack as ForState marker
                    stack.addElement("FOR:" + varName + ":" + end + ":" + (ip + 1));
                    // Find matching NEXT to know where to loop back
                    // (stored in in.b as the ip of the NEXT instruction)
                    break;
                }

                case OP_NEXT: {
                    // a = varname
                    // Find FOR frame on stack
                    String varName = in.a;
                    // Search stack top-down for FOR:<varName>
                    int forIdx = -1;
                    for (int si = stack.size() - 1; si >= 0; si--) {
                        Object se = stack.elementAt(si);
                        if (se instanceof String) {
                            String ss = (String) se;
                            if (ss.startsWith("FOR:" + varName + ":")) {
                                forIdx = si; break;
                            }
                        }
                    }
                    if (forIdx < 0) break; // no matching for
                    String frame = (String) stack.elementAt(forIdx);
                    String[] fp = JerMux.split(frame.substring(4), ':');
                    // fp[0]=var, fp[1]=end, fp[2]=body_start_ip
                    int end      = parseInt(fp[1], vars);
                    int bodyIp   = Integer.parseInt(fp[2]);
                    int cur      = getIntVar(varName, vars);
                    cur++;
                    vars.put(varName, String.valueOf(cur));
                    if (cur <= end) {
                        ip = bodyIp;
                        continue;
                    } else {
                        stack.removeElementAt(forIdx);
                    }
                    break;
                }

                case OP_WHILE: {
                    // a=condition  b=while-ip (self)
                    // Push while ip onto stack so ENDWHILE can jump back
                    stack.addElement("WHILE:" + ip);
                    if (!evalCondition(in.a, vars)) {
                        // Skip to matching ENDWHILE
                        // We store end ip in in.b (set by compiler)
                        int endIp = parseInt(in.b, vars);
                        if (endIp > ip) {
                            ip = endIp + 1;
                            // Pop the WHILE frame we just pushed
                            for (int si = stack.size()-1; si >= 0; si--) {
                                Object se = stack.elementAt(si);
                                if (se instanceof String && ((String)se).startsWith("WHILE:"+ip)) {
                                    stack.removeElementAt(si); break;
                                }
                            }
                            // Clean up: find and remove WHILE:<old_ip>
                            for (int si = stack.size()-1; si >= 0; si--) {
                                Object se = stack.elementAt(si);
                                if (se instanceof String) {
                                    String ss = (String)se;
                                    if (ss.startsWith("WHILE:")) {
                                        int whileIp = Integer.parseInt(ss.substring(6));
                                        if (whileIp == ip - 1) {
                                            stack.removeElementAt(si); break;
                                        }
                                    }
                                }
                            }
                            continue;
                        }
                    }
                    break;
                }

                case OP_ENDWHILE: {
                    // Find top-most WHILE on stack and jump back to it
                    for (int si = stack.size() - 1; si >= 0; si--) {
                        Object se = stack.elementAt(si);
                        if (se instanceof String) {
                            String ss = (String)se;
                            if (ss.startsWith("WHILE:")) {
                                int whileIp = Integer.parseInt(ss.substring(6));
                                // Re-evaluate: jump back to WHILE instruction
                                ip = whileIp;
                                stack.removeElementAt(si);
                                continue;
                            }
                        }
                    }
                    break;
                }

                case OP_FUNC: {
                    // a=funcname b=param list (space-sep)
                    // At runtime, skip over function body (jump to ENDFUNC)
                    // in.b holds the ip of matching ENDFUNC
                    int endFuncIp = parseInt(in.b, vars);
                    if (endFuncIp > 0) {
                        ip = endFuncIp + 1;
                        continue;
                    }
                    break;
                }

                case OP_ENDFUNC: {
                    // Return if called
                    if (callStack.size() > 0) {
                        int ret = ((Integer)callStack.elementAt(callStack.size()-1)).intValue();
                        callStack.removeElementAt(callStack.size()-1);
                        ip = ret;
                        continue;
                    }
                    break;
                }

                case OP_FUNCRETURN: {
                    // a=value to push as return value
                    if (in.a.length() > 0)
                        stack.addElement(resolveStr(in.a, vars));
                    if (callStack.size() > 0) {
                        int ret = ((Integer)callStack.elementAt(callStack.size()-1)).intValue();
                        callStack.removeElementAt(callStack.size()-1);
                        ip = ret;
                        continue;
                    }
                    break;
                }

                // ==========================================
                // v1.4 Shorthand conditionals
                // ==========================================

                case OP_IFGT: {
                    // a="v1 v2" b=label
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length >= 2) {
                        int lhs = parseInt(p[0], vars);
                        int rhs = parseInt(p[1], vars);
                        if (lhs > rhs) {
                            Integer idx = (Integer)labels.get(in.b);
                            if (idx != null) { ip = idx.intValue(); continue; }
                        }
                    }
                    break;
                }

                case OP_IFLT: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length >= 2) {
                        int lhs = parseInt(p[0], vars);
                        int rhs = parseInt(p[1], vars);
                        if (lhs < rhs) {
                            Integer idx = (Integer)labels.get(in.b);
                            if (idx != null) { ip = idx.intValue(); continue; }
                        }
                    }
                    break;
                }

                case OP_IFEQ: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length >= 2) {
                        String l = getVar(p[0], vars);
                        String r = resolveStr(p[1], vars);
                        if (l.equals(r)) {
                            Integer idx = (Integer)labels.get(in.b);
                            if (idx != null) { ip = idx.intValue(); continue; }
                        }
                    }
                    break;
                }

                case OP_IFNE: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length >= 2) {
                        String l = getVar(p[0], vars);
                        String r = resolveStr(p[1], vars);
                        if (!l.equals(r)) {
                            Integer idx = (Integer)labels.get(in.b);
                            if (idx != null) { ip = idx.intValue(); continue; }
                        }
                    }
                    break;
                }

                // ==========================================
                // v1.4 Graphics (stubs — require canvas)
                // ==========================================

                case OP_LOADIMG: {
                    // a=id  b=filename  — stub, image table not impl in base
                    out.append("[loadimg " + in.a + " " + in.b + " - canvas required]\n");
                    break;
                }

                case OP_DRAWSPRITE: {
                    // a="id x y [frame]"  b=""
                    if (canvasRef == null) break;
                    // In base impl, draw a placeholder rect for the sprite
                    String[] p = JerMux.split(in.a, ' ');
                    int sx = p.length > 1 ? parseInt(p[1], vars) : 0;
                    int sy = p.length > 2 ? parseInt(p[2], vars) : 0;
                    canvasRef.fillRectC(sx, sy, 16, 16); // 16x16 placeholder
                    break;
                }

                case OP_ANIM:
                    // Stub — animation frame tracking in canvas
                    break;

                case OP_COLLIDE: {
                    // a=result  b="id1 id2" — simple AABB stub
                    vars.put(in.a, "0"); // always no-collision in base
                    break;
                }

                case OP_PLAYSOUND:
                case OP_LOOPSOUND:
                    // Sound stub — log attempt, no actual audio
                    out.append("[sound: " + resolveStr(in.a, vars) + "]\n");
                    break;

                case OP_STOPSOUND:
                    break;

                // ==========================================
                // v1.4 Network
                // ==========================================

                case OP_HTTPGET: {
                    // a=result  b=url
                    if (vfs == null) { vars.put(in.a, ""); break; }
                    try {
                        String url = resolveStr(in.b, vars);
                        // Use proxy if relative
                        if (!url.startsWith("http")) url = JerMux.BASE_URL + url;
                        String resp = httpGetStr(url);
                        vars.put(in.a, resp);
                    } catch (Exception e) {
                        vars.put(in.a, "ERR:" + e.getMessage());
                    }
                    break;
                }

                case OP_HTTPPOST: {
                    // a=result  b="url body"
                    vars.put(in.a, "ERR:httppost not impl");
                    break;
                }

                // ==========================================
                // v1.4 Timer (stubs — J2ME single thread)
                // ==========================================

                case OP_TIMER:
                    // a=id  b=ms  — store in vars as __timer_<id>=<ms>
                    vars.put("__timer_" + in.a,
                        String.valueOf(System.currentTimeMillis() + parseInt(in.b, vars)));
                    break;

                case OP_ONTIMER: {
                    // a=id  b=label — check if timer expired, jump if so
                    String timerKey = "__timer_" + in.a;
                    String tsStr = (String)vars.get(timerKey);
                    if (tsStr != null) {
                        long exp = Long.parseLong(tsStr);
                        if (System.currentTimeMillis() >= exp) {
                            vars.remove(timerKey);
                            Integer idx = (Integer)labels.get(in.b);
                            if (idx != null) { ip = idx.intValue(); continue; }
                        }
                    }
                    break;
                }

                // ==========================================
                // v1.4 Trig (integer, degrees * 1000)
                // ==========================================

                case OP_SIN: {
                    // a=result  b=angle(degrees)
                    int deg = parseInt(in.b, vars);
                    int sinVal = sinInt(deg);
                    vars.put(in.a, String.valueOf(sinVal));
                    break;
                }

                case OP_COS: {
                    int deg = parseInt(in.b, vars);
                    int cosVal = cosInt(deg);
                    vars.put(in.a, String.valueOf(cosVal));
                    break;
                }

                case OP_ATAN2: {
                    // a=result  b="y x"
                    String[] p = JerMux.split(in.b, ' ');
                    int y = p.length > 0 ? parseInt(p[0], vars) : 0;
                    int x = p.length > 1 ? parseInt(p[1], vars) : 0;
                    vars.put(in.a, String.valueOf(atan2Int(y, x)));
                    break;
                }

                // ==========================================
                // v1.4 Debug
                // ==========================================

                case OP_TRACE:
                    out.append("[TRACE] ").append(resolveStr(in.a, vars)).append('\n');
                    break;

                // ==========================================
                // v1.4 Save/Load Game
                // ==========================================

                case OP_SAVEGAME: {
                    // a=slot  b=not used
                    // Save all current vars to VFS /save/<slot>.sav
                    if (vfs == null) break;
                    String slot  = resolveStr(in.a, vars);
                    String sPath = "/save/" + slot + ".sav";
                    vfs.createDir("/save");
                    StringBuffer saveBuf = new StringBuffer();
                    Enumeration vkeys = vars.keys();
                    while (vkeys.hasMoreElements()) {
                        String k = (String)vkeys.nextElement();
                        if (!k.startsWith("__"))
                            saveBuf.append(k).append("=")
                                   .append(vars.get(k)).append("\n");
                    }
                    vfs.writeFile(sPath, saveBuf.toString());
                    vfs.saveToRMS();
                    out.append("[saved: " + sPath + "]\n");
                    break;
                }

                case OP_LOADGAME: {
                    // a=slot
                    if (vfs == null) break;
                    String slot  = resolveStr(in.a, vars);
                    String sPath = "/save/" + slot + ".sav";
                    String data  = vfs.readFile(sPath);
                    if (data != null) {
                        String[] lines = JerMux.split(data, '\n');
                        for (int li = 0; li < lines.length; li++) {
                            int eq = lines[li].indexOf('=');
                            if (eq > 0) {
                                vars.put(lines[li].substring(0, eq),
                                         lines[li].substring(eq + 1));
                            }
                        }
                        out.append("[loaded: " + sPath + "]\n");
                    } else {
                        out.append("[no save: " + sPath + "]\n");
                    }
                    break;
                }

                default:
                    throw new Exception(
                        "Unknown opcode: " + in.op + " at ip=" + ip);
            }
            ip++;
        }

        // Close all open file handles
        Enumeration fhKeys = fileHandles.keys();
        while (fhKeys.hasMoreElements()) {
            Object key = fhKeys.nextElement();
            FileHandle fh =
                (FileHandle) fileHandles.get(key);
            if (fh != null) fh.close();
        }

        if (maxSteps <= 0)
            out.append("\n[ERR: max steps "
                + MAX_STEPS + " exceeded]\n");

        return out.toString();
    }

    // ==========================================================
    // Parser
    // ==========================================================

    private Vector parseSource(String src)
            throws Exception {
        Vector   ins   = new Vector();
        String[] lines = JerMux.split(src, '\n');

        for (int li = 0; li < lines.length; li++) {
            String line = lines[li].trim();

            if (line.length() == 0
                || line.charAt(0) == '#') continue;

            if (line.charAt(0) == ':') {
                ins.addElement(new Instruction(
                    OP_LABEL,
                    line.substring(1).trim(), ""));
                continue;
            }

            line = stripComment(line);
            String[] tok = tokenize(line);
            if (tok.length == 0) continue;
            String kw = tok[0].toLowerCase();

            // ---- v1.1 ------------------------------------
            if (kw.equals("print"))
                ins.addElement(new Instruction(
                    OP_PRINT, arg(tok,1), ""));

            else if (kw.equals("println"))
                ins.addElement(new Instruction(
                    OP_PRINTLN, arg(tok,1), ""));

            else if (kw.equals("printv"))
                ins.addElement(new Instruction(
                    OP_PRINTV,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("let")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": let <var> = <val>");
                ins.addElement(new Instruction(
                    OP_LET, tok[1], tok[3]));
            }

            else if (kw.equals("add"))
                ins.addElement(new Instruction(
                    OP_ADD,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("sub"))
                ins.addElement(new Instruction(
                    OP_SUB,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("mul"))
                ins.addElement(new Instruction(
                    OP_MUL,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("div"))
                ins.addElement(new Instruction(
                    OP_DIV,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("if")) {
                if (tok.length < 5)
                    throw new Exception(
                        "L"+(li+1)
                        +": if <v> <op> <v> \"<lbl>\"");
                ins.addElement(new Instruction(
                    OP_IF,
                    tok[1]+" "+tok[2]+" "+tok[3],
                    stripQ(tok[4])));
            }

            else if (kw.equals("goto"))
                ins.addElement(new Instruction(
                    OP_GOTO,
                    stripQ(req(tok,1,li,kw)), ""));

            else if (kw.equals("input"))
                ins.addElement(new Instruction(
                    OP_INPUT,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("end"))
                ins.addElement(new Instruction(
                    OP_END, "", ""));

            // ---- v1.2 ------------------------------------
            else if (kw.equals("mod"))
                ins.addElement(new Instruction(
                    OP_MOD,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("neg"))
                ins.addElement(new Instruction(
                    OP_NEG,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("abs"))
                ins.addElement(new Instruction(
                    OP_ABS,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("inc"))
                ins.addElement(new Instruction(
                    OP_INC,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("dec"))
                ins.addElement(new Instruction(
                    OP_DEC,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("rand"))
                ins.addElement(new Instruction(
                    OP_RAND,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("strcat"))
                ins.addElement(new Instruction(
                    OP_STRCAT,
                    req(tok,1,li,kw),
                    arg(tok,2)));

            else if (kw.equals("strlen"))
                ins.addElement(new Instruction(
                    OP_STRLEN,
                    req(tok,1,li,kw),
                    arg(tok,2)));

            else if (kw.equals("strcmp")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": strcmp <r> <a> <b>");
                ins.addElement(new Instruction(
                    OP_STRCMP,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            else if (kw.equals("not"))
                ins.addElement(new Instruction(
                    OP_NOT,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("max"))
                ins.addElement(new Instruction(
                    OP_MAX,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("min"))
                ins.addElement(new Instruction(
                    OP_MIN,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            // ---- v1.3 Arrays -----------------------------
            else if (kw.equals("array"))
                ins.addElement(new Instruction(
                    OP_ARRAY,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("setarr")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": setarr <arr> <i> <val>");
                ins.addElement(new Instruction(
                    OP_SETARR,
                    tok[1]+" "+tok[2],
                    tok[3]));
            }

            else if (kw.equals("getarr")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": getarr <r> <arr> <i>");
                ins.addElement(new Instruction(
                    OP_GETARR,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            else if (kw.equals("arrlen"))
                ins.addElement(new Instruction(
                    OP_ARRLEN,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("pusharr"))
                ins.addElement(new Instruction(
                    OP_PUSHARR,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("poparr"))
                ins.addElement(new Instruction(
                    OP_POPARR,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            // ---- v1.3 Call/Return ------------------------
            else if (kw.equals("call"))
                ins.addElement(new Instruction(
                    OP_CALL,
                    stripQ(req(tok,1,li,kw)), ""));

            else if (kw.equals("return"))
                ins.addElement(new Instruction(
                    OP_RETURN, "", ""));

            else if (kw.equals("push"))
                ins.addElement(new Instruction(
                    OP_PUSH,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("pop"))
                ins.addElement(new Instruction(
                    OP_POP,
                    req(tok,1,li,kw), ""));

            // ---- v1.3 Strings ----------------------------
            else if (kw.equals("substr")) {
                if (tok.length < 5)
                    throw new Exception(
                        "L"+(li+1)
                        +": substr <r> <s> <i> <len>");
                ins.addElement(new Instruction(
                    OP_SUBSTR,
                    tok[1],
                    tok[2]+" "+tok[3]+" "+tok[4]));
            }

            else if (kw.equals("indexof")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": indexof <r> <s> <find>");
                ins.addElement(new Instruction(
                    OP_INDEXOF,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            else if (kw.equals("toupper"))
                ins.addElement(new Instruction(
                    OP_TOUPPER,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("tolower"))
                ins.addElement(new Instruction(
                    OP_TOLOWER,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("trim"))
                ins.addElement(new Instruction(
                    OP_TRIM2,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("tostr"))
                ins.addElement(new Instruction(
                    OP_TOSTR,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("toint"))
                ins.addElement(new Instruction(
                    OP_TOINT,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("replace")) {
                if (tok.length < 5)
                    throw new Exception(
                        "L"+(li+1)
                        +": replace <r> <s> <a> <b>");
                ins.addElement(new Instruction(
                    OP_REPLACE,
                    tok[1],
                    tok[2]+" "+tok[3]+" "+tok[4]));
            }

            else if (kw.equals("split")) {
                if (tok.length < 5)
                    throw new Exception(
                        "L"+(li+1)
                        +": split <r> <s> <d> <i>");
                ins.addElement(new Instruction(
                    OP_SPLIT,
                    tok[1],
                    tok[2]+" "+tok[3]+" "+tok[4]));
            }

            else if (kw.equals("startswith"))
                ins.addElement(new Instruction(
                    OP_STARTSWITH,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("endswith"))
                ins.addElement(new Instruction(
                    OP_ENDSWITH,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            // ---- v1.3 Math -------------------------------
            else if (kw.equals("pow")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": pow <r> <x> <n>");
                ins.addElement(new Instruction(
                    OP_POW,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            else if (kw.equals("sqrt"))
                ins.addElement(new Instruction(
                    OP_SQRT,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("clamp")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": clamp <x> <min> <max>");
                ins.addElement(new Instruction(
                    OP_CLAMP,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            else if (kw.equals("sign"))
                ins.addElement(new Instruction(
                    OP_SIGN,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("bitand")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": bitand <r> <a> <b>");
                ins.addElement(new Instruction(
                    OP_BITAND,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            else if (kw.equals("bitor")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": bitor <r> <a> <b>");
                ins.addElement(new Instruction(
                    OP_BITOR,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            else if (kw.equals("bitxor")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": bitxor <r> <a> <b>");
                ins.addElement(new Instruction(
                    OP_BITXOR,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            else if (kw.equals("bitnot"))
                ins.addElement(new Instruction(
                    OP_BITNOT,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("shl")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": shl <r> <a> <n>");
                ins.addElement(new Instruction(
                    OP_SHL,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            else if (kw.equals("shr")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": shr <r> <a> <n>");
                ins.addElement(new Instruction(
                    OP_SHR,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            // ---- v1.3 System -----------------------------
            else if (kw.equals("gettime"))
                ins.addElement(new Instruction(
                    OP_GETTIME,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("delay"))
                ins.addElement(new Instruction(
                    OP_DELAY,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("assert")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": assert <v> <op> <v>");
                ins.addElement(new Instruction(
                    OP_ASSERT,
                    tok[1]+" "+tok[2]+" "+tok[3],
                    ""));
            }

            // ---- v1.3 Canvas -----------------------------
            else if (kw.equals("canvas"))
                ins.addElement(new Instruction(
                    OP_CANVAS,
                    arg(tok,1), ""));

            else if (kw.equals("setcolor")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": setcolor <r> <g> <b>");
                ins.addElement(new Instruction(
                    OP_SETCOLOR,
                    tok[1]+" "+tok[2]+" "+tok[3],
                    ""));
            }

            else if (kw.equals("setbg")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": setbg <r> <g> <b>");
                ins.addElement(new Instruction(
                    OP_SETBG,
                    tok[1]+" "+tok[2]+" "+tok[3],
                    ""));
            }

            else if (kw.equals("clearscreen")
                  || kw.equals("cls"))
                ins.addElement(new Instruction(
                    OP_CLEARSCR, "", ""));

            else if (kw.equals("drawrect")) {
                if (tok.length < 5)
                    throw new Exception(
                        "L"+(li+1)
                        +": drawrect"
                        +" <x> <y> <w> <h>");
                ins.addElement(new Instruction(
                    OP_DRAWRECT,
                    tok[1]+" "+tok[2]
                    +" "+tok[3]+" "+tok[4], ""));
            }

            else if (kw.equals("fillrect")) {
                if (tok.length < 5)
                    throw new Exception(
                        "L"+(li+1)
                        +": fillrect"
                        +" <x> <y> <w> <h>");
                ins.addElement(new Instruction(
                    OP_FILLRECT,
                    tok[1]+" "+tok[2]
                    +" "+tok[3]+" "+tok[4], ""));
            }

            else if (kw.equals("drawtext")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": drawtext"
                        +" <x> <y> <text>");
                ins.addElement(new Instruction(
                    OP_DRAWTEXT,
                    tok[1]+" "+tok[2],
                    tok[3]));
            }

            else if (kw.equals("drawline")) {
                if (tok.length < 5)
                    throw new Exception(
                        "L"+(li+1)
                        +": drawline"
                        +" <x1> <y1> <x2> <y2>");
                ins.addElement(new Instruction(
                    OP_DRAWLINE,
                    tok[1]+" "+tok[2]
                    +" "+tok[3]+" "+tok[4], ""));
            }

            else if (kw.equals("setpixel")) {
                if (tok.length < 3)
                    throw new Exception(
                        "L"+(li+1)
                        +": setpixel <x> <y>");
                ins.addElement(new Instruction(
                    OP_SETPIXEL,
                    tok[1]+" "+tok[2], ""));
            }

            else if (kw.equals("circle")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": circle <x> <y> <r>");
                ins.addElement(new Instruction(
                    OP_CIRCLE,
                    tok[1]+" "+tok[2]+" "+tok[3],
                    ""));
            }

            else if (kw.equals("fillcircle")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": fillcircle <x> <y> <r>");
                ins.addElement(new Instruction(
                    OP_FILLCIRCLE,
                    tok[1]+" "+tok[2]+" "+tok[3],
                    ""));
            }

            else if (kw.equals("refresh"))
                ins.addElement(new Instruction(
                    OP_REFRESH, "", ""));

            else if (kw.equals("getwidth"))
                ins.addElement(new Instruction(
                    OP_GETWIDTH,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("getheight"))
                ins.addElement(new Instruction(
                    OP_GETHEIGHT,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("getkey"))
                ins.addElement(new Instruction(
                    OP_GETKEY,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("waitkey"))
                ins.addElement(new Instruction(
                    OP_WAITKEY,
                    req(tok,1,li,kw), ""));

            // ---- v1.3 Files ------------------------------
            else if (kw.equals("fopen")) {
                if (tok.length < 4)
                    throw new Exception(
                        "L"+(li+1)
                        +": fopen <h> <path> <mode>");
                ins.addElement(new Instruction(
                    OP_FOPEN,
                    tok[1],
                    tok[2]+" "+tok[3]));
            }

            else if (kw.equals("fread"))
                ins.addElement(new Instruction(
                    OP_FREAD,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("fwrite"))
                ins.addElement(new Instruction(
                    OP_FWRITE,
                    req(tok,1,li,kw),
                    arg(tok,2)));

            else if (kw.equals("fclose"))
                ins.addElement(new Instruction(
                    OP_FCLOSE,
                    req(tok,1,li,kw), ""));

            else if (kw.equals("fexists"))
                ins.addElement(new Instruction(
                    OP_FEXISTS,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("fsize"))
                ins.addElement(new Instruction(
                    OP_FSIZE,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            // ---- v1.4 Control flow ------------------

            else if (kw.equals("for")) {
                // for <var> <start> <end>
                if (tok.length < 4)
                    throw new Exception("L"+(li+1)+": for <var> <start> <end>");
                ins.addElement(new Instruction(
                    OP_FOR, tok[1]+" "+tok[2]+" "+tok[3], "0"));
            }

            else if (kw.equals("next"))
                ins.addElement(new Instruction(
                    OP_NEXT, tok.length > 1 ? tok[1] : "", ""));

            else if (kw.equals("while")) {
                // while <v1> <op> <v2>
                if (tok.length < 4)
                    throw new Exception("L"+(li+1)+": while <v1> <op> <v2>");
                ins.addElement(new Instruction(
                    OP_WHILE, tok[1]+" "+tok[2]+" "+tok[3], "0"));
            }

            else if (kw.equals("endwhile"))
                ins.addElement(new Instruction(OP_ENDWHILE, "", ""));

            else if (kw.equals("func")) {
                // func <name> [params...]
                String fname = tok.length > 1 ? tok[1] : "?";
                StringBuffer params = new StringBuffer();
                for (int ti = 2; ti < tok.length; ti++) {
                    if (ti > 2) params.append(' ');
                    params.append(tok[ti]);
                }
                ins.addElement(new Instruction(
                    OP_FUNC, fname, params.toString()));
            }

            else if (kw.equals("endfunc"))
                ins.addElement(new Instruction(OP_ENDFUNC, "", ""));

            else if (kw.equals("return")) {
                String retVal = tok.length > 1 ? tok[1] : "";
                ins.addElement(new Instruction(OP_FUNCRETURN, retVal, ""));
            }

            else if (kw.equals("let") && tok.length >= 4 && tok[2].equals("=")) {
                // let x = expr  (v1.4: supports + - * / between vars/literals)
                // Collect everything after "="
                StringBuffer expr = new StringBuffer();
                for (int ti = 3; ti < tok.length; ti++) {
                    if (ti > 3) expr.append(' ');
                    expr.append(tok[ti]);
                }
                ins.addElement(new Instruction(OP_LETEXPR, tok[1], expr.toString()));
            }

            // ---- v1.4 shorthand conditionals --------
            else if (kw.equals("ifgt"))
                ins.addElement(new Instruction(
                    OP_IFGT,
                    req(tok,1,li,kw)+" "+req(tok,2,li,kw),
                    req(tok,3,li,kw)));

            else if (kw.equals("iflt"))
                ins.addElement(new Instruction(
                    OP_IFLT,
                    req(tok,1,li,kw)+" "+req(tok,2,li,kw),
                    req(tok,3,li,kw)));

            else if (kw.equals("ifeq"))
                ins.addElement(new Instruction(
                    OP_IFEQ,
                    req(tok,1,li,kw)+" "+req(tok,2,li,kw),
                    req(tok,3,li,kw)));

            else if (kw.equals("ifne"))
                ins.addElement(new Instruction(
                    OP_IFNE,
                    req(tok,1,li,kw)+" "+req(tok,2,li,kw),
                    req(tok,3,li,kw)));

            // ---- v1.4 Graphics ----------------------

            else if (kw.equals("loadimg"))
                ins.addElement(new Instruction(
                    OP_LOADIMG,
                    req(tok,1,li,kw),
                    arg(tok,2)));

            else if (kw.equals("drawsprite")) {
                // drawsprite id x y [frame]
                StringBuffer sb14 = new StringBuffer();
                for (int ti = 1; ti < tok.length; ti++) {
                    if (ti > 1) sb14.append(' ');
                    sb14.append(tok[ti]);
                }
                ins.addElement(new Instruction(OP_DRAWSPRITE, sb14.toString(), ""));
            }

            else if (kw.equals("anim")) {
                StringBuffer sb14 = new StringBuffer();
                for (int ti = 1; ti < tok.length; ti++) {
                    if (ti > 1) sb14.append(' ');
                    sb14.append(tok[ti]);
                }
                ins.addElement(new Instruction(OP_ANIM, sb14.toString(), ""));
            }

            else if (kw.equals("collide"))
                ins.addElement(new Instruction(
                    OP_COLLIDE,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)+" "+(tok.length>3?tok[3]:"")));

            else if (kw.equals("playsound"))
                ins.addElement(new Instruction(
                    OP_PLAYSOUND, arg(tok,1), ""));

            else if (kw.equals("loopsound"))
                ins.addElement(new Instruction(
                    OP_LOOPSOUND, arg(tok,1), ""));

            else if (kw.equals("stopsound"))
                ins.addElement(new Instruction(OP_STOPSOUND, "", ""));

            // ---- v1.4 Network -----------------------

            else if (kw.equals("httpget"))
                ins.addElement(new Instruction(
                    OP_HTTPGET,
                    req(tok,1,li,kw),
                    arg(tok,2)));

            else if (kw.equals("httppost")) {
                StringBuffer sb14 = new StringBuffer();
                for (int ti = 2; ti < tok.length; ti++) {
                    if (ti > 2) sb14.append(' ');
                    sb14.append(tok[ti]);
                }
                ins.addElement(new Instruction(
                    OP_HTTPPOST, req(tok,1,li,kw), sb14.toString()));
            }

            // ---- v1.4 Misc --------------------------

            else if (kw.equals("timer"))
                ins.addElement(new Instruction(
                    OP_TIMER,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("ontimer"))
                ins.addElement(new Instruction(
                    OP_ONTIMER,
                    req(tok,1,li,kw),
                    req(tok,2,li,kw)));

            else if (kw.equals("sin"))
                ins.addElement(new Instruction(
                    OP_SIN, req(tok,1,li,kw), req(tok,2,li,kw)));

            else if (kw.equals("cos"))
                ins.addElement(new Instruction(
                    OP_COS, req(tok,1,li,kw), req(tok,2,li,kw)));

            else if (kw.equals("atan2"))
                ins.addElement(new Instruction(
                    OP_ATAN2, req(tok,1,li,kw),
                    req(tok,2,li,kw)+" "+req(tok,3,li,kw)));

            else if (kw.equals("trace"))
                ins.addElement(new Instruction(
                    OP_TRACE, arg(tok,1), ""));

            else if (kw.equals("savegame"))
                ins.addElement(new Instruction(
                    OP_SAVEGAME, arg(tok,1), ""));

            else if (kw.equals("loadgame"))
                ins.addElement(new Instruction(
                    OP_LOADGAME, arg(tok,1), ""));

            else
                throw new Exception(
                    "L"+(li+1)
                    +": unknown keyword '"
                    +kw+"'");
        }
        return ins;
    }

    // ==========================================================
    // Helpers
    // ==========================================================

    private String stripComment(String line) {
        boolean inQ = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') inQ = !inQ;
            if (!inQ && c == '#')
                return line.substring(0, i).trim();
        }
        return line;
    }

    private String req(String[] tok, int idx,
                        int li, String kw)
            throws Exception {
        if (idx >= tok.length)
            throw new Exception(
                "L"+(li+1)+": '"+kw
                +"' missing arg "+idx);
        return tok[idx];
    }

    private String arg(String[] tok, int idx) {
        return idx < tok.length
            ? tok[idx] : "\"\"";
    }

    private String[] tokenize(String line) {
        Vector v = new Vector();
        int i = 0;
        while (i < line.length()) {
            char c = line.charAt(i);
            if (c == ' ' || c == '\t') {
                i++; continue;
            }
            if (c == '"') {
                int end = line.indexOf('"', i + 1);
                if (end < 0) end = line.length()-1;
                v.addElement(
                    line.substring(i, end + 1));
                i = end + 1;
            } else {
                int end = i;
                while (end < line.length()
                    && line.charAt(end) != ' '
                    && line.charAt(end) != '\t')
                    end++;
                v.addElement(
                    line.substring(i, end));
                i = end;
            }
        }
        String[] arr = new String[v.size()];
        for (int j = 0; j < arr.length; j++)
            arr[j] = (String) v.elementAt(j);
        return arr;
    }

    private Vector loadBytecode(String bc) {
        Vector   v     = new Vector();
        String[] lines = JerMux.split(bc, '\n');
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].trim();
            if (l.length() == 0) continue;
            v.addElement(Instruction.deserialize(l));
        }
        return v;
    }

    private String resolveStr(String s,
                               Hashtable vars) {
        if (s == null) return "";
        if (s.startsWith("\"")) return stripQ(s);
        Object v = vars.get(s);
        return v == null ? "" : (String) v;
    }

    private String getVar(String name,
                           Hashtable vars) {
        Object v = vars.get(name);
        return v == null ? "0" : (String) v;
    }

    private int getIntVar(String name,
                           Hashtable vars) {
        try {
            return Integer.parseInt(
                getVar(name, vars));
        } catch (Exception e) { return 0; }
    }

    private int parseInt(String s, Hashtable vars) {
        if (s == null) return 0;
        if (vars.containsKey(s)) {
            try {
                return Integer.parseInt(
                    (String) vars.get(s));
            } catch (Exception e) { return 0; }
        }
        try {
            return Integer.parseInt(s);
        } catch (Exception e) { return 0; }
    }

    private boolean evalCondition(String cond,
                                   Hashtable vars) {
        String[] p = JerMux.split(cond, ' ');
        if (p.length < 3) return false;
        String op = p[1];
        try {
            int lhs = getIntVar(p[0], vars);
            int rhs = Integer.parseInt(stripQ(p[2]));
            if (op.equals(">"))  return lhs >  rhs;
            if (op.equals("<"))  return lhs <  rhs;
            if (op.equals(">=")) return lhs >= rhs;
            if (op.equals("<=")) return lhs <= rhs;
            if (op.equals("==")) return lhs == rhs;
            if (op.equals("!=")) return lhs != rhs;
        } catch (Exception e) {}
        String l = getVar(p[0], vars);
        String r = stripQ(p[2]);
        if (op.equals("==")) return l.equals(r);
        if (op.equals("!=")) return !l.equals(r);
        int cmp = l.compareTo(r);
        if (op.equals(">"))  return cmp >  0;
        if (op.equals("<"))  return cmp <  0;
        if (op.equals(">=")) return cmp >= 0;
        if (op.equals("<=")) return cmp <= 0;
        return false;
    }

    private String stripQ(String s) {
        if (s == null) return "";
        if (s.startsWith("\"")
            && s.endsWith("\"")
            && s.length() >= 2)
            return s.substring(1, s.length()-1);
        return s;
    }

    // ==========================================================
    // v1.4 Helpers
    // ==========================================================

    /**
     * Evaluate a simple expression: operands separated by + - * /
     * Supports variables and literals. Left-to-right evaluation.
     * e.g.: "x + 5 * 2"  or  ""hello" + world"
     */
    private int evalExpr(String expr, Hashtable vars) {
        if (expr == null || expr.length() == 0) return 0;
        expr = expr.trim();

        // Try plain integer
        try { return Integer.parseInt(expr); } catch (Exception e) {}

        // Try plain variable
        if (expr.indexOf(' ') < 0) return parseInt(expr, vars);

        // Tokenise by spaces, evaluate left-to-right
        String[] toks = JerMux.split(expr, ' ');
        if (toks.length == 0) return 0;

        int acc = parseInt(toks[0], vars);
        int i   = 1;
        while (i < toks.length - 1) {
            String op  = toks[i];
            int    rhs = parseInt(toks[i + 1], vars);
            if      (op.equals("+")) acc += rhs;
            else if (op.equals("-")) acc -= rhs;
            else if (op.equals("*")) acc *= rhs;
            else if (op.equals("/")) { if (rhs != 0) acc /= rhs; }
            else if (op.equals("%")) { if (rhs != 0) acc %= rhs; }
            i += 2;
        }
        return acc;
    }

    /** Evaluate a string expression (for let x = "a" + b style) */
    private String evalStrExpr(String expr, Hashtable vars) {
        if (expr == null) return "";
        expr = expr.trim();
        // If it starts with quote, do string concat
        if (expr.startsWith("\"")) {
            // Try to find + operator outside quotes
            boolean inQ = false;
            int plusIdx = -1;
            for (int i = 0; i < expr.length(); i++) {
                char c = expr.charAt(i);
                if (c == '"') inQ = !inQ;
                if (!inQ && c == '+') { plusIdx = i; break; }
            }
            if (plusIdx > 0) {
                String left  = expr.substring(0, plusIdx).trim();
                String right = expr.substring(plusIdx + 1).trim();
                String lVal  = left.startsWith("\"") ? stripQ2(left) : (String)vars.get(left);
                String rVal  = right.startsWith("\"") ? stripQ2(right) : (String)vars.get(right);
                if (lVal == null) lVal = "";
                if (rVal == null) rVal = "";
                return lVal + rVal;
            }
            return stripQ2(expr);
        }
        // Numeric expression
        return String.valueOf(evalExpr(expr, vars));
    }

    private String stripQ2(String s) {
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2)
            return s.substring(1, s.length() - 1);
        return s;
    }

    /** Simple HTTP GET returning response body as string */
    private String httpGetStr(String url) {
        javax.microedition.io.HttpConnection conn = null;
        java.io.InputStream in = null;
        try {
            conn = (javax.microedition.io.HttpConnection)
                javax.microedition.io.Connector.open(url);
            conn.setRequestMethod(javax.microedition.io.HttpConnection.GET);
            conn.setRequestProperty("User-Agent", "JerMux/1.4");
            int code = conn.getResponseCode();
            if (code != 200) return "ERR:HTTP " + code;
            in = conn.openInputStream();
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[256]; int n;
            while ((n = in.read(buf)) != -1) baos.write(buf, 0, n);
            return new String(baos.toByteArray(), "UTF-8").trim();
        } catch (Exception e) {
            return "ERR:" + e.getMessage();
        } finally {
            try { if (in   != null) in.close();   } catch (Exception e) {}
            try { if (conn != null) conn.close(); } catch (Exception e) {}
        }
    }

    // ---- Integer trig (result * 1000) --------------------------------
    // Pre-computed sin table for 0..90 degrees (scaled *1000)
    private static final int[] SIN_TABLE = {
        0,17,35,52,70,87,105,122,139,156,
        174,191,208,225,242,259,276,292,309,326,
        342,358,375,391,407,423,438,454,469,485,
        500,515,530,545,559,574,588,602,616,629,
        643,656,669,682,695,707,719,731,743,755,
        766,777,788,799,809,819,829,839,848,857,
        866,875,883,891,899,906,914,921,927,934,
        940,946,951,956,961,966,970,974,978,982,
        985,988,990,993,995,996,998,999,999,1000,1000
    };

    private static int sinInt(int deg) {
        deg = ((deg % 360) + 360) % 360;
        if (deg <= 90)  return SIN_TABLE[deg];
        if (deg <= 180) return SIN_TABLE[180 - deg];
        if (deg <= 270) return -SIN_TABLE[deg - 180];
        return -SIN_TABLE[360 - deg];
    }

    private static int cosInt(int deg) { return sinInt(deg + 90); }

    private static int atan2Int(int y, int x) {
        // Approximate atan2 in degrees using integer math
        if (x == 0 && y == 0) return 0;
        if (x == 0) return y > 0 ? 90 : -90;
        // Use ratio, clamp to avoid large numbers
        int ratio = (y * 1000) / (x == 0 ? 1 : x);
        // Simple linear approx: atan(ratio/1000) ≈ ratio * 57 / 1000
        int deg = (ratio * 57) / 1000;
        if (x < 0) deg = y >= 0 ? deg + 180 : deg - 180;
        return deg;
    }

    // ==========================================================
    // FileHandle inner class
    // ==========================================================

    private static class FileHandle {
        private String       path;
        private String       mode;
        private VirtualFS    vfs;
        private String       content;
        private int          readPos;
        private StringBuffer writeBuffer;

        FileHandle(String path, String mode,
                    VirtualFS vfs) {
            this.path        = path;
            this.mode        = mode;
            this.vfs         = vfs;
            this.readPos     = 0;
            this.writeBuffer = new StringBuffer();

            if (mode.equals("r")
                || mode.equals("a")) {
                String ex = vfs.readFile(
                    vfs.resolvePath(path));
                content = ex != null ? ex : "";
                if (mode.equals("a"))
                    writeBuffer.append(content);
            } else {
                content = "";
            }
        }

        String readLine() {
            if (readPos >= content.length())
                return "";
            int nl =
                content.indexOf('\n', readPos);
            String line;
            if (nl < 0) {
                line = content.substring(readPos);
                readPos = content.length();
            } else {
                line = content.substring(
                    readPos, nl);
                readPos = nl + 1;
            }
            return line;
        }

        void write(String text) {
            writeBuffer.append(text);
        }

        void close() {
            if (mode.equals("w")
                || mode.equals("a")) {
                vfs.writeFile(
                    vfs.resolvePath(path),
                    writeBuffer.toString());
                vfs.saveToRMS();
            }
        }
    }

    // ==========================================================
    // Instruction inner class
    // ==========================================================

    private static class Instruction {
        int    op;
        String a, b;

        Instruction(int op, String a, String b) {
            this.op = op;
            this.a  = a != null ? a : "";
            this.b  = b != null ? b : "";
        }

        String serialize() {
            return op + "|" + esc(a) + "|" + esc(b);
        }

        static Instruction deserialize(String line) {
            int p1 = line.indexOf('|');
            int p2 = p1 >= 0
                ? line.indexOf('|', p1+1) : -1;
            if (p1 < 0 || p2 < 0)
                return new Instruction(9, "", "");
            int op = 0;
            try {
                op = Integer.parseInt(
                    line.substring(0, p1));
            } catch (Exception e) {}
            return new Instruction(op,
                unesc(line.substring(p1+1, p2)),
                unesc(line.substring(p2+1)));
        }

        private static String esc(String s) {
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '\\') sb.append("\\\\");
                else if (c == '|') sb.append("\\p");
                else sb.append(c);
            }
            return sb.toString();
        }

        private static String unesc(String s) {
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '\\'
                    && i+1 < s.length()) {
                    char n = s.charAt(i+1);
                    if (n == '\\') {
                        sb.append('\\'); i++;
                    } else if (n == 'p') {
                        sb.append('|'); i++;
                    } else {
                        sb.append(c);
                    }
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }
    }
}