package View;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * Short game sounds (EI-UI-10, CR-33, CR-35), made by tools/sound/make_sounds.py: a dark, quiet cave.
 * Sounds play on their own threads and never hold up the game; up to three can sound at once. A computer without sound simply stays quiet.
 * Mute is kept until the application closes.
 */
public final class Sound {
    /** The moments that have a sound. */
    public enum Effect { ROLL, CAPTURE, RIGHT, WRONG, WIN }

    private static final Logger LOG = Logger.getLogger(Sound.class.getName());
    private static final float RATE = 44_100f;
    /** About a twentieth of a second. */
    private static final int PIECE = 4096;
    /** The WAV files start with 44 bytes that describe the sound; the samples follow. */
    private static final int WAV_HEADER = 44;
    private static final Map<Effect, byte[]> LOADED = new ConcurrentHashMap<>();
    /** Three at once are enough; one more is left out instead of being heard too late. */
    private static final ExecutorService PLAYER = new ThreadPoolExecutor(0, 3, 5, TimeUnit.SECONDS, new SynchronousQueue<>(), r -> {
        Thread t = new Thread(r, "sound");
        t.setDaemon(true);
        return t;
    }, new ThreadPoolExecutor.DiscardPolicy());
    private static volatile boolean muted;
    /** Set after the first failure, so a computer without sound does not try again and again. */
    private static volatile boolean unavailable;

    private Sound() { }

    /** @return true while the sound is off */
    public static boolean isMuted() { return muted; }

    /** @param on true to turn the sound off, false to turn it on */
    public static void setMuted(boolean on) { muted = on; }

    /**
     * Plays a sound unless the sound is off. Returns at once.
     *
     * @param effect which sound
     */
    public static void play(Effect effect) {
        if (muted || unavailable) return;
        PLAYER.execute(() -> write(samples(effect), 0));
    }

    /**
     * Plays a sound so that one moment in it comes at the time that belongs to the speed of the game:
     * a fast game leaves out the beginning, and a slow one waits.
     *
     * @param effect which sound
     * @param momentMs when the moment is in the sound, for example the blow of the capture
     */
    static void playFor(Effect effect, int momentMs) {
        if (muted || unavailable) return;
        int early = momentMs - Speed.scaled(momentMs);
        PLAYER.execute(() -> write(samples(effect), early));
    }

    /**
     * @param early above 0: so many milliseconds are left out; below 0: so many milliseconds of silence come first
     * @return the samples to play
     */
    static byte[] shifted(byte[] samples, int early) {
        int bytes = 2 * Math.round(Math.abs(early) * RATE / 1000);
        if (early > 0) return Arrays.copyOfRange(samples, Math.min(bytes, samples.length), samples.length);
        byte[] later = new byte[samples.length + bytes];
        System.arraycopy(samples, 0, later, bytes, samples.length);
        return later;
    }

    private static void write(byte[] all, int early) {
        byte[] samples = early == 0 ? all : shifted(all, early);
        AudioFormat format = new AudioFormat(RATE, 16, 1, true, false);
        try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
            line.open(format);
            line.start();
            // In small pieces, so Mute also ends a sound that plays now.
            for (int at = 0; at < samples.length; at += PIECE) {
                if (muted) {
                    line.flush();
                    return;
                }
                line.write(samples, at, Math.min(PIECE, samples.length - at));
            }
            line.drain();
        } catch (Exception | LinkageError e) {
            unavailable = true;
            LOG.log(Level.INFO, "No sound on this computer; the game goes on quietly", e);
        }
    }

    /**
     * The sound of an effect as 16-bit mono samples. Package-private so the tests can check it.
     *
     * @param effect which sound
     * @return the samples, little-endian
     */
    static byte[] samples(Effect effect) {
        return LOADED.computeIfAbsent(effect, e -> {
            String file = "sounds/" + e.name().toLowerCase(Locale.ROOT) + ".wav";
            try (InputStream in = Sound.class.getResourceAsStream(file)) {
                if (in == null) throw new IOException(file + " is missing");
                byte[] all = in.readAllBytes();
                return Arrays.copyOfRange(all, Math.min(WAV_HEADER, all.length), all.length);
            } catch (IOException ex) {
                LOG.log(Level.INFO, "A sound cannot be read; it stays quiet", ex);
                return new byte[0];
            }
        });
    }
}
