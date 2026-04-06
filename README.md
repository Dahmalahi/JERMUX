
# JER MUX v1.3

**A retro terminal emulator + powerful scripting environment for old Java feature phones (J2ME / MIDP 2.0 / CLDC 1.1)**

Turn your Nokia, Sony Ericsson, Motorola, or Samsung feature phone into a programmable mini-computer with shell, graphics, file system, and internet access.

![JER MUX Terminal](https://via.placeholder.com/800x400/001100/00FF00?text=JER+ MUX+Terminal+Screenshot)  
*(Add real screenshots here later)*

## ✨ Features

- **Beautiful retro terminal** with black/green theme (plus amber & hacker themes)
- **JERMER v1.3** — full scripting language with arrays, subroutines, canvas drawing, file I/O, bit operations
- **VirtualFS** — persistent filesystem using RMS + JSR-75 (real phone storage)
- **Package Manager** — `pkg install`, `pkg search`, `pkg upgrade` (downloads .pkg files)
- **Canvas Graphics** — draw pixels, lines, rectangles, circles, text directly from scripts
- **Networking** — `wget`, `curl`, `ping`, AI chat via proxy
- **Built-in tools** — text editor, file browser, theme switcher, neofetch-style banner

## Quick Start

1. Install the `.jad` / `.jar` on your feature phone (or use FreeJ2ME / J2ME Loader emulator)
2. Open JER MUX
3. Type these commands:

```bash
help                    # list all commands
ls                      # see files
run hello               # run the demo
run canvas_demo         # graphical demo
cat jermer-ref.txt      # full JERMER language reference
pkg list                # see installed packages
```

## JERMER Scripting (v1.3)

Write scripts with `.jerm` extension and run them instantly:

```jerm
# Simple canvas example
canvas on
setbg 0 0 0
clearscreen
setcolor 0 255 0
fillrect 20 20 80 60
setcolor 255 255 0
drawtext 30 40 "Hello from JERMER v1.3!"
refresh
waitkey k
canvas off
end
```

Full language reference is included in the system (`cat jermer-ref.txt`).

## Repository Contents

- `src/` — All Java source files (JerMux.java, JermerCompiler.java, VirtualFS.java, etc.)
- `build.xml` — Ant build script for J2ME
- `res/` — Icons and resources
- `examples/` — Demo scripts (.jerm files)
- `docs/` — Full documentation

## How to Build

```bash
# Using Ant (recommended)
ant clean
ant jar

# Output: dist/JerMux.jar + JerMux.jad
```

Requirements:
- Java ME SDK / WTK
- `jsr75.jar` in classpath for full file system support



## Community & Support

- Report bugs or request features: [Issues](https://github.com/Dahmalahi/JERMUX/issues)
- Want to contribute? See [CONTRIBUTING.md](CONTRIBUTING.md)
- Follow development on X/Twitter or Telegram (add links if you have them)

## License

This project is licensed under the **GNU License** — feel free to use, modify, and distribute.

Made with nostalgia for the golden age of feature phones.

**DASH ANIMATION V2** — Keeping J2ME alive in 2026+

---



**Create these files too:**

#### `.gitignore`
```gitignore
*.class
*.jar
*.jad
/bin/
/dist/
/build/
Thumbs.db
.DS_Store
```

