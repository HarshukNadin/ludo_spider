package View;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * Short game sounds (EI-UI-10, CR-33, CR-35), CR-40), mixed by tools/sound/mix_sounds.py from takes that were made with ElevenLabs.
 * Sounds play on their own threads and never hold up the game; up to three can sound at once. A computer without sound simply stays quiet.
 * Mute is kept until the application closes.
 */
public final class Sound {
    /** The moments that have a sound. */
    public enum Effect { ROLL, CAPTURE, RIGHT, WRONG, WIN, STEP, HOME, QUESTION, CLICK, LEAP, SLAM, OPENING }

    private static final Logger LOG = Logger.getLogger(Sound.class.getName());
    private static final float RATE = 44_100f;
    /** About a twentieth of a second. */
    private static final int PIECE = 8192;
    /** The WAV files start with 44 bytes that describe the sound; the samples follow. */
    private static final int WAV_HEADER = 44;
    /** Two samples of two bytes, left and right. */
    private static final int FRAME = 4;
    /** Steps closer together than this would only be noise. */
    private static final long STEP_GAP = 85_000_000L;
    private static final Map<Effect, byte[]> LOADED = new ConcurrentHashMap<>();
    /** Three at once are enough; one more is left out instead of being heard too late. */
    private static final ThreadPoolExecutor PLAYER = new ThreadPoolExecutor(0, 3, 5, TimeUnit.SECONDS, new SynchronousQueue<>(), r -> {
        Thread t = new Thread(r, "sound");
        t.setDaemon(true);
        return t;
    }, new ThreadPoolExecutor.DiscardPolicy());
    private static volatile boolean muted;
    /** Set when the players skip the film, so its sound ends too. */
    private static volatile boolean skipped;
    /** Set after the first failure, so a computer without sound does not try again and again. */
    private static volatile boolean unavailable;
    private static long lastStep = System.nanoTime() - STEP_GAP;

    private Sound() { }

    /** @return true while the sound is off */
    public static boolean isMuted() { return muted; }

    /** Ends the sound of the film. */
    static void stopOpening() { skipped = true; }

    /** @param on true to turn the sound off, false to turn it on */
    public static void setMuted(boolean on) { muted = on; }

    /**
     * Plays a sound unless the sound is off. Returns at once.
     *
     * @param effect which sound
     */
    public static void play(Effect effect) {
        if (muted || unavailable) return;
        PLAYER.execute(() -> write(samples(effect), 0, effect == Effect.OPENING));
    }

    /**
     * The feet of a spider, from where it is. No step is quite like the last one, and other sounds always go first.
     *
     * @param side where it is, from -1 (left) to 1 (right)
     * @param far  from 0 (at the front of the board) to 1 (at the back)
     */
    static void step(double side, double far) {
        long now = System.nanoTime();
        if (muted || unavailable || now - lastStep < STEP_GAP || PLAYER.getActiveCount() > 1) return;
        lastStep = now;
        double pitch = ThreadLocalRandom.current().nextDouble(0.88, 1.12);
        PLAYER.execute(() -> write(placed(samples(Effect.STEP), pitch, side, 1 - 0.55 * far), 0));
    }

    /**
     * @param samples a stereo sound
     * @param pitch   how fast it is played: above 1 it is higher and shorter
     * @param side    from -1 (left) to 1 (right)
     * @param loud    from 0 to 1
     * @return the sound at that place
     */
    static byte[] placed(byte[] samples, double pitch, double side, double loud) {
        int frames = (int) (samples.length / FRAME / pitch);
        double left = loud * Math.min(1, 1 - 0.75 * side), right = loud * Math.min(1, 1 + 0.75 * side);
        ByteBuffer in = ByteBuffer.wrap(samples).order(ByteOrder.LITTLE_ENDIAN), out = ByteBuffer.allocate(frames * FRAME).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < frames; i++) {
            int at = (int) (i * pitch) * FRAME;
            out.putShort((short) (in.getShort(at) * left)).putShort((short) (in.getShort(at + 2) * right));
        }
        return out.array();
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
        int bytes = FRAME * Math.round(Math.abs(early) * RATE / 1000);
        if (early > 0) return Arrays.copyOfRange(samples, Math.min(bytes, samples.length), samples.length);
        byte[] later = new byte[samples.length + bytes];
        System.arraycopy(samples, 0, later, bytes, samples.length);
        return later;
    }

    private static void write(byte[] all, int early) { write(all, early, false); }

    private static void write(byte[] all, int early, boolean film) {
        byte[] samples = early == 0 ? all : shifted(all, early);
        AudioFormat format = new AudioFormat(RATE, 16, 2, true, false);
        try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
            line.open(format);
            line.start();
            // In small pieces, so Mute also ends a sound that plays now.
            for (int at = 0; at < samples.length; at += PIECE) {
                if (muted || film && skipped) {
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
     * The sound of an effect as 16-bit stereo samples. Package-private so the tests can check it.
     *
     * @param effect which sound
     * @return the samples, little-endian, left and right in turn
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
