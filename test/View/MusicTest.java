package View;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import org.junit.jupiter.api.Test;

/** The music behind the game (CR-40). */
class MusicTest {
    private static int at(byte[] b, int i) { return (short) ((b[i] & 0xFF) | (b[i + 1] << 8)); }

    @Test
    void theMusicGoesRoundWithoutAGap() throws Exception {
        byte[] all;
        try (InputStream in = Music.open()) { all = in.readAllBytes(); }
        assertEquals(64, all.length / 4 / 22_050.0, 0.1, "seconds");
        for (int side = 0; side < 4; side += 2) assertTrue(Math.abs(at(all, side) - at(all, all.length - 4 + side)) < 1500, "the end meets the beginning");
    }

    @Test
    void theVolumeChangesEvenly() {
        byte[] b = new byte[400];
        for (int i = 0; i < b.length; i += 2) {
            b[i] = (byte) (10_000 & 0xFF);
            b[i + 1] = (byte) (10_000 >> 8);
        }
        Music.soften(b, b.length, 0, 0.5);
        assertEquals(0, at(b, 0));
        assertEquals(2_500, at(b, 200), 60);
        assertEquals(5_000, at(b, 398), 60);
    }
}
