package View;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The game sounds and Mute (EI-UI-10, CR-33). */
class SoundTest {
    @AfterEach
    void soundBackOn() { Sound.setMuted(false); }

    @Test
    void everySoundIsShortAndNotEmpty() {
        for (Sound.Effect e : Sound.Effect.values()) {
            byte[] s = Sound.samples(e);
            double seconds = s.length / 4 / 44_100.0;
            assertTrue(seconds > 0.5 && seconds < (e == Sound.Effect.WIN || e == Sound.Effect.OPENING ? 9.5 : 3.5), e + " lasts " + seconds + " s");
            boolean loud = false;
            for (int i = 0; i < s.length; i += 2) if (Math.abs((short) ((s[i] & 0xFF) | (s[i + 1] << 8))) > 3000) loud = true;
            assertTrue(loud, e + " can be heard");
        }
    }

    @Test
    void soundsStartAndEndQuietly() {
        // A sound that starts or stops at full volume clicks in the speakers.
        for (Sound.Effect e : Sound.Effect.values()) {
            byte[] s = Sound.samples(e);
            assertEquals(0, (short) ((s[0] & 0xFF) | (s[1] << 8)), e + " starts at 0");
            int last = s.length - 2;
            assertTrue(Math.abs((short) ((s[last] & 0xFF) | (s[last + 1] << 8))) < 500, e + " ends quietly");
        }
    }

    @Test
    void aStepIsHeardWhereTheSpiderIs() {
        byte[] step = Sound.samples(Sound.Effect.STEP);
        double[] left = power(Sound.placed(step, 1, -1, 1)), right = power(Sound.placed(step, 1, 1, 1)), back = power(Sound.placed(step, 1, 0, 0.45)), front = power(Sound.placed(step, 1, 0, 1));
        assertTrue(left[0] > 4 * left[1], "on the left");
        assertTrue(right[1] > 4 * right[0], "on the right");
        assertTrue(front[0] > 2 * back[0], "softer at the back");
        assertTrue(Sound.placed(step, 1.1, 0, 1).length < step.length, "a higher step is shorter");
        assertEquals(0, Sound.placed(new byte[0], 1.1, 0, 1).length, "a missing sound stays quiet");
    }

    /** @return the power of the left and the right side */
    private static double[] power(byte[] s) {
        double[] p = new double[2];
        for (int i = 0; i < s.length; i += 2) p[i / 2 % 2] += Math.pow((short) ((s[i] & 0xFF) | (s[i + 1] << 8)), 2);
        return p;
    }

    @Test
    void theGripAndTheSlamAreHeardAtTheirMoments() {
        assertEquals(Board3D.GRAB_MS, loudest(Sound.Effect.CAPTURE), 30, "the queen takes the spider");
        assertEquals(Board3D.SLAM_MS, loudest(Sound.Effect.SLAM), 30, "it hits the ground");
    }

    /** @return when the loudest moment of a sound is, in ms */
    private static double loudest(Sound.Effect e) {
        byte[] s = Sound.samples(e);
        int at = 0, most = 0;
        for (int i = 0; i < s.length; i += 2) {
            int v = Math.abs((short) ((s[i] & 0xFF) | (s[i + 1] << 8)));
            if (v > most) {
                most = v;
                at = i;
            }
        }
        return at / 4 / 44.1;
    }

    @Test
    void muteIsKeptUntilTurnedBackOn() {
        assertFalse(Sound.isMuted());
        Sound.setMuted(true);
        assertTrue(Sound.isMuted());
        Sound.play(Sound.Effect.WIN);   // returns at once and plays nothing
        Sound.setMuted(false);
        assertFalse(Sound.isMuted());
    }

    @Test
    void playingNeverWaitsForTheSound() {
        long start = System.nanoTime();
        Sound.play(Sound.Effect.WIN);
        assertTrue(System.nanoTime() - start < 200_000_000L, "play() returned only after the sound");
    }

    @Test
    void everyMuteButtonShowsAndChangesTheSameSound() {
        SoundButton one = new SoundButton();
        assertEquals("Mute", one.getText());
        one.doClick();
        assertTrue(Sound.isMuted());
        assertEquals("Sound on", one.getText());
        SoundButton other = new SoundButton();
        assertEquals("Sound on", other.getText(), "a button on another screen agrees");
        other.doClick();
        assertFalse(Sound.isMuted());
    }
}
