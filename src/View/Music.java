package View;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * The quiet music behind the whole game (CR-40). The file goes round without a gap and is read a little at a
 * time, so it takes almost no memory. Mute also stops the music, and the music goes on when the sound is back.
 */
final class Music {
    private static final Logger LOG = Logger.getLogger(Music.class.getName());
    private static final String FILE = "sounds/music.wav";
    private static final AudioFormat FORMAT = new AudioFormat(22_050f, 16, 2, true, false);
    /** About a tenth of a second. */
    private static final int PIECE = 8192;
    private static final int WAV_HEADER = 44;
    private static final int WAIT_MS = 150;
    /** The effects have to stand out, so the music is much softer. */
    private static final double LEVEL = 0.38;
    /** How much the volume may change from one piece to the next: it comes and goes in about two seconds. */
    private static final double FADE = 0.05;
    private static Thread player;

    private Music() { }

    /** Starts the music once. It ends with the application. */
    static synchronized void start() {
        if (player != null) return;
        player = new Thread(Music::run, "music");
        player.setDaemon(true);
        player.start();
    }

    private static void run() {
        try (SourceDataLine line = AudioSystem.getSourceDataLine(FORMAT)) {
            line.open(FORMAT, 4 * PIECE);
            line.start();
            byte[] piece = new byte[PIECE];
            double volume = 0;
            while (true) {
                try (InputStream in = open()) {
                    int n = in.readNBytes(piece, 0, PIECE);
                    while (n > 0) {
                        while (Sound.isMuted()) {
                            line.flush();
                            volume = 0;
                            Thread.sleep(WAIT_MS);
                        }
                        double next = Math.min(LEVEL, volume + FADE * LEVEL);
                        soften(piece, n, volume, next);
                        volume = next;
                        line.write(piece, 0, n);
                        n = in.readNBytes(piece, 0, PIECE);
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception | LinkageError e) {
            LOG.log(Level.INFO, "No music on this computer; the game goes on without it", e);
        }
    }

    /** @return the music from its first sample */
    static InputStream open() throws IOException {
        java.net.URL file = Music.class.getResource(FILE);
        if (file == null) throw new IOException(FILE + " is missing");
        return fromFirstSample(new BufferedInputStream(file.openStream(), PIECE));
    }

    private static InputStream fromFirstSample(InputStream music) throws IOException {
        try {
            music.skipNBytes(WAV_HEADER);
            return music;
        } catch (IOException e) {
            music.close();
            throw e;
        }
    }

    /** Changes the volume of the first n bytes evenly from one level to the other. */
    static void soften(byte[] piece, int n, double from, double to) {
        for (int i = 0; i + 1 < n; i += 2) {
            int v = (int) ((short) ((piece[i] & 0xFF) | (piece[i + 1] << 8)) * (from + (to - from) * i / n));
            piece[i] = (byte) v;
            piece[i + 1] = (byte) (v >> 8);
        }
    }
}
