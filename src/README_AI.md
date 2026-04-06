# JER MUX v1.4 — AI Developer README

> This README is written for AI assistants helping with the JER MUX project.
> Read this first before making any code changes.

---

## What is JER MUX?

JER MUX is a **J2ME MIDlet** (Java ME, CLDC 1.1 / MIDP 2.0) that acts as a
terminal-style mini operating system for old feature phones (Nokia, MTK, etc.).
It includes:

- A **shell terminal** (black/green canvas-based UI)
- A **scripting language** called **JERMER** (`.jerm` source, `.jbc` bytecode)
- A **virtual filesystem** backed by RMS + optional JSR-75 (TFCard)
- A **package manager** supporting online and offline (`.pkg`) installs
- A **Canvas Launcher** (graphical menu for canvas apps)
- A **built-in AI** via HTTP proxy

---

## File Map

| File | Role |
|---|---|
| `JerMux.java` | Main MIDlet. Shell, commands, install screen, storage chooser |
| `JermerCompiler.java` | JERMER language compiler + VM (opcodes 0–110) |
| `PackageManager.java` | Online + offline package install, RMS registry |
| `VirtualFS.java` | In-memory + RMS virtual filesystem with JSR-75 option |
| `FileSystem.java` | JSR-75 wrapper for real card storage |
| `ZipParser.java` | Pure-Java ZIP parser (for `.pkg` files) |
| `AppStorage.java` | RMS key/value store, boot log, time formatters |
| `TextEditor.java` | Simple J2ME TextBox-based editor |
| `Stubs.java` | Stub classes: AITerminal, ThemeManager, NetworkTask, etc. |
| `JERMER_v1.4.md` | Full JERMER language reference |

---

## Key Architecture Decisions

### J2ME Constraints (ALWAYS respect these)
- **NO** `java.lang.reflect` — CLDC 1.1 has none
- **NO** floating point — use integer math only
- **NO** generics — use `Vector`, `Hashtable`, raw arrays
- **NO** `java.util.regex` — parse strings manually
- **NO** threads pool — use `new Thread() { public void run() {} }.start()`
- **NO** lambda / anonymous functions beyond simple `Runnable`-style inner classes
- **Memory** is very limited — keep buffers small (512 bytes max for HTTP reads)
- **String operations** are expensive — minimize allocation in loops
- **ALL** collections: `Vector` (not ArrayList), `Hashtable` (not HashMap)

### JERMER VM Design
- Source (`.jerm`) → compiled to **line-based bytecode** (`.jbc`)
- Each instruction is serialized as: `opcode|arg_a|arg_b\n`
- Pipe chars and backslashes are escaped in args
- Variables are `Hashtable<String, String>` — everything is a string
- Integers are parsed on-the-fly with `parseInt()`
- Arrays are `Hashtable<String, String[]>`
- Call stack is a `Vector<Integer>` of return IPs
- For/while loops use the runtime `stack` Vector with marker strings

### Storage Strategy
1. **RMS only** (always available) — `AppStorage` + `VirtualFS`
2. **JSR-75** (optional, TFCard/SDCard) — `FileSystem.java`
3. On first install, user chooses storage path. Saved in RMS as `storage_path`

### AI Proxy
- **Built-in proxy URL**: `http://api-dl-j2meuploader.ndukadavid70.workers.dev/api/ai/chatgpt?text=`
- Usage: append URL-encoded question directly to the URL
- Response: JSON with `"response"` field (or `"text"` / `"answer"`)
- `AITerminal.extractAIResponse()` handles JSON field extraction
- Legacy proxy (`cf-proxy.ndukadavid70.workers.dev`) used only for `wget`/`curl`

### Package Format (`.pkg`)
- `.pkg` files are ZIP archives
- Must contain `package.meta` at root or in `PKGBUILD/`
- Files go in `PKGBUILD/` subfolder → installed to VFS
- `.jerm` files are compiled automatically to `.jbc`
- **Online**: fetched from `http://jermux.free.nf/packages/<n>.pkg`
- **Offline**: `pkg off install <path>` reads from VirtualFS directly

---

## JERMER Language Summary

### Opcode Ranges
- `0–12`: v1.1 (print, let, add, sub, mul, div, if, goto, input, end)
- `13–24`: v1.2 (mod, neg, abs, inc, dec, rand, strcat, strlen, strcmp, not, max, min)
- `25–34`: v1.3 arrays (array, setarr, getarr, arrlen, pusharr, poparr, call, return, push, pop)
- `35–45`: v1.3 strings (substr, indexof, toupper, tolower, trim, tostr, toint, replace, split, startswith, endswith)
- `46–55`: v1.3 math (pow, sqrt, clamp, sign, bitand, bitor, bitxor, bitnot, shl, shr)
- `56–58`: v1.3 system (gettime, delay, assert)
- `59–75`: v1.3 canvas (canvas, setcolor, setbg, clearscreen, drawrect, fillrect, drawtext, drawline, setpixel, circle, refresh, getwidth, getheight, getkey, waitkey, fillcircle)
- `76–81`: v1.3 files (fopen, fread, fwrite, fclose, fexists, fsize)
- `82–89`: **v1.4** control (for, next, while, endwhile, func, endfunc, return, letexpr)
- `90–96`: **v1.4** graphics/audio (loadimg, drawsprite, anim, collide, playsound, loopsound, stopsound)
- `97–98`: **v1.4** network (httpget, httppost)
- `99–110`: **v1.4** misc (timer, ontimer, sin, cos, atan2, trace, savegame, loadgame, ifgt, iflt, ifeq, ifne)

### Bytecode Format
```
opcode_int|arg_a_escaped|arg_b_escaped
```
Pipe chars `|` in args are escaped as `\p`, backslashes as `\\`.

### Variable System
- All variables are strings in a `Hashtable`
- Integers parsed lazily with `parseInt(name, vars)` which checks hashtable first, then `Integer.parseInt()`
- `resolveStr(val, vars)` returns literal (unquoted) or variable value

---

## CanvasTerminal (v1.4)

`CanvasTerminal` is a new graphical canvas screen (extends `Canvas`) that:
1. Scans `/home/user/` and `/bin/` for `.jerm`/`.jbc` files containing `canvas on`
2. Shows them in a green-on-black retro menu
3. UP/DOWN to navigate, FIRE to launch, BACK to return to terminal
4. Launched by the `canvas` shell command
5. `JerMux.launchCanvasScript(src)` creates a `JermerCanvas` and runs the script

---

## Storage Path Chooser (v1.4)

On first install (before username setup), the user sees:
1. A `ChoiceGroup` listing all detected storage roots (from `FileSystem.listRoots()`)
2. Plus "(RMS only — no card)" as option 0
3. Selected path saved to RMS as `storage_path`
4. `VirtualFS.setJSR75Root(path + "JerMux/")` is called on each launch

---

## Common Patterns

### Adding a new shell command
In `JerMux.executeCommand()`, add a new `if (name.equals("myCmd"))` block.
Return a `String` result or `""` for no output.

### Adding a new JERMER opcode
1. Add constant: `private static final int OP_MYOP = <next_number>;`
2. Add parser case in `parseSource()` before the final `else throw` block
3. Add runtime case in `run()` `switch` before the `default` case
4. Document in `JERMER_v1.4.md`

### Adding a new pkg command
In `JerMux.executeCommand()`, find the `if (name.equals("pkg"))` block and add
a new `if (sub.equals("mysubcmd"))` branch.

### HTTP in J2ME
```java
HttpConnection conn = (HttpConnection) Connector.open(url);
conn.setRequestMethod(HttpConnection.GET);
int code = conn.getResponseCode();
InputStream in = conn.openInputStream();
// read...
conn.close();
```
Always close connections in `finally` blocks. Buffer size: max 512 bytes per chunk.

---

## Build Notes

- **Build tool**: `ant` with `build.xml` (not provided here)
- **Bootclasspath** must include `jsr75.jar` for JSR-75 file access
- **WTK** or `microemulator` for testing on PC
- Main class: `JerMux` (extends `MIDlet`)
- All `.java` files compile together (no packages, all in default package)
- Target: CLDC 1.1 (`-source 1.3 -target 1.1`)

---

## Known Limitations / TODOs

- `for/while` loop nesting: uses stack markers — works for 3–4 levels
- `func` with named parameters: parameters must be pushed before `call` manually
- `loadimg`/`drawsprite`: basic placeholder (16×16 rect) on non-MMAPI devices
- `playsound`/`loopsound`: stub on devices without MMAPI
- `httppost`: stub, not yet implemented
- `sin`/`cos`: integer degrees, result ×1000 (e.g. sin(90) = 1000)
- `atan2`: linear approximation, ±5° accuracy

---

*JER MUX v1.4 | JERMER Language v1.4 | AI README*
