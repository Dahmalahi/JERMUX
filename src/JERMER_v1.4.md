# JERMER Language v1.4 — Complete Reference

> **JER MUX v1.4 | J2ME CLDC 1.1 / MIDP 2.0 | Opcodes 0–110**  
> Fully backward-compatible with v1.3 (opcodes 0–81).

---

## What's New in v1.4

| Category | New Features |
|---|---|
| Control Flow | `for/next`, `while/endwhile`, `func/endfunc/return` |
| Expressions | `let x = a + b * c` (inline math & string concat) |
| Shorthand if | `ifgt`, `iflt`, `ifeq`, `ifne` |
| Graphics | `loadimg`, `drawsprite`, `anim`, `collide` |
| Audio | `playsound`, `loopsound`, `stopsound` |
| Network | `httpget`, `httppost` |
| Timers | `timer`, `ontimer` |
| Math | `sin`, `cos`, `atan2` (integer, degrees) |
| Debug | `trace` |
| Game State | `savegame`, `loadgame` |
| Performance | MAX_STEPS raised from 100,000 → 250,000 |

---

## Program Structure

```jerm
# comment — ignored by compiler
# JERMER source file: myapp.jerm

# Declare functions first (they are skipped at parse time)
func init
  println "Init!"
endfunc

# Main code starts here
call init
println "Hello World"
end
```

---

## All Commands

### Output

| Command | Description | Example |
|---|---|---|
| `print "text"` | Print without newline | `print "Hello "` |
| `println "text"` | Print with newline | `println "World"` |
| `printv var` | Print variable value + newline | `printv score` |
| `trace "msg"` | Debug output (prefixed [TRACE]) | `trace "checkpoint 1"` |

---

### Variables

```jerm
# v1.3 style (still works)
let x = 10
set x 10          # alias for let

# v1.4 expressions  ← NEW
let x = a + b
let x = score * 2 + bonus
let x = width / 2
let x = hp % 10
let title = "Score: " + score   # string concat
```

---

### Arithmetic

| Command | Description |
|---|---|
| `add r val` | r = r + val |
| `sub r val` | r = r − val |
| `mul r val` | r = r × val |
| `div r val` | r = r ÷ val |
| `mod r val` | r = r mod val |
| `inc r` | r = r + 1 |
| `dec r` | r = r − 1 |
| `neg r` | r = −r |
| `abs r` | r = |r| |
| `pow r x n` | r = x^n |
| `sqrt r x` | r = √x (integer) |
| `rand r max` | r = random 0..max−1 |
| `max r val` | r = max(r, val) |
| `min r val` | r = min(r, val) |
| `clamp r mn mx` | clamp r between mn and mx |
| `sign r x` | r = sign(x) → −1, 0, 1 |

---

### Control Flow

#### Labels & Goto (v1.1)
```jerm
:loop_label
  ...
goto "loop_label"
```

#### If / Goto (v1.1)
```jerm
if x > 10 "label"
if x == "hello" "done"
# operators: > < >= <= == !=
```

#### Shorthand Conditionals (v1.4)
```jerm
ifgt x 10 "label"    # jump if x > 10
iflt x 0  "neg"      # jump if x < 0
ifeq x y  "equal"    # jump if x == y (string or int)
ifne x 0  "nonzero"  # jump if x != 0
```

#### For Loop (v1.4) ← NEW
```jerm
for i 1 10
  printv i
next i
```

#### While Loop (v1.4) ← NEW
```jerm
let x = 100
while x > 0
  printv x
  let x = x - 15
endwhile
println "done"
```

---

### Functions (v1.4) ← NEW

```jerm
# Define functions at the top of your file
func greet name
  print "Hello, "
  printv name
endfunc

func add a b
  let result = a + b
  return result
endfunc

# Call a function
call greet "World"

# Call and get return value
push 5
push 3
call add
pop result
printv result   # prints 8
```

**Notes:**
- Functions are skipped during sequential execution
- Parameters are passed by pushing them onto the stack before `call`
- Return value is pushed onto stack; use `pop` to retrieve it
- `call` works the same as in v1.3 (label-based)

---

### Subroutines (v1.3, still works)
```jerm
call "my_sub"
end

:my_sub
  println "in subroutine"
return
```

---

### Stack (v1.3)
```jerm
push 42
push x
pop result
```

---

### Arrays (v1.3)
```jerm
array scores 10
setarr scores 0 100
setarr scores 1 200
getarr r scores 0
arrlen len scores
pusharr scores 999
poparr last scores
```

---

### Strings (v1.3)

| Command | Description |
|---|---|
| `strcat r val` | r = r + val |
| `strlen r str` | r = length of str |
| `substr r src i len` | r = substring |
| `indexof r src find` | r = first index of find in src |
| `toupper r str` | r = upper-case |
| `tolower r str` | r = lower-case |
| `trim r str` | r = trimmed string |
| `tostr r num` | r = number to string |
| `toint r str` | r = string to int |
| `replace r src from to` | replace in string |
| `split r src delim idx` | split by delimiter, get index |
| `startswith r prefix` | r = 1 if starts with |
| `endswith r suffix` | r = 1 if ends with |
| `strcmp r s1 s2` | r = compare (−1, 0, 1) |

---

### Math (v1.4) ← NEW

Results are integer (scaled ×1000 for trig):

```jerm
sin result 45    # result = 707  (sin(45°) × 1000)
cos result 60    # result = 500  (cos(60°) × 1000)
atan2 r 100 100  # r = 45 degrees
```

---

### Canvas / Graphics

```jerm
canvas on           # enable canvas mode
canvas off          # disable canvas mode

setbg r g b         # set background color
clearscreen         # fill with background color
setcolor r g b      # set draw color

fillrect x y w h    # filled rectangle
drawrect x y w h    # outlined rectangle
circle x y radius   # outlined circle
fillcircle x y r    # filled circle
drawline x1 y1 x2 y2
setpixel x y
drawtext x y "text"

refresh             # push frame to screen
getwidth r          # r = canvas width
getheight r         # r = canvas height
```

#### v1.4 Sprite Commands ← NEW
```jerm
loadimg 1 "player.png"       # load image id 1
drawsprite 1 x y frame       # draw sprite at x,y
anim 1 4 0 1 2 3             # frame animation
collide r 1 2                # r=1 if sprites 1 and 2 overlap
```

*Note: `loadimg`/`drawsprite` are functional on devices with JSR-135 or JSR-226. On basic J2ME, a placeholder rectangle is drawn.*

---

### Input

```jerm
getkey k      # k = current key (non-blocking, 0 if none)
waitkey k     # k = key (blocking)
input x       # text input (blocks, stores in x)
delay 500     # sleep 500ms
```

---

### Audio (v1.4) ← NEW

```jerm
playsound "jump.wav"    # play once from /res/
loopsound "music.wav"   # loop
stopsound               # stop all audio
```

*Note: requires device with MMAPI (JSR-135). Silently ignored on unsupported devices.*

---

### Networking (v1.4) ← NEW

```jerm
httpget result "http://example.com/api"
println result

# Using the built-in AI proxy
httpget answer "http://api-dl-j2meuploader.ndukadavid70.workers.dev/api/ai/chatgpt?text=hello"
println answer
```

Returns response body as string. On error, returns `ERR:message`.

---

### Timers (v1.4) ← NEW

```jerm
timer 1 3000       # set timer id=1 to 3000ms
:loop
  ontimer 1 "timeout"
  ...
  delay 100
  goto "loop"
:timeout
  println "Timer fired!"
  end
```

---

### File I/O (v1.3)

```jerm
fopen f "/tmp/data.txt" w
fwrite f "Hello\n"
fwrite f "Line 2\n"
fclose f

fopen g "/tmp/data.txt" r
fread line g
println line
fclose g

fexists r "/tmp/data.txt"
fsize r "/tmp/data.txt"
```

Modes: `r` (read), `w` (write/create), `a` (append)

---

### Game Save/Load (v1.4) ← NEW

```jerm
let score = 1000
let level = 5
savegame "slot1"     # saves all vars to /save/slot1.sav

# --- later ---
loadgame "slot1"     # restores all vars
printv score
printv level
```

---

### System

```jerm
gettime r     # r = current time in milliseconds
assert x > 0 "x must be positive"
end           # terminate program
```

---

### Bit Operations (v1.3)

| Command | Description |
|---|---|
| `bitand r a b` | r = a & b |
| `bitor r a b` | r = a \| b |
| `bitxor r a b` | r = a ^ b |
| `bitnot r x` | r = ~x |
| `shl r a n` | r = a << n |
| `shr r a n` | r = a >> n |

---

## Complete Opcode Table

| Op | Code | v1.4 |
|---|---|---|
| PRINT | 0 | |
| PRINTLN | 1 | |
| LET | 2 | |
| ADD…DIV | 3–11 | |
| PRINTV | 12 | |
| MOD…MIN | 13–24 | |
| ARRAY ops | 25–30 | |
| CALL/RETURN/PUSH/POP | 31–34 | |
| String ops | 35–45 | |
| Math ops | 46–55 | |
| GETTIME/DELAY/ASSERT | 56–58 | |
| Canvas ops | 59–75 | |
| File ops | 76–81 | |
| **FOR** | **82** | **✅** |
| **NEXT** | **83** | **✅** |
| **WHILE** | **84** | **✅** |
| **ENDWHILE** | **85** | **✅** |
| **FUNC** | **86** | **✅** |
| **ENDFUNC** | **87** | **✅** |
| **FUNCRETURN** | **88** | **✅** |
| **LETEXPR** | **89** | **✅** |
| **LOADIMG** | **90** | **✅** |
| **DRAWSPRITE** | **91** | **✅** |
| **ANIM** | **92** | **✅** |
| **COLLIDE** | **93** | **✅** |
| **PLAYSOUND** | **94** | **✅** |
| **LOOPSOUND** | **95** | **✅** |
| **STOPSOUND** | **96** | **✅** |
| **HTTPGET** | **97** | **✅** |
| **HTTPPOST** | **98** | **✅** |
| **TIMER** | **99** | **✅** |
| **ONTIMER** | **100** | **✅** |
| **SIN** | **101** | **✅** |
| **COS** | **102** | **✅** |
| **ATAN2** | **103** | **✅** |
| **TRACE** | **104** | **✅** |
| **SAVEGAME** | **105** | **✅** |
| **LOADGAME** | **106** | **✅** |
| **IFGT** | **107** | **✅** |
| **IFLT** | **108** | **✅** |
| **IFEQ** | **109** | **✅** |
| **IFNE** | **110** | **✅** |

---

## Example: Simple Platformer

```jerm
# platformer.jerm — JERMER v1.4

loadimg 1 "player.png"

let playerX = 50
let playerY = 100
let vy = 0
let frame = 0

:game_loop
  canvas on
  setbg 0 0 30
  clearscreen

  # Gravity
  let vy = vy + 2
  let playerY = playerY + vy

  # Floor
  ifgt playerY 180 "on_floor"
  goto "after_floor"
  :on_floor
    let playerY = 180
    let vy = 0
  :after_floor

  # Input
  getkey k
  ifeq k -3 "move_left"
  ifeq k -4 "move_right"
  ifeq k -1 "jump"
  goto "after_input"

  :move_left
    let playerX = playerX - 3
    goto "after_input"
  :move_right
    let playerX = playerX + 3
    goto "after_input"
  :jump
    ifne vy 0 "after_input"
    let vy = -12
  :after_input

  # Draw
  drawsprite 1 playerX playerY frame
  refresh

  # Animate
  let frame = frame + 1
  ifgt frame 3 "reset_frame"
  goto "game_loop"
  :reset_frame
    let frame = 0
    goto "game_loop"

canvas off
end
```

---

## Example: HTTP AI Chat

```jerm
# ai_chat.jerm — JERMER v1.4

println "JER MUX AI Chat"
println "Type 'exit' to quit"
println ""

:chat_loop
  print "You: "
  input question
  ifeq question "exit" "done"

  let url = "http://api-dl-j2meuploader.ndukadavid70.workers.dev/api/ai/chatgpt?text="
  strcat url question
  httpget answer url
  print "AI: "
  println answer
  println ""
  goto "chat_loop"

:done
  println "Bye!"
  end
```

---

## Package Metadata (package.meta) — v1.4

```
Package: mygame
Version: 1.0
Summary: A fun platformer
Author: YourName
Section: games
JERMER-Version: 1.4
Requires-Canvas: true
Requires-Sound: false
Requires-Network: false
Min-JerMux: 1.4
```

---

## Offline Package Install

Put a `.pkg` file in `/home/user/` then run:

```
pkg off install myapp.pkg
```

Or with full path:

```
pkg off install /home/user/myapp.pkg
```

---

*JERMER v1.4 — JER MUX Project*
