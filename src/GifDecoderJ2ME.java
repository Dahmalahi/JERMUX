import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Vector;
import javax.microedition.lcdui.Image;

/**
 * Decodeur GIF 100% J2ME (MIDP 2.0 / CLDC 1.1).
 * Aucune dependance AWT / Android : uniquement javax.microedition.lcdui.Image.
 *
 * Supporte :
 *  - GIF87a et GIF89a
 *  - Table de couleurs globale et locale
 *  - LZW (code size 2 a 8 bits, tableau de taille 4097 pour eviter les
 *    depassements d'index lies au code clear/end-of-information)
 *  - Entrelacement (interlace)
 *  - Transparence (Graphic Control Extension)
 *  - Delais d'animation (en millisecondes)
 *  - Disposal method basique (restauration sur fond ou image precedente)
 *
 * Utilisation :
 *   GifDecoderJ2ME dec = new GifDecoderJ2ME();
 *   dec.decode("/test.gif");
 *   int n = dec.getFrameCount();
 *   Image img = dec.getFrame(0);
 *   int delay = dec.getDelay(0);
 */
public class GifDecoderJ2ME {

    // ---- Constantes GIF ----
    private static final int MAX_STACK_SIZE = 4096;   // taille max dictionnaire LZW
    private static final int LZW_ARRAY_SIZE = 4097;    // +1 pour eviter tout depassement

    // ---- Limites memoire (cahier des charges) ----
    public static final int MAX_FILE_SIZE = 500 * 1024;      // 500 Ko max pour le fichier
    public static final int MAX_ESTIMATED_MEMORY = 5 * 1024 * 1024; // 5 Mo max memoire estimee
    public static final int MAX_FRAMES = 20;                 // 20 trames max

    // ---- Resultats du decodage ----
    private Vector frames;      // Vector<Image>
    private Vector delays;      // Vector<Integer> (en ms)
    private int gifWidth;
    private int gifHeight;
    private long fileSizeBytes; // poids du fichier en octets
    private long estimatedMemory; // memoire estimee en octets

    // ---- Etat interne du flux GIF ----
    private byte[] rawData;     // donnees brutes du fichier GIF en memoire
    private int pos;            // position de lecture courante

    private int[] globalColorTable;
    private boolean gctFlag;
    private int gctSize;
    private int backgroundIndex;

    // Zone logique de l'ecran GIF (canvas virtuel commun a toutes les trames)
    private int[] screenPixels; // buffer RGB cumulatif (pour disposal / composition)

    // Extension de controle graphique (valable pour la trame suivante uniquement)
    private int transparentIndex = -1;
    private boolean transparencyFlag = false;
    private int disposalMethod = 0;
    private int delayTimeCs = 10; // en centiemes de seconde (defaut 100ms)

    // Erreur eventuelle (message en francais, affiche par le Canvas)
    private String errorMessage = null;

    public GifDecoderJ2ME() {
        frames = new Vector();
        delays = new Vector();
    }

    /**
     * Decode un fichier GIF a partir d'une ressource embarquee dans le JAR.
     * @param resourcePath chemin de la ressource, ex : "/test.gif"
     * @return true si le decodage a reussi, false sinon (voir getErrorMessage())
     */
    public boolean decode(String resourcePath) {
        InputStream in = null;
        try {
            in = getClass().getResourceAsStream(resourcePath);
            if (in == null) {
                errorMessage = "Fichier introuvable: " + resourcePath;
                return false;
            }

            // Lecture complete du flux en memoire (necessaire pour verifier la taille
            // avant de lancer le decodage LZW couteux en memoire).
            byte[] data = readAllBytes(in);
            return decode(data);

        } catch (IOException e) {
            errorMessage = "Erreur lecture GIF: " + e.getMessage();
            return false;
        } finally {
            if (in != null) {
                try { in.close(); } catch (IOException ignored) { }
            }
        }
    }

    /**
     * Decode un GIF deja present en memoire (ex: octets lus depuis
     * VirtualFS/JSR-75/RMS via readBinaryFile()). Ajoute pour permettre
     * le chargement de sprites GIF hors du JAR (JERMER image_from_file /
     * spriteimg), sans dependre de getResourceAsStream().
     *
     * @param data octets bruts du fichier .gif
     * @return true si le decodage a reussi, false sinon (voir getErrorMessage())
     */
    public boolean decode(byte[] data) {
        try {
            if (data == null) {
                errorMessage = "Donnees GIF nulles";
                return false;
            }
            rawData = data;
            fileSizeBytes = rawData.length;

            if (fileSizeBytes > MAX_FILE_SIZE) {
                errorMessage = "Fichier trop volumineux: " + (fileSizeBytes / 1024) + " Ko (max 500 Ko)";
                return false;
            }
            if (fileSizeBytes == 0) {
                errorMessage = "Fichier GIF vide";
                return false;
            }

            pos = 0;
            return parseGif();

        } catch (OutOfMemoryError oom) {
            errorMessage = "Memoire insuffisante pour decoder ce GIF";
            return false;
        } finally {
            // On libere le buffer brut, il n'est plus necessaire une fois decode
            rawData = null;
        }
    }

    /** Lit entierement un InputStream dans un tableau d'octets (CLDC 1.1 friendly). */
    private byte[] readAllBytes(InputStream in) throws IOException {
        byte[] buffer = new byte[4096];
        int total = 0;
        Vector chunks = new Vector();

        int read;
        while ((read = in.read(buffer)) != -1) {
            byte[] chunk = new byte[read];
            System.arraycopy(buffer, 0, chunk, 0, read);
            chunks.addElement(chunk);
            total += read;
        }

        byte[] result = new byte[total];
        int offset = 0;
        for (int i = 0; i < chunks.size(); i++) {
            byte[] chunk = (byte[]) chunks.elementAt(i);
            System.arraycopy(chunk, 0, result, offset, chunk.length);
            offset += chunk.length;
        }
        return result;
    }

    // ------------------------------------------------------------------
    //  Parsing du flux GIF (en-tete, blocs, trailer)
    // ------------------------------------------------------------------

    private boolean parseGif() {
        // --- En-tete : "GIF87a" ou "GIF89a" (6 octets) ---
        String sig = readString(6);
        if (sig == null || (!sig.equals("GIF87a") && !sig.equals("GIF89a"))) {
            errorMessage = "Signature GIF invalide";
            return false;
        }

        // --- Logical Screen Descriptor (7 octets) ---
        gifWidth = readShort();
        gifHeight = readShort();
        int packed = readByte();
        gctFlag = (packed & 0x80) != 0;
        gctSize = 2 << (packed & 0x07);
        backgroundIndex = readByte();
        readByte(); // pixel aspect ratio, non utilise

        if (gifWidth <= 0 || gifHeight <= 0 || gifWidth > 1024 || gifHeight > 1024) {
            errorMessage = "Dimensions GIF invalides";
            return false;
        }

        // Estimation memoire preliminaire (avant de savoir le nombre exact de trames)
        long perFrameBytes = (long) gifWidth * (long) gifHeight * 4; // 32-bit ARGB

        // --- Table de couleurs globale ---
        if (gctFlag) {
            globalColorTable = readColorTable(gctSize);
        }

        // Buffer cumulatif representant l'ecran logique courant (pour composition/disposal)
        screenPixels = new int[gifWidth * gifHeight];

        int previousScreen[] = null; // sauvegarde pour disposal "restore to previous"
        int frameCount = 0;

        // --- Boucle sur les blocs jusqu'au trailer (0x3B) ---
        boolean running = true;
        while (running) {
            if (pos >= rawData.length) {
                break; // fin de flux prematuree : on garde ce qui a ete decode
            }
            int blockType = readByte();

            if (blockType == 0x21) {
                // Extension
                int label = readByte();
                if (label == 0xF9) {
                    parseGraphicControlExtension();
                } else {
                    skipSubBlocks();
                }
            } else if (blockType == 0x2C) {
                // Image Descriptor -> decode une trame
                if (frameCount >= MAX_FRAMES) {
                    // On ignore les trames excedentaires pour respecter la limite
                    skipImageBlock();
                } else {
                    // NOTE : on ne coupe plus le decodage sur une estimation memoire a
                    // priori (l'ancien seuil fixe de 5 Mo tronquait des GIFs plus grands
                    // apres seulement 2-3 trames). On decode jusqu'a la vraie limite du
                    // telephone : si le tas Java est reellement insuffisant, l'appel a
                    // Image.createRGBImage() dans decodeImageBlock() levera un
                    // OutOfMemoryError, capture plus bas, qui arrete proprement en
                    // conservant les trames deja decodees.
                    boolean ok;
                    try {
                        ok = decodeImageBlock(previousScreen);
                    } catch (OutOfMemoryError oom) {
                        errorMessage = "Memoire insuffisante : arret a la trame " + frameCount
                                + " (" + frames.size() + " trames conservees)";
                        running = false;
                        break;
                    }
                    if (!ok) {
                        running = false;
                        break;
                    }
                    frameCount++;
                    estimatedMemory = perFrameBytes * frameCount;
                }
                // reset des attributs de controle graphique pour la trame suivante
                transparentIndex = -1;
                transparencyFlag = false;
                disposalMethod = 0;
            } else if (blockType == 0x3B) {
                // Trailer : fin du GIF
                running = false;
            } else {
                // Bloc inconnu : on tente de s'arreter proprement
                running = false;
            }
        }

        estimatedMemory = perFrameBytes * frames.size();

        if (frames.size() == 0) {
            if (errorMessage == null) {
                errorMessage = "Aucune trame decodee";
            }
            return false;
        }
        return true;
    }

    /** Parse l'extension de controle graphique (delai, transparence, disposal). */
    private void parseGraphicControlExtension() {
        int blockSize = readByte(); // toujours 4
        if (blockSize != 4) {
            skipSubBlocksAfterSize(blockSize);
            return;
        }
        int packed = readByte();
        disposalMethod = (packed >> 2) & 0x07;
        transparencyFlag = (packed & 0x01) != 0;
        delayTimeCs = readShort();
        transparentIndex = readByte();
        readByte(); // block terminator (0x00)

        if (!transparencyFlag) {
            transparentIndex = -1;
        }
    }

    /** Ignore un bloc image (utilise quand MAX_FRAMES est depasse). */
    private void skipImageBlock() {
        readShort(); readShort(); readShort(); readShort(); // left, top, width, height
        int packed = readByte();
        boolean lct = (packed & 0x80) != 0;
        if (lct) {
            int size = 2 << (packed & 0x07);
            pos += size * 3; // sauter la table de couleurs locale
        }
        readByte(); // LZW minimum code size
        skipSubBlocks();
    }

    /** Decode un bloc image (Image Descriptor + donnees LZW) en une trame Image. */
    private boolean decodeImageBlock(int[] previousScreen) {
        int imgLeft = readShort();
        int imgTop = readShort();
        int imgWidth = readShort();
        int imgHeight = readShort();
        int packed = readByte();

        boolean lctFlag = (packed & 0x80) != 0;
        boolean interlace = (packed & 0x40) != 0;
        int lctSize = 2 << (packed & 0x07);

        int[] colorTable = globalColorTable;
        if (lctFlag) {
            colorTable = readColorTable(lctSize);
        }
        if (colorTable == null) {
            errorMessage = "Table de couleurs manquante";
            return false;
        }

        int lzwMinCodeSize = readByte();

        // Lecture des sous-blocs de donnees LZW en un seul tableau contigu
        byte[] lzwData = readSubBlocksAsBytes();
        if (lzwData == null) {
            errorMessage = "Donnees LZW illisibles";
            return false;
        }

        // Decompression LZW -> indices de couleur pour cette trame (imgWidth x imgHeight)
        short[] indices = decodeLZW(lzwData, lzwMinCodeSize, imgWidth * imgHeight);
        if (indices == null) {
            errorMessage = "Erreur de decompression LZW";
            return false;
        }

        // Gestion du disposal method de la trame precedente : si "restore to background"
        // on efface la zone concernee du screenPixels avant de composer la nouvelle trame.
        // (Simplification : on applique le disposal juste avant de dessiner, comme le veut
        //  le standard, en se basant sur le disposalMethod courant qui s'applique a CETTE trame
        //  une fois affichee - donc ici on gere le cas "previous" en sauvegardant avant dessin).

        int[] savedRegion = null;
        if (disposalMethod == 3 && previousScreen != null) {
            // Restore to previous : rien a faire ici, geree via previousScreen au rendu suivant
        }
        if (disposalMethod == 3) {
            savedRegion = new int[screenPixels.length];
            System.arraycopy(screenPixels, 0, savedRegion, 0, screenPixels.length);
        }

        // Composition de la trame sur le buffer ecran (avec gestion de l'entrelacement)
        composeFrame(indices, colorTable, imgLeft, imgTop, imgWidth, imgHeight, interlace);

        // Creation de l'image J2ME 32-bit ARGB via createRGBImage
        int[] frameBuffer = new int[gifWidth * gifHeight];
        System.arraycopy(screenPixels, 0, frameBuffer, 0, screenPixels.length);

        Image frameImage;
        try {
            frameImage = Image.createRGBImage(frameBuffer, gifWidth, gifHeight, true);
        } catch (Throwable t) {
            errorMessage = "Erreur creation image trame";
            return false;
        }

        frames.addElement(frameImage);
        int delayMs = delayTimeCs * 10;
        if (delayMs <= 0) {
            delayMs = 100; // valeur par defaut raisonnable si le GIF ne precise rien
        }
        delays.addElement(new Integer(delayMs));

        // Application du disposal method APRES affichage pour preparer la trame suivante
        if (disposalMethod == 2) {
            // Restore to background : on efface la zone de l'image avec la couleur de fond
            // (transparent si le fond est transparent, sinon couleur d'index de fond)
            clearRegion(imgLeft, imgTop, imgWidth, imgHeight);
        } else if (disposalMethod == 3 && savedRegion != null) {
            System.arraycopy(savedRegion, 0, screenPixels, 0, screenPixels.length);
        }
        // disposalMethod 0 ou 1 : on ne fait rien, le buffer reste tel quel (accumulation)

        return true;
    }

    /** Efface une region du buffer ecran (utilise pour disposal method 2). */
    private void clearRegion(int left, int top, int w, int h) {
        for (int y = 0; y < h; y++) {
            int sy = top + y;
            if (sy < 0 || sy >= gifHeight) continue;
            for (int x = 0; x < w; x++) {
                int sx = left + x;
                if (sx < 0 || sx >= gifWidth) continue;
                screenPixels[sy * gifWidth + sx] = 0x00000000; // transparent
            }
        }
    }

    /** Compose les indices decodes d'une trame sur le buffer ecran cumulatif. */
    private void composeFrame(short[] indices, int[] colorTable, int left, int top,
                               int w, int h, boolean interlace) {
        if (!interlace) {
            for (int y = 0; y < h; y++) {
                writeRow(indices, colorTable, y * w, left, top + y, w);
            }
        } else {
            // Ordre d'entrelacement standard GIF : passes 1,2,3,4
            int[] startRow = {0, 4, 2, 1};
            int[] step = {8, 8, 4, 2};
            int srcRow = 0;
            for (int pass = 0; pass < 4; pass++) {
                for (int y = startRow[pass]; y < h; y += step[pass]) {
                    writeRow(indices, colorTable, srcRow * w, left, top + y, w);
                    srcRow++;
                }
            }
        }
    }

    /** Ecrit une ligne de pixels (avec gestion transparence) dans le buffer ecran. */
    private void writeRow(short[] indices, int[] colorTable, int srcOffset,
                           int destX, int destY, int w) {
        if (destY < 0 || destY >= gifHeight) return;
        int rowBase = destY * gifWidth;
        for (int x = 0; x < w; x++) {
            int dx = destX + x;
            if (dx < 0 || dx >= gifWidth) continue;
            int colorIndex = indices[srcOffset + x] & 0xFF;

            if (transparencyFlag && colorIndex == transparentIndex) {
                continue; // pixel transparent : on laisse le fond existant visible
            }
            if (colorIndex >= colorTable.length) {
                continue;
            }
            screenPixels[rowBase + dx] = colorTable[colorIndex];
        }
    }

    // ------------------------------------------------------------------
    //  Decompression LZW (coeur de l'algorithme GIF)
    // ------------------------------------------------------------------

    /**
     * Decode un flux LZW en tableau d'indices de couleur.
     * Les tableaux du dictionnaire sont dimensionnes a LZW_ARRAY_SIZE (4097)
     * pour eviter tout depassement d'index, y compris sur les codes speciaux
     * clear code / end-of-information code.
     */
    private short[] decodeLZW(byte[] data, int minCodeSize, int expectedPixels) {
        try {
            int clearCode = 1 << minCodeSize;
            int endCode = clearCode + 1;
            int codeSize = minCodeSize + 1;
            int codeMask = (1 << codeSize) - 1;

            // Dictionnaire LZW : prefixes, suffixes, longueurs -- taille 4097
            int[] prefix = new int[LZW_ARRAY_SIZE];
            short[] suffix = new short[LZW_ARRAY_SIZE];
            short[] pixelStack = new short[LZW_ARRAY_SIZE];

            int available = endCode + 1;
            int oldCode = -1;
            int codeSizeCur = codeSize;
            int codeMaskCur = codeMask;

            short[] output = new short[expectedPixels];
            int outPos = 0;

            int bitBuffer = 0;
            int bitsInBuffer = 0;
            int dataPos = 0;
            int dataLen = data.length;

            int firstByteOfCode = 0;

            while (outPos < expectedPixels) {
                // Lecture d'un code de codeSizeCur bits depuis le flux de bits
                while (bitsInBuffer < codeSizeCur) {
                    if (dataPos >= dataLen) {
                        // Flux termine prematurement : on retourne ce qu'on a (tolerant)
                        if (outPos > 0) {
                            short[] trimmed = new short[outPos];
                            System.arraycopy(output, 0, trimmed, 0, outPos);
                            return padOutput(trimmed, expectedPixels);
                        }
                        return null;
                    }
                    bitBuffer |= (data[dataPos] & 0xFF) << bitsInBuffer;
                    dataPos++;
                    bitsInBuffer += 8;
                }
                int code = bitBuffer & codeMaskCur;
                bitBuffer >>= codeSizeCur;
                bitsInBuffer -= codeSizeCur;

                if (code == clearCode) {
                    // Reinitialisation du dictionnaire
                    codeSizeCur = minCodeSize + 1;
                    codeMaskCur = (1 << codeSizeCur) - 1;
                    available = endCode + 1;
                    oldCode = -1;
                    continue;
                }
                if (code == endCode) {
                    break;
                }

                int inCode = code;
                int stackTop = 0;

                if (code >= available) {
                    // Cas special KwKwK
                    if (code != available || oldCode == -1) {
                        // Code invalide : on arrete proprement
                        break;
                    }
                    pixelStack[stackTop++] = (short) firstByteOfCode;
                    code = oldCode;
                }

                // Depile la chaine de codes jusqu'a un code racine (< clearCode)
                while (code >= clearCode + 2 && stackTop < LZW_ARRAY_SIZE - 1) {
                    if (code < 0 || code >= LZW_ARRAY_SIZE) {
                        break;
                    }
                    pixelStack[stackTop++] = suffix[code];
                    code = prefix[code];
                }
                if (code < 0 || code >= LZW_ARRAY_SIZE) {
                    // securite : code corrompu, on stoppe le decodage ici
                    break;
                }

                firstByteOfCode = code;
                pixelStack[stackTop++] = (short) code;

                // Ecriture de la pile (ordre inverse) dans la sortie
                for (int i = stackTop - 1; i >= 0 && outPos < expectedPixels; i--) {
                    output[outPos++] = pixelStack[i];
                }

                // Ajout d'une nouvelle entree au dictionnaire
                if (available < LZW_ARRAY_SIZE - 1 && oldCode != -1) {
                    prefix[available] = oldCode;
                    suffix[available] = (short) firstByteOfCode;
                    available++;

                    // BUG CORRIGE : il faut agrandir la taille de code DES QUE available
                    // atteint la limite representable (>=), pas seulement quand elle la
                    // depasse (>). Avec un ">" le decodeur restait desynchronise d'un bit
                    // par rapport a l'encodeur des le premier changement de taille de code
                    // (typiquement autour de 512 entrees, 9->10 bits), ce qui corrompait
                    // tout le flux binaire a partir de ce point (image tronquee/aberrante).
                    if (available >= codeMaskCur + 1 && codeSizeCur < 12) {
                        codeSizeCur++;
                        codeMaskCur = (1 << codeSizeCur) - 1;
                    }
                }

                oldCode = inCode;
            }

            if (outPos < expectedPixels) {
                return padOutput(trimArray(output, outPos), expectedPixels);
            }
            return output;

        } catch (ArrayIndexOutOfBoundsException e) {
            // Filet de securite absolu : ne doit normalement jamais se produire
            // grace au dimensionnement LZW_ARRAY_SIZE, mais on protege quand meme.
            return null;
        }
    }

    private short[] trimArray(short[] arr, int len) {
        short[] out = new short[len];
        System.arraycopy(arr, 0, out, 0, len);
        return out;
    }

    /** Complete un tableau de sortie trop court avec des zeros (pixel index 0). */
    private short[] padOutput(short[] partial, int expectedSize) {
        if (partial.length >= expectedSize) return partial;
        short[] full = new short[expectedSize];
        System.arraycopy(partial, 0, full, 0, partial.length);
        return full;
    }

    // ------------------------------------------------------------------
    //  Utilitaires bas niveau de lecture du flux GIF
    // ------------------------------------------------------------------

    private int readByte() {
        if (pos >= rawData.length) return 0;
        return rawData[pos++] & 0xFF;
    }

    private int readShort() {
        int b0 = readByte();
        int b1 = readByte();
        return b0 | (b1 << 8);
    }

    private String readString(int len) {
        if (pos + len > rawData.length) return null;
        StringBuffer sb = new StringBuffer(len);
        for (int i = 0; i < len; i++) {
            sb.append((char) (rawData[pos++] & 0xFF));
        }
        return sb.toString();
    }

    /** Lit une table de couleurs de 'size' entrees, chacune sur 3 octets RGB. */
    private int[] readColorTable(int size) {
        int[] table = new int[size];
        for (int i = 0; i < size; i++) {
            int r = readByte();
            int g = readByte();
            int b = readByte();
            table[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        return table;
    }

    /** Ignore une suite de sous-blocs (taille + donnees) jusqu'au terminateur 0x00. */
    private void skipSubBlocks() {
        int size;
        while ((size = readByte()) != 0) {
            pos += size;
            if (pos > rawData.length) {
                pos = rawData.length;
                return;
            }
        }
    }

    /** Ignore les sous-blocs restants apres avoir deja consomme 'alreadyRead' octets du premier bloc. */
    private void skipSubBlocksAfterSize(int alreadyRead) {
        pos += alreadyRead;
        // Le bloc de controle graphique a une taille fixe de 4 ; si different,
        // on tente quand meme de retrouver le terminateur standard.
        int term = readByte();
        if (term != 0) {
            pos--; // remise en place, ce n'etait pas le terminateur
            skipSubBlocks();
        }
    }

    /** Concatene tous les sous-blocs de donnees (image LZW) en un seul tableau d'octets. */
    private byte[] readSubBlocksAsBytes() {
        Vector chunks = new Vector();
        int total = 0;
        int size;
        while ((size = readByte()) != 0) {
            if (pos + size > rawData.length) {
                size = rawData.length - pos;
                if (size < 0) size = 0;
            }
            byte[] chunk = new byte[size];
            System.arraycopy(rawData, pos, chunk, 0, size);
            pos += size;
            chunks.addElement(chunk);
            total += size;
            if (pos >= rawData.length) break;
        }
        byte[] result = new byte[total];
        int offset = 0;
        for (int i = 0; i < chunks.size(); i++) {
            byte[] chunk = (byte[]) chunks.elementAt(i);
            System.arraycopy(chunk, 0, result, offset, chunk.length);
            offset += chunk.length;
        }
        return result;
    }

    // ------------------------------------------------------------------
    //  API publique
    // ------------------------------------------------------------------

    public int getFrameCount() {
        return frames.size();
    }

    public Image getFrame(int n) {
        if (n < 0 || n >= frames.size()) return null;
        return (Image) frames.elementAt(n);
    }

    public int getDelay(int n) {
        if (n < 0 || n >= delays.size()) return 100;
        return ((Integer) delays.elementAt(n)).intValue();
    }

    public int[] getDelays() {
        int[] result = new int[delays.size()];
        for (int i = 0; i < delays.size(); i++) {
            result[i] = ((Integer) delays.elementAt(i)).intValue();
        }
        return result;
    }

    public int getWidth() {
        return gifWidth;
    }

    public int getHeight() {
        return gifHeight;
    }

    /** Poids du fichier GIF en octets. */
    public long getFileSize() {
        return fileSizeBytes;
    }

    /** Memoire estimee occupee par les trames decodees (en octets). */
    public long getEstimatedMemory() {
        return estimatedMemory;
    }

    /** Message d'erreur en francais si le decodage a echoue ou a rencontre un probleme. */
    public String getErrorMessage() {
        return errorMessage;
    }
}