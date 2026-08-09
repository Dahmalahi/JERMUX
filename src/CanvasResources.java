import javax.microedition.lcdui.*;
import javax.microedition.lcdui.game.*;
import javax.microedition.io.*;
import javax.microedition.io.file.*;
import java.io.*;
import java.util.*;

/**
 * CanvasResources — JerMux Visual Effects Engine v2.0
 *
 * Fully CLDC 1.0 / MIDP 1.0 compatible:
 *   - Zero Math.sin/cos/sqrt/atan2/PI usage — replaced with
 *     pre-computed 256-entry integer lookup tables (SIN256)
 *     and a pure-integer iSqrt() / iAtan2().
 *   - No Thread.join(long) — polling sleep loop.
 *   - No generics, no enhanced-for.
 *
 * Auto-fit full-screen scaling:
 *   Renders into a 128x128 logical buffer, nearest-neighbour
 *   upscaled to fill ANY physical screen.  Presets supported:
 *     96x65  128x128  128x160  176x208  176x220
 *     240x320  320x240  320x480  360x480  360x640  480x800 …
 *   setScreenSize(w,h) switches the physical target at runtime
 *   (wired to terminal command "screen WxH").
 *   listScreenPresets() shows all supported sizes + scale info.
 */
public class CanvasResources extends GameCanvas implements Runnable {

    // ================================================================
    // Pure-integer trig tables — CLDC 1.0 safe
    // sin256[i] = sin(i * 2*PI / 256) * 1024, i = 0..255
    // cos is the same table offset by 64: cos(a) = sin(a+64)
    // ================================================================

    private static final int[] SIN256 = {
           0,  25,  50,  75, 100, 125, 150, 175,
         200, 224, 249, 273, 297, 321, 345, 369,
         392, 415, 438, 460, 483, 505, 527, 548,
         570, 591, 612, 632, 652, 672, 692, 711,
         730, 748, 767, 784, 802, 819, 836, 852,
         868, 884, 899, 914, 928, 942, 955, 968,
         980, 993,1004,1016,1026,1037,1047,1056,
        1065,1074,1082,1090,1097,1104,1110,1116,
        1122,1127,1131,1135,1139,1142,1145,1147,
        1149,1151,1152,1152,1152,1152,1151,1149,
        1148,1145,1143,1140,1136,1132,1128,1123,
        1118,1112,1106,1100,1093,1086,1078,1070,
        1062,1053,1044,1034,1024,1014,1003, 992,
         980, 969, 957, 944, 932, 919, 906, 892,
         878, 864, 850, 835, 820, 805, 790, 774,
         758, 742, 726, 709, 692, 676, 658, 641,
         624, 606, 589, 571, 553, 535, 517, 498,
         480, 462, 443, 425, 406, 387, 368, 350,
         331, 312, 293, 274, 255, 236, 217, 198,
         178, 159, 140, 121, 101,  82,  63,  44,
          25,   6, -14, -33, -52, -71, -90,-109,
        -128,-148,-167,-186,-205,-223,-242,-261,
        -279,-298,-316,-334,-352,-370,-388,-406,
        -423,-441,-458,-475,-492,-509,-525,-542,
        -558,-574,-589,-605,-620,-635,-650,-664,
        -678,-692,-706,-719,-732,-745,-758,-770,
        -782,-794,-805,-816,-827,-837,-848,-857,
        -867,-876,-885,-894,-902,-910,-917,-925,
        -932,-938,-945,-951,-956,-962,-967,-971,
        -976,-980,-984,-987,-990,-993,-996,-998,
       -1000,-1001,-1002,-1003,-1004,-1004,-1004,-1003,
       -1002,-1001,-1000, -998, -996, -993, -991, -988,
        -984, -981, -977, -972, -968, -963, -958, -952,
        -946, -940, -934, -927, -920, -913, -905, -898,
        -890, -881, -873, -864, -855, -845, -836, -826,
        -816, -806, -795, -784, -773, -762, -751, -739,
        -727, -715, -703, -691, -678, -665, -653, -640,
        -626, -613, -600, -586, -572, -558, -544, -530,
        -516, -501, -487, -472, -457, -442, -427, -412,
        -397, -382, -367, -351, -336, -320, -305, -289,
        -273, -258, -242, -226, -210, -194, -178, -162,
        -146, -130, -114,  -98,  -82,  -66,  -50,  -33,
         -17,   -1,   16,   32,   48,   65,   81,   97
    };

    /** sin of angle a (0..255 = full circle), result * 1024 */
    private static int iSin(int a) { return SIN256[a & 255]; }
    /** cos of angle a (0..255 = full circle), result * 1024 */
    private static int iCos(int a) { return SIN256[(a + 64) & 255]; }

    /** Integer square root — Newton-Raphson, no floating point. */
    private static int iSqrt(int n) {
        if (n <= 0) return 0;
        int x = n, y = (x + 1) >> 1;
        while (y < x) { x = y; y = (x + n / x) >> 1; }
        return x;
    }

    /**
     * Integer atan2.
     * Returns angle in 0..255 units (full circle = 256 units).
     * dy, dx may be any sign.
     */
    private static int iAtan2(int dy, int dx) {
        if (dx == 0 && dy == 0) return 0;
        int ax = dx < 0 ? -dx : dx;
        int ay = dy < 0 ? -dy : dy;
        int angle = (ax >= ay)
            ? (ay * 64) / (ax + 1)
            : 64 - (ax * 64) / (ay + 1);
        if      (dx >= 0 && dy >= 0) return angle;
        else if (dx <  0 && dy >= 0) return 128 - angle;
        else if (dx <  0 && dy <  0) return 128 + angle;
        else                          return 256 - angle;
    }

    // ================================================================
    // Screen presets
    // ================================================================

    private static final int[][] KNOWN_SCREENS = {
        { 96,  65}, {128,128}, {128,160}, {132,176},
        {176,208},  {176,220}, {220,176}, {240,320},
        {320,240},  {240,400}, {320,480}, {360,480},
        {360,640},  {480,800}, {480,854}, {540,960},
        {720,1280}
    };

    // ================================================================
    // Constants
    // ================================================================

    private static final int MAX_IMAGES    = 32;
    private static final int MAX_SPRITES   = 64;
    private static final int MAX_PARTICLES = 512;
    private static final int DEFAULT_FPS   = 30;
    private static final int LOGICAL_W_DEF = 128;
    private static final int LOGICAL_H_DEF = 128;

    // Effect IDs
    public static final int FX_NONE         =  0;
    public static final int FX_PLASMA       =  1;
    public static final int FX_STARFIELD    =  2;
    public static final int FX_FIRE         =  3;
    public static final int FX_MATRIX       =  4;
    public static final int FX_TUNNEL       =  5;
    public static final int FX_WAVE         =  6;
    public static final int FX_PARTICLES    =  7;
    public static final int FX_SCANLINES    =  8;
    public static final int FX_FADE_IN      =  9;
    public static final int FX_FADE_OUT     = 10;
    public static final int FX_CHECKERBOARD = 11;
    public static final int FX_SPECTRUM     = 12;

    // ================================================================
    // State
    // ================================================================

    private int    width, height;           // logical render size
    private int    screenW, screenH;        // physical display size
    private int    scaleX, scaleY;          // upscale factors
    private int    offsetX, offsetY;        // letterbox offsets
    private int[]  backbuffer;              // ARGB logical buffer

    private int     tick    = 0;
    private int     fps     = DEFAULT_FPS;
    private boolean running = false;
    private Thread  animThread;

    private Image[]  imageCache = new Image[MAX_IMAGES];
    private String[] imagePaths = new String[MAX_IMAGES];
    private int      imageCount = 0;

    private int[]     sprX       = new int[MAX_SPRITES];
    private int[]     sprY       = new int[MAX_SPRITES];
    private int[]     sprW       = new int[MAX_SPRITES];
    private int[]     sprH       = new int[MAX_SPRITES];
    private int[]     sprImg     = new int[MAX_SPRITES];
    private int[]     sprTx      = new int[MAX_SPRITES];
    private int[]     sprTy      = new int[MAX_SPRITES];
    private boolean[] sprVisible = new boolean[MAX_SPRITES];
    private int       spriteCount = 0;

    // Particles (fixed-point *100)
    private int[]  pX       = new int[MAX_PARTICLES];
    private int[]  pY       = new int[MAX_PARTICLES];
    private int[]  pVX      = new int[MAX_PARTICLES];
    private int[]  pVY      = new int[MAX_PARTICLES];
    private int[]  pLife    = new int[MAX_PARTICLES];
    private int[]  pMaxLife = new int[MAX_PARTICLES];
    private int[]  pColor   = new int[MAX_PARTICLES];
    private int    pCount   = 0;

    private int[]  fireBuf;
    private static final int[] FIRE_PAL = buildFirePalette();

    private int[]  matrixY, matrixSpeed;
    private int    matrixCols;

    private static final int STAR_COUNT = 180;
    private int[]  starX = new int[STAR_COUNT];
    private int[]  starY = new int[STAR_COUNT];
    private int[]  starZ = new int[STAR_COUNT];

    private int[]  tunnelDist, tunnelAngle;

    private int    currentEffect = FX_NONE;
    private int    bgColor       = 0xFF000000;
    private int    drawColor     = 0xFF00FF00;
    private int    fadeAlpha     = 0;

    private String primaryRoot = null;
    private Vector extraRoots  = new Vector();

    public interface CanvasKeyCallback {
        void onKeyPressed(int keyCode);
        void onKeyReleased(int keyCode);
    }
    private CanvasKeyCallback keyCallback = null;

    // ================================================================
    // Constructor
    // ================================================================

    public CanvasResources(boolean suppressKeys, String storageRoot) {
        super(suppressKeys);
        this.primaryRoot = storageRoot;
        setFullScreenMode(true);
        screenW = getWidth();
        screenH = getHeight();
        applyLogicalSize(LOGICAL_W_DEF, LOGICAL_H_DEF);
    }

    // ================================================================
    // Auto-fit screen scaling
    // ================================================================

    /**
     * Compute scale and allocate buffer for given logical size.
     * Uses the larger of (screenW/lw, screenH/lh) as the integer
     * scale so the image always fills the screen completely.
     */
    private void applyLogicalSize(int lw, int lh) {
        width  = lw;
        height = lh;
        int sx = (screenW + lw - 1) / lw;   // ceil div
        int sy = (screenH + lh - 1) / lh;
        int s  = sx > sy ? sx : sy;          // fill entirely
        if (s < 1) s = 1;
        scaleX  = s;
        scaleY  = s;
        offsetX = (screenW - lw * scaleX) / 2;
        offsetY = (screenH - lh * scaleY) / 2;
        backbuffer = new int[lw * lh];
        initEffectState();
    }

    /**
     * Called from terminal "screen WxH".
     * Selects the best logical size for the given physical dimensions
     * (clean integer scale) and re-initialises canvas state.
     */
    public void setScreenSize(int pw, int ph) {
        screenW = pw;
        screenH = ph;
        // Find logical width that gives smallest fractional remainder
        int[] cands = {128, 96, 176, 240, 320};
        int bestLW = 128, bestRem = Integer.MAX_VALUE;
        for (int i = 0; i < cands.length; i++) {
            int c = cands[i];
            if (c > pw) continue;
            int sc  = (pw + c - 1) / c;
            int rem = pw - c * sc; if (rem < 0) rem = -rem;
            if (rem < bestRem) { bestRem = rem; bestLW = c; }
        }
        int sc = (pw + bestLW - 1) / bestLW; if (sc < 1) sc = 1;
        int lh = ph / sc; if (lh < 1) lh = 1;
        applyLogicalSize(bestLW, lh);
    }

    /** Return status string showing all preset screen sizes + derived scale. */
    public static String listScreenPresets() {
        StringBuffer sb = new StringBuffer("Screen presets (WxH -> logical scale):\n");
        int[] cands = {128, 96, 176, 240, 320};
        for (int i = 0; i < KNOWN_SCREENS.length; i++) {
            int pw = KNOWN_SCREENS[i][0], ph = KNOWN_SCREENS[i][1];
            int bestLW = 128, bestRem = Integer.MAX_VALUE;
            for (int j = 0; j < cands.length; j++) {
                int c = cands[j]; if (c > pw) continue;
                int sc = (pw+c-1)/c, rem = pw - c*sc; if (rem<0)rem=-rem;
                if (rem < bestRem) { bestRem = rem; bestLW = c; }
            }
            int sc = (pw + bestLW - 1) / bestLW; if (sc < 1) sc = 1;
            int lh = ph / sc; if (lh < 1) lh = 1;
            sb.append("  ").append(pw).append("x").append(ph)
              .append(" -> ").append(bestLW).append("x").append(lh)
              .append(" @").append(sc).append("x\n");
        }
        sb.append("  (other sizes: auto-computed)");
        return sb.toString();
    }

    // ================================================================
    // Resource loading
    // ================================================================

    public void addStorageRoot(String root) {
        if (root != null && !extraRoots.contains(root))
            extraRoots.addElement(root);
    }

    public int loadImage(String filename) {
        for (int i = 0; i < imageCount; i++)
            if (filename.equals(imagePaths[i]) && imageCache[i] != null)
                return i;
        if (imageCount >= MAX_IMAGES) return -1;

        Image img = null;
        String[] sub = {"lib/", "res/", "res/icons/"};
        Vector roots = new Vector();
        if (primaryRoot != null) roots.addElement(primaryRoot);
        for (int r = 0; r < extraRoots.size(); r++)
            roots.addElement(extraRoots.elementAt(r));

        outer:
        for (int r = 0; r < roots.size(); r++) {
            String base = (String) roots.elementAt(r);
            if (!base.endsWith("/")) base += "/";
            for (int s = 0; s < sub.length; s++) {
                img = loadImageJSR75(base + sub[s] + filename);
                if (img != null) break outer;
            }
        }
        if (img == null) {
            try { img = Image.createImage("/" + filename); }
            catch (Exception e) {}
        }
        if (img == null) return -1;

        int idx = imageCount++;
        imageCache[idx] = img;
        imagePaths[idx] = filename;
        return idx;
    }

    private Image loadImageJSR75(String url) {
        FileConnection fc = null;
        try {
            fc = (FileConnection) Connector.open(url, Connector.READ);
            if (!fc.exists() || fc.isDirectory()) return null;
            InputStream is = fc.openInputStream();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[512]; int n;
            while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
            is.close();
            byte[] b = baos.toByteArray();
            return Image.createImage(b, 0, b.length);
        } catch (Exception e) {
            return null;
        } finally {
            if (fc != null) try { fc.close(); } catch (Exception e2) {}
        }
    }

    public String[] listAvailableImages() {
        Vector found = new Vector();
        String[] sub = {"lib/", "res/", "res/icons/"};
        Vector roots = new Vector();
        if (primaryRoot != null) roots.addElement(primaryRoot);
        for (int r = 0; r < extraRoots.size(); r++)
            roots.addElement(extraRoots.elementAt(r));
        for (int r = 0; r < roots.size(); r++) {
            String base = (String) roots.elementAt(r);
            if (!base.endsWith("/")) base += "/";
            for (int s = 0; s < sub.length; s++) {
                FileConnection fc = null;
                try {
                    fc = (FileConnection) Connector.open(base+sub[s], Connector.READ);
                    if (fc.exists() && fc.isDirectory()) {
                        Enumeration e = fc.list();
                        while (e.hasMoreElements()) {
                            String nm = (String) e.nextElement();
                            String lo = nm.toLowerCase();
                            if ((lo.endsWith(".png")||lo.endsWith(".jpg")
                              ||lo.endsWith(".bmp")||lo.endsWith(".gif"))
                                && !found.contains(nm))
                                found.addElement(nm);
                        }
                    }
                } catch (Exception ex) {
                } finally {
                    if (fc != null) try { fc.close(); } catch (Exception e2) {}
                }
            }
        }
        String[] arr = new String[found.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = (String) found.elementAt(i);
        return arr;
    }

    // ================================================================
    // Sprite management
    // ================================================================

    public void setSprite(int id, int img, int tx, int ty, int w, int h) {
        if (id < 0 || id >= MAX_SPRITES) return;
        sprImg[id]=img; sprTx[id]=tx; sprTy[id]=ty;
        sprW[id]=w; sprH[id]=h; sprVisible[id]=true;
        if (id >= spriteCount) spriteCount = id + 1;
    }
    public void moveSpriteAbsolute(int id, int x, int y) {
        if (id>=0&&id<MAX_SPRITES){sprX[id]=x;sprY[id]=y;}
    }
    public void moveSpriteRelative(int id, int dx, int dy) {
        if (id>=0&&id<MAX_SPRITES){sprX[id]+=dx;sprY[id]+=dy;}
    }
    public void setSpriteVisible(int id, boolean v) {
        if (id>=0&&id<MAX_SPRITES) sprVisible[id]=v;
    }
    public boolean checkCollision(int a, int b) {
        if (a<0||a>=spriteCount||b<0||b>=spriteCount) return false;
        return !(sprX[a]+sprW[a]<=sprX[b]||sprX[b]+sprW[b]<=sprX[a]
               ||sprY[a]+sprH[a]<=sprY[b]||sprY[b]+sprH[b]<=sprY[a]);
    }

    // ================================================================
    // Particle system
    // ================================================================

    public void emitParticles(int cx, int cy, int count,
                               int speed, int lifetime, int color) {
        for (int i = 0; i < count && pCount < MAX_PARTICLES; i++) {
            int ang = fastRand() & 255;
            int s   = (fastRand() % speed) + 20;
            int idx = pCount++;
            pX[idx]       = cx * 100;
            pY[idx]       = cy * 100;
            pVX[idx]      = (iCos(ang) * s) >> 10;
            pVY[idx]      = (iSin(ang) * s) >> 10;
            pLife[idx]    = lifetime;
            pMaxLife[idx] = lifetime;
            pColor[idx]   = color;
        }
    }

    private void updateParticles() {
        int alive = 0;
        for (int i = 0; i < pCount; i++) {
            if (pLife[i] <= 0) continue;
            pX[i]+=pVX[i]; pY[i]+=pVY[i]; pVY[i]+=3; pLife[i]--;
            if (alive != i) {
                pX[alive]=pX[i]; pY[alive]=pY[i];
                pVX[alive]=pVX[i]; pVY[alive]=pVY[i];
                pLife[alive]=pLife[i]; pMaxLife[alive]=pMaxLife[i];
                pColor[alive]=pColor[i];
            }
            alive++;
        }
        pCount = alive;
    }

    private void drawParticlesToBuf() {
        for (int i = 0; i < pCount; i++) {
            int px=pX[i]/100, py=pY[i]/100;
            if (px<0||px>=width||py<0||py>=height) continue;
            int alpha=(pLife[i]*255)/pMaxLife[i];
            int c=(pColor[i]&0x00FFFFFF)|(alpha<<24);
            backbuffer[py*width+px]=c;
            if (px+1<width&&py+1<height) {
                backbuffer[py*width+px+1]=c;
                backbuffer[(py+1)*width+px]=c;
                backbuffer[(py+1)*width+px+1]=c;
            }
        }
    }

    // ================================================================
    // Visual effects — pure integer, zero Math trig
    // ================================================================

    private void renderPlasma() {
        int t = tick & 255;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int a1 = (x*2 + t) & 255;
                int a2 = (y*2 + (tick*13/10)) & 255;
                int a3 = ((x+y) + (tick*7/10)) & 255;
                int ddx = x-width/2, ddy = y-height/2;
                int dist = iSqrt(ddx*ddx + ddy*ddy);
                int a4 = (dist*2 + (tick*8/10)) & 255;
                int v  = (iSin(a1)+iSin(a2)+iSin(a3)+iSin(a4)+4096) >> 5;
                if (v<0)v=0; if (v>255)v=255;
                int r=(iSin((v*2)&255)+1024)*255>>11;
                int g=(iSin((v*2+85)&255)+1024)*255>>11;
                int b=(iSin((v*2+170)&255)+1024)*255>>11;
                if(r<0)r=0;if(r>255)r=255;
                if(g<0)g=0;if(g>255)g=255;
                if(b<0)b=0;if(b>255)b=255;
                backbuffer[y*width+x]=0xFF000000|(r<<16)|(g<<8)|b;
            }
        }
    }

    private void renderStarfield() {
        clearBuffer(0xFF000000);
        for (int i = 0; i < STAR_COUNT; i++) {
            starZ[i]--;
            if (starZ[i]<=0) {
                starX[i]=(fastRand()%width)-width/2;
                starY[i]=(fastRand()%height)-height/2;
                starZ[i]=8;
            }
            int sx=starX[i]*8/(starZ[i]+1)+width/2;
            int sy=starY[i]*8/(starZ[i]+1)+height/2;
            if (sx<0||sx>=width||sy<0||sy>=height) continue;
            int bright=(8-starZ[i])*28+28;
            if(bright<0)bright=0;if(bright>255)bright=255;
            int c=0xFF000000|(bright<<16)|(bright<<8)|bright;
            backbuffer[sy*width+sx]=c;
            if (starZ[i]<3&&sx+1<width) backbuffer[sy*width+sx+1]=c;
        }
    }

    private void renderFire() {
        int w=width, h=height;
        for (int x=0;x<w;x++)
            fireBuf[(h-1)*w+x]=((fastRand()&0xFF)>60)?255:(fastRand()&0x7F);
        for (int y=0;y<h-1;y++) for (int x=0;x<w;x++) {
            int s=fireBuf[(y+1)*w+((x-1+w)%w)]
                 +fireBuf[(y+1)*w+x]
                 +fireBuf[(y+1)*w+((x+1)%w)]
                 +fireBuf[((y+2)<h?(y+2):y)*w+x];
            int v=(s>>2)-1; fireBuf[y*w+x]=v<0?0:v;
        }
        for (int i=0;i<w*h;i++) {
            int v=fireBuf[i]; if(v>255)v=255;
            backbuffer[i]=FIRE_PAL[v];
        }
    }

    private static int[] buildFirePalette() {
        int[] p=new int[256];
        for (int i=0;i<256;i++) {
            int r=i*3; if(r>255)r=255;
            int g=i*2-128; if(g<0)g=0; if(g>255)g=255;
            int b=i*2-220; if(b<0)b=0; if(b>255)b=255;
            p[i]=0xFF000000|(r<<16)|(g<<8)|b;
        }
        return p;
    }

    private void renderMatrix() {
        for (int i=0;i<backbuffer.length;i++) {
            int g=(backbuffer[i]>>8)&0xFF; g=g>12?g-12:0;
            backbuffer[i]=0xFF000000|(g<<8);
        }
        for (int col=0;col<matrixCols;col++) {
            matrixY[col]+=matrixSpeed[col];
            if (matrixY[col]>height+16) {
                matrixY[col]=-(fastRand()%height);
                matrixSpeed[col]=2+fastRand()%6;
            }
            int cx=col*8, cy=matrixY[col];
            if (cy>=0&&cy<height) {
                drawCharBlock(cx,cy,0xFFCCFFCC);
                for (int tr=1;tr<=6;tr++) {
                    int ty2=cy-tr*8; if(ty2<0)continue;
                    int g2=200-tr*25; if(g2<0)g2=0;
                    drawCharBlock(cx,ty2,0xFF000000|(g2<<8));
                }
            }
        }
    }

    private void drawCharBlock(int x,int y,int color) {
        for (int dy=1;dy<7;dy++) for (int dx=1;dx<7;dx++) {
            int px=x+dx, py=y+dy;
            if (px>=0&&px<width&&py>=0&&py<height)
                backbuffer[py*width+px]=color;
        }
    }

    private void renderTunnel() {
        int texSize=64;
        for (int y=0;y<height;y++) for (int x=0;x<width;x++) {
            int idx=y*width+x;
            int d=tunnelDist[idx], a=tunnelAngle[idx];
            int tx=(d+tick*2)&(texSize-1);
            int ty2=(a+tick)&(texSize-1);
            boolean ch=((tx/8)^(ty2/8))!=0;
            int shade=d<64?(255-d*3):0;
            backbuffer[idx]=ch?0xFF000000|(shade<<16):0xFF000000|shade;
        }
    }

    private void renderWave() {
        clearBuffer(bgColor);
        int bands=6, bh=height/bands;
        for (int band=0;band<bands;band++) {
            int hue=((band*42)+(tick*3))&255;
            int r=(iSin(hue)+1024)*255>>11;
            int g=(iSin((hue+85)&255)+1024)*255>>11;
            int b=(iSin((hue+170)&255)+1024)*255>>11;
            if(r<0)r=0;if(r>255)r=255;
            if(g<0)g=0;if(g>255)g=255;
            if(b<0)b=0;if(b>255)b=255;
            int color=0xFF000000|(r<<16)|(g<<8)|b;
            for (int x=0;x<width;x++) {
                int a2=(x+(tick&255)+band*30)&255;
                int offset=(iSin(a2)*bh)>>11;
                int yc=band*bh+bh/2+offset;
                for (int ddy=-2;ddy<=2;ddy++) {
                    int fy=yc+ddy;
                    if (fy>=0&&fy<height) backbuffer[fy*width+x]=color;
                }
            }
        }
    }

    private void renderScanlines() {
        for (int y=1;y<height;y+=2) for (int x=0;x<width;x++) {
            int c=backbuffer[y*width+x];
            backbuffer[y*width+x]=0xFF000000
                |(((c>>16)&0xFF)>>1<<16)
                |(((c>>8)&0xFF)>>1<<8)
                |((c&0xFF)>>1);
        }
    }

    private boolean renderFadeIn() {
        fadeAlpha-=8; if(fadeAlpha<0)fadeAlpha=0;
        blendToBlack(fadeAlpha); return fadeAlpha<=0;
    }
    private boolean renderFadeOut() {
        fadeAlpha+=8; if(fadeAlpha>255)fadeAlpha=255;
        blendToBlack(fadeAlpha); return fadeAlpha>=255;
    }
    private void blendToBlack(int alpha) {
        int inv=255-alpha;
        for (int i=0;i<backbuffer.length;i++) {
            int c=backbuffer[i];
            int r=((c>>16)&0xFF)*inv>>8;
            int g=((c>>8)&0xFF)*inv>>8;
            int b=(c&0xFF)*inv>>8;
            backbuffer[i]=0xFF000000|(r<<16)|(g<<8)|b;
        }
    }

    private void renderCheckerboard() {
        int sz=16;
        for (int y=0;y<height;y++) for (int x=0;x<width;x++) {
            boolean on=(((x+tick)/sz)^((y+tick)/sz)&1)==0;
            int hue=((x+y+tick*2)&255);
            int r=on?(iSin(hue)+1024)*255>>11:0;
            int g=on?(iSin((hue+85)&255)+1024)*255>>11:0;
            int b=on?(iSin((hue+170)&255)+1024)*255>>11:0;
            if(r<0)r=0;if(r>255)r=255;
            if(g<0)g=0;if(g>255)g=255;
            if(b<0)b=0;if(b>255)b=255;
            backbuffer[y*width+x]=0xFF000000|(r<<16)|(g<<8)|b;
        }
    }

    private void renderSpectrum() {
        int barW=width/32; if(barW<2)barW=2;
        int bars=width/barW;
        for (int bar=0;bar<bars;bar++) {
            int hue=((bar*256/bars)+(tick*4))&255;
            int r=(iSin(hue)+1024)*255>>11;
            int g=(iSin((hue+85)&255)+1024)*255>>11;
            int bl=(iSin((hue+170)&255)+1024)*255>>11;
            if(r<0)r=0;if(r>255)r=255;
            if(g<0)g=0;if(g>255)g=255;
            if(bl<0)bl=0;if(bl>255)bl=255;
            int a2=(bar*8+tick)&255;
            int sv=iSin(a2); if(sv<0)sv=-sv;
            int barH=sv*height>>10;
            for (int y=0;y<height;y++) {
                int color=(y>=height-barH)?0xFF000000|(r<<16)|(g<<8)|bl:0xFF000000;
                for (int dx=0;dx<barW&&bar*barW+dx<width;dx++)
                    backbuffer[y*width+bar*barW+dx]=color;
            }
        }
    }

    // ================================================================
    // Drawing primitives
    // ================================================================

    public void bufferClear()           { clearBuffer(bgColor); }
    public void bufferSetBg(int rgb)    { bgColor  =0xFF000000|(rgb&0xFFFFFF); }
    public void bufferSetColor(int rgb) { drawColor=0xFF000000|(rgb&0xFFFFFF); }

    public void bufferSetPixel(int x,int y) {
        if (x>=0&&x<width&&y>=0&&y<height) backbuffer[y*width+x]=drawColor;
    }

    public void bufferDrawLine(int x1,int y1,int x2,int y2) {
        int dx=x2-x1; if(dx<0)dx=-dx;
        int dy=y2-y1; if(dy<0)dy=-dy;
        int sx=x1<x2?1:-1, sy=y1<y2?1:-1, err=dx-dy;
        while(true) {
            bufferSetPixel(x1,y1);
            if(x1==x2&&y1==y2)break;
            int e2=err<<1;
            if(e2>-dy){err-=dy;x1+=sx;}
            if(e2< dx){err+=dx;y1+=sy;}
        }
    }

    public void bufferFillRect(int x,int y,int w,int h) {
        for(int r=y;r<y+h;r++) for(int c=x;c<x+w;c++) bufferSetPixel(c,r);
    }
    public void bufferDrawRect(int x,int y,int w,int h) {
        bufferDrawLine(x,y,x+w-1,y); bufferDrawLine(x,y+h-1,x+w-1,y+h-1);
        bufferDrawLine(x,y,x,y+h-1); bufferDrawLine(x+w-1,y,x+w-1,y+h-1);
    }

    public void bufferCircle(int cx,int cy,int r,boolean filled) {
        if (filled) {
            for(int dy=-r;dy<=r;dy++) {
                int dx=iSqrt(r*r-dy*dy);
                bufferDrawLine(cx-dx,cy+dy,cx+dx,cy+dy);
            }
        } else {
            int x=0,y=r,d=3-2*r;
            while(x<=y) {
                bufferSetPixel(cx+x,cy+y);bufferSetPixel(cx-x,cy+y);
                bufferSetPixel(cx+x,cy-y);bufferSetPixel(cx-x,cy-y);
                bufferSetPixel(cx+y,cy+x);bufferSetPixel(cx-y,cy+x);
                bufferSetPixel(cx+y,cy-x);bufferSetPixel(cx-y,cy-x);
                if(d<0)d+=4*x+6;else{d+=4*(x-y)+10;y--;}
                x++;
            }
        }
    }

    public void bufferDrawText(int x,int y,String s) {
        if(s==null)return;
        for(int i=0;i<s.length();i++) drawChar5x7(x+i*6,y,s.charAt(i));
    }

    public void bufferDrawImage(int imgIdx,int srcX,int srcY,
                                 int srcW,int srcH,int dstX,int dstY) {
        if(imgIdx<0||imgIdx>=imageCount||imageCache[imgIdx]==null)return;
        Image img=imageCache[imgIdx];
        if(srcW<=0)srcW=img.getWidth(); if(srcH<=0)srcH=img.getHeight();
        int[] px=new int[srcW*srcH];
        try{img.getRGB(px,0,srcW,srcX,srcY,srcW,srcH);}catch(Exception e){return;}
        for(int row=0;row<srcH;row++) for(int col=0;col<srcW;col++) {
            int dx=dstX+col, dy=dstY+row;
            if(dx<0||dx>=width||dy<0||dy>=height)continue;
            int sp=px[row*srcW+col], sa=(sp>>24)&0xFF;
            if(sa==0)continue;
            if(sa==255){backbuffer[dy*width+dx]=sp;continue;}
            int dp=backbuffer[dy*width+dx];
            int nr=(((sp>>16)&0xFF)*sa+((dp>>16)&0xFF)*(255-sa))>>8;
            int ng=(((sp>>8)&0xFF)*sa+((dp>>8)&0xFF)*(255-sa))>>8;
            int nb=((sp&0xFF)*sa+(dp&0xFF)*(255-sa))>>8;
            backbuffer[dy*width+dx]=0xFF000000|(nr<<16)|(ng<<8)|nb;
        }
    }

    // ================================================================
    // Effect control
    // ================================================================

    public void startEffect(int id) {
        stopEffect();
        currentEffect=id;
        if(id==FX_FADE_IN)fadeAlpha=255;
        if(id==FX_FADE_OUT)fadeAlpha=0;
        running=true;
        animThread=new Thread(this);
        animThread.start();
    }

    public void stopEffect() {
        running=false; currentEffect=FX_NONE;
        if(animThread!=null) {
            for(int i=0;i<10&&animThread.isAlive();i++)
                try{Thread.sleep(50);}catch(Exception e2){}
            animThread=null;
        }
    }

    public void setFps(int f){fps=f<1?1:f>60?60:f;}

    public void renderFrame() {
        renderEffect(currentEffect);
        drawSpritesToBuf(); drawParticlesToBuf(); flushBuffer();
    }

    public void run() {
        long ms=1000L/fps;
        while(running) {
            long t0=System.currentTimeMillis();
            renderEffect(currentEffect);
            updateParticles();
            drawSpritesToBuf(); drawParticlesToBuf(); flushBuffer();
            tick++;
            long sl=ms-(System.currentTimeMillis()-t0);
            if(sl>0)try{Thread.sleep(sl);}catch(Exception e){}
        }
    }

    private void renderEffect(int id) {
        switch(id) {
            case FX_PLASMA:       renderPlasma();       break;
            case FX_STARFIELD:    renderStarfield();    break;
            case FX_FIRE:         renderFire();         break;
            case FX_MATRIX:       renderMatrix();       break;
            case FX_TUNNEL:       renderTunnel();       break;
            case FX_WAVE:         renderWave();         break;
            case FX_PARTICLES:    clearBuffer(bgColor); break;
            case FX_SCANLINES:    renderScanlines();    break;
            case FX_FADE_IN:      renderFadeIn();       break;
            case FX_FADE_OUT:     renderFadeOut();      break;
            case FX_CHECKERBOARD: renderCheckerboard(); break;
            case FX_SPECTRUM:     renderSpectrum();     break;
            default:              clearBuffer(bgColor); break;
        }
    }

    // ================================================================
    // Flush: nearest-neighbour scale to physical screen
    // ================================================================

    private void flushBuffer() {
        Graphics g=getGraphics();
        if(scaleX==1&&scaleY==1&&offsetX==0&&offsetY==0) {
            g.drawImage(Image.createRGBImage(backbuffer,width,height,false),
                0,0,Graphics.TOP|Graphics.LEFT);
        } else {
            int pw=width*scaleX, ph=height*scaleY;
            int[] sc=new int[pw*ph];
            for(int sy2=0;sy2<ph;sy2++) {
                int sr=sy2/scaleY; if(sr>=height)sr=height-1;
                int sb=sr*width, db=sy2*pw;
                for(int sx2=0;sx2<pw;sx2++) {
                    int scc=sx2/scaleX; if(scc>=width)scc=width-1;
                    sc[db+sx2]=backbuffer[sb+scc];
                }
            }
            if(offsetX!=0||offsetY!=0){g.setColor(0,0,0);g.fillRect(0,0,screenW,screenH);}
            g.drawImage(Image.createRGBImage(sc,pw,ph,false),
                offsetX,offsetY,Graphics.TOP|Graphics.LEFT);
        }
        flushGraphics();
    }

    private void drawSpritesToBuf() {
        for(int id=0;id<spriteCount;id++) if(sprVisible[id])
            bufferDrawImage(sprImg[id],sprTx[id],sprTy[id],
                            sprW[id],sprH[id],sprX[id],sprY[id]);
    }

    // ================================================================
    // Input
    // ================================================================

    public void setKeyCallback(CanvasKeyCallback cb){keyCallback=cb;}
    protected void keyPressed(int k) {if(keyCallback!=null)keyCallback.onKeyPressed(k);}
    protected void keyReleased(int k){if(keyCallback!=null)keyCallback.onKeyReleased(k);}

    // ================================================================
    // Init
    // ================================================================

    private void clearBuffer(int c){for(int i=0;i<backbuffer.length;i++)backbuffer[i]=c;}

    private int randState=12345;
    private int fastRand(){
        randState^=(randState<<13);randState^=(randState>>7);randState^=(randState<<17);
        return randState<0?-randState:randState;
    }

    private void initEffectState() {
        for(int i=0;i<STAR_COUNT;i++){
            starX[i]=(fastRand()%width)-width/2;
            starY[i]=(fastRand()%height)-height/2;
            starZ[i]=fastRand()%8+1;
        }
        fireBuf=new int[width*height];
        matrixCols=width/8+1;
        matrixY=new int[matrixCols]; matrixSpeed=new int[matrixCols];
        for(int i=0;i<matrixCols;i++){
            matrixY[i]=-(fastRand()%height); matrixSpeed[i]=2+fastRand()%5;
        }
        tunnelDist=new int[width*height]; tunnelAngle=new int[width*height];
        for(int y=0;y<height;y++) for(int x=0;x<width;x++) {
            int dx=x-width/2, dy=y-height/2;
            int dist=iSqrt(dx*dx+dy*dy);
            tunnelDist [y*width+x]=dist>0?(64*64/dist):255;
            tunnelAngle[y*width+x]=iAtan2(dy,dx);
        }
    }

    // ================================================================
    // 5×7 bitmap font  (ASCII 32..90 = space..Z)
    // ================================================================

    private void drawChar5x7(int x,int y,char c) {
        if(c<32||c>90)c='?';
        int idx=(c-32)*5; if(idx+5>FONT5X7.length)return;
        for(int col=0;col<5;col++) {
            int bits=FONT5X7[idx+col]&0xFF;
            for(int row=0;row<7;row++)
                if((bits&(1<<row))!=0) bufferSetPixel(x+col,y+row);
        }
    }

    private static final byte[] FONT5X7 = {
        0x00,0x00,0x00,0x00,0x00, 0x00,0x00,0x5F,0x00,0x00,
        0x00,0x07,0x00,0x07,0x00, 0x14,0x7F,0x14,0x7F,0x14,
        0x24,0x2A,0x7F,0x2A,0x12, 0x23,0x13,0x08,0x64,0x62,
        0x36,0x49,0x55,0x22,0x50, 0x00,0x05,0x03,0x00,0x00,
        0x00,0x1C,0x22,0x41,0x00, 0x00,0x41,0x22,0x1C,0x00,
        0x14,0x08,0x3E,0x08,0x14, 0x08,0x08,0x3E,0x08,0x08,
        0x00,0x50,0x30,0x00,0x00, 0x08,0x08,0x08,0x08,0x08,
        0x00,0x60,0x60,0x00,0x00, 0x20,0x10,0x08,0x04,0x02,
        0x3E,0x51,0x49,0x45,0x3E, 0x00,0x42,0x7F,0x40,0x00,
        0x42,0x61,0x51,0x49,0x46, 0x21,0x41,0x45,0x4B,0x31,
        0x18,0x14,0x12,0x7F,0x10, 0x27,0x45,0x45,0x45,0x39,
        0x3C,0x4A,0x49,0x49,0x30, 0x01,0x71,0x09,0x05,0x03,
        0x36,0x49,0x49,0x49,0x36, 0x06,0x49,0x49,0x29,0x1E,
        0x00,0x36,0x36,0x00,0x00, 0x00,0x56,0x36,0x00,0x00,
        0x08,0x14,0x22,0x41,0x00, 0x14,0x14,0x14,0x14,0x14,
        0x00,0x41,0x22,0x14,0x08, 0x02,0x01,0x51,0x09,0x06,
        0x32,0x49,0x79,0x41,0x3E,
        0x7E,0x11,0x11,0x11,0x7E, 0x7F,0x49,0x49,0x49,0x36,
        0x3E,0x41,0x41,0x41,0x22, 0x7F,0x41,0x41,0x22,0x1C,
        0x7F,0x49,0x49,0x49,0x41, 0x7F,0x09,0x09,0x09,0x01,
        0x3E,0x41,0x49,0x49,0x7A, 0x7F,0x08,0x08,0x08,0x7F,
        0x00,0x41,0x7F,0x41,0x00, 0x20,0x40,0x41,0x3F,0x01,
        0x7F,0x08,0x14,0x22,0x41, 0x7F,0x40,0x40,0x40,0x40,
        0x7F,0x02,0x0C,0x02,0x7F, 0x7F,0x04,0x08,0x10,0x7F,
        0x3E,0x41,0x41,0x41,0x3E, 0x7F,0x09,0x09,0x09,0x06,
        0x3E,0x41,0x51,0x21,0x5E, 0x7F,0x09,0x19,0x29,0x46,
        0x46,0x49,0x49,0x49,0x31, 0x01,0x01,0x7F,0x01,0x01,
        0x3F,0x40,0x40,0x40,0x3F, 0x1F,0x20,0x40,0x20,0x1F,
        0x3F,0x40,0x38,0x40,0x3F, 0x63,0x14,0x08,0x14,0x63,
        0x07,0x08,0x70,0x08,0x07, 0x61,0x51,0x49,0x45,0x43,
    };

    // ================================================================
    // Accessors
    // ================================================================

    public int  getLogicalWidth()  { return width; }
    public int  getLogicalHeight() { return height; }
    public int  getCanvasWidth()   { return screenW; }
    public int  getCanvasHeight()  { return screenH; }
    public int  getTick()          { return tick; }
    public void resetTick()        { tick=0; }
    public int  getImageCount()    { return imageCount; }
    public int  getParticleCount() { return pCount; }
    public void clearParticles()   { pCount=0; }
    public String getPrimaryRoot() { return primaryRoot; }

    public String getStatus() {
        return "CanvasResources v2.0\n"
             + "  Screen  : " + screenW + "x" + screenH + "\n"
             + "  Logical : " + width   + "x" + height  + "\n"
             + "  Scale   : " + scaleX  + "x  off:" + offsetX + "," + offsetY + "\n"
             + "  Images  : " + imageCount  + "/" + MAX_IMAGES    + "\n"
             + "  Sprites : " + spriteCount + "/" + MAX_SPRITES   + "\n"
             + "  Particles:" + pCount      + "/" + MAX_PARTICLES + "\n"
             + "  Effect  : " + currentEffect + "  FPS:" + fps    + "\n"
             + "  Root    : " + (primaryRoot!=null?primaryRoot:"RMS only");
    }
}