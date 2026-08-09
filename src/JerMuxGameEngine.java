import javax.microedition.lcdui.*;
import java.util.*;

/**
 * JerMuxGameEngine — JERMER v1.6 Native Game Engine
 *
 * Provides a native sprite/physics/render pipeline that the JERMER VM
 * delegates to when running in game-mode.  All heavy lifting (physics
 * step, collision, rendering) happens in Java so the bytecode budget
 * per frame stays small.
 *
 * J2ME constraints respected:
 *  - No generics: Vector + Hashtable only
 *  - No reflection
 *  - No floating point: integer math throughout
 *  - Memory-light: minimal per-sprite allocation
 */
public class JerMuxGameEngine {

    // ---- Constants -----------------------------------------------
    public static final int MAX_SPRITES    = 64; // v1.6: doubled
    public static final int MAX_CHANNELS   = 4;
    public static final int MAX_TILEMAPS   = 4;
    public static final int MAX_PARTICLES  = 512; // v2.0: raised to 512
    public static final int DEFAULT_FPS    = 30;

    // ---- State ---------------------------------------------------
    private boolean active       = false;
    private int     targetFPS    = DEFAULT_FPS;
    private int     currentFPS   = 0;
    private String  loopFunction = null;

    // Sprites: indexed by sprite-id (0..MAX_SPRITES-1)
    private SpriteData[] sprites = new SpriteData[MAX_SPRITES];

    // Tilemaps: indexed by map-id (0..MAX_TILEMAPS-1)
    private TilemapData[] tilemaps = new TilemapData[MAX_TILEMAPS];

    // Particles pool
    private ParticleData[] particles = new ParticleData[MAX_PARTICLES];

    // Camera
    private int camX = 0, camY = 0;
    private int camFollowId = -1;
    private int camMinX = -9999, camMinY = -9999;
    private int camMaxX = 9999,  camMaxY = 9999;
    private int shakeTimer = 0, shakeIntensity = 0;

    // Input state
    private int  currentKey      = 0;
    private int  prevKey         = 0;
    private boolean keyPressed   = false;
    private boolean keyReleased  = false;
    private int  touchX = -1, touchY = -1;
    private int  tapX   = -1, tapY   = -1;

    // Timing
    private long frameStart = 0;
    private long frameBudget = 1000 / DEFAULT_FPS;

    // Canvas reference for rendering
    private JermerCanvas canvasRef;

    // Compiler reference for calling user functions
    private JermerCompiler vm;

    // VirtualFS reference for real sprite image/GIF loading (v2.1).
    // May be null if the caller never wires it up -- loadImage() then
    // just no-ops and sprites keep rendering as color rectangles, same
    // as before this feature existed, instead of throwing.
    private VirtualFS vfs;

    public void setVFS(VirtualFS vfs) { this.vfs = vfs; }

    // FPS tracking
    private long fpsTimer    = 0;
    private int  frameCount  = 0;

    // ---- Constructor ---------------------------------------------

    public JerMuxGameEngine(JermerCanvas canvas, JermerCompiler compiler) {
        this.canvasRef = canvas;
        this.vm        = compiler;
        // Pre-fill particle pool
        for (int i = 0; i < MAX_PARTICLES; i++)
            particles[i] = new ParticleData();
    }

    // ==========================================================
    // Lifecycle
    // ==========================================================

    public boolean isAvailable() { return canvasRef != null; }
    public boolean isActive()    { return active; }

    public void setActive(boolean on) {
        active = on;
        if (on) frameStart = System.currentTimeMillis();
    }

    public void setTargetFPS(int fps) {
        if (fps <= 0) fps = 1;
        if (fps > 60) fps = 60;
        targetFPS    = fps;
        frameBudget  = 1000 / fps;
    }

    public void setLoopFunction(String funcName) {
        loopFunction = funcName;
    }

    public String getLoopFunctionName() { return loopFunction; }

    public int getCurrentFPS() { return currentFPS; }

    // ==========================================================
    // Per-frame update (called by JerMux main loop)
    // ==========================================================

    /**
     * Call once per frame from the MIDlet run loop.
     * Returns the output string from the user function (for debug).
     */
    public String update(String bytecodeStr) {
        if (!active) return "";
        frameStart = System.currentTimeMillis();

        // 1. Update physics for all sprites
        updatePhysics();

        // 2. Update particles
        updateParticles();

        // 3. Camera follow
        if (camFollowId >= 0 && camFollowId < MAX_SPRITES && sprites[camFollowId] != null) {
            SpriteData s = sprites[camFollowId];
            camX = s.x - (canvasRef != null ? canvasRef.getwidth()  / 2 : 64);
            camY = s.y - (canvasRef != null ? canvasRef.getheight() / 2 : 64);
            clampCamera();
        }

        // 4. Call user logic function
        String out = "";
        if (loopFunction != null && bytecodeStr != null && vm != null) {
            try {
                // Inject a 'call <loopFunction>' prefix into bytecode execution
                // by using a micro-program that calls the function
                // We rely on the VM's run() method; inject via a single-line script
                // executed at the start-of-program label:
                // This is handled externally by JerMux.launchCanvasScript which
                // keeps the full bytecode and calls vm.callFunction().
                // Here we just tick the vm step counter reset.
                vm.resetStepCounter();
            } catch (Exception e) { out = "[ERR] " + e.getMessage(); }
        }

        // 5. Advance any animated (GIF) sprite images
        updateSpriteImageAnim();

        // 6. Render
        renderFrame();

        // 7. FPS tracking
        frameCount++;
        long now = System.currentTimeMillis();
        if (now - fpsTimer >= 1000) {
            currentFPS = frameCount;
            frameCount = 0;
            fpsTimer   = now;
        }

        // 7. Frame timing — sleep to hit target FPS
        long elapsed = now - frameStart;
        if (elapsed < frameBudget) {
            try { Thread.sleep(frameBudget - elapsed); } catch (Exception e) {}
        }

        // 8. Decay screen shake
        if (shakeTimer > 0) shakeTimer -= (int)(frameBudget);

        // 9. Clear per-frame input events
        keyPressed  = (currentKey != prevKey && currentKey != 0);
        keyReleased = (currentKey == 0 && prevKey != 0);
        prevKey     = currentKey;
        tapX = -1; tapY = -1;

        return out;
    }

    // ==========================================================
    // Physics
    // ==========================================================

    private void updatePhysics() {
        int screenW = canvasRef != null ? canvasRef.getwidth()  : 240;
        int screenH = canvasRef != null ? canvasRef.getheight() : 320;

        for (int i = 0; i < MAX_SPRITES; i++) {
            SpriteData s = sprites[i];
            if (s == null || !s.active) continue;

            // v1.6 movement type handling
            String mt = s.movType != null ? s.movType : "none";

            if (mt.equals("platform")) {
                s.vy += s.gravity;
                s.x += s.vx;
                s.y += s.vy;
                // Clamp to screen bottom
                if (s.y + s.h > screenH) { s.y = screenH - s.h; s.vy = 0; }
                if (s.x < 0) s.x = 0;
                if (s.x + s.w > screenW) s.x = screenW - s.w;

            } else if (mt.equals("spaceship")) {
                s.x += s.vx;
                s.y += s.vy;
                // Wrap or clamp
                if (s.bounceEdges || s.wrapEdges) {
                    if (s.x < 0) s.x = s.wrapEdges ? screenW : 0;
                    if (s.x + s.w > screenW) s.x = s.wrapEdges ? -s.w : screenW - s.w;
                    if (s.y < 0) s.y = s.wrapEdges ? screenH : 0;
                    if (s.y + s.h > screenH) s.y = s.wrapEdges ? -s.h : screenH - s.h;
                }

            } else if (mt.equals("bounce")) {
                s.x += s.vx;
                s.y += s.vy;
                if (s.x <= 0 || s.x + s.w >= screenW) { s.vx = -s.vx; s.x += s.vx; }
                if (s.y <= 0 || s.y + s.h >= screenH) { s.vy = -s.vy; s.y += s.vy; }

            } else if (mt.equals("follow")) {
                // Follow sprite 1 (the typical player)
                SpriteData target = sprites.length > 1 ? sprites[1] : null;
                if (target != null && target.active) {
                    int dx = target.x - s.x;
                    int dy = target.y - s.y;
                    int spd = s.speed > 0 ? s.speed : 2;
                    if (Math.abs(dx) > spd) s.x += (dx > 0) ? spd : -spd;
                    if (Math.abs(dy) > spd) s.y += (dy > 0) ? spd : -spd;
                }

            } else if (mt.equals("wander")) {
                s.wanderTimer--;
                if (s.wanderTimer <= 0) {
                    s.wanderTimer = 20 + (int)(pseudoRand() % 40);
                    int dir = (int)(pseudoRand() % 4);
                    int spd = s.speed > 0 ? s.speed : 2;
                    s.wanderDX = dir == 0 ? spd : dir == 1 ? -spd : 0;
                    s.wanderDY = dir == 2 ? spd : dir == 3 ? -spd : 0;
                }
                s.x += s.wanderDX;
                s.y += s.wanderDY;
                if (s.bounceEdges) {
                    if (s.x < 0 || s.x + s.w > screenW) { s.wanderDX = -s.wanderDX; s.x += s.wanderDX*2; }
                    if (s.y < 0 || s.y + s.h > screenH) { s.wanderDY = -s.wanderDY; s.y += s.wanderDY*2; }
                }

            } else if (mt.equals("patrol")) {
                int spd = s.speed > 0 ? s.speed : 2;
                s.x += spd * (s.flipH ? -1 : 1);
                if (s.x < 0) { s.x = 0; s.flipH = false; }
                if (s.x + s.w > screenW) { s.x = screenW - s.w; s.flipH = true; }

            } else {
                // "none" or unrecognized — standard velocity + gravity
                s.vy += s.gravity;
                s.x += s.vx;
                s.y += s.vy;
            }

            // Advance animation frame
            if (s.animPlaying && s.animFrames != null && s.animFrames.length > 0) {
                s.animTimer++;
                if (s.animTimer >= s.animDelay) {
                    s.animTimer  = 0;
                    s.animCursor = (s.animCursor + 1) % s.animFrames.length;
                    s.frame      = s.animFrames[s.animCursor];
                }
            }
        }
    }

    // ==========================================================
    // Collision
    // ==========================================================

    public boolean spritesCollide(int id1, int id2) {
        if (id1 < 0 || id1 >= MAX_SPRITES) return false;
        if (id2 < 0 || id2 >= MAX_SPRITES) return false;
        SpriteData a = sprites[id1];
        SpriteData b = sprites[id2];
        if (a == null || !a.active || b == null || !b.active) return false;
        // AABB using collision box offsets
        int ax1 = a.x + a.bx, ay1 = a.y + a.by;
        int ax2 = ax1 + a.bw, ay2 = ay1 + a.bh;
        int bx1 = b.x + b.bx, by1 = b.y + b.by;
        int bx2 = bx1 + b.bw, by2 = by1 + b.bh;
        return ax1 < bx2 && ax2 > bx1 && ay1 < by2 && ay2 > by1;
    }

    public boolean tileCollide(int mapId, int spriteId) {
        if (mapId < 0 || mapId >= MAX_TILEMAPS) return false;
        TilemapData map = tilemaps[mapId];
        if (map == null) return false;
        if (spriteId < 0 || spriteId >= MAX_SPRITES) return false;
        SpriteData s = sprites[spriteId];
        if (s == null || !s.active) return false;

        // Check all four corners of the sprite's collision box
        int bx1 = s.x + s.bx, by1 = s.y + s.by;
        int bx2 = bx1 + s.bw - 1, by2 = by1 + s.bh - 1;

        if (isSolidTile(map, bx1, by1)) return true;
        if (isSolidTile(map, bx2, by1)) return true;
        if (isSolidTile(map, bx1, by2)) return true;
        if (isSolidTile(map, bx2, by2)) return true;
        return false;
    }

    private boolean isSolidTile(TilemapData map, int worldX, int worldY) {
        int tx = worldX / map.tileSize;
        int ty = worldY / map.tileSize;
        if (tx < 0 || tx >= map.width || ty < 0 || ty >= map.height) return false;
        int tile = map.tiles[ty * map.width + tx];
        return tile > 0; // Tile 0 = empty/passable, anything else = solid
    }

    // ==========================================================
    // Rendering
    // ==========================================================

    private void renderFrame() {
        if (canvasRef == null) return;

        // Apply screen shake offset
        int shakeOX = 0, shakeOY = 0;
        if (shakeTimer > 0) {
            shakeOX = (JerMuxGameEngine.pseudoRand() % (shakeIntensity * 2)) - shakeIntensity;
            shakeOY = (JerMuxGameEngine.pseudoRand() % (shakeIntensity * 2)) - shakeIntensity;
        }

        // Clear screen
        canvasRef.clearScreen();

        // Draw tilemaps (layer 0 by convention)
        for (int i = 0; i < MAX_TILEMAPS; i++) {
            TilemapData map = tilemaps[i];
            if (map == null) continue;
            drawTilemap(map, shakeOX, shakeOY);
        }

        // Sort sprites by layer (simple insertion sort — MAX_SPRITES is tiny)
        int[] order = new int[MAX_SPRITES];
        int   count = 0;
        for (int i = 0; i < MAX_SPRITES; i++)
            if (sprites[i] != null && sprites[i].active && sprites[i].visible)
                order[count++] = i;
        // Insertion sort by layer
        for (int i = 1; i < count; i++) {
            int key = order[i]; int j = i - 1;
            while (j >= 0 && sprites[order[j]].layer > sprites[key].layer) {
                order[j+1] = order[j]; j--;
            }
            order[j+1] = key;
        }

        // Draw sprites
        for (int i = 0; i < count; i++) {
            SpriteData s = sprites[order[i]];
            int drawX = s.x - camX + shakeOX;
            int drawY = s.y - camY + shakeOY;
            if (s.flipH) drawX = canvasRef.getwidth() - drawX - s.w;

            if (s.img != null) {
                // v2.1: real decoded image/GIF frame — replaces the flat
                // color rect. flipH is baked into the blit itself (rather
                // than the drawX shift above) so the image mirrors in
                // place instead of jumping to the opposite screen edge.
                int[] rgb = s.img.getFrameRGB(s.imgFrame);
                int unflippedX = s.x - camX + shakeOX;
                canvasRef.drawImageRGB(rgb, s.img.width, s.img.height,
                    unflippedX, drawY, s.flipH, s.alpha);
            } else {
                canvasRef.setColor((s.color >> 16) & 0xFF, (s.color >> 8) & 0xFF, s.color & 0xFF);
                canvasRef.fillRectC(drawX, drawY, s.w, s.h);
            }
            // Draw label if set
            if (s.label != null && s.label.length() > 0)
                canvasRef.drawTextC(drawX + s.labelOX, drawY + s.labelOY, s.label);
        }

        // Draw particles
        for (int i = 0; i < MAX_PARTICLES; i++) {
            ParticleData p = particles[i];
            if (!p.active) continue;
            int px = p.x - camX + shakeOX;
            int py = p.y - camY + shakeOY;
            canvasRef.setColor((p.color >> 16) & 0xFF, (p.color >> 8) & 0xFF, p.color & 0xFF);
            canvasRef.fillRectC(px, py, 2, 2);
        }

        canvasRef.refresh();
    }

    private void drawTilemap(TilemapData map, int shakeOX, int shakeOY) {
        if (canvasRef == null) return;
        int screenW = canvasRef.getwidth();
        int screenH = canvasRef.getheight();
        int ts = map.tileSize;

        int startTX = camX / ts;
        int startTY = camY / ts;
        int endTX   = (camX + screenW) / ts + 1;
        int endTY   = (camY + screenH) / ts + 1;

        if (startTX < 0) startTX = 0;
        if (startTY < 0) startTY = 0;
        if (endTX > map.width)  endTX = map.width;
        if (endTY > map.height) endTY = map.height;

        for (int ty = startTY; ty < endTY; ty++) {
            for (int tx = startTX; tx < endTX; tx++) {
                int tile = map.tiles[ty * map.width + tx];
                if (tile == 0) continue;
                int dx = tx * ts - camX + shakeOX;
                int dy = ty * ts - camY + shakeOY;
                // Color by tile ID (basic palette — replace with atlas lookup if available)
                int c = tileColor(tile);
                canvasRef.setColor((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF);
                canvasRef.fillRectC(dx, dy, ts, ts);
                // Draw thin grid line
                canvasRef.setColor(0, 0, 0);
                canvasRef.drawRectC(dx, dy, ts, ts);
            }
        }
    }

    private int tileColor(int tile) {
        // Simple palette for un-textured tilemaps
        switch (tile % 8) {
            case 1: return 0x228B22; // grass green
            case 2: return 0x8B4513; // dirt brown
            case 3: return 0x808080; // stone grey
            case 4: return 0x1E90FF; // water blue
            case 5: return 0xFFD700; // gold/lava
            case 6: return 0x8B0000; // red brick
            case 7: return 0xC0C0C0; // metal
            default: return 0x404040;
        }
    }

    // ==========================================================
    // Particles
    // ==========================================================

    private void updateParticles() {
        long now = System.currentTimeMillis();
        for (int i = 0; i < MAX_PARTICLES; i++) {
            ParticleData p = particles[i];
            if (!p.active) continue;
            p.x += p.vx;
            p.y += p.vy;
            p.vy += 1; // gravity on particles
            if (now >= p.expiry) p.active = false;
        }
    }

    public void emitParticles(int x, int y, int count, int vx, int vy, int color, int lifetime) {
        long expiry = System.currentTimeMillis() + lifetime;
        int emitted = 0;
        for (int i = 0; i < MAX_PARTICLES && emitted < count; i++) {
            ParticleData p = particles[i];
            if (p.active) continue;
            p.active = true;
            p.x = x; p.y = y;
            // Spread particles randomly around base velocity
            p.vx = vx + (pseudoRand() % 5) - 2;
            p.vy = vy + (pseudoRand() % 5) - 2;
            p.color  = color;
            p.expiry = expiry;
            emitted++;
        }
    }

    /**
     * Advance the current frame of any sprite carrying an animated GIF
     * image, respecting each frame's own decoded delay (GifDecoderJ2ME
     * per-frame timing from the Graphic Control Extension), so playback
     * speed matches the source file instead of the game's own FPS.
     */
    private void updateSpriteImageAnim() {
        long now = System.currentTimeMillis();
        for (int i = 0; i < MAX_SPRITES; i++) {
            SpriteData s = sprites[i];
            if (s == null || s.img == null || !s.img.animated) continue;
            if (now < s.imgNextTickAt) continue;
            s.imgFrame = (s.imgFrame + 1) % s.img.frameCount;
            s.imgNextTickAt = now + s.img.getDelay(s.imgFrame);
        }
    }

    private static int pseudoRandState = 12345;
    private static int pseudoRand() {
        pseudoRandState = pseudoRandState * 1664525 + 1013904223;
        return (pseudoRandState >>> 1) & 0x7FFFFFFF;
    }

    // ==========================================================
    // Sprite management
    // ==========================================================

    public void createSprite(int id, int x, int y, int w, int h) {
        if (id < 0 || id >= MAX_SPRITES) return;
        SpriteData s = new SpriteData();
        s.id = id; s.x = x; s.y = y; s.w = w; s.h = h;
        s.bx = 0; s.by = 0; s.bw = w; s.bh = h;
        s.color  = 0xFFFFFF;
        s.active = true;
        s.visible = true;
        s.layer  = 0;
        sprites[id] = s;
    }

    public void deleteSprite(int id) {
        if (id >= 0 && id < MAX_SPRITES) sprites[id] = null;
    }

    /**
     * v2.1: real image/GIF loading (previously a no-op placeholder --
     * sprites only ever drew as flat-color rectangles). Loads the file
     * through VirtualFS (so it works for assets on JSR-75/SD storage or
     * packaged into a .pkg, not just JAR resources), sniffs GIF vs
     * PNG/JPEG, and decodes via ImageAssetJ2ME. Silently no-ops (keeping
     * the sprite's existing rect-color fallback) if vfs isn't wired up,
     * the file isn't found, or the format can't be decoded on this
     * device -- a bad asset path should never crash the game loop.
     */
    public void loadImage(int id, String filename) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        if (vfs == null || filename == null || filename.length() == 0) return;

        byte[] data = vfs.readImageBytes(filename);
        if (data == null) return; // asset not found -- keep rect fallback

        ImageAssetJ2ME asset = ImageAssetJ2ME.load(data);
        if (asset == null) return; // undecodable on this device -- keep rect fallback

        SpriteData s = sprites[id];
        s.img           = asset;
        s.imgFrame      = 0;
        s.imgNextTickAt = System.currentTimeMillis() + asset.getDelay(0);
        // Size the sprite (and its default collision box) to the real
        // image dimensions unless the script already gave it an explicit
        // box via spritebox — createSprite() sets bx/by/bw/bh = 0,0,w,h,
        // so a box still matching the pre-load w/h means "never customized".
        boolean boxMatchesOldSize = (s.bx == 0 && s.by == 0 && s.bw == s.w && s.bh == s.h);
        s.w = asset.width;
        s.h = asset.height;
        if (boxMatchesOldSize) { s.bw = asset.width; s.bh = asset.height; }
    }

    public void setSpriteImage(int id, String filename) {
        loadImage(id, filename);
    }

    /** True if sprite id has a real decoded image (vs. the color-rect fallback). */
    public boolean spriteHasImage(int id) {
        return id >= 0 && id < MAX_SPRITES && sprites[id] != null && sprites[id].img != null;
    }

    /** Clear a sprite's loaded image, reverting it to the color-rect fallback. */
    public void clearSpriteImage(int id) {
        if (id >= 0 && id < MAX_SPRITES && sprites[id] != null) sprites[id].img = null;
    }

    public void setSpriteColor(int id, int r, int g, int b) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].color = ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public void moveSprite(int id, int x, int y) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].x = x;
        sprites[id].y = y;
    }

    public int getSpriteX(int id) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return 0;
        return sprites[id].x;
    }

    public int getSpriteY(int id) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return 0;
        return sprites[id].y;
    }

    public void setSpriteVel(int id, int vx, int vy) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].vx = vx;
        sprites[id].vy = vy;
    }

    public void setSpriteGravity(int id, int gravity) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].gravity = gravity;
    }

    public void setSpriteBox(int id, int bx, int by, int bw, int bh) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        SpriteData s = sprites[id];
        s.bx = bx; s.by = by; s.bw = bw; s.bh = bh;
    }

    public void setSpriteLayer(int id, int layer) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].layer = layer;
    }

    public void setSpriteFlip(int id, boolean h, boolean v) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].flipH = h;
        sprites[id].flipV = v;
    }

    public void setSpriteAnim(int id, int[] frames, int delay) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        SpriteData s = sprites[id];
        s.animFrames = frames;
        s.animDelay  = delay > 0 ? delay : 1;
        s.animTimer  = 0;
        s.animCursor = 0;
    }

    public void playSpriteAnim(int id) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].animPlaying = true;
    }

    public void stopSpriteAnim(int id) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].animPlaying = false;
    }

    public void setSpriteVisible(int id, boolean visible) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].visible = visible;
    }

    public void setSpriteLabel(int id, String label, int ox, int oy) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].label   = label;
        sprites[id].labelOX = ox;
        sprites[id].labelOY = oy;
    }

    // ==========================================================
    // Tilemap management
    // ==========================================================

    public void createTilemap(int id, int tileSize, int[] tiles, int w, int h) {
        if (id < 0 || id >= MAX_TILEMAPS) return;
        TilemapData map = new TilemapData();
        map.id = id; map.tileSize = tileSize;
        map.tiles = tiles; map.width = w; map.height = h;
        tilemaps[id] = map;
    }

    public void setTilemapImage(int id, String filename) {
        // Placeholder for atlas image loading
    }

    public int getTile(int mapId, int tx, int ty) {
        if (mapId < 0 || mapId >= MAX_TILEMAPS) return 0;
        TilemapData map = tilemaps[mapId];
        if (map == null || tx < 0 || tx >= map.width || ty < 0 || ty >= map.height) return 0;
        return map.tiles[ty * map.width + tx];
    }

    public void setTile(int mapId, int tx, int ty, int tileNum) {
        if (mapId < 0 || mapId >= MAX_TILEMAPS) return;
        TilemapData map = tilemaps[mapId];
        if (map == null || tx < 0 || tx >= map.width || ty < 0 || ty >= map.height) return;
        map.tiles[ty * map.width + tx] = tileNum;
    }

    // ==========================================================
    // Camera
    // ==========================================================

    public void setCamera(int x, int y) {
        camFollowId = -1;
        camX = x; camY = y;
        clampCamera();
    }

    public void cameraFollow(int spriteId) {
        camFollowId = spriteId;
    }

    public void setCameraBounds(int minX, int minY, int maxX, int maxY) {
        camMinX = minX; camMinY = minY; camMaxX = maxX; camMaxY = maxY;
    }

    private void clampCamera() {
        if (camX < camMinX) camX = camMinX;
        if (camY < camMinY) camY = camMinY;
        if (camX > camMaxX) camX = camMaxX;
        if (camY > camMaxY) camY = camMaxY;
    }

    public void shake(int duration, int intensity) {
        shakeTimer     = duration;
        shakeIntensity = intensity > 0 ? intensity : 1;
    }

    // ==========================================================
    // Input
    // ==========================================================

    // ---- J2ME key-code → JERMER constant mapping --------------------
    // JERMER uses its own 5 constants (matching Canvas game-action values):
    //   KEY_UP=-1  KEY_DOWN=-2  KEY_LEFT=-3  KEY_RIGHT=-4  KEY_FIRE=-5
    //
    // J2ME Canvas.getGameAction() is unreliable across MTK/Nokia/Samsung
    // handsets, so we normalise here using both the standard game-action
    // codes AND every common raw keyCode variant seen in the wild.
    //
    // Raw keyCodes covered:
    //   Canvas UP=-1 / Nokia -1 / ITU-T 2='2'(50)
    //   Canvas DOWN=-2 / Nokia -2 / ITU-T 8='8'(56)
    //   Canvas LEFT=-3 / Nokia -3 / ITU-T 4='4'(52)
    //   Canvas RIGHT=-4 / Nokia -4 / ITU-T 6='6'(54)
    //   Canvas FIRE=-5 / Nokia centre/-7 / ITU-T 5='5'(53) / OK(21) / ENTER(10/13)
    //   Soft-left=-6,-21 / Soft-right=-7,-22 / BACK=-8,-11,-12
    //   Numeric row: 0-9 stored as positive char codes 48-57
    //   Star '*'=42  Hash '#'=35

    private static int mapKeyCode(int raw) {
        // Already a JERMER constant — pass through unchanged
        if (raw >= -5 && raw <= -1) return raw;

        switch (raw) {
            // ---- D-pad / navigation cluster ----
            // UP
            case -1: case 1:                        // Canvas.UP, game action 1
            case 50:                                // key '2' (ITU-T up)
            case -57: case -167:                    // Sony/Motorola up variants
                return KEY_UP;

            // DOWN
            case -2: case 6:                        // Canvas.DOWN, game action 6
            case 56:                                // key '8' (ITU-T down)
            case -58: case -168:
                return KEY_DOWN;

            // LEFT
            case -3: case 2:                        // Canvas.LEFT, game action 2
            case 52:                                // key '4' (ITU-T left)
            case -59: case -165:
                return KEY_LEFT;

            // RIGHT
            case -4: case 5:                        // Canvas.RIGHT, game action 5
            case 54:                                // key '6' (ITU-T right)
            case -60: case -166:
                return KEY_RIGHT;

            // FIRE / OK / centre
            case -5: case 8:                        // Canvas.FIRE, game action 8
            case 53:                                // key '5' (ITU-T fire)
            case 10: case 13:                       // ENTER / newline
            case 21:                                // DPAD_CENTER (MIDP2)
            case -20: case -23:                     // Nokia centre, Motorola
                return KEY_FIRE;

            // ---- Numeric keys (raw char codes) ----
            // NOTE: 50='2'/UP, 52='4'/LEFT, 53='5'/FIRE, 54='6'/RIGHT, 56='8'/DOWN
            // are already handled above as D-pad; only remaining digits listed here.
            case 48: return KEY_NUM0;
            case 49: return KEY_NUM1;
            case 51: return KEY_NUM3;
            case 55: return KEY_NUM7;
            case 57: return KEY_NUM9;
            case 42: return KEY_STAR;   // '*'
            case 35: return KEY_HASH;   // '#'

            // ---- Soft / function keys ----
            case -6: case -21: return KEY_SOFT1;
            case -7: case -22: return KEY_SOFT2;    // may overlap Nokia centre
            case -8: case -11: case -12: return KEY_BACK;

            default: return raw;        // unknown — pass raw value through
        }
    }

    // JERMER key constants (KEY_UP..KEY_FIRE match Canvas game-action values)
    public static final int KEY_UP    = -1;
    public static final int KEY_DOWN  = -2;
    public static final int KEY_LEFT  = -3;
    public static final int KEY_RIGHT = -4;
    public static final int KEY_FIRE  = -5;
    // Extended constants (positive so they don't conflict with game actions)
    public static final int KEY_SOFT1 = -6;
    public static final int KEY_SOFT2 = -7;
    public static final int KEY_BACK  = -8;
    public static final int KEY_NUM0  = 48;
    public static final int KEY_NUM1  = 49;
    public static final int KEY_NUM2  = 50;
    public static final int KEY_NUM3  = 51;
    public static final int KEY_NUM4  = 52;
    public static final int KEY_NUM5  = 53;
    public static final int KEY_NUM6  = 54;
    public static final int KEY_NUM7  = 55;
    public static final int KEY_NUM8  = 56;
    public static final int KEY_NUM9  = 57;
    public static final int KEY_STAR  = 42;
    public static final int KEY_HASH  = 35;

    /** Called by JermerCanvas key handlers */
    public void onKeyEvent(int key, boolean pressed) {
        int mapped = mapKeyCode(key);
        if (pressed) currentKey = mapped;
        else if (currentKey == mapped) currentKey = 0;
    }

    /** Called by JermerCanvas pointer handlers (MIDP 2.0) */
    public void onPointerEvent(int x, int y, boolean tap) {
        touchX = x; touchY = y;
        if (tap) { tapX = x; tapY = y; }
    }

    public int     getCurrentKey()    { return currentKey; }
    public boolean isKeyJustPressed() { return keyPressed; }
    public boolean isKeyJustReleased(){ return keyReleased; }
    public int     getTouchX()        { return touchX; }
    public int     getTouchY()        { return touchY; }
    public int     getTapX()          { return tapX; }
    public int     getTapY()          { return tapY; }

    // ==========================================================
    // Audio (channel-based stubs — MMAPI optional)
    // ==========================================================

    public void soundPlay(int channel, String file, boolean loop) {
        // Stub: full impl requires MMAPI (JSR-135)
        // Silently ignored on unsupported devices
    }

    public void soundStop(int channel) {}

    public void soundVolume(int channel, int vol) {}

    public void musicPlay(String file) {}

    public void musicStop() {}

    public void musicVolume(int vol) {}

    // ==========================================================
    // v1.6 Movement System
    // ==========================================================

    /** Set sprite movement type: "none","platform","spaceship","bounce","follow","wander","patrol" */
    public void setSpriteMovementType(int id, String type) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].movType = type != null ? type.toLowerCase() : "none";
    }

    public void setSpriteSpeed(int id, int speed) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].speed = speed;
    }

    public void setSpriteBounce(int id, boolean on) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].bounceEdges = on;
    }

    public void setSpriteWrap(int id, boolean on) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].wrapEdges = on;
    }

    public void setSpriteGroup(int id, int group) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].group = group;
    }

    public boolean groupCollide(int grp1, int grp2) {
        for (int i = 0; i < MAX_SPRITES; i++) {
            SpriteData a = sprites[i];
            if (a == null || !a.active || a.group != grp1) continue;
            for (int j = 0; j < MAX_SPRITES; j++) {
                SpriteData b = sprites[j];
                if (b == null || !b.active || b.group != grp2) continue;
                if (spritesCollide(i, j)) return true;
            }
        }
        return false;
    }

    public void setSpriteAlpha(int id, int alpha) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].alpha = (alpha < 0) ? 0 : (alpha > 255) ? 255 : alpha;
    }

    public void setSpriteTint(int id, int r, int g, int b) {
        setSpriteColor(id, r, g, b);
    }

    public void setSpriteScale(int id, int sx, int sy) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].scaleX = sx;
        sprites[id].scaleY = sy;
    }

    public void setSpriteRotation(int id, int angle) {
        if (id < 0 || id >= MAX_SPRITES || sprites[id] == null) return;
        sprites[id].rotation = angle;
    }

    // ==========================================================
    // v1.6 Camera Extensions
    // ==========================================================

    private int cameraZoom  = 100; // 100 = 1x, 200 = 2x
    private int cameraSmooth = 100;
    private int deadZoneX = 0, deadZoneY = 0, deadZoneW = 0, deadZoneH = 0;

    public void setCameraZoom(int level) {
        cameraZoom = (level < 10) ? 10 : (level > 400) ? 400 : level;
    }

    public void setCameraSmooth(int speed) {
        cameraSmooth = (speed < 0) ? 0 : (speed > 100) ? 100 : speed;
    }

    public void setCameraDeadZone(int x, int y, int w, int h) {
        deadZoneX = x; deadZoneY = y; deadZoneW = w; deadZoneH = h;
    }

    // ==========================================================
    // v1.6 Particle Emitter System
    // ==========================================================

    private static final int MAX_EMITTERS = 16;

    private static class EmitterData {
        boolean active;
        int id, x, y;
        int rate = 10; // particles/second
        int lifeMin = 500, lifeMax = 1000;
        int color = 0xFFFFFF;
        boolean running;
        long lastEmit;
    }

    private EmitterData[] emitters = new EmitterData[MAX_EMITTERS];

    public void createEmitter(int id, int x, int y) {
        if (id < 0 || id >= MAX_EMITTERS) return;
        EmitterData e = new EmitterData();
        e.id = id; e.x = x; e.y = y; e.active = true;
        emitters[id] = e;
    }

    public void setEmitterRate(int id, int rate) {
        if (id < 0 || id >= MAX_EMITTERS || emitters[id] == null) return;
        emitters[id].rate = rate > 0 ? rate : 1;
    }

    public void setEmitterLife(int id, int minMs, int maxMs) {
        if (id < 0 || id >= MAX_EMITTERS || emitters[id] == null) return;
        emitters[id].lifeMin = minMs;
        emitters[id].lifeMax = maxMs > minMs ? maxMs : minMs + 100;
    }

    public void startEmitter(int id) {
        if (id < 0 || id >= MAX_EMITTERS || emitters[id] == null) return;
        emitters[id].running = true;
        emitters[id].lastEmit = System.currentTimeMillis();
    }

    public void stopEmitter(int id) {
        if (id < 0 || id >= MAX_EMITTERS || emitters[id] == null) return;
        emitters[id].running = false;
    }

    private void updateEmitters() {
        long now = System.currentTimeMillis();
        for (int i = 0; i < MAX_EMITTERS; i++) {
            EmitterData e = emitters[i];
            if (e == null || !e.running) continue;
            long interval = 1000 / e.rate;
            if (now - e.lastEmit >= interval) {
                int life = e.lifeMin + (int)(pseudoRand() % Math.max(1, e.lifeMax - e.lifeMin));
                emitParticles(e.x, e.y, 1, (pseudoRand() % 7) - 3, -5, e.color, life);
                e.lastEmit = now;
            }
        }
    }

    // ==========================================================
    // Inner data classes (no generics — plain fields)
    // ==========================================================

    /** Per-sprite state */
    private static class SpriteData {
        int     id;
        int     x, y;           // world position
        int     w, h;           // size
        int     vx, vy;         // velocity
        int     gravity;        // gravity added to vy each frame
        int     bx, by, bw, bh; // collision box (relative to x,y)
        int     color;          // packed RGB for rect sprites
        int     layer;          // render order
        int     frame;          // current frame index
        boolean flipH, flipV;
        boolean active, visible;
        // Animation
        int[]   animFrames;
        int     animDelay, animTimer, animCursor;
        boolean animPlaying;
        // Label
        String  label;
        int     labelOX, labelOY;
        // v1.6 additions
        String  movType    = "none"; // movement type
        int     speed      = 0;
        boolean bounceEdges = false;
        boolean wrapEdges   = false;
        int     group      = 0;
        int     alpha      = 255;
        int     scaleX     = 100;
        int     scaleY     = 100;
        int     rotation   = 0;
        int     wanderTimer = 0;
        int     wanderDX   = 1;
        int     wanderDY   = 0;
        // v2.1: real decoded image (replaces the color-rect placeholder
        // when set). Null = sprite still renders as a plain filled rect,
        // exactly as before this feature existed.
        ImageAssetJ2ME img;
        int     imgFrame      = 0;   // current GIF frame index (0 for static images)
        long    imgNextTickAt = 0;   // System.currentTimeMillis() at which imgFrame should advance
    }

    /** Per-tilemap state */
    private static class TilemapData {
        int   id;
        int   tileSize;
        int[] tiles;
        int   width, height;
    }

    /** Particle data */
    private static class ParticleData {
        boolean active;
        int x, y;
        int vx, vy;
        int color;
        long expiry;
    }
}