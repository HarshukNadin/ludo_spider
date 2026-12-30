package View;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import javax.swing.JButton;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The speed of the game (CR-37). */
class SpeedTest {
    @AfterEach
    void backToNormal() { Speed.set(Speed.NORMAL); }

    @Test
    void theNormalSpeedChangesNothingAndTheOthersDo() {
        assertEquals(Speed.NORMAL, Speed.current());
        assertEquals(700, Speed.scaled(700));
        Speed.set(Speed.SLOW);
        assertTrue(Speed.scaled(700) > 700);
        int last = Speed.scaled(700);
        for (Speed s : new Speed[] {Speed.NORMAL, Speed.FAST, Speed.FASTEST}) {
            Speed.set(s);
            assertTrue(Speed.scaled(700) < last, s + " is faster");
            last = Speed.scaled(700);
        }
        assertEquals(1, Speed.scaled(1), "a timer never gets 0");
    }

    @Test
    void theButtonGoesThroughEverySpeed() {
        GameView view = new GameView();
        assertEquals("Speed: Normal", view.getSpeedText());
        StringBuilder seen = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            button(view).doClick();
            seen.append(view.getSpeedText().substring(7)).append(',');
        }
        assertEquals("Fast,Very fast,Slow,Normal,", seen.toString());
    }

    private static JButton button(Container c) {
        for (Component x : c.getComponents()) {
            if (x instanceof JButton b && b.getText().startsWith("Speed")) return b;
            JButton inside = x instanceof Container k ? button(k) : null;
            if (inside != null) return inside;
        }
        return null;
    }

    @Test
    void aSoundCanStartLaterOrLeaveOutItsBeginning() {
        byte[] s = new byte[2 * 44_100];
        s[2 * 4_410] = 7;   // after 100 ms
        assertEquals(7, Sound.shifted(s, 100)[0]);
        assertEquals(7, Sound.shifted(s, -50)[2 * (4_410 + 2_205)]);
        assertEquals(0, Sound.shifted(s, 5000).length, "nothing is left");
    }
}
