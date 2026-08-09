import javax.microedition.lcdui.Image;

/**
 * ImageAssetJ2ME — v2.1
 *
 * Replaces the old sprite placeholder-rectangle system with real decoded
 * image data, for both the game engine sprite API (spriteimg / OP_SPRITEIMG)
 * and the standalone canvas image API (image_from_file / drawimage).
 *
 * Format support:
 *   - PNG / JPEG (and any other format the device's Image.createImage()
 *     natively understands) -> single static frame.
 *   - GIF (87a/89a, static or animated) -> decoded via GifDecoderJ2ME,
 *     since Image.createImage() is NOT required to support GIF on MIDP 2.0
 *     and most feature-phone JVMs (Nokia S40, MTK, etc.) do not.
 *
 * JermerCanvas is a raw int[] pixel-buffer canvas (no native drawImage()
 * compositing), so frames are exposed as cached ARGB int[] arrays via
 * getFrameRGB(), ready for JermerCanvas.drawImageRGB().
 *
 * J2ME constraints respected: no generics, no autoboxed collections,
 * integer math only, minimal per-asset allocation (RGB buffers are
 * decoded lazily and cached per frame, not all up front).
 */
public class ImageAssetJ2ME {

    public Image[] frames;       // decoded frame images (length 1 for static images)
    public int[]   delays;       // per-frame delay in ms (GIF only; static = {0})
    public int     frameCount;
    public int     width, height;
    public boolean animated;
    public String  errorMessage; // non-null only when load() returned null

    // Lazily-built ARGB pixel cache, one int[] per frame (built on first draw).
    private int[][] rgbCache;

    private ImageAssetJ2ME() {}

    /**
     * Detect the format from the file's magic bytes and decode it.
     * @param data  raw file bytes (from VirtualFS.readImageBytes())
     * @return a populated ImageAssetJ2ME, or null if decoding failed
     *         entirely (check GifDecoderJ2ME-style error via the static
     *         lastError() helper if you need the reason).
     */
    public static ImageAssetJ2ME load(byte[] data) {
        if (data == null || data.length < 4) {
            lastError = "image data missing or too short";
            return null;
        }

        if (isGif(data)) {
            GifDecoderJ2ME dec = new GifDecoderJ2ME();
            boolean ok = dec.decode(data);
            if (!ok || dec.getFrameCount() == 0) {
                lastError = dec.getErrorMessage() != null
                    ? dec.getErrorMessage() : "GIF decode failed";
                return null;
            }
            ImageAssetJ2ME asset = new ImageAssetJ2ME();
            asset.frameCount = dec.getFrameCount();
            asset.frames     = new Image[asset.frameCount];
            for (int i = 0; i < asset.frameCount; i++) asset.frames[i] = dec.getFrame(i);
            asset.delays     = dec.getDelays();
            asset.width      = dec.getWidth();
            asset.height     = dec.getHeight();
            asset.animated   = asset.frameCount > 1;
            asset.rgbCache   = new int[asset.frameCount][];
            return asset;
        }

        // Not a GIF -- hand off to the platform decoder (PNG guaranteed by
        // MIDP 2.0, JPEG supported on most real devices; anything else
        // throws and is reported below rather than silently faked).
        try {
            Image img = Image.createImage(data, 0, data.length);
            ImageAssetJ2ME asset = new ImageAssetJ2ME();
            asset.frameCount = 1;
            asset.frames     = new Image[]{ img };
            asset.delays     = new int[]{ 0 };
            asset.width      = img.getWidth();
            asset.height     = img.getHeight();
            asset.animated   = false;
            asset.rgbCache   = new int[1][];
            return asset;
        } catch (Exception e) {
            lastError = "unsupported or corrupt image: " + e.getMessage();
            return null;
        } catch (Error e) {
            // Some MIDP stacks throw a raw Error (not Exception) for
            // unsupported formats instead of IllegalArgumentException.
            lastError = "unsupported or corrupt image";
            return null;
        }
    }

    /**
     * Build a blank, fully transparent image handle of the given size
     * (backs the JERMER "new_image r w h" opcode). There is no pixel-level
     * paint-into-image API yet, so this is currently only useful as a
     * safe, non-crashing target for drawimage / future drawing ops --
     * documented as a known limitation, not silently pretended-away.
     */
    public static ImageAssetJ2ME blank(int w, int h) {
        if (w <= 0) w = 1;
        if (h <= 0) h = 1;
        ImageAssetJ2ME asset = new ImageAssetJ2ME();
        asset.frameCount = 1;
        asset.width  = w;
        asset.height = h;
        asset.animated = false;
        asset.delays = new int[]{ 0 };
        int[] blankRgb = new int[w * h]; // all zero = fully transparent ARGB
        asset.rgbCache = new int[][]{ blankRgb };
        asset.frames = null; // no backing Image; getFrameRGB() serves straight from cache
        return asset;
    }

    /**
     * Return the ARGB pixel buffer (0xAARRGGBB per pixel) for a given
     * frame, decoding + caching it on first access via Image.getRGB()
     * (standard MIDP 2.0 API -- works for images produced by both
     * Image.createImage() and GifDecoderJ2ME, since GIF frames are also
     * plain javax.microedition.lcdui.Image instances).
     */
    public int[] getFrameRGB(int frameIdx) {
        if (frames == null) {
            // blank() case -- cache already holds the (single) buffer directly
            return rgbCache != null && rgbCache.length > 0 ? rgbCache[0] : null;
        }
        if (frameIdx < 0 || frameIdx >= frameCount) frameIdx = 0;
        if (rgbCache[frameIdx] == null) {
            Image img = frames[frameIdx];
            int[] buf = new int[width * height];
            img.getRGB(buf, 0, width, 0, 0, width, height);
            rgbCache[frameIdx] = buf;
        }
        return rgbCache[frameIdx];
    }

    /** Delay in ms before advancing past this frame (GIF only; 0 for static images). */
    public int getDelay(int frameIdx) {
        if (delays == null || delays.length == 0) return 0;
        if (frameIdx < 0 || frameIdx >= delays.length) frameIdx = 0;
        int d = delays[frameIdx];
        return d > 0 ? d : 100; // GifDecoderJ2ME already floors this, but stay defensive
    }

    // ---- Magic-byte sniffing ------------------------------------------

    private static boolean isGif(byte[] d) {
        return d.length >= 6
            && d[0] == 'G' && d[1] == 'I' && d[2] == 'F'
            && d[3] == '8' && (d[4] == '7' || d[4] == '9') && d[5] == 'a';
    }

    // ---- Last-error reporting (static: load() has no instance yet) ----

    private static String lastError = null;
    public static String lastError() { return lastError; }
}