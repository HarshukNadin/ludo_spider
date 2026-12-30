package View;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** The words of the dramatic moments (EI-UI-14). */
class DramaTest {
    @Test
    void aWordComesTooBigSettlesAndGoesAway() {
        assertTrue(Drama.size(0, 850) > 2);
        assertEquals(1, Drama.size(450, 850), 0.03);
        assertTrue(Drama.size(840, 850) < 0.1);
        assertEquals(0, Drama.size(850, 850));
    }

    @Test
    void itNeverTurnsInsideOut() {
        for (int t = 0; t <= 700; t += 5) assertTrue(Drama.size(t, 620) >= 0, "at " + t);
    }
}
