import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.midlet.MIDlet;
import javax.microedition.midlet.MIDletStateChangeException;

/**
 * GIF Tester - MIDlet principal (MIDP 2.0 / CLDC 1.1)
 *
 * Charge un GIF embarque dans le JAR ("/test.gif"), le decode avec
 * GifDecoderJ2ME, puis l'affiche en boucle dans un Canvas plein ecran
 * avec un overlay d'informations (trame, delai, taille, memoire, poids).
 *
 * Ce fichier contient le MIDlet (GifTesterMIDlet) et le Canvas d'animation
 * (GifCanvas), comme demande dans le cahier des charges.
 */
public class GifTesterMIDlet extends MIDlet {

    private GifCanvas canvas;

    protected void startApp() throws MIDletStateChangeException {
        if (canvas == null) {
            canvas = new GifCanvas(this);
            Display.getDisplay(this).setCurrent(canvas);
            canvas.startDecodingAndPlay();
        }
    }

    protected void pauseApp() {
        if (canvas != null) {
            canvas.setPaused(true);
        }
    }

    protected void destroyApp(boolean unconditional) throws MIDletStateChangeException {
        if (canvas != null) {
            canvas.stopAnimation();
        }
    }

    /** Appele par le Canvas pour quitter proprement l'application. */
    void exitMIDlet() {
        try {
            destroyApp(true);
        } catch (MIDletStateChangeException e) {
            // ignore
        }
        notifyDestroyed();
    }
}

/**
 * Canvas plein ecran affichant l'animation GIF decodee, avec overlay
 * d'informations et gestion play/pause.
 */
class GifCanvas extends Canvas implements CommandListener, Runnable {

    private final GifTesterMIDlet midlet;
    private GifDecoderJ2ME decoder;

    private Image[] frames;
    private int[] delays;
    private int frameCount;
    private int currentFrame = 0;

    private boolean paused = false;
    private boolean running = false;
    private boolean decodeError = false;
    private boolean decoding = true;
    private String errorText = null;

    private Thread animThread;

    // Commandes MIDP (touches soft-key / menu)
    private final Command exitCommand = new Command("Exit", Command.EXIT, 1);
    private final Command playPauseCommand = new Command("Play/Pause", Command.SCREEN, 1);

    // Police pour l'overlay
    private final Font overlayFont = Font.getFont(Font.FACE_MONOSPACE, Font.STYLE_BOLD, Font.SIZE_SMALL);

    // Infos affichees en surimpression
    private long fileSizeBytes = 0;
    private long estimatedMemoryBytes = 0;

    GifCanvas(GifTesterMIDlet midlet) {
        this.midlet = midlet;
        setFullScreenMode(true);
        addCommand(exitCommand);
        addCommand(playPauseCommand);
        setCommandListener(this);
    }

    /** Lance le decodage du GIF dans un thread separe, puis demarre l'animation. */
    void startDecodingAndPlay() {
        Thread decodeThread = new Thread(new Runnable() {
            public void run() {
                doDecode();
            }
        });
        decodeThread.start();
    }

    private void doDecode() {
        decoder = new GifDecoderJ2ME();
        boolean ok = decoder.decode("/test.gif");

        fileSizeBytes = decoder.getFileSize();
        estimatedMemoryBytes = decoder.getEstimatedMemory();

        if (!ok || decoder.getFrameCount() == 0) {
            decodeError = true;
            errorText = decoder.getErrorMessage();
            if (errorText == null) {
                errorText = "Erreur de decodage GIF inconnue";
            }
            decoding = false;
            repaint();
            return;
        }

        frameCount = decoder.getFrameCount();
        frames = new Image[frameCount];
        delays = decoder.getDelays();
        for (int i = 0; i < frameCount; i++) {
            frames[i] = decoder.getFrame(i);
        }

        // Si un message d'erreur non bloquant existe (ex: memoire limite atteinte
        // en cours de route), on le garde pour affichage informatif, sans stopper.
        if (decoder.getErrorMessage() != null) {
            errorText = decoder.getErrorMessage();
        }

        decoding = false;
        running = true;
        animThread = new Thread(this);
        animThread.start();
    }

    /** Boucle d'animation : avance de trame en trame en respectant les delais. */
    public void run() {
        while (running) {
            if (!paused && frameCount > 0) {
                repaint();
                int delay = delays[currentFrame];
                if (delay <= 0) delay = 100;
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException e) {
                    // ignore
                }
                if (!paused) {
                    currentFrame = (currentFrame + 1) % frameCount;
                }
            } else {
                repaint();
                try {
                    Thread.sleep(150);
                } catch (InterruptedException e) {
                    // ignore
                }
            }
        }
    }

    void stopAnimation() {
        running = false;
        if (animThread != null) {
            animThread.interrupt();
        }
    }

    void setPaused(boolean p) {
        paused = p;
        repaint();
    }

    // ------------------------------------------------------------------
    //  Gestion des touches
    // ------------------------------------------------------------------

    protected void keyPressed(int keyCode) {
        int gameAction = 0;
        try {
            gameAction = getGameAction(keyCode);
        } catch (IllegalArgumentException e) {
            gameAction = 0;
        }

        // Touche "5" (FIRE, souvent au centre du clavier) = play/pause
        if (keyCode == KEY_NUM5 || gameAction == FIRE) {
            togglePause();
        }
    }

    private void togglePause() {
        paused = !paused;
        repaint();
    }

    // ------------------------------------------------------------------
    //  Gestion des commandes (soft-keys)
    // ------------------------------------------------------------------

    public void commandAction(Command c, Displayable d) {
        if (c == exitCommand) {
            stopAnimation();
            midlet.exitMIDlet();
        } else if (c == playPauseCommand) {
            togglePause();
        }
    }

    // ------------------------------------------------------------------
    //  Rendu graphique
    // ------------------------------------------------------------------

    protected void paint(Graphics g) {
        int w = getWidth();
        int h = getHeight();

        // Fond noir
        g.setColor(0x000000);
        g.fillRect(0, 0, w, h);

        if (decoding) {
            drawCenteredMessage(g, "Decodage du GIF en cours...");
            return;
        }

        if (decodeError) {
            drawErrorScreen(g);
            return;
        }

        if (frames == null || frameCount == 0) {
            drawCenteredMessage(g, "Aucune trame a afficher");
            return;
        }

        // Affichage de la trame courante, centree.
        // IMPORTANT : on NE force PAS x/y a 0 quand ils sont negatifs. Le Canvas MIDP
        // clippe automatiquement tout dessin qui deborde de l'ecran, donc laisser des
        // coordonnees negatives ici centre correctement l'image ET rogne les bords de
        // maniere symetrique quand le GIF est plus grand que l'ecran (ex: 320x240 affiche
        // sur un ecran 240x320 sera recadre au centre, pas cale en haut a gauche).
        Image frame = frames[currentFrame];
        int fw = decoder.getWidth();
        int fh = decoder.getHeight();
        int x = (w - fw) / 2;
        int y = (h - fh) / 2;
        g.drawImage(frame, x, y, Graphics.TOP | Graphics.LEFT);

        drawOverlay(g, w, h);
    }

    /** Dessine l'ecran d'erreur (ex: fichier trop volumineux, memoire insuffisante). */
    private void drawErrorScreen(Graphics g) {
        int w = getWidth();
        int h = getHeight();

        g.setColor(0xFFFFFF);
        g.setFont(overlayFont);

        String msg = (errorText != null) ? errorText : "Erreur inconnue";
        int lineHeight = overlayFont.getHeight() + 2;

        // Titre
        g.drawString("ERREUR GIF", 10, 10, Graphics.TOP | Graphics.LEFT);

        // Message d'erreur, avec retour a la ligne simple si trop long
        drawWrappedText(g, msg, 10, 10 + lineHeight * 2, w - 20);

        // Infos complementaires si disponibles
        int infoY = h - lineHeight * 3;
        if (fileSizeBytes > 0) {
            g.drawString("Poids: " + formatKo(fileSizeBytes), 10, infoY, Graphics.TOP | Graphics.LEFT);
            infoY += lineHeight;
        }
        if (estimatedMemoryBytes > 0) {
            g.drawString("Memoire: " + formatMo(estimatedMemoryBytes), 10, infoY, Graphics.TOP | Graphics.LEFT);
        }
    }

    private void drawWrappedText(Graphics g, String text, int x, int y, int maxWidth) {
        int lineHeight = overlayFont.getHeight() + 2;
        StringBuffer line = new StringBuffer();
        int curY = y;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            line.append(ch);
            if (overlayFont.stringWidth(line.toString()) > maxWidth) {
                // Retire le dernier caractere et affiche la ligne
                line.deleteCharAt(line.length() - 1);
                g.drawString(line.toString(), x, curY, Graphics.TOP | Graphics.LEFT);
                curY += lineHeight;
                line = new StringBuffer();
                line.append(ch);
            }
        }
        if (line.length() > 0) {
            g.drawString(line.toString(), x, curY, Graphics.TOP | Graphics.LEFT);
        }
    }

    private void drawCenteredMessage(Graphics g, String msg) {
        g.setColor(0xFFFFFF);
        g.setFont(overlayFont);
        int w = getWidth();
        int h = getHeight();
        int tw = overlayFont.stringWidth(msg);
        g.drawString(msg, (w - tw) / 2, h / 2, Graphics.TOP | Graphics.LEFT);
    }

    /** Dessine l'overlay d'informations en texte blanc, en haut de l'ecran. */
    private void drawOverlay(Graphics g, int w, int h) {
        g.setFont(overlayFont);
        int lineHeight = overlayFont.getHeight() + 2;
        int y = 2;
        int x = 4;

        // Legere bande semi-opaque non disponible en MIDP standard (pas d'alpha sur fillRect
        // garanti) -> on utilise un fond noir plein pour garantir la lisibilite du texte blanc.
        g.setColor(0x000000);
        g.fillRect(0, 0, w, lineHeight * 6 + 4);

        g.setColor(0xFFFFFF);

        // Trame actuelle / total
        g.drawString("Trame: " + (currentFrame + 1) + "/" + frameCount, x, y, Graphics.TOP | Graphics.LEFT);
        y += lineHeight;

        // Delai de la trame actuelle
        int delay = (currentFrame < delays.length) ? delays[currentFrame] : 0;
        g.drawString("Delai: " + delay + " ms", x, y, Graphics.TOP | Graphics.LEFT);
        y += lineHeight;

        // Dimensions du GIF
        g.drawString("Taille: " + decoder.getWidth() + "x" + decoder.getHeight(), x, y, Graphics.TOP | Graphics.LEFT);
        y += lineHeight;

        // Etat play/pause
        String etat = paused ? "|| PAUSE" : "> PLAY";
        g.drawString(etat, x, y, Graphics.TOP | Graphics.LEFT);
        y += lineHeight;

        // Memoire estimee
        g.drawString("Memoire: " + formatMo(estimatedMemoryBytes), x, y, Graphics.TOP | Graphics.LEFT);
        y += lineHeight;

        // Poids du fichier
        g.drawString("Poids: " + formatKo(fileSizeBytes), x, y, Graphics.TOP | Graphics.LEFT);
    }

    // ------------------------------------------------------------------
    //  Utilitaires de formatage
    // ------------------------------------------------------------------

    /** Formate une taille en octets vers une chaine en Ko (ex: "245 Ko"). */
    private String formatKo(long bytes) {
        long ko = bytes / 1024;
        return ko + " Ko";
    }

    /** Formate une taille en octets vers une chaine en Mo avec une decimale (ex: "1.2 Mo"). */
    private String formatMo(long bytes) {
        // Calcul manuel de la decimale (pas de String.format en CLDC 1.1)
        long tenths = (bytes * 10) / (1024 * 1024);
        long whole = tenths / 10;
        long frac = tenths % 10;
        return whole + "." + frac + " Mo";
    }
}