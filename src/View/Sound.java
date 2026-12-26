package View;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * Short game sounds (EI-UI-10, CR-33). The tones are made in code, so the game needs no sound files.
 * Sounds play on their own thread and never hold up the game. A computer without sound simply stays quiet.
 * Mute is kept until the application closes.
 */
public final class Sound {
    /** The moments that have a sound. */
    public enum Effect { ROLL, CAPTURE, RIGHT, WRONG, WIN }

    private static final Logger LOG = Logger.getLogger(Sound.class.getName());
    private static final float RATE = 22_050f;
    private static final ExecutorService PLAYER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sound");
        t.setDaemon(true);
        return t;
    });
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
        byte[] samples = samples(effect);
        PLAYER.execute(() -> write(samples));
    }

    private static void write(byte[] samples) {
        AudioFormat format = new AudioFormat(RATE, 16, 1, true, false);
        try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
            line.open(format);
            line.start();
            line.write(samples, 0, samples.length);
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
        return switch (effect) {
            // Three quick clicks, like dice on a table.
            case ROLL -> tones(new double[] {900, 0, 700, 0, 1100}, new int[] {25, 35, 25, 35, 30}, 0.35);
            // A falling tone: a piece goes back to its castle.
            case CAPTURE -> glide(660, 220, 260, 0.45);
            // Two rising notes.
            case RIGHT -> tones(new double[] {660, 990}, new int[] {110, 180}, 0.4);
            // Two low falling notes.
            case WRONG -> tones(new double[] {330, 247}, new int[] {140, 220}, 0.4);
            // A short rising chord, one note after the other.
            case WIN -> tones(new double[] {523, 659, 784, 1047}, new int[] {120, 120, 120, 320}, 0.4);
        };
    }

    /** Notes one after the other; a frequency of 0 is a short silence. */
    private static byte[] tones(double[] freqs, int[] millis, double volume) {
        int total = 0;
        for (int ms : millis) total += (int) (RATE * ms / 1000);
        byte[] out = new byte[total * 2];
        int at = 0;
        for (int i = 0; i < freqs.length; i++) {
            int n = (int) (RATE * millis[i] / 1000);
            for (int k = 0; k < n; k++, at++) {
                double fade = Math.min(1, Math.min(k, n - k) / (RATE * 0.005)); // 5 ms in and out, so no clicks
                double v = freqs[i] == 0 ? 0 : Math.sin(2 * Math.PI * freqs[i] * k / RATE) * volume * fade;
                put(out, at, v);
            }
        }
        return out;
    }

    /** One tone that slides from one frequency to another. */
    private static byte[] glide(double from, double to, int millis, double volume) {
        int n = (int) (RATE * millis / 1000);
        byte[] out = new byte[n * 2];
        double phase = 0;
        for (int k = 0; k < n; k++) {
            double f = from + (to - from) * k / n;
            phase += 2 * Math.PI * f / RATE;
            double fade = Math.min(1, Math.min(k, n - k) / (RATE * 0.005));
            put(out, k, Math.sin(phase) * volume * fade);
        }
        return out;
    }

    private static void put(byte[] out, int index, double value) {
        short s = (short) Math.round(Math.max(-1, Math.min(1, value)) * Short.MAX_VALUE);
        out[index * 2] = (byte) s;
        out[index * 2 + 1] = (byte) (s >> 8);
    }
}
