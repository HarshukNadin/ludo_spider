package View;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** The film when the game starts (CR-46). */
class OpeningTest {
    @Test
    void everyPictureIsThereAndHasTheSameSize() throws Exception {
        int[] first = Opening.read(0);
        assertEquals(1920, first[0], "sharp on a big screen");
        assertEquals(1080, first[1]);
        for (int i = 0; i < Opening.PICTURES; i++)
            assertNotNull(Opening.class.getResource(String.format("opening/f%03d.jpg", i)), "picture " + i);
        int[] last = Opening.read(Opening.PICTURES - 1);
        assertEquals(first.length, last.length);
        int[] same = new int[last.length];
        try (var in = Opening.class.getResourceAsStream("opening/f167.jpg")) {
            javax.imageio.ImageIO.read(in).getRGB(0, 0, last[0], last[1], same, 2, last[0]);
        }
        same[0] = last[0];
        same[1] = last[1];
        assertArrayEquals(same, last, "the right colors");
        assertThrows(java.io.IOException.class, () -> Opening.read(Opening.PICTURES), "no picture after the last one");
    }

    @Test
    void thePicturesFollowTheClock() {
        assertEquals(0, Opening.at(0));
        assertEquals(24, Opening.at(1));
        assertEquals(Opening.PICTURES - 1, Opening.at(60), "the last one stays");
    }
}
