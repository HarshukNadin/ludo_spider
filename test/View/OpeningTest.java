package View;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** The film when the game starts (CR-46). */
class OpeningTest {
    @Test
    void everyPictureIsThereAndHasTheSameSize() throws Exception {
        int[] first = Opening.read(0);
        assertEquals(16 * first[1], 9 * first[0], "a wide picture");
        for (int i = 0; i < Opening.PICTURES; i++)
            assertNotNull(Opening.class.getResource(String.format("opening/f%03d.jpg", i)), "picture " + i);
        int[] last = Opening.read(Opening.PICTURES - 1);
        assertEquals(first.length, last.length);
        assertThrows(java.io.IOException.class, () -> Opening.read(Opening.PICTURES), "no picture after the last one");
    }

    @Test
    void thePicturesFollowTheClock() {
        assertEquals(0, Opening.at(0));
        assertEquals(24, Opening.at(1));
        assertEquals(Opening.PICTURES - 1, Opening.at(60), "the last one stays");
    }
}
