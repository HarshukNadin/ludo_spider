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
            double seconds = s.length / 2 / 44_100.0;
            assertTrue(seconds > 0.5 && seconds < 3.5, e + " lasts " + seconds + " s");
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
