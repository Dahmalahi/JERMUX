import java.util.*;

/**
 * JermerCompiler v2.0 "Phoenix"
 * JERMER Language - JER MUX Built-in Scripting
 *
 * Backward compatible: opcodes 0-240 = v1.6.1
 * New opcodes 241-260 = v2.0
 *  241  TRY          try
 *  242  CATCH        catch <varname>
 *  243  ENDTRY       endtry
 *  244  THROW        throw "message"
 *  245  LOCAL        local <var> = <val>
 *  246  LOCALCLEAR   (internal: clear local scope on endfunc)
 *  247  FOREACH      foreach <var> <array>
 *  248  ENDFOREACH   endforeach
 *  249  SWITCH       switch <var>
 *  250  CASE         case <val>
 *  251  ENDSWITCH    endswitch
 *  252  IMPORT       import "lib.eh"  (alias for use)
 *  253  INTERP       interp r "template"  (string interpolation {var})
 *  254  LOCALGET     (internal)
 *  255  LOCALSET     (internal)
 *  256  STRFMT       strfmt r "fmt" val  (sprintf-like)
 *  257  ISNULL       isnull r var
 *  258  TYPEOF       typeof r var
 *  259  ASSERT2      assert2 cond "msg"  (v2.0 enhanced assert)
 *  260  NOP          nop
 *
 *  111  SPRITE       sprite id x y w h
 *  112  SPRITEIMG    spriteimg id "file"
 *  113  SPRITECOLOR  spritecolor id r g b
 *  114  SPRITEMOVE   spritemove id x y
 *  115  SPRITEGETX   spritegetx r id
 *  116  SPRITEGETY   spritegety r id
 *  117  SPRITEVEL    spritevel id vx vy
 *  118  SPRITEGRAVITY spritegravity id amount
 *  119  SPRITEBOX    spritebox id x y w h
 *  120  SPRITEHIT    spritehit r id1 id2
 *  121  SPRITEDEL    spritedel id
 *  122  SPRITELAYER  spritelayer id layer
 *  123  SPRITEFLIP   spriteflip id h v
 *  124  SPRITEANIM   spriteanim id framecount delay f0 f1...
 *  125  SPRITEPLAY   spriteplay id
 *  126  SPRITESTOP   spritestop id
 *  127  SPRITESHOW   spriteshow id
 *  128  SPRITEHIDE   spritehide id
 *  129  SPRITETEXT   spritetext id "label" ox oy
 *  130  GAMEMODE     gamemode on|off|auto
 *  131  FRAMERATE    framerate fps
 *  132  GAMELOOP     gameloop "funcname"
 *  133  GAMEKEY      gamekey r
 *  134  GAMEKEYPRESSED  gamekeypressed r
 *  135  GAMEKEYRELEASED gamekeyreleased r
 *  136  GAMETOUCH    gametouch x y
 *  137  GAMETOUCHTAP gametouchtap x y
 *  138  CAMERA       camera x y
 *  139  CAMERAFOLLOW camerafollow id
 *  140  CAMERABOUNDS camerabounds minX minY maxX maxY
 *  141  SHAKE        shake duration intensity
 *  142  TILEMAP      tilemap id tilesize arrname w h
 *  143  TILEMAPIMG   tilemapimg id "file"
 *  144  TILECOLLIDE  tilecollide r mapid spriteid
 *  145  TILESGET     tilesget r mapid x y
 *  146  TILESET      tileset mapid x y tilenum
 *  147  PARTICLES    particles x y count vx vy color lifetime
 *  148  SOUNDPLAY    soundplay channel "file"
 *  149  SOUNDLOOP    soundloop channel "file"
 *  150  SOUNDSTOP    soundstop channel
 *  151  SOUNDVOLUME  soundvolume channel vol
 *  152  MUSICPLAY    musicplay "file"
 *  153  MUSICSTOP    musicstop
 *  154  MUSICVOLUME  musicvolume vol
 *  155  GETFPS       getfps r
 *  156  GETSTEPS     getsteps r
 *  157  FRAMEWARN    framewarn threshold
 *  158  PROFILESTART profilestart
 *  159  PROFILEEND   profileend r
 *  160  GAMEMODECHECK gamemodecheck r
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

    // ---- Opcodes v1.5 Sprite System (111-129) ---------------
    private static final int OP_SPRITE        = 111;
    private static final int OP_SPRITEIMG     = 112;
    private static final int OP_SPRITECOLOR   = 113;
    private static final int OP_SPRITEMOVE    = 114;
    private static final int OP_SPRITEGETX    = 115;
    private static final int OP_SPRITEGETY    = 116;
    private static final int OP_SPRITEVEL     = 117;
    private static final int OP_SPRITEGRAVITY = 118;
    private static final int OP_SPRITEBOX     = 119;
    private static final int OP_SPRITEHIT     = 120;
    private static final int OP_SPRITEDEL     = 121;
    private static final int OP_SPRITELAYER   = 122;
    private static final int OP_SPRITEFLIP    = 123;
    private static final int OP_SPRITEANIM    = 124;
    private static final int OP_SPRITEPLAY    = 125;
    private static final int OP_SPRITESTOP    = 126;
    private static final int OP_SPRITESHOW    = 127;
    private static final int OP_SPRITEHIDE    = 128;
    private static final int OP_SPRITETEXT    = 129;

    // ---- Opcodes v1.5 Game Loop (130-132) -------------------
    private static final int OP_GAMEMODE  = 130;
    private static final int OP_FRAMERATE = 131;
    private static final int OP_GAMELOOP  = 132;

    // ---- Opcodes v1.5 Input (133-137) -----------------------
    private static final int OP_GAMEKEY          = 133;
    private static final int OP_GAMEKEYPRESSED   = 134;
    private static final int OP_GAMEKEYRELEASED  = 135;
    private static final int OP_GAMETOUCH        = 136;
    private static final int OP_GAMETOUCHTAP     = 137;

    // ---- Opcodes v1.5 Camera (138-141) ----------------------
    private static final int OP_CAMERA       = 138;
    private static final int OP_CAMERAFOLLOW = 139;
    private static final int OP_CAMERABOUNDS = 140;
    private static final int OP_SHAKE        = 141;

    // ---- Opcodes v1.5 Tilemap (142-146) ---------------------
    private static final int OP_TILEMAP     = 142;
    private static final int OP_TILEMAPIMG  = 143;
    private static final int OP_TILECOLLIDE = 144;
    private static final int OP_TILESGET    = 145;
    private static final int OP_TILESET     = 146;

    // ---- Opcodes v1.5 Particles (147) -----------------------
    private static final int OP_PARTICLES = 147;

    // ---- Opcodes v1.5 Channel Audio (148-154) ---------------
    private static final int OP_SOUNDPLAY   = 148;
    private static final int OP_SOUNDLOOP   = 149;
    private static final int OP_SOUNDSTOP   = 150;
    private static final int OP_SOUNDVOLUME = 151;
    private static final int OP_MUSICPLAY   = 152;
    private static final int OP_MUSICSTOP   = 153;
    private static final int OP_MUSICVOLUME = 154;

    // ---- Opcodes v1.5 Debug/Perf (155-160) ------------------
    private static final int OP_GETFPS       = 155;
    private static final int OP_GETSTEPS     = 156;
    private static final int OP_FRAMEWARN    = 157;
    private static final int OP_PROFILESTART = 158;
    private static final int OP_PROFILEEND   = 159;
    private static final int OP_GAMEMODECHECK = 160;

    // ---- Opcodes v1.6 Enhanced Canvas & Movement (161-190) ---
    private static final int OP_CANVASCREATE  = 161;
    private static final int OP_CANVASSHOW    = 162;
    private static final int OP_CANVASCLEAR   = 163;
    private static final int OP_COLOR         = 164;
    private static final int OP_PIXEL         = 165;
    private static final int OP_LINE          = 166;
    private static final int OP_RECT          = 167;
    private static final int OP_FILLCIRC2     = 168;
    private static final int OP_TEXT          = 169;
    private static final int OP_CANVASREFRESH = 170;
    private static final int OP_SETMOV        = 171;
    private static final int OP_SETSPEED      = 172;
    private static final int OP_SETGRAV2      = 173;
    private static final int OP_BOUNCE        = 174;
    private static final int OP_WRAP          = 175;
    private static final int OP_SETPOS        = 176;
    private static final int OP_SETVEL        = 177;
    private static final int OP_UIVIBRATE     = 178;
    private static final int OP_UIFLASH       = 179;
    private static final int OP_UIAPPTITLE    = 180;
    private static final int OP_ROUNDRECT     = 181;
    private static final int OP_FILLROUNDRECT = 182;
    private static final int OP_LINEWIDTH     = 183;
    private static final int OP_POLYGON       = 184;
    private static final int OP_BEZIER        = 185;
    private static final int OP_CLIPRECT      = 186;
    private static final int OP_CLIPCLEAR     = 187;
    private static final int OP_SETALPHA      = 188;
    private static final int OP_CANVASOFF     = 189;
    private static final int OP_SCREENW       = 190;

    // ---- Opcodes v1.6 Movement System (191-200) --------------
    private static final int OP_SPRITEGROUP       = 191;
    private static final int OP_SPRITECOLLGROUP   = 192;
    private static final int OP_SPRITEFADE        = 193;
    private static final int OP_SPRITETINT        = 194;
    private static final int OP_SPRITESCALE       = 195;
    private static final int OP_SPRITEROTATE      = 196;
    private static final int OP_SPRITEATTACH      = 197;
    private static final int OP_SPRITEONHIT       = 198;
    private static final int OP_SPRITEHITPOINT    = 199;
    private static final int OP_SPRITEHITPIXEL    = 200;

    // ---- Opcodes v1.6 Alchemy Integration (201-220) ---------
    private static final int OP_USE           = 201;
    private static final int OP_MSGBOX        = 202;
    private static final int OP_EDITBOX       = 203;
    private static final int OP_LISTBOX       = 204;
    private static final int OP_SYSTIME2      = 205;
    private static final int OP_DATESTR       = 206;
    private static final int OP_SLEEP2        = 207;
    private static final int OP_EXEC          = 208;
    private static final int OP_RND2          = 209;
    private static final int OP_RANDSEED      = 210;
    private static final int OP_NETWORKAVAIL  = 211;
    private static final int OP_CAMERAZOOM    = 212;
    private static final int OP_CAMERASMOOTH  = 213;
    private static final int OP_CAMERADEADZONE = 214;
    private static final int OP_CAMERAFLASH   = 215;
    private static final int OP_PARTICLECREATE = 216;
    private static final int OP_PARTICLERATE  = 217;
    private static final int OP_PARTICLELIFE  = 218;
    private static final int OP_PARTICLESTART = 219;
    private static final int OP_PARTICLESTOP  = 220;

    // ---- Opcodes v1.6.1 Canvas.eh API + Exit Menu (221-240) --
    private static final int OP_CANVASEXITMENU  = 221;  // auto exit menu (# / 0 / back)
    private static final int OP_CANVAS_GRAPHICS = 222;  // canvas graphics() → draw target
    private static final int OP_CANVAS_READKEY  = 223;  // canvas.read_key() → blocking
    private static final int OP_CANVAS_ACTCODE  = 224;  // canvas.action_code(key) → mapped action
    private static final int OP_CANVAS_HASPTR   = 225;  // canvas.has_ptr_events()
    private static final int OP_IMGLOAD         = 226;  // image_from_file path → img
    private static final int OP_IMGCREATE       = 227;  // new_image w h → img
    private static final int OP_IMGDRAW         = 228;  // drawimage img x y
    private static final int OP_FONTSTYLE       = 229;  // fontstyle face style size
    private static final int OP_STRWIDTH        = 230;  // strwidth r text font
    private static final int OP_FONTHEIGHT      = 231;  // fontheight r font
    private static final int OP_FILLTRIAGLE     = 232;  // filltriangle x1 y1 x2 y2 x3 y3
    private static final int OP_DRAWROUNDRECT   = 233;  // drawroundrect x y w h aw ah
    private static final int OP_FILLROUNDRECT2  = 234;  // fillroundrect x y w h aw ah
    private static final int OP_MSGBOX2         = 235;  // msgbox "title" "text"
    private static final int OP_LISTBOX2        = 236;  // listbox r items...
    private static final int OP_EDITBOX2        = 237;  // editbox r "prompt" "default"
    private static final int OP_SYSTITLE        = 238;  // systitle "title"
    private static final int OP_CANVASBACK      = 239;  // canvas.back() / Canvas.back()
    private static final int OP_SCREENBRIGHT    = 240;  // screenbright level

    // ---- Opcodes v2.0 (241-260) --------------------------------
    private static final int OP_TRY        = 241;  // try
    private static final int OP_CATCH      = 242;  // catch <varname>
    private static final int OP_ENDTRY     = 243;  // endtry
    private static final int OP_THROW      = 244;  // throw "message"
    private static final int OP_LOCAL      = 245;  // local <var> = <val>
    private static final int OP_LOCALCLEAR = 246;  // internal: clear locals on endfunc
    private static final int OP_FOREACH    = 247;  // foreach <var> <array>
    private static final int OP_ENDFOREACH = 248;  // endforeach
    private static final int OP_SWITCH     = 249;  // switch <var>
    private static final int OP_CASE       = 250;  // case <val>
    private static final int OP_ENDSWITCH  = 251;  // endswitch
    private static final int OP_IMPORT     = 252;  // import "lib.eh" (alias for use)
    private static final int OP_INTERP     = 253;  // interp r "template" (string interp)
    private static final int OP_STRFMT     = 256;  // strfmt r "fmt" val
    private static final int OP_ISNULL     = 257;  // isnull r var
    private static final int OP_TYPEOF     = 258;  // typeof r var
    private static final int OP_NOP        = 260;  // nop

    // ---- v2.2 "Real Image Decoding" opcodes -------------------
    // image_from_file / spriteimg now decode actual PNG/JPEG/GIF bytes
    // (via ImageAssetJ2ME + GifDecoderJ2ME) instead of storing a path
    // string and drawing a placeholder rectangle. These four opcodes
    // are new, additive introspection/control ops for the standalone
    // canvas image API (drawimage handles, not sprite images -- sprite
    // animation is automatic, driven by JerMuxGameEngine).
    private static final int OP_IMGWIDTH    = 261;  // image_width r img
    private static final int OP_IMGHEIGHT   = 262;  // image_height r img
    private static final int OP_IMGFRAMES   = 263;  // image_frame_count r img
    private static final int OP_IMGSETFRAME = 264;  // image_set_frame img n
    private static final int OP_IMGISANIM   = 265;  // image_is_animated r img

    // ---- v2.2 Alchemy .eh/.so library loading ----------------
    private static final int OP_LOADLIBRARY = 266;  // loadlibrary "lib.so" resultvar
    private static final int OP_LIBINFO     = 267;  // libinfo libvar resultvar (symbol count / soname)

    // ---- Constants -------------------------------------------
    // v2.2: raised from 2 billion (int) to 1 trillion -- needs a long,
    // since 1,000,000,000,000 overflows a 32-bit int (max ~2.247 billion).
    private static final long MAX_STEPS = 1000000000000L; // 1 trillion steps

    // ---- State -----------------------------------------------
    private byte[]      lastBytecode;
    private VirtualFS   vfs;
    private JermerCanvas canvasRef;

    // ---- v1.5 Game Engine reference --------------------------
    private JerMuxGameEngine gameEngine;

    // ---- v2.2 Canvas image handles (image_from_file / new_image / drawimage) ----
    // handle name -> ImageAssetJ2ME. Separate from the sprite system's
    // per-sprite images: this backs the standalone drawimage() API used
    // by scripts that draw directly to canvas without the game engine.
    private Hashtable imageHandles = new Hashtable();
    // handle name -> current frame index, for animated (GIF) handles
    // advanced manually via image_set_frame / automatically by drawimage.
    private Hashtable imageFrameCursor = new Hashtable();
    private Hashtable imageNextTickAt  = new Hashtable();
    private int nextImageHandleId = 0;

    // ---- Step counter for per-frame budget -------------------
    // v2.2: widened to long alongside MAX_STEPS (1 trillion) -- an int
    // would wrap long before a long-running script could ever hit it.
    private long stepCounter = 0;

    // ---- Profiler --------------------------------------------
    private long profileStart = 0;

    // ---- LCG Random ------------------------------------------
    private static long randSeed = System.currentTimeMillis();

    // ---- v1.6.1 Canvas library state -------------------------
    /** Set to true when script uses use "canvas.eh" */
    private boolean canvasLibraryUsed = false;
    /** Last parsed gameloop function name (for exit menu injection) */
    private String  gameloopFuncName  = null;

    // ---- v2.2 Alchemy .eh constant / .so library loading -----
    /**
     * Constants injected by `use "x.eh"` / `import "x.eh"`. Global (not
     * per-run) so a constant loaded once stays available for the rest of
     * this JermerCompiler instance's lifetime, mirroring how a real Alchemy
     * OS process keeps its loaded libraries resident.
     */
    private Hashtable globalConstants = new Hashtable();
    /**
     * Canonical .eh library name -> "1" once fully parsed. Prevents re-
     * parsing the same file every time it's `use`d, and breaks cycles when
     * two .eh files `use` each other (e.g. canvas.eh -> graphics.eh).
     */
    private Hashtable loadedEhLibs = new Hashtable();
    /**
     * Canonical .so library name -> human-readable descriptor
     * ("soname=...; N symbols") produced by loadSOFile(). Populated
     * regardless of which of the three real .so sub-formats was found
     * (redirect stub, text manifest, or Alchemy VM bytecode).
     */
    private Hashtable loadedSoLibs = new Hashtable();
    /** Function/type names declared with `def` / `type` in loaded .eh files (metadata only — not executable). */
    private Hashtable declaredEhSymbols = new Hashtable();

    // ---- v1.6.1 Per-frame persistent variables ---------------
    /** Variable table shared across game-loop frames. Reset by clearPersistentVars(). */
    private Hashtable persistentVars = null;
    /** Snapshot of vars saved at end of every run() — lets callFunction() read back frame changes. */
    private Hashtable lastVars       = null;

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

    public void setCanvasMode(boolean enabled) {}

    public void setVFS(VirtualFS vfs) {
        this.vfs = vfs;
        // v2.2: the game engine needs vfs too, for real spriteimg/GIF
        // loading -- keep both directions in sync regardless of call
        // order (setVFS before or after setGameEngine).
        if (gameEngine != null) gameEngine.setVFS(vfs);
    }

    /** Set game engine reference for v1.5 native commands */
    public void setGameEngine(JerMuxGameEngine engine) {
        this.gameEngine = engine;
        if (engine != null && vfs != null) engine.setVFS(vfs);
    }

    public long getStepCounter()    { return stepCounter; }
    public void resetStepCounter()  { stepCounter = 0;    }

    /** Clear per-frame state. Call before launching each new script. */
    public void clearPersistentVars() {
        persistentVars = null;
        lastVars       = null;
    }

    /**
     * Scan serialised bytecode and set canvasLibraryUsed / gameloopFuncName
     * without executing anything.  Must be called before run() whenever
     * compile() was NOT called first (i.e. launchCanvasBytecode path).
     */
    public void scanBytecodeForCanvas(String bc) {
        if (bc == null) return;
        int i = 0, len = bc.length();
        while (i < len) {
            // find end of line
            int nl = bc.indexOf('\n', i);
            if (nl < 0) nl = len;
            String line = bc.substring(i, nl).trim();
            i = nl + 1;
            if (line.length() == 0) continue;
            int p1 = line.indexOf('|');
            if (p1 < 0) continue;
            int op;
            try { op = Integer.parseInt(line.substring(0, p1)); }
            catch (NumberFormatException e) { continue; }
            // Canvas indicator opcodes
            if (op == 59 /*OP_CANVAS*/ || op == 130 /*OP_GAMEMODE*/
                    || (op >= 161 && op <= 240)) {
                canvasLibraryUsed = true;
            }
            // OP_USE = 201: check arg for "canvas"
            if (op == 201) {
                int p2 = line.indexOf('|', p1 + 1);
                String arg = p2 > 0 ? unescArg(line.substring(p1+1, p2))
                                    : unescArg(line.substring(p1+1));
                if (arg.indexOf("canvas") >= 0) canvasLibraryUsed = true;
            }
            // OP_GAMELOOP = 132: extract function name
            if (op == 132 && gameloopFuncName == null) {
                int p2 = line.indexOf('|', p1 + 1);
                String arg = p2 > 0 ? unescArg(line.substring(p1+1, p2))
                                    : unescArg(line.substring(p1+1));
                arg = stripQ2(arg.trim());
                if (arg.length() > 0) {
                    gameloopFuncName = arg;
                    if (gameEngine != null) gameEngine.setLoopFunction(arg);
                }
            }
        }
    }

    /** Unescape a bytecode arg (\p → |, \\ → \). */
    private static String unescArg(String s) {
        if (s == null || s.indexOf('\\') < 0) return s != null ? s : "";
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(i + 1);
                if      (n == '\\') { sb.append('\\'); i++; }
                else if (n == 'p')  { sb.append('|');  i++; }
                else                  sb.append(c);
            } else sb.append(c);
        }
        return sb.toString();
    }

    /** Escape a string for inclusion as a bytecode arg (| → \p, \ → \\). */
    private static String escArg(String s) {
        if (s == null) return "";
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if      (c == '\\') sb.append("\\\\");
            else if (c == '|')  sb.append("\\p");
            else                sb.append(c);
        }
        return sb.toString();
    }

    /** Seed built-in hardware-key constants into a vars table. */
    private static void seedKeyConstants(Hashtable v) {
        v.put("KEY_UP",    "-1");  v.put("KEY_DOWN",  "-2");
        v.put("KEY_LEFT",  "-3");  v.put("KEY_RIGHT", "-4");
        v.put("KEY_FIRE",  "-5");  v.put("KEY_SOFT1", "-6");
        v.put("KEY_SOFT2", "-7");  v.put("KEY_BACK",  "-8");
        v.put("KEY_NUM0",  "48");  v.put("KEY_NUM1",  "49");
        v.put("KEY_NUM2",  "50");  v.put("KEY_NUM3",  "51");
        v.put("KEY_NUM4",  "52");  v.put("KEY_NUM5",  "53");
        v.put("KEY_NUM6",  "54");  v.put("KEY_NUM7",  "55");
        v.put("KEY_NUM8",  "56");  v.put("KEY_NUM9",  "57");
        v.put("KEY_STAR",  "42");  v.put("KEY_HASH",  "35");
    }

    /** Returns true if the last compiled script used canvas features. */
    public boolean isCanvasScript() { return canvasLibraryUsed; }

    /**
     * Quick scan of raw JERMER source to decide if it needs a canvas.
     * Called BEFORE compilation so JerMux can route to launchCanvasScript().
     */
    public static boolean sourceNeedsCanvas(String src) {
        if (src == null) return false;
        String lo = src.toLowerCase();
        return lo.indexOf("canvas on")     >= 0
            || lo.indexOf("canvas create") >= 0
            || lo.indexOf("canvas show")   >= 0
            || lo.indexOf("new_canvas")    >= 0
            || lo.indexOf("use \"canvas")  >= 0
            || lo.indexOf("use 'canvas")   >= 0
            || lo.indexOf("import \"canvas") >= 0
            || lo.indexOf("import 'canvas") >= 0
            || lo.indexOf("gamemode on")   >= 0
            || lo.indexOf("gameloop")      >= 0;
    }

    // ==========================================================
    // Public API
    // ==========================================================

    public String compile(String name, String src) throws Exception {
        canvasLibraryUsed = false;
        gameloopFuncName  = null;
        Vector ins = parseSource(src);
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < ins.size(); i++)
            sb.append(((Instruction)ins.elementAt(i)).serialize()).append('\n');
        lastBytecode = sb.toString().getBytes("UTF-8");
        return "Compiled " + ins.size() + " instructions -> "
             + JerMux.replaceStr(name, ".jerm", ".jbc");
    }

    public String runSource(String src) throws Exception {
        Vector ins = parseSource(src);
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < ins.size(); i++)
            sb.append(((Instruction)ins.elementAt(i)).serialize()).append('\n');
        lastBytecode = sb.toString().getBytes("UTF-8");
        return run(sb.toString());
    }

    public byte[] getLastBytecode() { return lastBytecode; }

    /**
     * v1.5: Get the registered game loop function name from the game engine.
     * Delegates to engine so JerMux game loop can call it each frame.
     */
    public String getLoopFunctionName() {
        if (gameEngine == null) return null;
        return gameEngine.getLoopFunctionName();
    }

    /**
     * v1.5/v1.6.1: Call a named function each game-loop frame.
     *
     * Variables (player position, score, etc.) survive across frames because:
     *  1. All persistent vars are injected as LET preamble before the jump.
     *  2. After run() returns, lastVars (the final state) is merged back into
     *     persistentVars so the next frame sees the updated values.
     *
     * Mini-program layout:
     *   [LET var=value …] +  GOTO funcName  +  END  +  [full bytecode]
     *
     * GOTO lands at i+1 of OP_FUNC (inside body), skipping both the OP_FUNC
     * header (which would jump past the body) and all top-level setup code.
     */
    public String callFunction(String funcName, String bytecodeStr) throws Exception {
        if (funcName == null || bytecodeStr == null) return "";

        // Lazy-init: seed from setup-pass vars so first frame has correct values
        if (persistentVars == null) {
            persistentVars = new Hashtable();
            seedKeyConstants(persistentVars);
            if (lastVars != null) {
                Enumeration e = lastVars.keys();
                while (e.hasMoreElements()) {
                    Object k = e.nextElement();
                    persistentVars.put(k, lastVars.get(k));
                }
            }
        }

        // Build LET preamble: "2|varname|value\n" for each persistent var
        StringBuffer preamble = new StringBuffer();
        Enumeration varKeys = persistentVars.keys();
        while (varKeys.hasMoreElements()) {
            String k = (String) varKeys.nextElement();
            if (k.startsWith("KEY_")) continue;
            String v = (String) persistentVars.get(k);
            if (v == null) v = "";
            preamble.append("2|").append(escArg(k))
                    .append("|").append(escArg(v)).append("\n");
        }

        // GOTO(6) funcName → END(9) → [full bytecode]
        String miniProg = preamble.toString()
            + "6|" + escArg(funcName) + "|\n"
            + "9||\n"
            + bytecodeStr;

        resetStepCounter();
        String result = run(miniProg);

        // Merge frame-end vars back into persistentVars
        if (lastVars != null) {
            Enumeration e = lastVars.keys();
            while (e.hasMoreElements()) {
                Object k = e.nextElement();
                persistentVars.put(k, lastVars.get(k));
            }
        }
        return result;
    }

    // ==========================================================
    // Run
    // ==========================================================

    public String run(String bytecodeStr) throws Exception {
        Vector    ins         = loadBytecode(bytecodeStr);
        Hashtable vars        = new Hashtable();
        Hashtable labels      = new Hashtable();
        Hashtable arrays      = new Hashtable();
        Hashtable fileHandles = new Hashtable();
        Vector    stack       = new Vector();
        Vector    callStack   = new Vector();
        StringBuffer out      = new StringBuffer();

        // Seed built-in key constants (must match JerMuxGameEngine.mapKeyCode output)
        vars.put("KEY_UP",    "-1");
        vars.put("KEY_DOWN",  "-2");
        vars.put("KEY_LEFT",  "-3");
        vars.put("KEY_RIGHT", "-4");
        vars.put("KEY_FIRE",  "-5");
        vars.put("KEY_SOFT1", "-6");
        vars.put("KEY_SOFT2", "-7");
        vars.put("KEY_BACK",  "-8");
        vars.put("KEY_NUM0",  "48");
        vars.put("KEY_NUM1",  "49");
        vars.put("KEY_NUM2",  "50");
        vars.put("KEY_NUM3",  "51");
        vars.put("KEY_NUM4",  "52");
        vars.put("KEY_NUM5",  "53");
        vars.put("KEY_NUM6",  "54");
        vars.put("KEY_NUM7",  "55");
        vars.put("KEY_NUM8",  "56");
        vars.put("KEY_NUM9",  "57");
        vars.put("KEY_STAR",  "42");
        vars.put("KEY_HASH",  "35");

        // v2.2: bring in every constant already loaded from .eh files by a
        // previous `use` in this session (globalConstants persists across
        // run() calls on the same JermerCompiler instance).
        if (!globalConstants.isEmpty()) {
            Enumeration ehKeys = globalConstants.keys();
            while (ehKeys.hasMoreElements()) {
                Object k = ehKeys.nextElement();
                vars.put(k, globalConstants.get(k));
            }
        }

        // If compile() was never called (bytecode-only launch), detect canvas state now
        if (!canvasLibraryUsed && gameloopFuncName == null) {
            scanBytecodeForCanvas(bytecodeStr);
        }

        // Pre-scan labels and patch FUNC/WHILE end-ips
        for (int i = 0; i < ins.size(); i++) {
            Instruction in = (Instruction) ins.elementAt(i);
            if (in.op == OP_LABEL)
                labels.put(in.a, new Integer(i));
            // Register OP_FUNC at i+1 so GOTO "funcName" lands *inside* the
            // function body — not on the OP_FUNC header which skips the whole body.
            else if (in.op == OP_FUNC && in.a != null && in.a.length() > 0)
                labels.put(in.a, new Integer(i + 1));
        }
        patchFuncs(ins);
        patchWhiles(ins);

        // v1.6.1: if canvas.eh was compiled in, activate game engine
        if (canvasLibraryUsed && gameEngine != null) {
            gameEngine.setActive(true);
        }

        int  ip       = 0;
        long maxSteps = MAX_STEPS;
        stepCounter   = 0;

        while (ip < ins.size() && maxSteps-- > 0) {
            stepCounter++;
            Instruction in = (Instruction) ins.elementAt(ip);

            switch (in.op) {

                // ==========================================
                // v1.1
                // ==========================================

                case OP_PRINT: {
                    String pval = resolveStr(in.a, vars);
                    // v2.0: auto-interpolate {varname} placeholders
                    if (pval.indexOf('{') >= 0) pval = interpolate(pval, vars);
                    out.append(pval);
                    break;
                }

                case OP_PRINTLN: {
                    String plval = resolveStr(in.a, vars);
                    if (plval.indexOf('{') >= 0) plval = interpolate(plval, vars);
                    out.append(plval).append('\n');
                    break;
                }

                case OP_PRINTV:
                    out.append(getVar(in.a, vars)).append('\n');
                    break;

                case OP_LET:
                    vars.put(in.a, resolveStr(in.b, vars));
                    break;

                case OP_ADD:
                    vars.put(in.a, String.valueOf(
                        getIntVar(in.a, vars) + parseInt(in.b, vars)));
                    break;

                case OP_SUB:
                    vars.put(in.a, String.valueOf(
                        getIntVar(in.a, vars) - parseInt(in.b, vars)));
                    break;

                case OP_MUL:
                    vars.put(in.a, String.valueOf(
                        getIntVar(in.a, vars) * parseInt(in.b, vars)));
                    break;

                case OP_DIV: {
                    int d = parseInt(in.b, vars);
                    if (d == 0) throw new Exception("Division by zero at ip=" + ip);
                    vars.put(in.a, String.valueOf(getIntVar(in.a, vars) / d));
                    break;
                }

                case OP_IF: {
                    if (evalCondition(in.a, vars)) {
                        Integer idx = (Integer) labels.get(in.b);
                        if (idx == null) throw new Exception("Undefined label: " + in.b);
                        ip = idx.intValue(); continue;
                    }
                    break;
                }

                case OP_GOTO: {
                    Integer idx = (Integer) labels.get(in.a);
                    if (idx == null) throw new Exception("Undefined label: " + in.a);
                    ip = idx.intValue(); continue;
                }

                case OP_LABEL:  break;
                case OP_INPUT:
                    if (!vars.containsKey(in.a)) vars.put(in.a, "");
                    break;

                case OP_END:
                    ip = ins.size(); continue;

                // ==========================================
                // v1.2
                // ==========================================

                case OP_MOD: {
                    int d2 = parseInt(in.b, vars);
                    if (d2 == 0) throw new Exception("Modulo by zero");
                    vars.put(in.a, String.valueOf(getIntVar(in.a, vars) % d2));
                    break;
                }

                case OP_NEG:
                    vars.put(in.a, String.valueOf(-getIntVar(in.a, vars)));
                    break;

                case OP_ABS: {
                    int v = getIntVar(in.a, vars);
                    vars.put(in.a, String.valueOf(v < 0 ? -v : v));
                    break;
                }

                case OP_INC:
                    vars.put(in.a, String.valueOf(getIntVar(in.a, vars) + 1));
                    break;

                case OP_DEC:
                    vars.put(in.a, String.valueOf(getIntVar(in.a, vars) - 1));
                    break;

                case OP_RAND:
                    vars.put(in.a, String.valueOf(nextRand(parseInt(in.b, vars))));
                    break;

                case OP_STRCAT: {
                    String cur = getVar(in.a, vars);
                    vars.put(in.a, cur + resolveStr(in.b, vars));
                    break;
                }

                case OP_STRLEN:
                    vars.put(in.a, String.valueOf(resolveStr(in.b, vars).length()));
                    break;

                case OP_STRCMP: {
                    String[] p = JerMux.split(in.b, ' ');
                    String sa  = p.length > 0 ? resolveStr(p[0], vars) : "";
                    String sb2 = p.length > 1 ? resolveStr(p[1], vars) : "";
                    int cmp = sa.compareTo(sb2);
                    vars.put(in.a, String.valueOf(cmp < 0 ? -1 : cmp > 0 ? 1 : 0));
                    break;
                }

                case OP_NOT: {
                    int v2 = getIntVar(in.a, vars);
                    vars.put(in.a, v2 == 0 ? "1" : "0");
                    break;
                }

                case OP_MAX: {
                    int a2 = getIntVar(in.a, vars), b2 = parseInt(in.b, vars);
                    vars.put(in.a, String.valueOf(a2 > b2 ? a2 : b2));
                    break;
                }

                case OP_MIN: {
                    int a3 = getIntVar(in.a, vars), b3 = parseInt(in.b, vars);
                    vars.put(in.a, String.valueOf(a3 < b3 ? a3 : b3));
                    break;
                }

                // ==========================================
                // v1.3 Arrays
                // ==========================================

                case OP_ARRAY: {
                    int size = parseInt(in.b, vars);
                    if (size < 0) size = 0;
                    String[] arr = new String[size];
                    for (int x = 0; x < size; x++) arr[x] = "0";
                    arrays.put(in.a, arr);
                    break;
                }

                case OP_SETARR: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length < 2) break;
                    String[] arr = (String[]) arrays.get(p[0]);
                    if (arr == null) break;
                    int idx = parseInt(p[1], vars);
                    if (idx >= 0 && idx < arr.length)
                        arr[idx] = resolveStr(in.b, vars);
                    break;
                }

                case OP_GETARR: {
                    String[] p = JerMux.split(in.b, ' ');
                    if (p.length < 2) { vars.put(in.a, "0"); break; }
                    String[] arr = (String[]) arrays.get(p[0]);
                    if (arr == null) { vars.put(in.a, "0"); break; }
                    int idx = parseInt(p[1], vars);
                    vars.put(in.a, (idx >= 0 && idx < arr.length) ? arr[idx] : "0");
                    break;
                }

                case OP_ARRLEN: {
                    String[] arr = (String[]) arrays.get(in.b);
                    vars.put(in.a, arr == null ? "0" : String.valueOf(arr.length));
                    break;
                }

                case OP_PUSHARR: {
                    String[] arr = (String[]) arrays.get(in.a);
                    if (arr == null) break;
                    String[] newArr = new String[arr.length + 1];
                    System.arraycopy(arr, 0, newArr, 0, arr.length);
                    newArr[arr.length] = resolveStr(in.b, vars);
                    arrays.put(in.a, newArr);
                    break;
                }

                case OP_POPARR: {
                    String[] arr = (String[]) arrays.get(in.b);
                    if (arr == null || arr.length == 0) { vars.put(in.a, "0"); break; }
                    vars.put(in.a, arr[arr.length - 1]);
                    String[] newArr = new String[arr.length - 1];
                    System.arraycopy(arr, 0, newArr, 0, arr.length - 1);
                    arrays.put(in.b, newArr);
                    break;
                }

                // ==========================================
                // v1.3 Call / Return
                // ==========================================

                case OP_CALL: {
                    Integer idx = (Integer) labels.get(in.a);
                    if (idx == null) throw new Exception("Undefined label: " + in.a);
                    callStack.addElement(new Integer(ip + 1));
                    ip = idx.intValue(); continue;
                }

                case OP_RETURN: {
                    if (callStack.size() == 0)
                        throw new Exception("return: empty call stack");
                    int ret = ((Integer) callStack.elementAt(callStack.size()-1)).intValue();
                    callStack.removeElementAt(callStack.size()-1);
                    ip = ret; continue;
                }

                case OP_PUSH:
                    stack.addElement(resolveStr(in.a, vars));
                    break;

                case OP_POP: {
                    if (stack.size() == 0) { vars.put(in.a, "0"); break; }
                    vars.put(in.a, (String) stack.elementAt(stack.size()-1));
                    stack.removeElementAt(stack.size()-1);
                    break;
                }

                // ==========================================
                // v1.3 Strings
                // ==========================================

                case OP_SUBSTR: {
                    String[] p = JerMux.split(in.b, ' ');
                    if (p.length < 3) { vars.put(in.a, ""); break; }
                    String s = resolveStr(p[0], vars);
                    int i2 = parseInt(p[1], vars); int len = parseInt(p[2], vars);
                    if (i2 < 0) i2 = 0;
                    if (i2 > s.length()) i2 = s.length();
                    int end2 = i2 + len;
                    if (end2 > s.length()) end2 = s.length();
                    vars.put(in.a, s.substring(i2, end2));
                    break;
                }

                case OP_INDEXOF: {
                    String[] p = JerMux.split(in.b, ' ');
                    if (p.length < 2) { vars.put(in.a, "-1"); break; }
                    vars.put(in.a, String.valueOf(
                        resolveStr(p[0], vars).indexOf(resolveStr(p[1], vars))));
                    break;
                }

                case OP_TOUPPER:
                    vars.put(in.a, resolveStr(in.b, vars).toUpperCase()); break;

                case OP_TOLOWER:
                    vars.put(in.a, resolveStr(in.b, vars).toLowerCase()); break;

                case OP_TRIM2:
                    vars.put(in.a, resolveStr(in.b, vars).trim()); break;

                case OP_TOSTR:
                    vars.put(in.a, String.valueOf(parseInt(in.b, vars))); break;

                case OP_TOINT:
                    try {
                        vars.put(in.a, String.valueOf(
                            Integer.parseInt(resolveStr(in.b, vars).trim())));
                    } catch (Exception e) { vars.put(in.a, "0"); }
                    break;

                case OP_REPLACE: {
                    String[] p = JerMux.split(in.b, ' ');
                    String s = p.length > 0 ? resolveStr(p[0], vars) : "";
                    String from = p.length > 1 ? resolveStr(p[1], vars) : "";
                    String to   = p.length > 2 ? resolveStr(p[2], vars) : "";
                    vars.put(in.a, JerMux.replaceStr(s, from, to));
                    break;
                }

                case OP_SPLIT: {
                    String[] p = JerMux.split(in.b, ' ');
                    if (p.length < 3) { vars.put(in.a, ""); break; }
                    String s = resolveStr(p[0], vars);
                    String d = resolveStr(p[1], vars);
                    int idx2 = parseInt(p[2], vars);
                    String[] parts = splitStr(s, d);
                    vars.put(in.a, (idx2 >= 0 && idx2 < parts.length) ? parts[idx2] : "");
                    break;
                }

                case OP_STARTSWITH:
                    vars.put(in.a,
                        resolveStr(in.a, vars).startsWith(resolveStr(in.b, vars)) ? "1" : "0");
                    break;

                case OP_ENDSWITH:
                    vars.put(in.a,
                        resolveStr(in.a, vars).endsWith(resolveStr(in.b, vars)) ? "1" : "0");
                    break;

                // ==========================================
                // v1.3 Math
                // ==========================================

                case OP_POW: {
                    String[] p = JerMux.split(in.b, ' ');
                    int base2 = parseInt(p[0], vars);
                    int exp2  = p.length > 1 ? parseInt(p[1], vars) : 0;
                    int res2  = 1;
                    for (int px = 0; px < exp2; px++) res2 *= base2;
                    vars.put(in.a, String.valueOf(res2));
                    break;
                }

                case OP_SQRT: {
                    int n2 = parseInt(in.b, vars);
                    vars.put(in.a, String.valueOf(n2 < 0 ? 0 : (int) Math.sqrt(n2)));
                    break;
                }

                case OP_CLAMP: {
                    String[] p = JerMux.split(in.b, ' ');
                    int v3 = getIntVar(in.a, vars);
                    int mn = p.length > 0 ? parseInt(p[0], vars) : v3;
                    int mx = p.length > 1 ? parseInt(p[1], vars) : v3;
                    vars.put(in.a, String.valueOf(v3 < mn ? mn : v3 > mx ? mx : v3));
                    break;
                }

                case OP_SIGN: {
                    int v4 = parseInt(in.b, vars);
                    vars.put(in.a, String.valueOf(v4 < 0 ? -1 : v4 > 0 ? 1 : 0));
                    break;
                }

                case OP_BITAND: { String[] p=JerMux.split(in.b,' ');
                    vars.put(in.a,String.valueOf(parseInt(p[0],vars)&parseInt(p[1],vars))); break; }
                case OP_BITOR: { String[] p=JerMux.split(in.b,' ');
                    vars.put(in.a,String.valueOf(parseInt(p[0],vars)|parseInt(p[1],vars))); break; }
                case OP_BITXOR: { String[] p=JerMux.split(in.b,' ');
                    vars.put(in.a,String.valueOf(parseInt(p[0],vars)^parseInt(p[1],vars))); break; }
                case OP_BITNOT:
                    vars.put(in.a, String.valueOf(~parseInt(in.b, vars))); break;
                case OP_SHL: { String[] p=JerMux.split(in.b,' ');
                    vars.put(in.a,String.valueOf(parseInt(p[0],vars)<<parseInt(p[1],vars))); break; }
                case OP_SHR: { String[] p=JerMux.split(in.b,' ');
                    vars.put(in.a,String.valueOf(parseInt(p[0],vars)>>parseInt(p[1],vars))); break; }

                // ==========================================
                // v1.3 System
                // ==========================================

                case OP_GETTIME:
                    vars.put(in.a, String.valueOf(System.currentTimeMillis()));
                    break;

                case OP_DELAY:
                    try { Thread.sleep(parseInt(in.a, vars)); } catch (Exception e) {}
                    break;

                case OP_DELAY_MS:
                    try { Thread.sleep(parseInt(in.a, vars)); } catch (Exception e) {}
                    break;

                case OP_ASSERT:
                    if (!evalCondition(in.a, vars))
                        throw new Exception("Assertion failed: " + in.a);
                    break;

                // ==========================================
                // v1.3 Canvas
                // ==========================================

                case OP_CANVAS:
                    if (canvasRef != null)
                        canvasRef.setCanvasVisible(in.a.equals("on"));
                    break;

                case OP_SETCOLOR: {
                    if (canvasRef == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    int scR = p.length > 0 ? parseInt(p[0], vars) : 0;
                    int scG = p.length > 1 ? parseInt(p[1], vars) : 0;
                    int scB = p.length > 2 ? parseInt(p[2], vars) : 0;
                    canvasRef.setColor(scR, scG, scB);
                    vars.put("_color", String.valueOf(((scR & 0xFF) << 16) | ((scG & 0xFF) << 8) | (scB & 0xFF)));
                    break;
                }

                case OP_SETBG: {
                    if (canvasRef == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    canvasRef.setBg(
                        p.length > 0 ? parseInt(p[0], vars) : 0,
                        p.length > 1 ? parseInt(p[1], vars) : 0,
                        p.length > 2 ? parseInt(p[2], vars) : 0);
                    break;
                }

                case OP_CLEARSCR:
                    if (canvasRef != null) canvasRef.clearScreen(); break;

                case OP_DRAWRECT: {
                    if (canvasRef == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    canvasRef.drawRectC(
                        p.length>0?parseInt(p[0],vars):0, p.length>1?parseInt(p[1],vars):0,
                        p.length>2?parseInt(p[2],vars):0, p.length>3?parseInt(p[3],vars):0);
                    break;
                }

                case OP_FILLRECT: {
                    if (canvasRef == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    canvasRef.fillRectC(
                        p.length>0?parseInt(p[0],vars):0, p.length>1?parseInt(p[1],vars):0,
                        p.length>2?parseInt(p[2],vars):0, p.length>3?parseInt(p[3],vars):0);
                    break;
                }

                case OP_DRAWTEXT: {
                    if (canvasRef == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    canvasRef.drawTextC(
                        p.length>0?parseInt(p[0],vars):0,
                        p.length>1?parseInt(p[1],vars):0,
                        resolveStr(in.b, vars));
                    break;
                }

                case OP_DRAWLINE: {
                    if (canvasRef == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    canvasRef.drawLineC(
                        p.length>0?parseInt(p[0],vars):0, p.length>1?parseInt(p[1],vars):0,
                        p.length>2?parseInt(p[2],vars):0, p.length>3?parseInt(p[3],vars):0);
                    break;
                }

                case OP_SETPIXEL: {
                    if (canvasRef == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    canvasRef.setPixelC(
                        p.length>0?parseInt(p[0],vars):0, p.length>1?parseInt(p[1],vars):0);
                    break;
                }

                case OP_CIRCLE: {
                    if (canvasRef == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    canvasRef.circleC(
                        p.length>0?parseInt(p[0],vars):0, p.length>1?parseInt(p[1],vars):0,
                        p.length>2?parseInt(p[2],vars):0, false);
                    break;
                }

                case OP_FILLCIRCLE: {
                    if (canvasRef == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    canvasRef.circleC(
                        p.length>0?parseInt(p[0],vars):0, p.length>1?parseInt(p[1],vars):0,
                        p.length>2?parseInt(p[2],vars):0, true);
                    break;
                }

                case OP_REFRESH:
                    if (canvasRef != null) canvasRef.refresh(); break;

                case OP_GETWIDTH:
                    vars.put(in.a, canvasRef != null
                        ? String.valueOf(canvasRef.getwidth()) : "128"); break;

                case OP_GETHEIGHT:
                    vars.put(in.a, canvasRef != null
                        ? String.valueOf(canvasRef.getheight()) : "128"); break;

                case OP_GETKEY:
                    vars.put(in.a, canvasRef != null
                        ? String.valueOf(canvasRef.getkey()) : "0"); break;

                case OP_WAITKEY:
                    vars.put(in.a, canvasRef != null
                        ? String.valueOf(canvasRef.waitkey()) : "0"); break;

                // ==========================================
                // v1.3 Files
                // ==========================================

                case OP_FOPEN: {
                    if (vfs == null) break;
                    String[] p = JerMux.split(in.b, ' ');
                    String path = p.length > 0 ? resolveStr(p[0], vars) : "";
                    String mode = p.length > 1 ? p[1] : "r";
                    fileHandles.put(in.a, new FileHandle(path, mode, vfs));
                    break;
                }

                case OP_FREAD: {
                    FileHandle fh = (FileHandle) fileHandles.get(in.b);
                    vars.put(in.a, fh != null ? fh.readLine() : "");
                    break;
                }

                case OP_FWRITE: {
                    FileHandle fh = (FileHandle) fileHandles.get(in.a);
                    if (fh != null) fh.write(resolveStr(in.b, vars));
                    break;
                }

                case OP_FCLOSE: {
                    FileHandle fh = (FileHandle) fileHandles.get(in.a);
                    if (fh != null) { fh.close(); fileHandles.remove(in.a); }
                    break;
                }

                case OP_FEXISTS:
                    vars.put(in.a, (vfs != null
                        && vfs.exists(vfs.resolvePath(resolveStr(in.b, vars)))) ? "1" : "0");
                    break;

                case OP_FSIZE: {
                    String content = (vfs != null
                        ? vfs.readFile(vfs.resolvePath(resolveStr(in.b, vars))) : null);
                    vars.put(in.a, content != null
                        ? String.valueOf(content.length()) : "0");
                    break;
                }

                // ==========================================
                // v1.4 Control Flow
                // ==========================================

                case OP_FOR: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length < 3) break;
                    String varName = p[0];
                    int start = parseInt(p[1], vars);
                    int end   = parseInt(p[2], vars);
                    // Initialize counter
                    vars.put(varName, String.valueOf(start));
                    if (start > end) {
                        // Skip to NEXT
                        int forIp = ip;
                        int depth = 1;
                        for (int fi = ip + 1; fi < ins.size() && depth > 0; fi++) {
                            int fop = ((Instruction)ins.elementAt(fi)).op;
                            if (fop == OP_FOR) depth++;
                            if (fop == OP_NEXT) { depth--; if (depth == 0) { ip = fi; break; } }
                        }
                    } else {
                        // Push loop state: "FOR:varName:end:bodyIp"
                        stack.addElement("FOR:" + varName + ":" + end + ":" + (ip + 1));
                    }
                    break;
                }

                case OP_NEXT: {
                    // Find top-most FOR on stack
                    int forIdx = -1;
                    for (int si = stack.size()-1; si >= 0; si--) {
                        Object se = stack.elementAt(si);
                        if (se instanceof String && ((String)se).startsWith("FOR:")) {
                            forIdx = si; break;
                        }
                    }
                    if (forIdx < 0) break;
                    String frame = (String) stack.elementAt(forIdx);
                    String[] parts = JerMux.split(frame, ':');
                    // parts: [FOR, varName, end, bodyIp]
                    String varName = parts[1];
                    int end    = Integer.parseInt(parts[2]);
                    int bodyIp = Integer.parseInt(parts[3]);
                    int cur    = getIntVar(varName, vars);
                    cur++;
                    vars.put(varName, String.valueOf(cur));
                    if (cur <= end) {
                        ip = bodyIp; continue;
                    } else {
                        stack.removeElementAt(forIdx);
                    }
                    break;
                }

                case OP_WHILE: {
                    stack.addElement("WHILE:" + ip);
                    if (!evalCondition(in.a, vars)) {
                        int endIp = parseInt(in.b, vars);
                        if (endIp > ip) { ip = endIp + 1; }
                        // Remove the WHILE frame we just pushed
                        for (int si = stack.size()-1; si >= 0; si--) {
                            Object se = stack.elementAt(si);
                            if (se instanceof String && ((String)se).startsWith("WHILE:")) {
                                stack.removeElementAt(si); break;
                            }
                        }
                        continue;
                    }
                    break;
                }

                case OP_ENDWHILE: {
                    for (int si = stack.size()-1; si >= 0; si--) {
                        Object se = stack.elementAt(si);
                        if (se instanceof String && ((String)se).startsWith("WHILE:")) {
                            int whileIp = Integer.parseInt(((String)se).substring(6));
                            ip = whileIp;
                            stack.removeElementAt(si);
                            continue;
                        }
                    }
                    break;
                }

                case OP_FUNC: {
                    int endFuncIp = parseInt(in.b, vars);
                    if (endFuncIp > 0) { ip = endFuncIp + 1; continue; }
                    break;
                }

                case OP_ENDFUNC: {
                    // v2.0: clear any local vars declared in this function
                    Vector lkEndfunc = new Vector();
                    Enumeration lkeEndfunc = vars.keys();
                    while (lkeEndfunc.hasMoreElements()) {
                        String k3 = (String) lkeEndfunc.nextElement();
                        if (k3.startsWith("__local__")) lkEndfunc.addElement(k3);
                    }
                    for (int lki2 = 0; lki2 < lkEndfunc.size(); lki2++)
                        vars.remove(lkEndfunc.elementAt(lki2));
                    if (callStack.size() > 0) {
                        int ret = ((Integer)callStack.elementAt(callStack.size()-1)).intValue();
                        callStack.removeElementAt(callStack.size()-1);
                        ip = ret; continue;
                    }
                    break;
                }

                case OP_FUNCRETURN: {
                    if (in.a.length() > 0)
                        stack.addElement(resolveStr(in.a, vars));
                    if (callStack.size() > 0) {
                        int ret = ((Integer)callStack.elementAt(callStack.size()-1)).intValue();
                        callStack.removeElementAt(callStack.size()-1);
                        ip = ret; continue;
                    }
                    break;
                }

                case OP_LETEXPR:
                    vars.put(in.a, evalExprStr(in.b, vars));
                    break;

                // ==========================================
                // v1.4 Shorthand Conditionals
                // ==========================================

                case OP_IFGT: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length >= 2 && parseInt(p[0], vars) > parseInt(p[1], vars)) {
                        Integer idx = (Integer)labels.get(in.b);
                        if (idx != null) { ip = idx.intValue(); continue; }
                    }
                    break;
                }

                case OP_IFLT: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length >= 2 && parseInt(p[0], vars) < parseInt(p[1], vars)) {
                        Integer idx = (Integer)labels.get(in.b);
                        if (idx != null) { ip = idx.intValue(); continue; }
                    }
                    break;
                }

                case OP_IFEQ: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length >= 2 && getVar(p[0], vars).equals(resolveStr(p[1], vars))) {
                        Integer idx = (Integer)labels.get(in.b);
                        if (idx != null) { ip = idx.intValue(); continue; }
                    }
                    break;
                }

                case OP_IFNE: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length >= 2 && !getVar(p[0], vars).equals(resolveStr(p[1], vars))) {
                        Integer idx = (Integer)labels.get(in.b);
                        if (idx != null) { ip = idx.intValue(); continue; }
                    }
                    break;
                }

                // ==========================================
                // v1.4 Graphics (legacy sprite)
                // ==========================================

                case OP_LOADIMG:
                    if (gameEngine != null)
                        gameEngine.loadImage(parseInt(in.a, vars), resolveStr(in.b, vars));
                    break;

                case OP_DRAWSPRITE: {
                    if (canvasRef == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    int sx = p.length > 1 ? parseInt(p[1], vars) : 0;
                    int sy = p.length > 2 ? parseInt(p[2], vars) : 0;
                    canvasRef.fillRectC(sx, sy, 16, 16);
                    break;
                }

                case OP_ANIM: break; // handled by game engine in v1.5

                case OP_COLLIDE:
                    vars.put(in.a, "0"); break;

                case OP_PLAYSOUND:
                case OP_LOOPSOUND:
                    out.append("[sound: " + resolveStr(in.a, vars) + "]\n"); break;

                case OP_STOPSOUND: break;

                // ==========================================
                // v1.4 Network
                // ==========================================

                case OP_HTTPGET: {
                    String url = resolveStr(in.b, vars);
                    vars.put(in.a, httpGetStr(url));
                    break;
                }

                case OP_HTTPPOST:
                    vars.put(in.a, "ERR:httppost not implemented");
                    break;

                // ==========================================
                // v1.4 Timers
                // ==========================================

                case OP_TIMER:
                    // Timer managed by canvasRef / game engine
                    if (canvasRef != null)
                        canvasRef.setTimer(parseInt(in.a, vars), parseInt(in.b, vars));
                    break;

                case OP_ONTIMER: {
                    if (canvasRef != null && canvasRef.isTimerFired(parseInt(in.a, vars))) {
                        Integer idx = (Integer)labels.get(in.b);
                        if (idx != null) { ip = idx.intValue(); continue; }
                    }
                    break;
                }

                // ==========================================
                // v1.4 Trig
                // ==========================================

                case OP_SIN:
                    vars.put(in.a, String.valueOf(sinInt(parseInt(in.b, vars)))); break;

                case OP_COS:
                    vars.put(in.a, String.valueOf(cosInt(parseInt(in.b, vars)))); break;

                case OP_ATAN2: {
                    String[] p = JerMux.split(in.b, ' ');
                    int y5 = parseInt(p[0], vars);
                    int x5 = p.length > 1 ? parseInt(p[1], vars) : 1;
                    vars.put(in.a, String.valueOf(atan2Int(y5, x5)));
                    break;
                }

                case OP_TRACE:
                    out.append("[TRACE] ").append(resolveStr(in.a, vars)).append('\n');
                    break;

                case OP_SAVEGAME: {
                    String slot = resolveStr(in.a, vars);
                    if (vfs != null) {
                        StringBuffer sv = new StringBuffer();
                        Enumeration keys = vars.keys();
                        while (keys.hasMoreElements()) {
                            String k = (String) keys.nextElement();
                            sv.append(k).append('=').append((String)vars.get(k)).append('\n');
                        }
                        vfs.writeFile("/save/" + slot + ".sav", sv.toString());
                        vfs.saveToRMS();
                    }
                    break;
                }

                case OP_LOADGAME: {
                    String slot = resolveStr(in.a, vars);
                    if (vfs != null) {
                        String data = vfs.readFile("/save/" + slot + ".sav");
                        if (data != null) {
                            String[] lines2 = splitLines(data);
                            for (int li = 0; li < lines2.length; li++) {
                                int eq = lines2[li].indexOf('=');
                                if (eq > 0)
                                    vars.put(lines2[li].substring(0, eq),
                                             lines2[li].substring(eq + 1));
                            }
                        }
                    }
                    break;
                }

                // ==========================================
                // v1.5 Sprite System
                // ==========================================

                case OP_SPRITE: {
                    // a="id x y w h"
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    int sid = p.length>0?parseInt(p[0],vars):0;
                    int sx  = p.length>1?parseInt(p[1],vars):0;
                    int sy  = p.length>2?parseInt(p[2],vars):0;
                    int sw  = p.length>3?parseInt(p[3],vars):16;
                    int sh  = p.length>4?parseInt(p[4],vars):16;
                    gameEngine.createSprite(sid, sx, sy, sw, sh);
                    break;
                }

                case OP_SPRITEIMG: {
                    if (gameEngine == null) break;
                    gameEngine.setSpriteImage(parseInt(in.a, vars), resolveStr(in.b, vars));
                    break;
                }

                case OP_SPRITECOLOR: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.b, ' ');
                    gameEngine.setSpriteColor(parseInt(in.a, vars),
                        p.length>0?parseInt(p[0],vars):0,
                        p.length>1?parseInt(p[1],vars):0,
                        p.length>2?parseInt(p[2],vars):0);
                    break;
                }

                case OP_SPRITEMOVE: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.b, ' ');
                    gameEngine.moveSprite(parseInt(in.a, vars),
                        p.length>0?parseInt(p[0],vars):0,
                        p.length>1?parseInt(p[1],vars):0);
                    break;
                }

                case OP_SPRITEGETX:
                    vars.put(in.a, gameEngine != null
                        ? String.valueOf(gameEngine.getSpriteX(parseInt(in.b, vars))) : "0");
                    break;

                case OP_SPRITEGETY:
                    vars.put(in.a, gameEngine != null
                        ? String.valueOf(gameEngine.getSpriteY(parseInt(in.b, vars))) : "0");
                    break;

                case OP_SPRITEVEL: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.b, ' ');
                    gameEngine.setSpriteVel(parseInt(in.a, vars),
                        p.length>0?parseInt(p[0],vars):0,
                        p.length>1?parseInt(p[1],vars):0);
                    break;
                }

                case OP_SPRITEGRAVITY:
                    if (gameEngine != null)
                        gameEngine.setSpriteGravity(parseInt(in.a, vars), parseInt(in.b, vars));
                    break;

                case OP_SPRITEBOX: {
                    // a=id  b="bx by bw bh"
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.b, ' ');
                    gameEngine.setSpriteBox(parseInt(in.a, vars),
                        p.length>0?parseInt(p[0],vars):0, p.length>1?parseInt(p[1],vars):0,
                        p.length>2?parseInt(p[2],vars):16, p.length>3?parseInt(p[3],vars):16);
                    break;
                }

                case OP_SPRITEHIT:
                    if (gameEngine != null) {
                        String[] p = JerMux.split(in.b, ' ');
                        int id1 = parseInt(p[0], vars);
                        int id2 = p.length>1?parseInt(p[1],vars):0;
                        vars.put(in.a, gameEngine.spritesCollide(id1, id2) ? "1" : "0");
                    } else {
                        vars.put(in.a, "0");
                    }
                    break;

                case OP_SPRITEDEL:
                    if (gameEngine != null) gameEngine.deleteSprite(parseInt(in.a, vars));
                    break;

                case OP_SPRITELAYER:
                    if (gameEngine != null)
                        gameEngine.setSpriteLayer(parseInt(in.a, vars), parseInt(in.b, vars));
                    break;

                case OP_SPRITEFLIP: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.b, ' ');
                    gameEngine.setSpriteFlip(parseInt(in.a, vars),
                        p.length>0 && parseInt(p[0],vars)!=0,
                        p.length>1 && parseInt(p[1],vars)!=0);
                    break;
                }

                case OP_SPRITEANIM: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length < 3) break;
                    int sid2 = parseInt(p[0], vars);
                    int fcnt = parseInt(p[1], vars);
                    int fdly = parseInt(p[2], vars);
                    int[] frames = new int[fcnt];
                    for (int fi = 0; fi < fcnt && fi + 3 < p.length; fi++)
                        frames[fi] = parseInt(p[fi+3], vars);
                    gameEngine.setSpriteAnim(sid2, frames, fdly);
                    break;
                }

                case OP_SPRITEPLAY:
                    if (gameEngine != null) gameEngine.playSpriteAnim(parseInt(in.a, vars)); break;

                case OP_SPRITESTOP:
                    if (gameEngine != null) gameEngine.stopSpriteAnim(parseInt(in.a, vars)); break;

                case OP_SPRITESHOW:
                    if (gameEngine != null) gameEngine.setSpriteVisible(parseInt(in.a, vars), true); break;

                case OP_SPRITEHIDE:
                    if (gameEngine != null) gameEngine.setSpriteVisible(parseInt(in.a, vars), false); break;

                case OP_SPRITETEXT: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.b, ' ');
                    String lbl  = p.length>0 ? resolveStr(p[0], vars) : "";
                    int    ox   = p.length>1 ? parseInt(p[1], vars) : 0;
                    int    oy   = p.length>2 ? parseInt(p[2], vars) : 0;
                    gameEngine.setSpriteLabel(parseInt(in.a, vars), lbl, ox, oy);
                    break;
                }

                // ==========================================
                // v1.5 Game Loop
                // ==========================================

                case OP_GAMEMODE: {
                    String mode = resolveStr(in.a, vars);
                    if (gameEngine != null) {
                        if (mode.equals("on"))   gameEngine.setActive(true);
                        else if (mode.equals("off")) gameEngine.setActive(false);
                        else if (mode.equals("auto")) gameEngine.setActive(gameEngine.isAvailable());
                    }
                    break;
                }

                case OP_FRAMERATE:
                    if (gameEngine != null)
                        gameEngine.setTargetFPS(parseInt(in.a, vars));
                    break;

                case OP_GAMELOOP:
                    if (gameEngine != null)
                        gameEngine.setLoopFunction(resolveStr(in.a, vars));
                    break;

                // ==========================================
                // v1.5 Input
                // ==========================================

                case OP_GAMEKEY:
                    vars.put(in.a, gameEngine != null
                        ? String.valueOf(gameEngine.getCurrentKey()) : "0");
                    break;

                case OP_GAMEKEYPRESSED:
                    vars.put(in.a, gameEngine != null
                        ? String.valueOf(gameEngine.isKeyJustPressed()) : "0");
                    break;

                case OP_GAMEKEYRELEASED:
                    vars.put(in.a, gameEngine != null
                        ? String.valueOf(gameEngine.isKeyJustReleased()) : "0");
                    break;

                case OP_GAMETOUCH: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (gameEngine != null && p.length >= 2) {
                        vars.put(p[0], String.valueOf(gameEngine.getTouchX()));
                        vars.put(p[1], String.valueOf(gameEngine.getTouchY()));
                    }
                    break;
                }

                case OP_GAMETOUCHTAP: {
                    String[] p = JerMux.split(in.a, ' ');
                    if (gameEngine != null && p.length >= 2) {
                        vars.put(p[0], String.valueOf(gameEngine.getTapX()));
                        vars.put(p[1], String.valueOf(gameEngine.getTapY()));
                    }
                    break;
                }

                // ==========================================
                // v1.5 Camera
                // ==========================================

                case OP_CAMERA: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    gameEngine.setCamera(
                        p.length>0?parseInt(p[0],vars):0,
                        p.length>1?parseInt(p[1],vars):0);
                    break;
                }

                case OP_CAMERAFOLLOW:
                    if (gameEngine != null) gameEngine.cameraFollow(parseInt(in.a, vars)); break;

                case OP_CAMERABOUNDS: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    gameEngine.setCameraBounds(
                        p.length>0?parseInt(p[0],vars):0, p.length>1?parseInt(p[1],vars):0,
                        p.length>2?parseInt(p[2],vars):9999, p.length>3?parseInt(p[3],vars):9999);
                    break;
                }

                case OP_SHAKE: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    gameEngine.shake(
                        p.length>0?parseInt(p[0],vars):200,
                        p.length>1?parseInt(p[1],vars):3);
                    break;
                }

                // ==========================================
                // v1.5 Tilemap
                // ==========================================

                case OP_TILEMAP: {
                    // a="id tilesize arrname w h"
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    if (p.length < 5) break;
                    int mapId    = parseInt(p[0], vars);
                    int tileSize = parseInt(p[1], vars);
                    String arrName = p[2];
                    int mapW = parseInt(p[3], vars);
                    int mapH = parseInt(p[4], vars);
                    String[] tileArr = (String[]) arrays.get(arrName);
                    int[] tileData = new int[mapW * mapH];
                    if (tileArr != null) {
                        for (int ti = 0; ti < tileData.length && ti < tileArr.length; ti++)
                            tileData[ti] = Integer.parseInt(tileArr[ti]);
                    }
                    gameEngine.createTilemap(mapId, tileSize, tileData, mapW, mapH);
                    break;
                }

                case OP_TILEMAPIMG:
                    if (gameEngine != null)
                        gameEngine.setTilemapImage(parseInt(in.a, vars), resolveStr(in.b, vars));
                    break;

                case OP_TILECOLLIDE: {
                    if (gameEngine == null) { vars.put(in.a, "0"); break; }
                    String[] p = JerMux.split(in.b, ' ');
                    int mapId2  = p.length>0?parseInt(p[0],vars):0;
                    int sid3    = p.length>1?parseInt(p[1],vars):0;
                    vars.put(in.a, gameEngine.tileCollide(mapId2, sid3) ? "1" : "0");
                    break;
                }

                case OP_TILESGET: {
                    if (gameEngine == null) { vars.put(in.a, "0"); break; }
                    String[] p = JerMux.split(in.b, ' ');
                    int mapId3 = p.length>0?parseInt(p[0],vars):0;
                    int tx     = p.length>1?parseInt(p[1],vars):0;
                    int ty     = p.length>2?parseInt(p[2],vars):0;
                    vars.put(in.a, String.valueOf(gameEngine.getTile(mapId3, tx, ty)));
                    break;
                }

                case OP_TILESET: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    int mapId4 = p.length>0?parseInt(p[0],vars):0;
                    int tx2    = p.length>1?parseInt(p[1],vars):0;
                    int ty2    = p.length>2?parseInt(p[2],vars):0;
                    int tnum   = parseInt(in.b, vars);
                    gameEngine.setTile(mapId4, tx2, ty2, tnum);
                    break;
                }

                // ==========================================
                // v1.5 Particles
                // ==========================================

                case OP_PARTICLES: {
                    if (gameEngine == null) break;
                    String[] p = JerMux.split(in.a, ' ');
                    int px2  = p.length>0?parseInt(p[0],vars):0;
                    int py2  = p.length>1?parseInt(p[1],vars):0;
                    int pcnt = p.length>2?parseInt(p[2],vars):10;
                    int pvx  = p.length>3?parseInt(p[3],vars):0;
                    int pvy  = p.length>4?parseInt(p[4],vars):0;
                    // color packed as r*65536+g*256+b or css-like "r,g,b" in in.b
                    int pcolor = parseColor(resolveStr(in.b, vars));
                    int plife  = 500; // default 500ms — override with 7th arg in future
                    gameEngine.emitParticles(px2, py2, pcnt, pvx, pvy, pcolor, plife);
                    break;
                }

                // ==========================================
                // v1.5 Channel Audio
                // ==========================================

                case OP_SOUNDPLAY: {
                    int ch = parseInt(in.a, vars);
                    if (gameEngine != null) gameEngine.soundPlay(ch, resolveStr(in.b, vars), false);
                    break;
                }

                case OP_SOUNDLOOP: {
                    int ch = parseInt(in.a, vars);
                    if (gameEngine != null) gameEngine.soundPlay(ch, resolveStr(in.b, vars), true);
                    break;
                }

                case OP_SOUNDSTOP:
                    if (gameEngine != null) gameEngine.soundStop(parseInt(in.a, vars));
                    break;

                case OP_SOUNDVOLUME: {
                    int ch = parseInt(in.a, vars);
                    if (gameEngine != null) gameEngine.soundVolume(ch, parseInt(in.b, vars));
                    break;
                }

                case OP_MUSICPLAY:
                    if (gameEngine != null) gameEngine.musicPlay(resolveStr(in.a, vars));
                    break;

                case OP_MUSICSTOP:
                    if (gameEngine != null) gameEngine.musicStop();
                    break;

                case OP_MUSICVOLUME:
                    if (gameEngine != null) gameEngine.musicVolume(parseInt(in.a, vars));
                    break;

                // ==========================================
                // v1.5 Debug / Profiler
                // ==========================================

                case OP_GETFPS:
                    vars.put(in.a, gameEngine != null
                        ? String.valueOf(gameEngine.getCurrentFPS()) : "0");
                    break;

                case OP_GETSTEPS:
                    vars.put(in.a, String.valueOf(stepCounter));
                    break;

                case OP_FRAMEWARN: {
                    int thresh = parseInt(in.a, vars);
                    if (stepCounter > thresh)
                        out.append("[WARN] Frame step budget exceeded: " + stepCounter + " > " + thresh + "\n");
                    break;
                }

                case OP_PROFILESTART:
                    profileStart = System.currentTimeMillis();
                    break;

                case OP_PROFILEEND:
                    vars.put(in.a, String.valueOf(System.currentTimeMillis() - profileStart));
                    break;

                case OP_GAMEMODECHECK:
                    vars.put(in.a, (gameEngine != null && gameEngine.isAvailable()) ? "1" : "0");
                    break;

                // ==========================================
                // v1.6 Enhanced Canvas
                // ==========================================

                case OP_CANVASCREATE:
                    // canvas create — switch to graphical mode (alias for canvas on)
                    if (canvasRef != null) canvasRef.setVisible(true);
                    break;

                case OP_CANVASSHOW:
                    if (canvasRef != null) canvasRef.setVisible(true);
                    break;

                case OP_CANVASCLEAR:
                    if (canvasRef != null) canvasRef.clearScreen();
                    break;

                case OP_CANVASOFF:
                    if (canvasRef != null) canvasRef.setVisible(false);
                    if (gameEngine != null) gameEngine.setActive(false);
                    break;

                case OP_COLOR: {
                    // color r g b
                    String[] cv = splitStr(in.a, " ");
                    if (cv.length >= 3 && canvasRef != null) {
                        int cR = parseInt(cv[0],vars);
                        int cG = parseInt(cv[1],vars);
                        int cB = parseInt(cv[2],vars);
                        canvasRef.setColor(cR, cG, cB);
                        vars.put("_color", String.valueOf(((cR & 0xFF) << 16) | ((cG & 0xFF) << 8) | (cB & 0xFF)));
                    }
                    break;
                }

                case OP_PIXEL: {
                    // pixel x y
                    String[] pv = splitStr(in.a, " ");
                    if (pv.length >= 2 && canvasRef != null)
                        canvasRef.drawPixelC(parseInt(pv[0],vars), parseInt(pv[1],vars));
                    break;
                }

                case OP_LINE: {
                    // line x1 y1 x2 y2
                    String[] lv = splitStr(in.a, " ");
                    if (lv.length >= 4 && canvasRef != null)
                        canvasRef.drawLineC(parseInt(lv[0],vars), parseInt(lv[1],vars),
                                            parseInt(lv[2],vars), parseInt(lv[3],vars));
                    break;
                }

                case OP_RECT: {
                    // rect x y w h
                    String[] rv = splitStr(in.a, " ");
                    if (rv.length >= 4 && canvasRef != null)
                        canvasRef.drawRectC(parseInt(rv[0],vars), parseInt(rv[1],vars),
                                            parseInt(rv[2],vars), parseInt(rv[3],vars));
                    break;
                }

                case OP_FILLCIRC2: {
                    // fillcircle x y r (v1.6 alias)
                    String[] fcv = splitStr(in.a, " ");
                    if (fcv.length >= 3 && canvasRef != null)
                        canvasRef.fillCircleC(parseInt(fcv[0],vars), parseInt(fcv[1],vars), parseInt(fcv[2],vars));
                    break;
                }

                case OP_TEXT: {
                    // text "str" x y
                    if (canvasRef != null) {
                        String[] tv = splitStr(in.a, " ", 3);
                        if (tv.length >= 3) {
                            int tx = parseInt(tv[1], vars);
                            int ty = parseInt(tv[2], vars);
                            canvasRef.drawTextC(tx, ty, resolveStr(tv[0], vars));
                        }
                    }
                    break;
                }

                case OP_CANVASREFRESH:
                    if (canvasRef != null) canvasRef.refresh();
                    break;

                case OP_SETALPHA: {
                    int alpha = parseInt(in.a, vars);
                    if (canvasRef != null) canvasRef.setAlpha(alpha);
                    break;
                }

                case OP_LINEWIDTH: {
                    int lw = parseInt(in.a, vars);
                    if (canvasRef != null) canvasRef.setLineWidth(lw);
                    break;
                }

                case OP_SCREENW:
                    vars.put(in.a, canvasRef != null ? String.valueOf(canvasRef.getwidth()) : "240");
                    break;

                // ==========================================
                // v1.6 Movement System
                // ==========================================

                case OP_SETMOV: {
                    // setmov id "type"
                    int smId = parseInt(in.a, vars);
                    String smType = resolveStr(in.b, vars);
                    if (gameEngine != null) gameEngine.setSpriteMovementType(smId, smType);
                    break;
                }

                case OP_SETSPEED: {
                    int ssId = parseInt(in.a, vars);
                    int ssSpeed = parseInt(in.b, vars);
                    if (gameEngine != null) gameEngine.setSpriteSpeed(ssId, ssSpeed);
                    break;
                }

                case OP_SETGRAV2: {
                    int sgId = parseInt(in.a, vars);
                    int sgGrav = parseInt(in.b, vars);
                    if (gameEngine != null) gameEngine.setSpriteGravity(sgId, sgGrav);
                    break;
                }

                case OP_BOUNCE: {
                    String[] bv = splitStr(in.a, " ");
                    if (bv.length >= 2 && gameEngine != null)
                        gameEngine.setSpriteBounce(parseInt(bv[0],vars), parseInt(bv[1],vars) != 0);
                    break;
                }

                case OP_WRAP: {
                    String[] wv = splitStr(in.a, " ");
                    if (wv.length >= 2 && gameEngine != null)
                        gameEngine.setSpriteWrap(parseInt(wv[0],vars), parseInt(wv[1],vars) != 0);
                    break;
                }

                case OP_SETPOS: {
                    String[] spv = splitStr(in.a, " ");
                    if (spv.length >= 3 && gameEngine != null)
                        gameEngine.moveSprite(parseInt(spv[0],vars), parseInt(spv[1],vars), parseInt(spv[2],vars));
                    break;
                }

                case OP_SETVEL: {
                    String[] svv = splitStr(in.a, " ");
                    if (svv.length >= 3 && gameEngine != null)
                        gameEngine.setSpriteVel(parseInt(svv[0],vars), parseInt(svv[1],vars), parseInt(svv[2],vars));
                    break;
                }

                case OP_SPRITEGROUP: {
                    int sgpId = parseInt(in.a, vars);
                    int sgpGrp = parseInt(in.b, vars);
                    if (gameEngine != null) gameEngine.setSpriteGroup(sgpId, sgpGrp);
                    break;
                }

                case OP_SPRITECOLLGROUP: {
                    String[] scgv = splitStr(in.a, " ");
                    if (scgv.length >= 2) {
                        boolean hit = gameEngine != null && gameEngine.groupCollide(parseInt(scgv[0],vars), parseInt(scgv[1],vars));
                        vars.put(in.b, hit ? "1" : "0");
                    }
                    break;
                }

                case OP_SPRITEFADE: {
                    int sfId = parseInt(in.a, vars);
                    int sfAlpha = parseInt(in.b, vars);
                    if (gameEngine != null) gameEngine.setSpriteAlpha(sfId, sfAlpha);
                    break;
                }

                case OP_SPRITETINT: {
                    String[] stv = splitStr(in.a, " ");
                    if (stv.length >= 4 && gameEngine != null)
                        gameEngine.setSpriteTint(parseInt(stv[0],vars), parseInt(stv[1],vars),
                                                  parseInt(stv[2],vars), parseInt(stv[3],vars));
                    break;
                }

                case OP_SPRITESCALE: {
                    String[] sscv = splitStr(in.a, " ");
                    if (sscv.length >= 3 && gameEngine != null)
                        gameEngine.setSpriteScale(parseInt(sscv[0],vars), parseInt(sscv[1],vars), parseInt(sscv[2],vars));
                    break;
                }

                case OP_SPRITEROTATE: {
                    int srId = parseInt(in.a, vars);
                    int srAng = parseInt(in.b, vars);
                    if (gameEngine != null) gameEngine.setSpriteRotation(srId, srAng);
                    break;
                }

                // ==========================================
                // v1.6 UI / Vibrate / Flash
                // ==========================================

                case OP_UIVIBRATE: {
                    // ui_vibrate ms — display manager vibrate
                    int vms = parseInt(in.a, vars);
                    try {
                        // Display.vibrate() is available in MIDP 2.0
                        // canvasRef can provide display reference
                    } catch (Exception e) {}
                    break;
                }

                case OP_UIFLASH: {
                    int fms = parseInt(in.a, vars);
                    // screen flash effect
                    if (canvasRef != null) canvasRef.flashScreen(fms);
                    break;
                }

                case OP_UIAPPTITLE:
                    // No-op on J2ME (no window title API) — stored for compat
                    break;

                // ==========================================
                // v1.6 Alchemy Integration
                // ==========================================

                case OP_USE: {
                    // use "libname.eh" / "libname.so" — v2.2: actually loads
                    // the real file instead of just string-matching the name.
                    String libName2 = resolveStr(in.a, vars);
                    if (libName2.equals("canvas.eh") || libName2.equals("canvas") ||
                        libName2.equals("graphics.eh") || libName2.equals("image.eh")) {
                        canvasLibraryUsed = true;
                        if (gameEngine != null) gameEngine.setActive(true);
                    }
                    if (vfs != null) {
                        try {
                            if (libName2.endsWith(".so")) {
                                loadSOFile(libName2, out);
                            } else {
                                // default to .eh for bare names and canvas/graphics/image
                                loadEHFile(libName2, vars, out, 0);
                            }
                        } catch (Exception e) {
                            out.append("[WARN] use: ").append(e.getMessage()).append('\n');
                        }
                    }
                    break;
                }

                case OP_LOADLIBRARY: {
                    // loadlibrary "libname.so" resultvar
                    String rawLib = resolveStr(in.a, vars);
                    String desc = null;
                    try {
                        desc = loadSOFile(rawLib, out);
                    } catch (Exception e) {
                        out.append("[ERR] loadlibrary: ").append(e.getMessage()).append('\n');
                    }
                    vars.put(in.b, desc != null ? ("LIB:" + canonicalSoName(rawLib)) : "ERR");
                    break;
                }

                case OP_LIBINFO: {
                    // libinfo libvar resultvar — resultvar = "soname=...; N symbols"
                    // or the resolved .eh constant count, whichever was loaded.
                    String libHandle = getVar(in.a, vars);
                    String canon = libHandle.startsWith("LIB:") ? libHandle.substring(4) : libHandle;
                    String info = (String) loadedSoLibs.get(canon);
                    if (info == null) info = (String) loadedSoLibs.get(canonicalSoName(canon));
                    if (info == null) info = "not loaded";
                    vars.put(in.b, info);
                    break;
                }

                case OP_SYSTIME2:
                    vars.put(in.a, String.valueOf(System.currentTimeMillis()));
                    break;

                case OP_SLEEP2: {
                    int sleepMs = parseInt(in.a, vars);
                    try { Thread.sleep(Math.min(sleepMs, 5000)); } catch (Exception e) {}
                    break;
                }

                case OP_RND2: {
                    int rndMax = parseInt(in.a, vars);
                    vars.put(in.b, String.valueOf(nextRand(rndMax <= 0 ? 1 : rndMax)));
                    break;
                }

                case OP_RANDSEED:
                    randSeed = (long) parseInt(in.a, vars);
                    break;

                case OP_NETWORKAVAIL:
                    vars.put(in.a, "1"); // assume available; actual check at network call time
                    break;

                case OP_CAMERAZOOM: {
                    int czLevel = parseInt(in.a, vars);
                    if (gameEngine != null) gameEngine.setCameraZoom(czLevel);
                    break;
                }

                case OP_CAMERASMOOTH: {
                    int csSpeed = parseInt(in.a, vars);
                    if (gameEngine != null) gameEngine.setCameraSmooth(csSpeed);
                    break;
                }

                case OP_CAMERADEADZONE: {
                    String[] dz = splitStr(in.a, " ");
                    if (dz.length >= 4 && gameEngine != null)
                        gameEngine.setCameraDeadZone(parseInt(dz[0],vars), parseInt(dz[1],vars),
                                                      parseInt(dz[2],vars), parseInt(dz[3],vars));
                    break;
                }

                case OP_CAMERAFLASH: {
                    String[] cf = splitStr(in.a, " ");
                    if (cf.length >= 4 && canvasRef != null)
                        canvasRef.flashColor(parseInt(cf[0],vars), parseInt(cf[1],vars),
                                             parseInt(cf[2],vars), parseInt(cf[3],vars));
                    break;
                }

                case OP_PARTICLECREATE: {
                    // particlecreate id x y
                    String[] pcv = splitStr(in.a, " ");
                    if (pcv.length >= 3 && gameEngine != null)
                        gameEngine.createEmitter(parseInt(pcv[0],vars), parseInt(pcv[1],vars), parseInt(pcv[2],vars));
                    break;
                }

                case OP_PARTICLERATE: {
                    int prId = parseInt(in.a, vars);
                    int prRate = parseInt(in.b, vars);
                    if (gameEngine != null) gameEngine.setEmitterRate(prId, prRate);
                    break;
                }

                case OP_PARTICLELIFE: {
                    String[] plv = splitStr(in.a, " ");
                    if (plv.length >= 3 && gameEngine != null)
                        gameEngine.setEmitterLife(parseInt(plv[0],vars), parseInt(plv[1],vars), parseInt(plv[2],vars));
                    break;
                }

                case OP_PARTICLESTART: {
                    if (gameEngine != null) gameEngine.startEmitter(parseInt(in.a, vars));
                    break;
                }

                case OP_PARTICLESTOP: {
                    if (gameEngine != null) gameEngine.stopEmitter(parseInt(in.a, vars));
                    break;
                }

                // ==========================================
                // v1.6.1 Canvas.eh API + Exit Menu
                // ==========================================

                case OP_CANVASEXITMENU: {
                    // Auto exit-menu: check if # / 0 / Back pressed → return to terminal
                    if (canvasRef != null) {
                        int exitKey = canvasRef.getkey(); // non-blocking
                        if (exitKey == 35 || exitKey == '#' ||  // KEY_HASH
                            exitKey == 48 || exitKey == '0' ||  // KEY_0
                            exitKey == -8 || exitKey == -11) {  // KEY_BACK / soft-back
                            if (gameEngine != null) gameEngine.setActive(false);
                            canvasRef.goBack();
                            out.append("\n[EXIT] Back to terminal\n");
                            ip = ins.size(); continue;
                        }
                    }
                    break;
                }

                case OP_CANVASBACK: {
                    // canvas.back() / Canvas.back() — explicit exit to terminal
                    if (gameEngine != null) gameEngine.setActive(false);
                    if (canvasRef != null)  canvasRef.goBack();
                    ip = ins.size(); continue;
                }

                case OP_CANVAS_READKEY: {
                    // canvas.read_key r — blocking key read (same as waitkey)
                    int rkResult = 0;
                    if (canvasRef != null) rkResult = canvasRef.waitkey();
                    vars.put(in.a, String.valueOf(rkResult));
                    break;
                }

                case OP_CANVAS_ACTCODE: {
                    // canvas.action_code r key — map raw key to named action constant
                    int rawKey = parseInt(in.b, vars);
                    int action;
                    switch (rawKey) {
                        case -1:  action = 1;  break; // UP
                        case -2:  action = 6;  break; // DOWN
                        case -3:  action = 2;  break; // LEFT
                        case -4:  action = 5;  break; // RIGHT
                        case -5:  action = 8;  break; // FIRE
                        case -8:  action = -8; break; // BACK
                        default:  action = rawKey; break;
                    }
                    vars.put(in.a, String.valueOf(action));
                    break;
                }

                case OP_CANVAS_HASPTR: {
                    // canvas.has_ptr_events r — always return 1 on MIDP 2.0
                    vars.put(in.a, "1");
                    break;
                }

                case OP_IMGLOAD: {
                    // image_from_file r "path" — v2.2: actually decode the
                    // file (PNG/JPEG via the platform, GIF via
                    // GifDecoderJ2ME) instead of just remembering its path.
                    // On failure (missing file, undecodable format) r is
                    // set to "" so scripts can check it with isnull/strlen
                    // rather than the program silently drawing nothing
                    // later with no way to detect why.
                    String imgPath = resolveStr(in.b, vars);
                    String handle  = "";
                    if (vfs != null && imgPath != null && imgPath.length() > 0) {
                        byte[] data = vfs.readImageBytes(imgPath);
                        if (data != null) {
                            ImageAssetJ2ME asset = ImageAssetJ2ME.load(data);
                            if (asset != null) {
                                handle = "img#" + (nextImageHandleId++);
                                imageHandles.put(handle, asset);
                                imageFrameCursor.put(handle, new Integer(0));
                                imageNextTickAt.put(handle,
                                    new Long(System.currentTimeMillis() + asset.getDelay(0)));
                            }
                        }
                    }
                    vars.put(in.a, handle);
                    break;
                }

                case OP_IMGCREATE: {
                    // new_image r w h — create a blank transparent image
                    // handle. There's no paint-into-image primitive yet
                    // (documented limitation, not faked), so this is
                    // mainly useful as a safe drawimage target today.
                    String[] imsz = splitStr(in.b, " ");
                    String handle = "";
                    if (imsz.length >= 2) {
                        int iw = parseInt(imsz[0], vars);
                        int ih = parseInt(imsz[1], vars);
                        ImageAssetJ2ME asset = ImageAssetJ2ME.blank(iw, ih);
                        handle = "img#" + (nextImageHandleId++);
                        imageHandles.put(handle, asset);
                        imageFrameCursor.put(handle, new Integer(0));
                    }
                    vars.put(in.a, handle);
                    break;
                }

                case OP_IMGDRAW: {
                    // drawimage imgvar x y — blit a decoded image handle.
                    // Animated (GIF) handles auto-advance their own frame
                    // here each time they're drawn, exactly like sprite
                    // images do in the game engine, so a plain canvas
                    // script that calls drawimage once per loop iteration
                    // gets correct GIF playback for free.
                    String[] imd = splitStr(in.b, " ");
                    if (imd.length >= 2 && canvasRef != null) {
                        String handle = resolveStr(in.a, vars);
                        ImageAssetJ2ME asset = (ImageAssetJ2ME) imageHandles.get(handle);
                        if (asset != null) {
                            int ix = parseInt(imd[0], vars);
                            int iy = parseInt(imd[1], vars);
                            int frame = 0;
                            if (asset.animated) {
                                frame = advanceImageHandleFrame(handle, asset);
                            }
                            canvasRef.drawImageRGB(asset.getFrameRGB(frame),
                                asset.width, asset.height, ix, iy, false, 255);
                        }
                    }
                    break;
                }

                case OP_IMGWIDTH: {
                    ImageAssetJ2ME asset = (ImageAssetJ2ME) imageHandles.get(resolveStr(in.b, vars));
                    vars.put(in.a, String.valueOf(asset != null ? asset.width : 0));
                    break;
                }

                case OP_IMGHEIGHT: {
                    ImageAssetJ2ME asset = (ImageAssetJ2ME) imageHandles.get(resolveStr(in.b, vars));
                    vars.put(in.a, String.valueOf(asset != null ? asset.height : 0));
                    break;
                }

                case OP_IMGFRAMES: {
                    ImageAssetJ2ME asset = (ImageAssetJ2ME) imageHandles.get(resolveStr(in.b, vars));
                    vars.put(in.a, String.valueOf(asset != null ? asset.frameCount : 0));
                    break;
                }

                case OP_IMGISANIM: {
                    ImageAssetJ2ME asset = (ImageAssetJ2ME) imageHandles.get(resolveStr(in.b, vars));
                    vars.put(in.a, (asset != null && asset.animated) ? "1" : "0");
                    break;
                }

                case OP_IMGSETFRAME: {
                    // image_set_frame img n — manually select a GIF frame
                    // (e.g. for a sprite-sheet-style GIF driven by game
                    // logic instead of its own embedded delays).
                    String handle = resolveStr(in.a, vars);
                    ImageAssetJ2ME asset = (ImageAssetJ2ME) imageHandles.get(handle);
                    if (asset != null && asset.frameCount > 0) {
                        int n = parseInt(in.b, vars);
                        if (n < 0) n = 0;
                        n = n % asset.frameCount;
                        imageFrameCursor.put(handle, new Integer(n));
                    }
                    break;
                }

                case OP_FONTSTYLE: {
                    // fontstyle face style size
                    // JermerCanvas uses a fixed 5x7 bitmap font with no runtime
                    // font-switching API. This opcode is accepted but is a no-op
                    // on this canvas implementation. Font constants are still
                    // useful for Alchemy OS compatibility and future extension.
                    break;
                }

                case OP_STRWIDTH: {
                    // strwidth r "text" [font]
                    // JermerCanvas bitmap font: each char = 5px + 1px spacing = 6px
                    String[] swp = splitStr(in.b, " ", 2);
                    String swText = resolveStr(swp[0], vars);
                    int swResult = swText.length() * 6;
                    vars.put(in.a, String.valueOf(swResult));
                    break;
                }

                case OP_FONTHEIGHT: {
                    // fontheight r [font]
                    // JermerCanvas bitmap font: 7px tall
                    vars.put(in.a, "7");
                    break;
                }

                case OP_FILLTRIAGLE: {
                    // filltriangle x1 y1 x2 y2 x3 y3
                    // JermerCanvas.fillTriangle takes (x1,y1,x2,y2,x3,y3,color)
                    // We use the color already set on the canvas via OP_COLOR/OP_SETCOLOR.
                    // We store it ourselves in the vars map under "_color" when set.
                    String[] ftv = splitStr(in.a, " ");
                    if (ftv.length >= 6 && canvasRef != null) {
                        String colorStr = (String) vars.get("_color");
                        int ftColor = (colorStr != null) ? parseInt(colorStr, vars) : 0x00FF00;
                        canvasRef.fillTriangle(
                            parseInt(ftv[0],vars), parseInt(ftv[1],vars),
                            parseInt(ftv[2],vars), parseInt(ftv[3],vars),
                            parseInt(ftv[4],vars), parseInt(ftv[5],vars),
                            ftColor);
                    }
                    break;
                }

                case OP_DRAWROUNDRECT: {
                    // drawroundrect x y w h arcw arch
                    // JermerCanvas has no native rounded-rect — degrade to drawRect.
                    String[] drrv = splitStr(in.a, " ");
                    if (drrv.length >= 4 && canvasRef != null)
                        canvasRef.drawRectC(parseInt(drrv[0],vars), parseInt(drrv[1],vars),
                                            parseInt(drrv[2],vars), parseInt(drrv[3],vars));
                    break;
                }

                case OP_FILLROUNDRECT2: {
                    // fillroundrect x y w h arcw arch
                    // JermerCanvas has no native rounded-rect — degrade to fillRect.
                    String[] frrv = splitStr(in.a, " ");
                    if (frrv.length >= 4 && canvasRef != null)
                        canvasRef.fillRectC(parseInt(frrv[0],vars), parseInt(frrv[1],vars),
                                            parseInt(frrv[2],vars), parseInt(frrv[3],vars));
                    break;
                }

                case OP_MSGBOX2: {
                    // msgbox "title" "text" — draw a simple dialog and wait for key
                    String mbTitle = resolveStr(in.a, vars);
                    String mbText  = resolveStr(in.b, vars);
                    if (canvasRef != null) {
                        int mbW = canvasRef.getwidth();
                        int mbH = canvasRef.getheight();
                        int bx = 10, by = mbH/2 - 20, bw = mbW - 20, bh = 40;
                        canvasRef.fillRect(bx, by, bw, bh, 0x222222);
                        canvasRef.drawRect(bx, by, bw, bh, 0xFFFFFF);
                        canvasRef.drawText(bx + 4, by + 4,  mbTitle, 0xFFFF00);
                        canvasRef.drawText(bx + 4, by + 14, mbText,  0xFFFFFF);
                        canvasRef.drawText(bx + 4, by + 28, "Press any key", 0x888888);
                        canvasRef.refresh();
                        canvasRef.waitkey();
                    }
                    break;
                }

                case OP_LISTBOX2: {
                    // listbox r item0 item1 ... — simple scrolling list
                    String[] lbItems = splitStr(in.b, " ");
                    int lbSel = 0;
                    if (canvasRef != null && lbItems.length > 0) {
                        boolean lbDone = false;
                        while (!lbDone) {
                            int lbW = canvasRef.getwidth();
                            int lbH = canvasRef.getheight();
                            canvasRef.fillRect(0, 0, lbW, lbH, 0x111111);
                            canvasRef.drawText(2, 2, "Select:", 0xFFFF00);
                            for (int li2 = 0; li2 < lbItems.length; li2++) {
                                int ly = 12 + li2 * 10;
                                int itemColor = (li2 == lbSel) ? 0x000000 : 0xCCCCCC;
                                int bgC = (li2 == lbSel) ? 0x0088FF : 0x111111;
                                canvasRef.fillRect(2, ly - 1, lbW - 4, 9, bgC);
                                canvasRef.drawText(4, ly, resolveStr(lbItems[li2], vars), itemColor);
                            }
                            canvasRef.refresh();
                            int lbKey = canvasRef.waitkey();
                            // Key mapping: game-engine mapped codes (negative) or raw LCDUI codes
                            // UP:   game=-1, raw LCDUI UP key varies by device (-1 or negative)
                            // DOWN: game=-2
                            // FIRE: game=-5, or key 5 (53), or # (35), or 0 (48)
                            if (lbKey == -1 || lbKey == -3) {
                                // UP or LEFT
                                if (lbSel > 0) lbSel--;
                            } else if (lbKey == -2 || lbKey == -4) {
                                // DOWN or RIGHT
                                if (lbSel < lbItems.length - 1) lbSel++;
                            } else if (lbKey == -5 || lbKey == 35 || lbKey == 53 || lbKey == 48) {
                                // FIRE or # or 5 or 0 → confirm selection
                                lbDone = true;
                            }
                        }
                    }
                    vars.put(in.a, String.valueOf(lbSel));
                    break;
                }

                case OP_EDITBOX2: {
                    // editbox r "prompt" "default"
                    // On J2ME feature phones without a MIDP TextBox here, we return
                    // the default value immediately (TextBox requires Display switch).
                    // Full implementation would need to push a TextBox to Display.
                    String[] ebp = splitStr(in.b, " ", 2);
                    String ebDefault = (ebp.length > 1) ? resolveStr(ebp[1], vars) : "";
                    vars.put(in.a, ebDefault);
                    break;
                }

                case OP_SYSTITLE: {
                    // systitle "title" — JermerCanvas is a raw pixel buffer canvas;
                    // it has no window title API. Accepted but no-op on this platform.
                    break;
                }

                case OP_SCREENBRIGHT: {
                    // screenbright level — screen brightness 0-100 (best-effort)
                    // No standard MIDP API, silently ignored on most devices
                    break;
                }

                // ==========================================
                // v2.0 New opcodes
                // ==========================================

                case OP_IMPORT: {
                    // import "libname.eh" — alias for use; same runtime behaviour
                    String impLib = resolveStr(in.a, vars);
                    if (impLib.equals("canvas.eh") || impLib.equals("canvas") ||
                        impLib.equals("graphics.eh") || impLib.equals("image.eh")) {
                        canvasLibraryUsed = true;
                        if (gameEngine != null) gameEngine.setActive(true);
                    }
                    if (vfs != null) {
                        try {
                            if (impLib.endsWith(".so")) {
                                loadSOFile(impLib, out);
                            } else {
                                loadEHFile(impLib, vars, out, 0);
                            }
                        } catch (Exception e) {
                            out.append("[WARN] import: ").append(e.getMessage()).append('\n');
                        }
                    }
                    break;
                }

                case OP_NOP:
                    break; // no operation

                case OP_THROW: {
                    // throw "message" — raises an exception string
                    String throwMsg = resolveStr(in.a, vars);
                    throw new Exception("[THROW] " + throwMsg);
                }

                case OP_TRY:
                    // try — marker only; patchTryCatch() resolves catch/endtry ips
                    break;

                case OP_CATCH:
                    // catch varname — reached normally (no exception): skip to endtry
                    // This means a TRY block completed without throwing; jump past CATCH body.
                    // The catch ip is stored in in.b by patchTryCatch() at parse time.
                    if (in.b != null && in.b.length() > 0) {
                        try {
                            int endTryIp = Integer.parseInt(in.b);
                            ip = endTryIp; continue;
                        } catch (NumberFormatException e2) {}
                    }
                    break;

                case OP_ENDTRY:
                    // endtry — no-op at runtime (control falls through)
                    break;

                case OP_LOCAL: {
                    // local <var> = <val>  — function-scoped variable
                    // Stored with __local__ prefix; cleared by OP_ENDFUNC
                    String lval = evalExprStr(in.b != null ? in.b : "0", vars);
                    vars.put("__local__" + in.a, lval);
                    vars.put(in.a, lval);
                    break;
                }

                case OP_LOCALCLEAR: {
                    // Clear all __local__ vars (called internally on endfunc)
                    Vector lkeys = new Vector();
                    Enumeration lke = vars.keys();
                    while (lke.hasMoreElements()) {
                        String k2 = (String) lke.nextElement();
                        if (k2.startsWith("__local__")) lkeys.addElement(k2);
                    }
                    for (int lki = 0; lki < lkeys.size(); lki++)
                        vars.remove(lkeys.elementAt(lki));
                    break;
                }

                case OP_FOREACH: {
                    // foreach <var> <array>
                    // in.a = loop variable name, in.b = array name
                    // Uses stack to track: ["FOREACH", arrayName, var, index, length]
                    String feArr = in.b;
                    String[] feData = (String[]) arrays.get(feArr);
                    if (feData == null || feData.length == 0) {
                        // Skip to matching endforeach
                        int depth2 = 1;
                        ip++;
                        while (ip < ins.size() && depth2 > 0) {
                            int op2 = ((Instruction) ins.elementAt(ip)).op;
                            if (op2 == OP_FOREACH)   depth2++;
                            if (op2 == OP_ENDFOREACH) depth2--;
                            if (depth2 > 0) ip++;
                        }
                        break;
                    }
                    // Push frame: marker, arrayName, varName, currentIndex, ipOfForeach
                    stack.addElement("__FOREACH__");
                    stack.addElement(feArr);
                    stack.addElement(in.a);
                    stack.addElement("0");
                    stack.addElement(String.valueOf(ip));
                    vars.put(in.a, feData[0]);
                    break;
                }

                case OP_ENDFOREACH: {
                    // Pop foreach frame and loop or exit
                    if (stack.size() >= 5) {
                        String feIpStr  = (String) stack.elementAt(stack.size()-1);
                        String feIdx    = (String) stack.elementAt(stack.size()-2);
                        String feVar2   = (String) stack.elementAt(stack.size()-3);
                        String feArrN   = (String) stack.elementAt(stack.size()-4);
                        String feMarker = (String) stack.elementAt(stack.size()-5);
                        if ("__FOREACH__".equals(feMarker)) {
                            int nextIdx = Integer.parseInt(feIdx) + 1;
                            String[] feData2 = (String[]) arrays.get(feArrN);
                            if (feData2 != null && nextIdx < feData2.length) {
                                // Update index and loop var, jump back
                                stack.setElementAt(String.valueOf(nextIdx), stack.size()-2);
                                vars.put(feVar2, feData2[nextIdx]);
                                ip = Integer.parseInt(feIpStr) + 1; // body start
                                continue;
                            } else {
                                // Done — pop frame
                                stack.removeElementAt(stack.size()-1);
                                stack.removeElementAt(stack.size()-1);
                                stack.removeElementAt(stack.size()-1);
                                stack.removeElementAt(stack.size()-1);
                                stack.removeElementAt(stack.size()-1);
                            }
                        }
                    }
                    break;
                }

                case OP_SWITCH: {
                    // switch <var> — push switch value onto stack
                    stack.addElement("__SWITCH__");
                    stack.addElement(resolveStr(in.a, vars));
                    break;
                }

                case OP_CASE: {
                    // case <val> — compare with switch value; if no match, skip to next case/endswitch
                    if (stack.size() >= 2) {
                        String sVal = (String) stack.elementAt(stack.size()-1);
                        String cVal = resolveStr(in.a, vars);
                        if (!sVal.equals(cVal)) {
                            // Skip forward to next OP_CASE or OP_ENDSWITCH at same depth
                            int depth3 = 0;
                            ip++;
                            while (ip < ins.size()) {
                                int op3 = ((Instruction) ins.elementAt(ip)).op;
                                if (op3 == OP_SWITCH)    depth3++;
                                if (op3 == OP_ENDSWITCH) { if (depth3 == 0) break; depth3--; }
                                if (op3 == OP_CASE && depth3 == 0) { ip--; break; }
                                ip++;
                            }
                        }
                        // If match: fall through and execute body until next case/endswitch
                    }
                    break;
                }

                case OP_ENDSWITCH: {
                    // Pop switch frame
                    if (stack.size() >= 2) {
                        String top2 = (String) stack.elementAt(stack.size()-2);
                        if ("__SWITCH__".equals(top2)) {
                            stack.removeElementAt(stack.size()-1);
                            stack.removeElementAt(stack.size()-1);
                        }
                    }
                    break;
                }

                case OP_INTERP: {
                    // interp r "template" — expand {varname} in template
                    String tmpl = resolveStr(in.b, vars);
                    vars.put(in.a, interpolate(tmpl, vars));
                    break;
                }

                case OP_STRFMT: {
                    // strfmt r "fmt" val — very simple format: replaces first {} with val
                    String[] sfp = splitStr(in.b, " ", 2);
                    if (sfp.length >= 2) {
                        String fmt2 = resolveStr(sfp[0], vars);
                        String val2 = resolveStr(sfp[1], vars);
                        int brace = fmt2.indexOf("{}");
                        if (brace >= 0)
                            fmt2 = fmt2.substring(0, brace) + val2 + fmt2.substring(brace + 2);
                        vars.put(in.a, fmt2);
                    }
                    break;
                }

                case OP_ISNULL: {
                    // isnull r var — r=1 if var is not set, r=0 if set
                    String isnullKey = in.b;
                    vars.put(in.a, vars.containsKey(isnullKey) ? "0" : "1");
                    break;
                }

                case OP_TYPEOF: {
                    // typeof r var — returns "int", "string", or "array"
                    String toKey = in.b;
                    if (arrays.containsKey(toKey)) {
                        vars.put(in.a, "array");
                    } else {
                        String toVal = (String) vars.get(toKey);
                        if (toVal == null) { vars.put(in.a, "null"); break; }
                        boolean isNum = true;
                        for (int ti2 = 0; ti2 < toVal.length(); ti2++) {
                            char tc = toVal.charAt(ti2);
                            if (ti2 == 0 && tc == '-') continue;
                            if (tc < '0' || tc > '9') { isNum = false; break; }
                        }
                        vars.put(in.a, isNum ? "int" : "string");
                    }
                    break;
                }

                // Unknown opcode — skip
            }

            ip++;
        }

        // Close any open file handles
        Enumeration fhKeys = fileHandles.keys();
        while (fhKeys.hasMoreElements()) {
            Object key = fhKeys.nextElement();
            ((FileHandle)fileHandles.get(key)).close();
        }

        if (maxSteps <= 0)
            out.append("[ERR] Max steps exceeded\n");

        // Persist final var state so callFunction() can read back frame changes
        lastVars = vars;

        return out.toString();
    }

    // ==========================================================
    // Parser
    // ==========================================================

    private Vector parseSource(String src) throws Exception {
        Vector ins = new Vector();
        String[] lines = splitLines(src);

        for (int li = 0; li < lines.length; li++) {
            String line = stripComment(lines[li]).trim();
            if (line.length() == 0) continue;

            if (line.startsWith(":")) {
                ins.addElement(new Instruction(OP_LABEL, line.substring(1).trim(), ""));
                continue;
            }

            String[] tok = tokenize(line);
            if (tok.length == 0) continue;
            String kw = tok[0].toLowerCase();

            // ---- v1.1 ------------------------------------
            if (kw.equals("print"))
                ins.addElement(new Instruction(OP_PRINT, arg(tok,1), ""));
            else if (kw.equals("println"))
                ins.addElement(new Instruction(OP_PRINTLN, arg(tok,1), ""));
            else if (kw.equals("printv"))
                ins.addElement(new Instruction(OP_PRINTV, req(tok,1,li,kw), ""));
            else if (kw.equals("set") || (kw.equals("let") && (tok.length < 4 || !tok[2].equals("=")))) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": let <var> <val>");
                ins.addElement(new Instruction(OP_LET, tok[1], tok[2]));
            }
            else if (kw.equals("add"))
                ins.addElement(new Instruction(OP_ADD, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("sub"))
                ins.addElement(new Instruction(OP_SUB, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("mul"))
                ins.addElement(new Instruction(OP_MUL, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("div"))
                ins.addElement(new Instruction(OP_DIV, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("if")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": if <v> <op> <v> \"<lbl>\"");
                ins.addElement(new Instruction(OP_IF, tok[1]+" "+tok[2]+" "+tok[3], stripQ(tok[4])));
            }
            else if (kw.equals("goto"))
                ins.addElement(new Instruction(OP_GOTO, stripQ(req(tok,1,li,kw)), ""));
            else if (kw.equals("input"))
                ins.addElement(new Instruction(OP_INPUT, req(tok,1,li,kw), ""));
            else if (kw.equals("end"))
                ins.addElement(new Instruction(OP_END, "", ""));

            // ---- v1.2 ------------------------------------
            else if (kw.equals("mod"))
                ins.addElement(new Instruction(OP_MOD, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("neg"))
                ins.addElement(new Instruction(OP_NEG, req(tok,1,li,kw), ""));
            else if (kw.equals("abs"))
                ins.addElement(new Instruction(OP_ABS, req(tok,1,li,kw), ""));
            else if (kw.equals("inc"))
                ins.addElement(new Instruction(OP_INC, req(tok,1,li,kw), ""));
            else if (kw.equals("dec"))
                ins.addElement(new Instruction(OP_DEC, req(tok,1,li,kw), ""));
            else if (kw.equals("rand"))
                ins.addElement(new Instruction(OP_RAND, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("strcat"))
                ins.addElement(new Instruction(OP_STRCAT, req(tok,1,li,kw), arg(tok,2)));
            else if (kw.equals("strlen"))
                ins.addElement(new Instruction(OP_STRLEN, req(tok,1,li,kw), arg(tok,2)));
            else if (kw.equals("strcmp")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": strcmp <r> <a> <b>");
                ins.addElement(new Instruction(OP_STRCMP, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("not"))
                ins.addElement(new Instruction(OP_NOT, req(tok,1,li,kw), ""));
            else if (kw.equals("max"))
                ins.addElement(new Instruction(OP_MAX, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("min"))
                ins.addElement(new Instruction(OP_MIN, req(tok,1,li,kw), req(tok,2,li,kw)));

            // ---- v1.3 Arrays -----------------------------
            else if (kw.equals("array"))
                ins.addElement(new Instruction(OP_ARRAY, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("setarr")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": setarr <arr> <i> <val>");
                ins.addElement(new Instruction(OP_SETARR, tok[1]+" "+tok[2], tok[3]));
            }
            else if (kw.equals("getarr")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": getarr <r> <arr> <i>");
                ins.addElement(new Instruction(OP_GETARR, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("arrlen"))
                ins.addElement(new Instruction(OP_ARRLEN, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("pusharr"))
                ins.addElement(new Instruction(OP_PUSHARR, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("poparr"))
                ins.addElement(new Instruction(OP_POPARR, req(tok,1,li,kw), req(tok,2,li,kw)));

            // ---- v1.3 Call/Return ------------------------
            else if (kw.equals("call"))
                ins.addElement(new Instruction(OP_CALL, stripQ(req(tok,1,li,kw)), ""));
            else if (kw.equals("push"))
                ins.addElement(new Instruction(OP_PUSH, req(tok,1,li,kw), ""));
            else if (kw.equals("pop"))
                ins.addElement(new Instruction(OP_POP, req(tok,1,li,kw), ""));

            // ---- v1.3 Strings ----------------------------
            else if (kw.equals("substr")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": substr <r> <s> <i> <len>");
                ins.addElement(new Instruction(OP_SUBSTR, tok[1], tok[2]+" "+tok[3]+" "+tok[4]));
            }
            else if (kw.equals("indexof")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": indexof <r> <s> <find>");
                ins.addElement(new Instruction(OP_INDEXOF, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("toupper"))
                ins.addElement(new Instruction(OP_TOUPPER, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("tolower"))
                ins.addElement(new Instruction(OP_TOLOWER, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("trim"))
                ins.addElement(new Instruction(OP_TRIM2, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("tostr"))
                ins.addElement(new Instruction(OP_TOSTR, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("toint"))
                ins.addElement(new Instruction(OP_TOINT, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("replace")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": replace <r> <s> <a> <b>");
                ins.addElement(new Instruction(OP_REPLACE, tok[1], tok[2]+" "+tok[3]+" "+tok[4]));
            }
            else if (kw.equals("split")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": split <r> <s> <d> <i>");
                ins.addElement(new Instruction(OP_SPLIT, tok[1], tok[2]+" "+tok[3]+" "+tok[4]));
            }
            else if (kw.equals("startswith"))
                ins.addElement(new Instruction(OP_STARTSWITH, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("endswith"))
                ins.addElement(new Instruction(OP_ENDSWITH, req(tok,1,li,kw), req(tok,2,li,kw)));

            // ---- v1.3 Math -------------------------------
            else if (kw.equals("pow")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": pow <r> <x> <n>");
                ins.addElement(new Instruction(OP_POW, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("sqrt"))
                ins.addElement(new Instruction(OP_SQRT, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("clamp")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": clamp <x> <min> <max>");
                ins.addElement(new Instruction(OP_CLAMP, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("sign"))
                ins.addElement(new Instruction(OP_SIGN, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("bitand")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": bitand <r> <a> <b>");
                ins.addElement(new Instruction(OP_BITAND, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("bitor")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": bitor <r> <a> <b>");
                ins.addElement(new Instruction(OP_BITOR, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("bitxor")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": bitxor <r> <a> <b>");
                ins.addElement(new Instruction(OP_BITXOR, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("bitnot"))
                ins.addElement(new Instruction(OP_BITNOT, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("shl")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": shl <r> <a> <n>");
                ins.addElement(new Instruction(OP_SHL, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("shr")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": shr <r> <a> <n>");
                ins.addElement(new Instruction(OP_SHR, tok[1], tok[2]+" "+tok[3]));
            }

            // ---- v1.3 System -----------------------------
            else if (kw.equals("gettime"))
                ins.addElement(new Instruction(OP_GETTIME, req(tok,1,li,kw), ""));
            else if (kw.equals("delay"))
                ins.addElement(new Instruction(OP_DELAY, req(tok,1,li,kw), ""));
            else if (kw.equals("assert")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": assert <v> <op> <v>");
                ins.addElement(new Instruction(OP_ASSERT, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }

            // ---- v1.3 Canvas -----------------------------
            else if (kw.equals("canvas"))
                ins.addElement(new Instruction(OP_CANVAS, arg(tok,1), ""));
            else if (kw.equals("setcolor")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": setcolor <r> <g> <b>");
                ins.addElement(new Instruction(OP_SETCOLOR, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("setbg")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": setbg <r> <g> <b>");
                ins.addElement(new Instruction(OP_SETBG, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("clearscreen") || kw.equals("cls"))
                ins.addElement(new Instruction(OP_CLEARSCR, "", ""));
            else if (kw.equals("drawrect")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": drawrect <x> <y> <w> <h>");
                ins.addElement(new Instruction(OP_DRAWRECT, tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4], ""));
            }
            else if (kw.equals("fillrect")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": fillrect <x> <y> <w> <h>");
                ins.addElement(new Instruction(OP_FILLRECT, tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4], ""));
            }
            else if (kw.equals("drawtext")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": drawtext <x> <y> <text>");
                ins.addElement(new Instruction(OP_DRAWTEXT, tok[1]+" "+tok[2], tok[3]));
            }
            else if (kw.equals("drawline")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": drawline <x1> <y1> <x2> <y2>");
                ins.addElement(new Instruction(OP_DRAWLINE, tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4], ""));
            }
            else if (kw.equals("setpixel")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": setpixel <x> <y>");
                ins.addElement(new Instruction(OP_SETPIXEL, tok[1]+" "+tok[2], ""));
            }
            else if (kw.equals("circle")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": circle <x> <y> <r>");
                ins.addElement(new Instruction(OP_CIRCLE, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("fillcircle")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": fillcircle <x> <y> <r>");
                ins.addElement(new Instruction(OP_FILLCIRCLE, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("refresh"))
                ins.addElement(new Instruction(OP_REFRESH, "", ""));
            else if (kw.equals("getwidth"))
                ins.addElement(new Instruction(OP_GETWIDTH, req(tok,1,li,kw), ""));
            else if (kw.equals("getheight"))
                ins.addElement(new Instruction(OP_GETHEIGHT, req(tok,1,li,kw), ""));
            else if (kw.equals("getkey"))
                ins.addElement(new Instruction(OP_GETKEY, req(tok,1,li,kw), ""));
            else if (kw.equals("waitkey"))
                ins.addElement(new Instruction(OP_WAITKEY, req(tok,1,li,kw), ""));

            // ---- v1.3 Files ------------------------------
            else if (kw.equals("fopen")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": fopen <h> <path> <mode>");
                ins.addElement(new Instruction(OP_FOPEN, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("fread"))
                ins.addElement(new Instruction(OP_FREAD, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("fwrite"))
                ins.addElement(new Instruction(OP_FWRITE, req(tok,1,li,kw), arg(tok,2)));
            else if (kw.equals("fclose"))
                ins.addElement(new Instruction(OP_FCLOSE, req(tok,1,li,kw), ""));
            else if (kw.equals("fexists"))
                ins.addElement(new Instruction(OP_FEXISTS, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("fsize"))
                ins.addElement(new Instruction(OP_FSIZE, req(tok,1,li,kw), req(tok,2,li,kw)));

            // ---- v1.4 Control flow -----------------------
            else if (kw.equals("for")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": for <var> <start> <end>");
                ins.addElement(new Instruction(OP_FOR, tok[1]+" "+tok[2]+" "+tok[3], "0"));
            }
            else if (kw.equals("next"))
                ins.addElement(new Instruction(OP_NEXT, tok.length > 1 ? tok[1] : "", ""));
            else if (kw.equals("while")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": while <v1> <op> <v2>");
                ins.addElement(new Instruction(OP_WHILE, tok[1]+" "+tok[2]+" "+tok[3], "0"));
            }
            else if (kw.equals("endwhile"))
                ins.addElement(new Instruction(OP_ENDWHILE, "", ""));
            else if (kw.equals("func")) {
                String fname = tok.length > 1 ? tok[1] : "?";
                StringBuffer params = new StringBuffer();
                for (int ti = 2; ti < tok.length; ti++) {
                    if (ti > 2) params.append(' ');
                    params.append(tok[ti]);
                }
                ins.addElement(new Instruction(OP_FUNC, fname, params.toString()));
            }
            else if (kw.equals("endfunc"))
                ins.addElement(new Instruction(OP_ENDFUNC, "", ""));
            else if (kw.equals("return")) {
                String retVal = tok.length > 1 ? tok[1] : "";
                ins.addElement(new Instruction(OP_FUNCRETURN, retVal, ""));
            }
            else if (kw.equals("let") && tok.length >= 4 && tok[2].equals("=")) {
                StringBuffer expr = new StringBuffer();
                for (int ti = 3; ti < tok.length; ti++) {
                    if (ti > 3) expr.append(' ');
                    expr.append(tok[ti]);
                }
                ins.addElement(new Instruction(OP_LETEXPR, tok[1], expr.toString()));
            }
            else if (kw.equals("ifgt"))
                ins.addElement(new Instruction(OP_IFGT,
                    req(tok,1,li,kw)+" "+req(tok,2,li,kw), req(tok,3,li,kw)));
            else if (kw.equals("iflt"))
                ins.addElement(new Instruction(OP_IFLT,
                    req(tok,1,li,kw)+" "+req(tok,2,li,kw), req(tok,3,li,kw)));
            else if (kw.equals("ifeq"))
                ins.addElement(new Instruction(OP_IFEQ,
                    req(tok,1,li,kw)+" "+req(tok,2,li,kw), req(tok,3,li,kw)));
            else if (kw.equals("ifne"))
                ins.addElement(new Instruction(OP_IFNE,
                    req(tok,1,li,kw)+" "+req(tok,2,li,kw), req(tok,3,li,kw)));

            // ---- v1.4 Graphics ---------------------------
            else if (kw.equals("loadimg"))
                ins.addElement(new Instruction(OP_LOADIMG, req(tok,1,li,kw), arg(tok,2)));
            else if (kw.equals("drawsprite")) {
                StringBuffer sb14 = new StringBuffer();
                for (int ti = 1; ti < tok.length; ti++) { if (ti>1) sb14.append(' '); sb14.append(tok[ti]); }
                ins.addElement(new Instruction(OP_DRAWSPRITE, sb14.toString(), ""));
            }
            else if (kw.equals("anim")) {
                StringBuffer sb14 = new StringBuffer();
                for (int ti = 1; ti < tok.length; ti++) { if (ti>1) sb14.append(' '); sb14.append(tok[ti]); }
                ins.addElement(new Instruction(OP_ANIM, sb14.toString(), ""));
            }
            else if (kw.equals("collide"))
                ins.addElement(new Instruction(OP_COLLIDE, req(tok,1,li,kw),
                    req(tok,2,li,kw)+" "+(tok.length>3?tok[3]:"")));
            else if (kw.equals("playsound"))
                ins.addElement(new Instruction(OP_PLAYSOUND, arg(tok,1), ""));
            else if (kw.equals("loopsound"))
                ins.addElement(new Instruction(OP_LOOPSOUND, arg(tok,1), ""));
            else if (kw.equals("stopsound"))
                ins.addElement(new Instruction(OP_STOPSOUND, "", ""));

            // ---- v1.4 Network ----------------------------
            else if (kw.equals("httpget"))
                ins.addElement(new Instruction(OP_HTTPGET, req(tok,1,li,kw), arg(tok,2)));
            else if (kw.equals("httppost")) {
                StringBuffer sb14 = new StringBuffer();
                for (int ti = 2; ti < tok.length; ti++) { if (ti>2) sb14.append(' '); sb14.append(tok[ti]); }
                ins.addElement(new Instruction(OP_HTTPPOST, req(tok,1,li,kw), sb14.toString()));
            }

            // ---- v1.4 Misc -------------------------------
            else if (kw.equals("timer"))
                ins.addElement(new Instruction(OP_TIMER, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("ontimer"))
                ins.addElement(new Instruction(OP_ONTIMER, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("sin"))
                ins.addElement(new Instruction(OP_SIN, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("cos"))
                ins.addElement(new Instruction(OP_COS, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("atan2"))
                ins.addElement(new Instruction(OP_ATAN2, req(tok,1,li,kw),
                    req(tok,2,li,kw)+" "+req(tok,3,li,kw)));
            else if (kw.equals("trace"))
                ins.addElement(new Instruction(OP_TRACE, arg(tok,1), ""));
            else if (kw.equals("savegame"))
                ins.addElement(new Instruction(OP_SAVEGAME, arg(tok,1), ""));
            else if (kw.equals("loadgame"))
                ins.addElement(new Instruction(OP_LOADGAME, arg(tok,1), ""));

            // ---- v1.5 Sprite -----------------------------
            else if (kw.equals("sprite")) {
                if (tok.length < 6) throw new Exception("L"+(li+1)+": sprite <id> <x> <y> <w> <h>");
                ins.addElement(new Instruction(OP_SPRITE,
                    tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4]+" "+tok[5], ""));
            }
            else if (kw.equals("spriteimg"))
                ins.addElement(new Instruction(OP_SPRITEIMG, req(tok,1,li,kw), arg(tok,2)));
            else if (kw.equals("spritecolor")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": spritecolor <id> <r> <g> <b>");
                ins.addElement(new Instruction(OP_SPRITECOLOR, tok[1], tok[2]+" "+tok[3]+" "+tok[4]));
            }
            else if (kw.equals("spritemove")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": spritemove <id> <x> <y>");
                ins.addElement(new Instruction(OP_SPRITEMOVE, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("spritegetx"))
                ins.addElement(new Instruction(OP_SPRITEGETX, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("spritegety"))
                ins.addElement(new Instruction(OP_SPRITEGETY, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("spritevel")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": spritevel <id> <vx> <vy>");
                ins.addElement(new Instruction(OP_SPRITEVEL, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("spritegravity"))
                ins.addElement(new Instruction(OP_SPRITEGRAVITY, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("spritebox")) {
                if (tok.length < 6) throw new Exception("L"+(li+1)+": spritebox <id> <x> <y> <w> <h>");
                ins.addElement(new Instruction(OP_SPRITEBOX, tok[1], tok[2]+" "+tok[3]+" "+tok[4]+" "+tok[5]));
            }
            else if (kw.equals("spritehit")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": spritehit <r> <id1> <id2>");
                ins.addElement(new Instruction(OP_SPRITEHIT, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("spritedel"))
                ins.addElement(new Instruction(OP_SPRITEDEL, req(tok,1,li,kw), ""));
            else if (kw.equals("spritelayer"))
                ins.addElement(new Instruction(OP_SPRITELAYER, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("spriteflip")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": spriteflip <id> <h> <v>");
                ins.addElement(new Instruction(OP_SPRITEFLIP, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("spriteanim")) {
                StringBuffer sb15 = new StringBuffer();
                for (int ti = 1; ti < tok.length; ti++) { if (ti>1) sb15.append(' '); sb15.append(tok[ti]); }
                ins.addElement(new Instruction(OP_SPRITEANIM, sb15.toString(), ""));
            }
            else if (kw.equals("spriteplay"))
                ins.addElement(new Instruction(OP_SPRITEPLAY, req(tok,1,li,kw), ""));
            else if (kw.equals("spritestop"))
                ins.addElement(new Instruction(OP_SPRITESTOP, req(tok,1,li,kw), ""));
            else if (kw.equals("spriteshow"))
                ins.addElement(new Instruction(OP_SPRITESHOW, req(tok,1,li,kw), ""));
            else if (kw.equals("spritehide"))
                ins.addElement(new Instruction(OP_SPRITEHIDE, req(tok,1,li,kw), ""));
            else if (kw.equals("spritetext")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": spritetext <id> <lbl> <ox> <oy>");
                ins.addElement(new Instruction(OP_SPRITETEXT, tok[1], tok[2]+" "+tok[3]+" "+tok[4]));
            }

            // ---- v1.5 Game Loop --------------------------
            else if (kw.equals("gamemode"))
                ins.addElement(new Instruction(OP_GAMEMODE, arg(tok,1), ""));
            else if (kw.equals("framerate"))
                ins.addElement(new Instruction(OP_FRAMERATE, req(tok,1,li,kw), ""));
            else if (kw.equals("gameloop")) {
                String glName = arg(tok, 1);
                ins.addElement(new Instruction(OP_GAMELOOP, glName, ""));
                // v1.6.1: remember the loop function name so we can inject exit-menu
                if (gameloopFuncName == null)
                    gameloopFuncName = stripQ(glName.trim());
            }

            // ---- v1.5 Input ------------------------------
            else if (kw.equals("gamekey"))
                ins.addElement(new Instruction(OP_GAMEKEY, req(tok,1,li,kw), ""));
            else if (kw.equals("gamekeypressed"))
                ins.addElement(new Instruction(OP_GAMEKEYPRESSED, req(tok,1,li,kw), ""));
            else if (kw.equals("gamekeyreleased"))
                ins.addElement(new Instruction(OP_GAMEKEYRELEASED, req(tok,1,li,kw), ""));
            else if (kw.equals("gametouch")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": gametouch <x> <y>");
                ins.addElement(new Instruction(OP_GAMETOUCH, tok[1]+" "+tok[2], ""));
            }
            else if (kw.equals("gametouchtap")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": gametouchtap <x> <y>");
                ins.addElement(new Instruction(OP_GAMETOUCHTAP, tok[1]+" "+tok[2], ""));
            }

            // ---- v1.5 Camera -----------------------------
            else if (kw.equals("camera")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": camera <x> <y>");
                ins.addElement(new Instruction(OP_CAMERA, tok[1]+" "+tok[2], ""));
            }
            else if (kw.equals("camerafollow"))
                ins.addElement(new Instruction(OP_CAMERAFOLLOW, req(tok,1,li,kw), ""));
            else if (kw.equals("camerabounds")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": camerabounds <x1> <y1> <x2> <y2>");
                ins.addElement(new Instruction(OP_CAMERABOUNDS,
                    tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4], ""));
            }
            else if (kw.equals("shake")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": shake <dur> <intensity>");
                ins.addElement(new Instruction(OP_SHAKE, tok[1]+" "+tok[2], ""));
            }

            // ---- v1.5 Tilemap ----------------------------
            else if (kw.equals("tilemap")) {
                if (tok.length < 6) throw new Exception("L"+(li+1)+": tilemap <id> <tilesize> <arr> <w> <h>");
                ins.addElement(new Instruction(OP_TILEMAP,
                    tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4]+" "+tok[5], ""));
            }
            else if (kw.equals("tilemapimg"))
                ins.addElement(new Instruction(OP_TILEMAPIMG, req(tok,1,li,kw), arg(tok,2)));
            else if (kw.equals("tilecollide")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": tilecollide <r> <mapid> <sprid>");
                ins.addElement(new Instruction(OP_TILECOLLIDE, tok[1], tok[2]+" "+tok[3]));
            }
            else if (kw.equals("tilesget")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": tilesget <r> <mapid> <x> <y>");
                ins.addElement(new Instruction(OP_TILESGET, tok[1], tok[2]+" "+tok[3]+" "+tok[4]));
            }
            else if (kw.equals("tileset")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": tileset <mapid> <x> <y> <tnum>");
                ins.addElement(new Instruction(OP_TILESET,
                    tok[1]+" "+tok[2]+" "+tok[3], tok[4]));
            }

            // ---- v1.5 Particles --------------------------
            else if (kw.equals("particles")) {
                // particles x y count vx vy color lifetime
                StringBuffer sb15 = new StringBuffer();
                for (int ti = 1; ti <= 5 && ti < tok.length; ti++) {
                    if (ti > 1) sb15.append(' ');
                    sb15.append(tok[ti]);
                }
                String pcolor2 = tok.length > 6 ? tok[6] : "255,128,0";
                ins.addElement(new Instruction(OP_PARTICLES, sb15.toString(), pcolor2));
            }

            // ---- v1.5 Channel Audio ----------------------
            else if (kw.equals("soundplay")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": soundplay <ch> <file>");
                ins.addElement(new Instruction(OP_SOUNDPLAY, tok[1], tok[2]));
            }
            else if (kw.equals("soundloop")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": soundloop <ch> <file>");
                ins.addElement(new Instruction(OP_SOUNDLOOP, tok[1], tok[2]));
            }
            else if (kw.equals("soundstop"))
                ins.addElement(new Instruction(OP_SOUNDSTOP, req(tok,1,li,kw), ""));
            else if (kw.equals("soundvolume")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": soundvolume <ch> <vol>");
                ins.addElement(new Instruction(OP_SOUNDVOLUME, tok[1], tok[2]));
            }
            else if (kw.equals("musicplay"))
                ins.addElement(new Instruction(OP_MUSICPLAY, arg(tok,1), ""));
            else if (kw.equals("musicstop"))
                ins.addElement(new Instruction(OP_MUSICSTOP, "", ""));
            else if (kw.equals("musicvolume"))
                ins.addElement(new Instruction(OP_MUSICVOLUME, req(tok,1,li,kw), ""));

            // ---- v1.5 Debug ------------------------------
            else if (kw.equals("getfps"))
                ins.addElement(new Instruction(OP_GETFPS, req(tok,1,li,kw), ""));
            else if (kw.equals("getsteps"))
                ins.addElement(new Instruction(OP_GETSTEPS, req(tok,1,li,kw), ""));
            else if (kw.equals("framewarn"))
                ins.addElement(new Instruction(OP_FRAMEWARN, req(tok,1,li,kw), ""));
            else if (kw.equals("profilestart"))
                ins.addElement(new Instruction(OP_PROFILESTART, "", ""));
            else if (kw.equals("profileend"))
                ins.addElement(new Instruction(OP_PROFILEEND, req(tok,1,li,kw), ""));
            else if (kw.equals("gamemodecheck"))
                ins.addElement(new Instruction(OP_GAMEMODECHECK, req(tok,1,li,kw), ""));

            // ---- v1.6 Enhanced Canvas ----------------------------
            else if (kw.equals("canvas") && tok.length > 1 && tok[1].equalsIgnoreCase("create"))
                ins.addElement(new Instruction(OP_CANVASCREATE, "", ""));
            else if (kw.equals("canvas") && tok.length > 1 && tok[1].equalsIgnoreCase("show"))
                ins.addElement(new Instruction(OP_CANVASSHOW, "", ""));
            else if (kw.equals("canvas") && tok.length > 1 && tok[1].equalsIgnoreCase("clear"))
                ins.addElement(new Instruction(OP_CANVASCLEAR, "", ""));
            else if (kw.equals("canvas") && tok.length > 1 && tok[1].equalsIgnoreCase("refresh"))
                ins.addElement(new Instruction(OP_CANVASREFRESH, "", ""));
            else if (kw.equals("canvas") && tok.length > 1 && tok[1].equalsIgnoreCase("off"))
                ins.addElement(new Instruction(OP_CANVASOFF, "", ""));
            else if (kw.equals("color")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": color <r> <g> <b>");
                ins.addElement(new Instruction(OP_COLOR, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("pixel")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": pixel <x> <y>");
                ins.addElement(new Instruction(OP_PIXEL, tok[1]+" "+tok[2], ""));
            }
            else if (kw.equals("line")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": line <x1> <y1> <x2> <y2>");
                ins.addElement(new Instruction(OP_LINE, tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4], ""));
            }
            else if (kw.equals("rect")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": rect <x> <y> <w> <h>");
                ins.addElement(new Instruction(OP_RECT, tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4], ""));
            }
            else if (kw.equals("text")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": text \"str\" <x> <y>");
                ins.addElement(new Instruction(OP_TEXT, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("setalpha"))
                ins.addElement(new Instruction(OP_SETALPHA, req(tok,1,li,kw), ""));
            else if (kw.equals("linewidth"))
                ins.addElement(new Instruction(OP_LINEWIDTH, req(tok,1,li,kw), ""));
            else if (kw.equals("screenw"))
                ins.addElement(new Instruction(OP_SCREENW, req(tok,1,li,kw), ""));

            // ---- v1.6 Movement -----------------------------------
            else if (kw.equals("setmov"))
                ins.addElement(new Instruction(OP_SETMOV, req(tok,1,li,kw), arg(tok,2)));
            else if (kw.equals("setspeed"))
                ins.addElement(new Instruction(OP_SETSPEED, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("setgrav"))
                ins.addElement(new Instruction(OP_SETGRAV2, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("bounce"))
                ins.addElement(new Instruction(OP_BOUNCE, req(tok,1,li,kw)+" "+req(tok,2,li,kw), ""));
            else if (kw.equals("wrap"))
                ins.addElement(new Instruction(OP_WRAP, req(tok,1,li,kw)+" "+req(tok,2,li,kw), ""));
            else if (kw.equals("setpos")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": setpos <id> <x> <y>");
                ins.addElement(new Instruction(OP_SETPOS, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("setvel")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": setvel <id> <vx> <vy>");
                ins.addElement(new Instruction(OP_SETVEL, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("spritegroup"))
                ins.addElement(new Instruction(OP_SPRITEGROUP, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("spritecollidegroup")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": spritecollidegroup <r> <grp1> <grp2>");
                ins.addElement(new Instruction(OP_SPRITECOLLGROUP, tok[1]+" "+tok[2], tok[3]));
            }
            else if (kw.equals("spritefade"))
                ins.addElement(new Instruction(OP_SPRITEFADE, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("spritetint")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": spritetint <id> <r> <g> <b>");
                ins.addElement(new Instruction(OP_SPRITETINT, tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4], ""));
            }
            else if (kw.equals("spritescale")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": spritescale <id> <sx> <sy>");
                ins.addElement(new Instruction(OP_SPRITESCALE, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("spriterotate"))
                ins.addElement(new Instruction(OP_SPRITEROTATE, req(tok,1,li,kw), req(tok,2,li,kw)));

            // ---- v1.6 UI ----------------------------------------
            else if (kw.equals("ui_vibrate"))
                ins.addElement(new Instruction(OP_UIVIBRATE, req(tok,1,li,kw), ""));
            else if (kw.equals("ui_flash"))
                ins.addElement(new Instruction(OP_UIFLASH, req(tok,1,li,kw), ""));
            else if (kw.equals("ui_set_app_title"))
                ins.addElement(new Instruction(OP_UIAPPTITLE, arg(tok,1), ""));

            // ---- v1.6 Alchemy -----------------------------------
            else if (kw.equals("use")) {
                String libRaw = arg(tok, 1);
                String libName = stripQ(libRaw.trim());
                ins.addElement(new Instruction(OP_USE, libRaw, ""));
                // v1.6.1: detect canvas-family libraries
                if (libName.equals("canvas.eh") || libName.equals("canvas") ||
                    libName.equals("graphics.eh") || libName.equals("image.eh")) {
                    canvasLibraryUsed = true;
                }
            }
            else if (kw.equals("loadlibrary")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": loadlibrary <libname.so> <resultvar>");
                ins.addElement(new Instruction(OP_LOADLIBRARY, tok[1], tok[2]));
            }
            else if (kw.equals("libinfo")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": libinfo <libvar> <resultvar>");
                ins.addElement(new Instruction(OP_LIBINFO, tok[1], tok[2]));
            }
            else if (kw.equals("systime"))
                ins.addElement(new Instruction(OP_SYSTIME2, req(tok,1,li,kw), ""));
            else if (kw.equals("sleep"))
                ins.addElement(new Instruction(OP_SLEEP2, req(tok,1,li,kw), ""));
            else if (kw.equals("rnd")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": rnd <max> <result>");
                ins.addElement(new Instruction(OP_RND2, tok[1], tok[2]));
            }
            else if (kw.equals("randseed"))
                ins.addElement(new Instruction(OP_RANDSEED, req(tok,1,li,kw), ""));
            else if (kw.equals("networkavailable"))
                ins.addElement(new Instruction(OP_NETWORKAVAIL, req(tok,1,li,kw), ""));
            else if (kw.equals("camerazoom"))
                ins.addElement(new Instruction(OP_CAMERAZOOM, req(tok,1,li,kw), ""));
            else if (kw.equals("camerasmooth"))
                ins.addElement(new Instruction(OP_CAMERASMOOTH, req(tok,1,li,kw), ""));
            else if (kw.equals("cameradeadzone")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": cameradeadzone <x> <y> <w> <h>");
                ins.addElement(new Instruction(OP_CAMERADEADZONE, tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4], ""));
            }
            else if (kw.equals("cameraflash")) {
                if (tok.length < 5) throw new Exception("L"+(li+1)+": cameraflash <r> <g> <b> <ms>");
                ins.addElement(new Instruction(OP_CAMERAFLASH, tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4], ""));
            }
            else if (kw.equals("particlecreate")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": particlecreate <id> <x> <y>");
                ins.addElement(new Instruction(OP_PARTICLECREATE, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("particlerate"))
                ins.addElement(new Instruction(OP_PARTICLERATE, req(tok,1,li,kw), req(tok,2,li,kw)));
            else if (kw.equals("particlelife")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": particlelife <id> <min> <max>");
                ins.addElement(new Instruction(OP_PARTICLELIFE, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            else if (kw.equals("particlestart"))
                ins.addElement(new Instruction(OP_PARTICLESTART, req(tok,1,li,kw), ""));
            else if (kw.equals("particlestop"))
                ins.addElement(new Instruction(OP_PARTICLESTOP, req(tok,1,li,kw), ""));
            else if (kw.equals("gamekey"))
                // already handled above but keep as fallback
                ins.addElement(new Instruction(OP_GAMEKEY, req(tok,1,li,kw), ""));

            // ---- v1.6.1 Canvas.eh High-Level API -----------------
            // canvas.read_key r  — blocking key read (maps canvas.read_key())
            else if (kw.equals("canvas.read_key") || kw.equals("canvas_readkey"))
                ins.addElement(new Instruction(OP_CANVAS_READKEY, req(tok,1,li,kw), ""));
            // canvas.action_code r key  — map raw key to action constant
            else if (kw.equals("canvas.action_code") || kw.equals("canvas_actioncode")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": canvas.action_code <r> <key>");
                ins.addElement(new Instruction(OP_CANVAS_ACTCODE, tok[1], tok[2]));
            }
            // canvas.back  — return to terminal from canvas
            else if (kw.equals("canvas.back") || kw.equals("canvas_back"))
                ins.addElement(new Instruction(OP_CANVASBACK, "", ""));
            // canvas.has_ptr_events r
            else if (kw.equals("canvas.has_ptr_events") || kw.equals("canvas_hasptr"))
                ins.addElement(new Instruction(OP_CANVAS_HASPTR, req(tok,1,li,kw), ""));
            // new_canvas [fullscreen]  — alias for canvas create + canvas show
            else if (kw.equals("new_canvas")) {
                ins.addElement(new Instruction(OP_CANVASCREATE, "", ""));
                ins.addElement(new Instruction(OP_CANVASSHOW,   "", ""));
                canvasLibraryUsed = true;
            }

            // ---- v1.6.1 Image API --------------------------------
            // image_from_file r "path"
            else if (kw.equals("image_from_file") || kw.equals("imgload")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": image_from_file <r> \"path\"");
                ins.addElement(new Instruction(OP_IMGLOAD, tok[1], tok[2]));
            }
            // new_image r w h
            else if (kw.equals("new_image") || kw.equals("imgcreate")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": new_image <r> <w> <h>");
                ins.addElement(new Instruction(OP_IMGCREATE, tok[1], tok[2]+" "+tok[3]));
            }
            // drawimage img x y
            else if (kw.equals("drawimage") || kw.equals("draw_image")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": drawimage <img> <x> <y>");
                ins.addElement(new Instruction(OP_IMGDRAW, tok[1], tok[2]+" "+tok[3]));
            }
            // ---- v2.2 Image introspection / control --------------
            // image_width r img
            else if (kw.equals("image_width") || kw.equals("imgwidth")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": image_width <r> <img>");
                ins.addElement(new Instruction(OP_IMGWIDTH, tok[1], tok[2]));
            }
            // image_height r img
            else if (kw.equals("image_height") || kw.equals("imgheight")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": image_height <r> <img>");
                ins.addElement(new Instruction(OP_IMGHEIGHT, tok[1], tok[2]));
            }
            // image_frame_count r img
            else if (kw.equals("image_frame_count") || kw.equals("imgframes")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": image_frame_count <r> <img>");
                ins.addElement(new Instruction(OP_IMGFRAMES, tok[1], tok[2]));
            }
            // image_is_animated r img
            else if (kw.equals("image_is_animated") || kw.equals("imgisanim")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": image_is_animated <r> <img>");
                ins.addElement(new Instruction(OP_IMGISANIM, tok[1], tok[2]));
            }
            // image_set_frame img n
            else if (kw.equals("image_set_frame") || kw.equals("imgsetframe")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": image_set_frame <img> <n>");
                ins.addElement(new Instruction(OP_IMGSETFRAME, tok[1], tok[2]));
            }

            // ---- v1.6.1 Font & Text Extras -----------------------
            // fontstyle face style size
            else if (kw.equals("fontstyle")) {
                if (tok.length < 4) throw new Exception("L"+(li+1)+": fontstyle <face> <style> <size>");
                ins.addElement(new Instruction(OP_FONTSTYLE, tok[1]+" "+tok[2]+" "+tok[3], ""));
            }
            // strwidth r "text" [font]
            else if (kw.equals("strwidth")) {
                if (tok.length < 3) throw new Exception("L"+(li+1)+": strwidth <r> <text>");
                String sfont = tok.length > 3 ? tok[3] : "0";
                ins.addElement(new Instruction(OP_STRWIDTH, tok[1], tok[2]+" "+sfont));
            }
            // fontheight r [font]
            else if (kw.equals("fontheight")) {
                String fhfont = tok.length > 2 ? tok[2] : "0";
                ins.addElement(new Instruction(OP_FONTHEIGHT, req(tok,1,li,kw), fhfont));
            }

            // ---- v1.6.1 Extra Drawing ----------------------------
            // filltriangle x1 y1 x2 y2 x3 y3
            else if (kw.equals("filltriangle") || kw.equals("fill_triangle")) {
                if (tok.length < 7) throw new Exception("L"+(li+1)+": filltriangle <x1> <y1> <x2> <y2> <x3> <y3>");
                ins.addElement(new Instruction(OP_FILLTRIAGLE,
                    tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4]+" "+tok[5]+" "+tok[6], ""));
            }
            // drawroundrect x y w h arcw arch
            else if (kw.equals("drawroundrect") || kw.equals("draw_roundrect")) {
                if (tok.length < 7) throw new Exception("L"+(li+1)+": drawroundrect <x> <y> <w> <h> <aw> <ah>");
                ins.addElement(new Instruction(OP_DRAWROUNDRECT,
                    tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4]+" "+tok[5]+" "+tok[6], ""));
            }
            // fillroundrect x y w h arcw arch
            else if (kw.equals("fillroundrect") || kw.equals("fill_roundrect")) {
                if (tok.length < 7) throw new Exception("L"+(li+1)+": fillroundrect <x> <y> <w> <h> <aw> <ah>");
                ins.addElement(new Instruction(OP_FILLROUNDRECT2,
                    tok[1]+" "+tok[2]+" "+tok[3]+" "+tok[4]+" "+tok[5]+" "+tok[6], ""));
            }

            // ---- v1.6.1 Standard Screens -------------------------
            // msgbox "title" "text"
            else if (kw.equals("msgbox")) {
                String mb_t = tok.length > 1 ? tok[1] : "\"\"";
                String mb_b = tok.length > 2 ? tok[2] : "\"\"";
                ins.addElement(new Instruction(OP_MSGBOX2, mb_t, mb_b));
            }
            // listbox r item0 item1 ...
            else if (kw.equals("listbox")) {
                StringBuffer lb = new StringBuffer();
                for (int li2 = 2; li2 < tok.length; li2++) {
                    if (li2 > 2) lb.append(' ');
                    lb.append(tok[li2]);
                }
                ins.addElement(new Instruction(OP_LISTBOX2, req(tok,1,li,kw), lb.toString()));
            }
            // editbox r "prompt" ["default"]
            else if (kw.equals("editbox")) {
                String eb_p = tok.length > 2 ? tok[2] : "\"\"";
                String eb_d = tok.length > 3 ? tok[3] : "\"\"";
                ins.addElement(new Instruction(OP_EDITBOX2, req(tok,1,li,kw), eb_p+" "+eb_d));
            }
            // systitle "title"
            else if (kw.equals("systitle"))
                ins.addElement(new Instruction(OP_SYSTITLE, arg(tok,1), ""));
            // screenbright level
            else if (kw.equals("screenbright"))
                ins.addElement(new Instruction(OP_SCREENBRIGHT, req(tok,1,li,kw), ""));

            // ---- v2.0: import (alias for use) -------------------
            else if (kw.equals("import")) {
                String libRaw  = arg(tok, 1);
                String libName = stripQ(libRaw.trim());
                // Compile exactly like 'use' but emit OP_IMPORT opcode
                ins.addElement(new Instruction(OP_IMPORT, libRaw, ""));
                if (libName.equals("canvas.eh") || libName.equals("canvas") ||
                    libName.equals("graphics.eh") || libName.equals("image.eh")) {
                    canvasLibraryUsed = true;
                }
            }

            // ---- v2.0: try / catch / endtry / throw ------------
            else if (kw.equals("try"))
                ins.addElement(new Instruction(OP_TRY, "", ""));
            else if (kw.equals("catch"))
                ins.addElement(new Instruction(OP_CATCH, arg(tok, 1), ""));
            else if (kw.equals("endtry"))
                ins.addElement(new Instruction(OP_ENDTRY, "", ""));
            else if (kw.equals("throw"))
                ins.addElement(new Instruction(OP_THROW, arg(tok, 1), ""));

            // ---- v2.0: local <var> = <val> ----------------------
            else if (kw.equals("local")) {
                // Syntax: local x = expr   OR   local x = a + b
                if (tok.length < 2)
                    throw new Exception("L"+(li+1)+": local <var> [= <val>]");
                String lv = tok[1];
                String lval = "0";
                if (tok.length >= 4 && tok[2].equals("=")) {
                    StringBuffer lsb = new StringBuffer();
                    for (int lt = 3; lt < tok.length; lt++) {
                        if (lt > 3) lsb.append(' ');
                        lsb.append(tok[lt]);
                    }
                    lval = lsb.toString();
                } else if (tok.length >= 3 && !tok[2].equals("=")) {
                    lval = tok[2];
                }
                ins.addElement(new Instruction(OP_LOCAL, lv, lval));
            }

            // ---- v2.0: foreach <var> <array> / endforeach -------
            else if (kw.equals("foreach")) {
                if (tok.length < 3)
                    throw new Exception("L"+(li+1)+": foreach <var> <array>");
                ins.addElement(new Instruction(OP_FOREACH, tok[1], tok[2]));
            }
            else if (kw.equals("endforeach"))
                ins.addElement(new Instruction(OP_ENDFOREACH, "", ""));

            // ---- v2.0: switch / case / endswitch ----------------
            else if (kw.equals("switch"))
                ins.addElement(new Instruction(OP_SWITCH, arg(tok, 1), ""));
            else if (kw.equals("case"))
                ins.addElement(new Instruction(OP_CASE, arg(tok, 1), ""));
            else if (kw.equals("endswitch"))
                ins.addElement(new Instruction(OP_ENDSWITCH, "", ""));

            // ---- v2.0: interp r "template" — string interpolation
            // Expands {varname} placeholders in the template string at runtime
            else if (kw.equals("interp")) {
                if (tok.length < 3)
                    throw new Exception("L"+(li+1)+": interp <r> \"template\"");
                ins.addElement(new Instruction(OP_INTERP, tok[1], tok[2]));
            }

            // ---- v2.0: strfmt r "fmt" val -----------------------
            else if (kw.equals("strfmt")) {
                if (tok.length < 4)
                    throw new Exception("L"+(li+1)+": strfmt <r> \"fmt\" <val>");
                ins.addElement(new Instruction(OP_STRFMT, tok[1], tok[2]+" "+tok[3]));
            }

            // ---- v2.0: isnull r var -----------------------------
            else if (kw.equals("isnull"))
                ins.addElement(new Instruction(OP_ISNULL,
                    req(tok,1,li,kw), req(tok,2,li,kw)));

            // ---- v2.0: typeof r var -----------------------------
            else if (kw.equals("typeof"))
                ins.addElement(new Instruction(OP_TYPEOF,
                    req(tok,1,li,kw), req(tok,2,li,kw)));

            // ---- v2.0: nop --------------------------------------
            else if (kw.equals("nop"))
                ins.addElement(new Instruction(OP_NOP, "", ""));

            else
                throw new Exception("L"+(li+1)+": unknown keyword '" + kw + "'");
        }

        // =====================================================
        // v1.6.1: Auto-inject OP_CANVASEXITMENU after the
        // gameloop function label when canvas.eh is in use.
        // This gives every frame a # / 0 / Back → terminal check.
        // =====================================================
        if (canvasLibraryUsed && gameloopFuncName != null) {
            for (int i = 0; i < ins.size(); i++) {
                Instruction cin = (Instruction) ins.elementAt(i);
                if (cin.op == OP_FUNC && cin.a.equals(gameloopFuncName)) {
                    ins.insertElementAt(new Instruction(OP_CANVASEXITMENU, "", ""), i + 1);
                    break;
                }
            }
        }

        return ins;
    }

    // ==========================================================
    // Patch helpers
    // ==========================================================

    /** Patch FUNC b-field with matching ENDFUNC ip for fast skip */
    private void patchFuncs(Vector ins) {
        for (int i = 0; i < ins.size(); i++) {
            Instruction in = (Instruction) ins.elementAt(i);
            if (in.op == OP_FUNC) {
                int depth = 1;
                for (int j = i+1; j < ins.size(); j++) {
                    int op2 = ((Instruction)ins.elementAt(j)).op;
                    if (op2 == OP_FUNC)    depth++;
                    if (op2 == OP_ENDFUNC) { depth--; if (depth == 0) { in.b = String.valueOf(j); break; } }
                }
            }
        }
    }

    /** Patch WHILE b-field with matching ENDWHILE ip for fast skip */
    private void patchWhiles(Vector ins) {
        for (int i = 0; i < ins.size(); i++) {
            Instruction in = (Instruction) ins.elementAt(i);
            if (in.op == OP_WHILE) {
                int depth = 1;
                for (int j = i+1; j < ins.size(); j++) {
                    int op2 = ((Instruction)ins.elementAt(j)).op;
                    if (op2 == OP_WHILE)    depth++;
                    if (op2 == OP_ENDWHILE) { depth--; if (depth == 0) { in.b = String.valueOf(j); break; } }
                }
            }
        }
    }

    // ==========================================================
    // Helpers
    // ==========================================================

    private String stripComment(String line) {
        boolean inQ = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') inQ = !inQ;
            if (!inQ && c == '#') return line.substring(0, i).trim();
        }
        return line;
    }

    private String req(String[] tok, int idx, int li, String kw) throws Exception {
        if (idx >= tok.length)
            throw new Exception("L"+(li+1)+": '"+kw+"' missing arg "+idx);
        return tok[idx];
    }

    private String arg(String[] tok, int idx) {
        return idx < tok.length ? tok[idx] : "\"\"";
    }

    private String[] tokenize(String line) {
        Vector v = new Vector();
        int i = 0;
        while (i < line.length()) {
            char c = line.charAt(i);
            if (c == ' ' || c == '\t') { i++; continue; }
            if (c == '"') {
                StringBuffer sb = new StringBuffer();
                sb.append(c); i++;
                while (i < line.length()) {
                    char d = line.charAt(i);
                    sb.append(d); i++;
                    if (d == '"') break;
                }
                v.addElement(sb.toString());
            } else {
                StringBuffer sb = new StringBuffer();
                while (i < line.length() && line.charAt(i) != ' ' && line.charAt(i) != '\t')
                    sb.append(line.charAt(i++));
                v.addElement(sb.toString());
            }
        }
        String[] result = new String[v.size()];
        for (int j = 0; j < v.size(); j++) result[j] = (String) v.elementAt(j);
        return result;
    }

    private String stripQ(String s) {
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2)
            return s.substring(1, s.length()-1);
        return s;
    }

    /**
     * v2.0: String interpolation — expands {varname} placeholders.
     * Example: interpolate("Score: {score}", vars) → "Score: 42"
     */
    private String interpolate(String tmpl, Hashtable vars) {
        if (tmpl == null || tmpl.indexOf('{') < 0) return tmpl != null ? tmpl : "";
        StringBuffer sb = new StringBuffer();
        int i = 0;
        while (i < tmpl.length()) {
            char c = tmpl.charAt(i);
            if (c == '{') {
                int end = tmpl.indexOf('}', i + 1);
                if (end > i) {
                    String vname = tmpl.substring(i + 1, end);
                    String vval  = (String) vars.get(vname);
                    sb.append(vval != null ? vval : vname);
                    i = end + 1;
                } else {
                    sb.append(c); i++;
                }
            } else {
                sb.append(c); i++;
            }
        }
        return sb.toString();
    }

    private static String[] splitLines(String s) {
        Vector v = new Vector();
        int start = 0;
        for (int i = 0; i <= s.length(); i++) {
            if (i == s.length() || s.charAt(i) == '\n') {
                String line = s.substring(start, i);
                if (line.endsWith("\r")) line = line.substring(0, line.length()-1);
                v.addElement(line);
                start = i + 1;
            }
        }
        String[] result = new String[v.size()];
        for (int j = 0; j < v.size(); j++) result[j] = (String) v.elementAt(j);
        return result;
    }

    // ==========================================================
    // v2.2 — Alchemy OS .eh / .so library loading
    // ==========================================================

    private static String stripQuotes(String s) {
        s = s.trim();
        if (s.length() >= 2 &&
            ((s.charAt(0) == '"'  && s.charAt(s.length()-1) == '"') ||
             (s.charAt(0) == '\'' && s.charAt(s.length()-1) == '\''))) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    /** Normalises a `use "X"` argument to the bare .eh filename, e.g. "canvas" or "'canvas.eh'" -> "canvas.eh". */
    private static String canonicalEhName(String raw) {
        String n = stripQuotes(raw).trim();
        if (n.length() == 0) return n;
        if (n.endsWith(".so")) return n; // caller routes .so separately
        if (!n.endsWith(".eh")) n = n + ".eh";
        return n;
    }

    private static String canonicalSoName(String raw) {
        String n = stripQuotes(raw).trim();
        if (n.length() == 0) return n;
        if (!n.endsWith(".so")) n = n + ".so";
        return n;
    }

    /**
     * Resolve a library filename to VFS content, trying the same directory
     * set JerMux actually installs bundled libraries into (see
     * JerMux.installBundledLibs()): /lib/ first, then /res/lib/ as a
     * fallback for JAR-resource-style access.
     */
    private String resolveLibPath(String name) {
        if (vfs == null) return null;
        String[] candidates = {
            "/lib/" + name,
            "/res/lib/" + name
        };
        for (int i = 0; i < candidates.length; i++) {
            if (vfs.isFile(candidates[i])) return candidates[i];
        }
        return null;
    }

    /**
     * Parse a real Alchemy OS `.eh` interface-header file and load its
     * `const` declarations as global constants, following `use`/`import`
     * lines inside the file recursively (e.g. canvas.eh -> graphics.eh).
     *
     * Supports:
     *   const NAME = 'c'        -> ASCII code of the character
     *   const NAME = "text"     -> string literal
     *   const NAME = 123        -> bare numeric/identifier literal
     *   const `Obj.method` = x  -> skipped (function alias, not a value)
     *   type Name < Parent;     -> recorded as metadata only
     *   def name(...): T;       -> recorded as metadata only (declares a
     *                              symbol name for later reference; the
     *                              actual behaviour still comes from
     *                              JERMER's own native opcodes)
     *   use "other.eh";         -> loaded recursively
     *
     * depth guards against pathological/circular `use` chains.
     */
    private void loadEHFile(String rawName, Hashtable vars, StringBuffer out, int depth) throws Exception {
        if (depth > 8) return; // safety valve, real lib graphs are shallow

        String canon = canonicalEhName(rawName);
        if (canon.length() == 0) return;

        if (loadedEhLibs.containsKey(canon)) {
            // Already parsed earlier in this session — just make sure this
            // run's vars table has everything (run() normally does this,
            // but a mid-script `use` of an already-loaded lib should too).
            Enumeration e = globalConstants.keys();
            while (e.hasMoreElements()) {
                Object k = e.nextElement();
                vars.put(k, globalConstants.get(k));
            }
            return;
        }

        String path = resolveLibPath(canon);
        String content = (path != null) ? vfs.readFile(path) : null;

        if (content == null) {
            // No real .eh on disk (e.g. libs never installed, or a name
            // JerMux doesn't ship) — mark as "loaded" anyway so we don't
            // retry every call, and warn once.
            loadedEhLibs.put(canon, "missing");
            out.append("[WARN] use: ").append(canon).append(" not found in /lib/ or /res/lib/\n");
            return;
        }

        // Mark loaded BEFORE recursing so a `use` cycle (A uses B, B uses A)
        // can't recurse forever.
        loadedEhLibs.put(canon, "1");

        String[] lines = splitLines(content);
        int loaded = 0;
        boolean inBlockComment = false;

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0) continue;

            if (inBlockComment) {
                int endIdx = line.indexOf("*/");
                if (endIdx < 0) continue;
                line = line.substring(endIdx + 2).trim();
                inBlockComment = false;
                if (line.length() == 0) continue;
            }

            // Strip a trailing line comment (// ...). Good enough for the
            // simple, single-purpose .eh files JerMux ships.
            int lc = line.indexOf("//");
            if (lc == 0) continue;
            if (lc > 0) line = line.substring(0, lc).trim();
            if (line.length() == 0) continue;

            if (line.startsWith("/*")) {
                int endIdx = line.indexOf("*/", 2);
                if (endIdx < 0) { inBlockComment = true; continue; }
                line = line.substring(endIdx + 2).trim();
                if (line.length() == 0) continue;
            }

            if (line.startsWith("use ") || line.startsWith("import ")) {
                int sp = line.indexOf(' ');
                String innerRaw = line.substring(sp + 1).trim();
                if (innerRaw.endsWith(";")) innerRaw = innerRaw.substring(0, innerRaw.length()-1).trim();
                if (innerRaw.endsWith(".so")) {
                    try { loadSOFile(innerRaw, out); } catch (Exception ignore) {}
                } else {
                    loadEHFile(innerRaw, vars, out, depth + 1);
                }
                continue;
            }

            if (line.startsWith("type ")) {
                // type Name < Parent;  — metadata only, no runtime effect yet.
                String tdef = line.substring(5).trim();
                if (tdef.endsWith(";")) tdef = tdef.substring(0, tdef.length()-1).trim();
                int ltPos = tdef.indexOf('<');
                String tname = (ltPos > 0 ? tdef.substring(0, ltPos) : tdef).trim();
                if (tname.length() > 0) declaredEhSymbols.put(tname, "type:" + canon);
                continue;
            }

            if (line.startsWith("def ")) {
                // def Name(...): Ret;  or  def Obj.method(...): Ret;
                String ddef = line.substring(4).trim();
                int parenPos = ddef.indexOf('(');
                String dname = (parenPos > 0 ? ddef.substring(0, parenPos) : ddef).trim();
                if (dname.length() > 0) declaredEhSymbols.put(dname, "def:" + canon);
                continue;
            }

            if (line.startsWith("const ")) {
                String rest = line.substring(6).trim();
                if (rest.endsWith(";")) rest = rest.substring(0, rest.length()-1).trim();

                // const `Obj.method` = something;  — function alias, not a value.
                if (rest.startsWith("`")) {
                    int btEnd = rest.indexOf('`', 1);
                    if (btEnd > 0) declaredEhSymbols.put(rest.substring(1, btEnd), "alias:" + canon);
                    continue;
                }

                int eqPos = rest.indexOf('=');
                if (eqPos < 0) continue;
                String name = rest.substring(0, eqPos).trim();
                String value = rest.substring(eqPos + 1).trim();
                if (name.length() == 0) continue;

                boolean wasCharLiteral = false;
                if (value.startsWith("'") && value.endsWith("'") && value.length() >= 2) {
                    value = value.substring(1, value.length() - 1);
                    wasCharLiteral = true;
                } else if (value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2) {
                    value = value.substring(1, value.length() - 1);
                } else if (value.startsWith("`") && value.endsWith("`") && value.length() >= 2) {
                    // const NAME = `some.func`;  (rare: value-side function ref) — keep the raw name.
                    value = value.substring(1, value.length() - 1);
                }

                if (wasCharLiteral) {
                    value = (value.length() == 1)
                        ? String.valueOf((int) value.charAt(0))
                        : (value.length() == 0 ? "0" : value);
                }

                globalConstants.put(name, value);
                vars.put(name, value);
                loaded++;
            }
            // anything else (stray tokens, forward decls we don't model) is ignored
        }

        if (loaded > 0) {
            System.out.println("[EH] Loaded " + loaded + " constants from " + canon);
        }
    }

    /**
     * Resolve and register a `.so` library. Real JerMux `.so` files come in
     * three shapes, all handled here:
     *
     *   1. Redirect stub:  "#=realname.so\n"                (tiny pointer file)
     *   2. Text manifest:  "#@alchemy.libs.LibX\nsoname=...\nsymbols=/x.symbols\n"
     *   3. Alchemy VM bytecode: starts with magic C0 DE 02 01, followed by
     *      a length-prefixed (2-byte big-endian) string/constant pool.
     *
     * For (3) this does NOT execute any bytecode — that would require a
     * second, full Alchemy VM implementation. It performs a best-effort
     * scan of the length-prefixed string pool to recover class/method/
     * string names for informational purposes (`libinfo`, `libs` command).
     */
    private String loadSOFile(String rawName, StringBuffer out) throws Exception {
        return loadSOFile(rawName, out, 0);
    }

    private String loadSOFile(String rawName, StringBuffer out, int depth) throws Exception {
        if (depth > 8) return null;
        String canon = canonicalSoName(rawName);
        if (canon.length() == 0) return null;

        if (loadedSoLibs.containsKey(canon)) {
            return (String) loadedSoLibs.get(canon);
        }

        String path = resolveLibPath(canon);
        byte[] data = (path != null && vfs != null) ? vfs.readBinaryFile(path) : null;

        if (data == null) {
            out.append("[WARN] loadlibrary: ").append(canon).append(" not found in /lib/ or /res/lib/\n");
            return null;
        }

        if (data.length >= 2 && data[0] == '#' && data[1] == '=') {
            // Redirect stub: "#=realname.so\n"
            String target = bytesToAscii(data, 2, data.length - 2).trim();
            String result = loadSOFile(target, out, depth + 1);
            if (result != null) loadedSoLibs.put(canon, "redirect -> " + target + " (" + result + ")");
            return (String) loadedSoLibs.get(canon);
        }

        if (data.length >= 2 && data[0] == '#' && data[1] == '@') {
            // Text manifest: "#@alchemy.libs.LibX\nsoname=X\nsymbols=/path.symbols\n"
            String text = bytesToAscii(data, 0, data.length);
            String[] lines = splitLines(text);
            String soname = canon;
            String symbolsPath = null;
            for (int i = 0; i < lines.length; i++) {
                String l = lines[i].trim();
                if (l.startsWith("soname=")) soname = l.substring(7).trim();
                else if (l.startsWith("symbols=")) symbolsPath = l.substring(8).trim();
            }
            int symCount = 0;
            if (symbolsPath != null && vfs != null) {
                String symText = vfs.readFile(symbolsPath);
                if (symText == null) symText = vfs.readFile("/lib" + symbolsPath);
                if (symText != null) {
                    String[] symLines = splitLines(symText);
                    for (int i = 0; i < symLines.length; i++) {
                        if (symLines[i].trim().length() > 0) symCount++;
                    }
                }
            }
            String desc = "soname=" + soname + "; " + symCount + " symbols";
            loadedSoLibs.put(canon, desc);
            return desc;
        }

        if (data.length >= 4 &&
            (data[0] & 0xFF) == 0xC0 && (data[1] & 0xFF) == 0xDE &&
            data[2] == 0x02 && data[3] == 0x01) {
            // Real Alchemy VM bytecode. Not executed — best-effort string
            // pool scan for informational metadata only.
            Vector names = scanStringPool(data);
            StringBuffer desc = new StringBuffer("bytecode; ").append(names.size()).append(" strings");
            if (names.size() > 0) {
                desc.append(" (e.g. ");
                for (int i = 0; i < names.size() && i < 3; i++) {
                    if (i > 0) desc.append(", ");
                    desc.append((String) names.elementAt(i));
                }
                desc.append(")");
            }
            String descStr = desc.toString();
            loadedSoLibs.put(canon, descStr);
            return descStr;
        }

        String desc = "unrecognised format (" + data.length + " bytes)";
        loadedSoLibs.put(canon, desc);
        return desc;
    }

    /** Best-effort 2-byte-length-prefixed UTF8 string pool scan for Alchemy .so bytecode (metadata only, no execution). */
    private Vector scanStringPool(byte[] data) {
        Vector out = new Vector();
        int pos = 4; // skip magic
        while (pos + 2 <= data.length && out.size() < 64) {
            int len = ((data[pos] & 0xFF) << 8) | (data[pos+1] & 0xFF);
            if (len <= 0 || len > 200 || pos + 2 + len > data.length) { pos++; continue; }
            boolean printable = true;
            for (int i = 0; i < len; i++) {
                int b = data[pos + 2 + i] & 0xFF;
                if (b < 0x09 || (b > 0x7E && b < 0xA0)) { printable = false; break; }
            }
            if (printable) {
                out.addElement(bytesToAscii(data, pos + 2, len));
                pos += 2 + len;
            } else {
                pos++;
            }
        }
        return out;
    }

    private static String bytesToAscii(byte[] data, int offset, int len) {
        StringBuffer sb = new StringBuffer(len);
        for (int i = 0; i < len; i++) sb.append((char) (data[offset + i] & 0xFF));
        return sb.toString();
    }

    private static String[] splitStr(String s, String delim, int maxParts) {
        Vector v = new Vector();
        int start = 0, idx;
        while ((maxParts <= 0 || v.size() < maxParts - 1) &&
               (idx = s.indexOf(delim, start)) >= 0) {
            v.addElement(s.substring(start, idx));
            start = idx + delim.length();
        }
        v.addElement(s.substring(start));
        String[] result = new String[v.size()];
        for (int i = 0; i < v.size(); i++) result[i] = (String) v.elementAt(i);
        return result;
    }

    private static String[] splitStr(String s, String delim) {
        return splitStr(s, delim, 0);
    }

    private Vector loadBytecode(String bytecodeStr) {
        Vector ins = new Vector();
        String[] lines = splitLines(bytecodeStr);
        for (int i = 0; i < lines.length; i++) {
            String ln = lines[i].trim();
            if (ln.length() > 0) ins.addElement(Instruction.deserialize(ln));
        }
        return ins;
    }

    // ---- Variable accessors ----------------------------------

    private String getVar(String name, Hashtable vars) {
        String v = (String) vars.get(name);
        if (v != null) return v;
        // v2.2: fall back to constants loaded from .eh files via `use`,
        // in case this vars table hasn't been merged yet (e.g. very first
        // instruction of a run(), before the seed step below executes).
        v = (String) globalConstants.get(name);
        if (v != null) return v;
        return name;
    }

    private int getIntVar(String name, Hashtable vars) {
        String v = (String) vars.get(name);
        if (v == null) { try { return Integer.parseInt(name); } catch (Exception e) { return 0; } }
        try { return Integer.parseInt(v); } catch (Exception e) { return 0; }
    }

    /**
     * Advance (if the frame's delay has elapsed) and return the current
     * frame index for an animated canvas image handle. Mirrors
     * JerMuxGameEngine.updateSpriteImageAnim() but keyed by handle string
     * since standalone canvas image handles aren't sprites.
     */
    private int advanceImageHandleFrame(String handle, ImageAssetJ2ME asset) {
        Integer curI = (Integer) imageFrameCursor.get(handle);
        int cur = curI != null ? curI.intValue() : 0;
        Long nextAtL = (Long) imageNextTickAt.get(handle);
        long nextAt = nextAtL != null ? nextAtL.longValue() : 0L;
        long now = System.currentTimeMillis();
        if (now >= nextAt) {
            cur = (cur + 1) % asset.frameCount;
            imageFrameCursor.put(handle, new Integer(cur));
            imageNextTickAt.put(handle, new Long(now + asset.getDelay(cur)));
        }
        return cur;
    }

    private int parseInt(String val, Hashtable vars) {
        String v = (String) vars.get(val);
        String s = v != null ? v : val;
        if (s.startsWith("\"") && s.endsWith("\""))
            s = s.substring(1, s.length()-1);
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
    }

    private String resolveStr(String val, Hashtable vars) {
        if (val == null) return "";
        if (val.startsWith("\"") && val.endsWith("\"") && val.length() >= 2)
            return val.substring(1, val.length()-1);
        String v = (String) vars.get(val);
        return v != null ? v : val;
    }

    // ---- Condition evaluator ---------------------------------

    private boolean evalCondition(String cond, Hashtable vars) {
        String[] parts = JerMux.split(cond, ' ');
        if (parts.length < 3) return false;
        String lhs = resolveStr(parts[0], vars);
        String op  = parts[1];
        String rhs = resolveStr(parts[2], vars);
        try {
            int l = Integer.parseInt(lhs);
            int r = Integer.parseInt(rhs);
            if (op.equals(">"))  return l > r;
            if (op.equals("<"))  return l < r;
            if (op.equals(">=")) return l >= r;
            if (op.equals("<=")) return l <= r;
            if (op.equals("==")) return l == r;
            if (op.equals("!=")) return l != r;
        } catch (Exception e) {
            if (op.equals("==")) return lhs.equals(rhs);
            if (op.equals("!=")) return !lhs.equals(rhs);
        }
        return false;
    }

    // ---- Expression evaluator (v1.4 LETEXPR) -----------------

    private int evalExpr(String expr, Hashtable vars) {
        expr = expr.trim();
        // Handle operator precedence: +/- then */% (simple left-to-right)
        // Find last +/- outside parens
        int plusIdx  = lastIndexOfOp(expr, '+');
        int minusIdx = lastIndexOfOp(expr, '-');
        int addIdx   = plusIdx > minusIdx ? plusIdx : minusIdx;
        if (addIdx > 0) {
            int l = evalExpr(expr.substring(0, addIdx), vars);
            int r = evalExpr(expr.substring(addIdx+1), vars);
            return expr.charAt(addIdx) == '+' ? l + r : l - r;
        }
        int mulIdx = lastIndexOfOp(expr, '*');
        int divIdx = lastIndexOfOp(expr, '/');
        int modIdx = lastIndexOfOp(expr, '%');
        int highIdx = mulIdx; char highOp = '*';
        if (divIdx > highIdx) { highIdx = divIdx; highOp = '/'; }
        if (modIdx > highIdx) { highIdx = modIdx; highOp = '%'; }
        if (highIdx > 0) {
            int l = evalExpr(expr.substring(0, highIdx), vars);
            int r = evalExpr(expr.substring(highIdx+1), vars);
            if (highOp == '*') return l * r;
            if (highOp == '/' && r != 0) return l / r;
            if (highOp == '%' && r != 0) return l % r;
            return 0;
        }
        return parseInt(expr.trim(), vars);
    }

    private int lastIndexOfOp(String expr, char op) {
        for (int i = expr.length()-1; i > 0; i--)
            if (expr.charAt(i) == op) return i;
        return -1;
    }

    private String evalExprStr(String expr, Hashtable vars) {
        expr = expr.trim();
        // Check for string concat: if any part is a quoted string, do string concat
        int plusIdx = expr.indexOf('+');
        if (plusIdx > 0) {
            String left  = expr.substring(0, plusIdx).trim();
            String right = expr.substring(plusIdx+1).trim();
            String lVal  = left.startsWith("\"") ? stripQ2(left) : (String)vars.get(left);
            String rVal  = right.startsWith("\"") ? stripQ2(right) : (String)vars.get(right);
            if (lVal == null) lVal = "";
            if (rVal == null) rVal = "";
            // If either looks like a string (non-numeric), concat
            boolean lStr = true; boolean rStr = true;
            try { Integer.parseInt(lVal); lStr = false; } catch (Exception e) {}
            try { Integer.parseInt(rVal); rStr = false; } catch (Exception e) {}
            if (lStr || rStr || left.startsWith("\"") || right.startsWith("\""))
                return lVal + rVal;
        }
        return String.valueOf(evalExpr(expr, vars));
    }

    private String stripQ2(String s) {
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2)
            return s.substring(1, s.length()-1);
        return s;
    }

    /** Parse color from "r,g,b" string or int string */
    private int parseColor(String s) {
        if (s == null) return 0xFFFFFF;
        int comma1 = s.indexOf(',');
        if (comma1 > 0) {
            int comma2 = s.indexOf(',', comma1+1);
            if (comma2 > 0) {
                try {
                    int r = Integer.parseInt(s.substring(0, comma1).trim());
                    int g = Integer.parseInt(s.substring(comma1+1, comma2).trim());
                    int b = Integer.parseInt(s.substring(comma2+1).trim());
                    return ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
                } catch (Exception e) {}
            }
        }
        try { return Integer.parseInt(s.trim()); } catch (Exception e) {}
        return 0xFFFFFF;
    }

    /** Simple HTTP GET */
    private String httpGetStr(String url) {
        javax.microedition.io.HttpConnection conn = null;
        java.io.InputStream in = null;
        try {
            conn = (javax.microedition.io.HttpConnection)
                javax.microedition.io.Connector.open(url);
            conn.setRequestMethod(javax.microedition.io.HttpConnection.GET);
            conn.setRequestProperty("User-Agent", "JerMux/1.6.1");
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

    // ---- Integer trig (result * 1000) ------------------------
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
        if (deg <= 180) return SIN_TABLE[180-deg];
        if (deg <= 270) return -SIN_TABLE[deg-180];
        return -SIN_TABLE[360-deg];
    }

    private static int cosInt(int deg)    { return sinInt(deg + 90); }

    private static int atan2Int(int y, int x) {
        if (x == 0 && y == 0) return 0;
        if (x == 0) return y > 0 ? 90 : -90;
        int ratio = (y * 1000) / (x == 0 ? 1 : x);
        int deg   = (ratio * 57) / 1000;
        if (x < 0) deg = y >= 0 ? deg + 180 : deg - 180;
        return deg;
    }

    // ==========================================================
    // FileHandle inner class
    // ==========================================================

    private static class FileHandle {
        private String       path, mode;
        private VirtualFS    vfs;
        private String       content;
        private int          readPos;
        private StringBuffer writeBuffer;

        FileHandle(String path, String mode, VirtualFS vfs) {
            this.path = path; this.mode = mode; this.vfs = vfs;
            this.readPos = 0; this.writeBuffer = new StringBuffer();
            if (mode.equals("r") || mode.equals("a")) {
                String ex = vfs.readFile(vfs.resolvePath(path));
                content = ex != null ? ex : "";
                if (mode.equals("a")) writeBuffer.append(content);
            } else { content = ""; }
        }

        String readLine() {
            if (readPos >= content.length()) return "";
            int nl = content.indexOf('\n', readPos);
            String line;
            if (nl < 0) { line = content.substring(readPos); readPos = content.length(); }
            else { line = content.substring(readPos, nl); readPos = nl + 1; }
            return line;
        }

        void write(String text) { writeBuffer.append(text); }

        void close() {
            if (mode.equals("w") || mode.equals("a")) {
                vfs.writeFile(vfs.resolvePath(path), writeBuffer.toString());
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

        String serialize() { return op + "|" + esc(a) + "|" + esc(b); }

        static Instruction deserialize(String line) {
            int p1 = line.indexOf('|');
            int p2 = p1 >= 0 ? line.indexOf('|', p1+1) : -1;
            if (p1 < 0 || p2 < 0) return new Instruction(9, "", "");
            int op = 0;
            try { op = Integer.parseInt(line.substring(0, p1)); } catch (Exception e) {}
            return new Instruction(op,
                unesc(line.substring(p1+1, p2)),
                unesc(line.substring(p2+1)));
        }

        /** CLDC 1.1 compatible split — String.split() not available in J2ME */
        private static String[] splitStr(String s, String delim, int maxParts) {
            Vector v = new Vector();
            int dlen = delim.length();
            int start = 0;
            while (true) {
                if (maxParts > 0 && v.size() >= maxParts - 1) {
                    v.addElement(s.substring(start));
                    break;
                }
                int idx = s.indexOf(delim, start);
                if (idx < 0) { v.addElement(s.substring(start)); break; }
                v.addElement(s.substring(start, idx));
                start = idx + dlen;
            }
            String[] arr = new String[v.size()];
            for (int i = 0; i < v.size(); i++) arr[i] = (String) v.elementAt(i);
            return arr;
        }
        private static String[] splitStr(String s, String delim) {
            return splitStr(s, delim, 0);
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
                if (c == '\\' && i+1 < s.length()) {
                    char n = s.charAt(i+1);
                    if (n == '\\') { sb.append('\\'); i++; }
                    else if (n == 'p') { sb.append('|'); i++; }
                    else sb.append(c);
                } else sb.append(c);
            }
            return sb.toString();
        }
    }
}