package View;

import static org.junit.jupiter.api.Assertions.*;

import javafx.geometry.Point3D;
import org.junit.jupiter.api.Test;

class MotionTest {
    @Test
    void aStandingFootGoesBackAndALiftedFootGoesForward() {
        for (double s = 0; s < 0.99; s += 0.01) {
            boolean stands = s + 0.01 < Motion.STANCE;
            if (stands) {
                assertEquals(0, Motion.lift(s), "a standing foot is on the ground");
                assertTrue(Motion.reach(s + 0.01) < Motion.reach(s), "and goes back under the body");
            } else if (s > Motion.STANCE) {
                assertTrue(Motion.lift(s) > 0);
                assertTrue(Motion.reach(s + 0.01) > Motion.reach(s), "a lifted foot goes forward");
            }
        }
        assertEquals(Motion.reach(0), Motion.reach(0.999999), 0.001, "the next step starts where this one ends");
    }

    @Test
    void aSpringSwingsBothWaysAndComesToRest() {
        Motion.Spring s = new Motion.Spring(4, 0.3);
        assertFalse(s.tick(16), "it rests until it is pushed");
        s.push(0.2);
        double low = 0, high = 0;
        int ticks = 0;
        while (s.tick(16)) {
            low = Math.min(low, s.get());
            high = Math.max(high, s.get());
            assertTrue(++ticks < 200, "it has to stop, or the board is drawn for ever");
        }
        assertTrue(high > 0.05 && high < 0.2 && low < 0);
        assertEquals(0, s.get());
    }

    @Test
    void aSpringStaysCalmWhenPicturesComeLate() {
        Motion.Spring s = new Motion.Spring(5, 0.3);
        s.push(0.2);
        for (int i = 0; i < 30; i++) {
            s.tick(100);
            assertTrue(Math.abs(s.get()) < 0.2);
        }
    }

    @Test
    void aFallTouchesTheGroundAtItsTimesAndEndsAtItsGoal() {
        double[] times = {0.5, 0.8, 1}, heights = {3, 1, 0.2}, lefts = {0.4, 0.1, 0};
        assertEquals(new Motion.Fall(1, 3), Motion.fall(0, times, heights, lefts, false));
        assertEquals(0, Motion.fall(0, times, heights, lefts, true).height());
        for (double t : times) assertEquals(0, Motion.fall(t - 1e-9, times, heights, lefts, false).height(), 1e-6);
        assertEquals(1, Motion.fall(0.65, times, heights, lefts, false).height(), 1e-9, "the second bounce is lower");
        assertEquals(new Motion.Fall(0, 0), Motion.fall(1, times, heights, lefts, false));
    }

    @Test
    void theMiddleOfThePictureIsStraightAhead() {
        assertEquals(new Point3D(0, 0, 1), Motion.through(400, 300, 800, 600, 32));
        Point3D top = Motion.through(400, 0, 800, 600, 90);
        assertEquals(-1, top.getY(), 1e-9, "half of 90 degrees up");
        assertEquals(0, top.getX(), 1e-9);
    }

    @Test
    void aLookMeetsTheGroundOnlyInFrontOfTheEye() {
        Point3D eye = new Point3D(1, -10, 2);
        assertEquals(new Point3D(11, 0, 2), Motion.meet(eye, new Point3D(1, 1, 0), 0));
        assertNull(Motion.meet(eye, new Point3D(1, -1, 0), 0), "it looks up");
        assertNull(Motion.meet(eye, new Point3D(1, 0, 0), 0), "it looks along the ground");
    }

    @Test
    void aWalkBeginsSlowlyAndReachesTheEvenSpeed() {
        assertEquals(0, Motion.start(0));
        assertEquals(1, Motion.start(1), 1e-9);
        double end = (Motion.start(1) - Motion.start(0.999)) / 0.001 / Motion.GENTLE;
        assertEquals(1, end, 0.01, "as fast as the next square");
        assertTrue(Motion.start(0.01) < 0.001);
    }

    @Test
    void aNewPoseIsReachedSoftlyAndNeverByAJump() {
        var pose = new javafx.beans.property.SimpleDoubleProperty(50);
        var shown = new javafx.beans.property.SimpleDoubleProperty(50);
        Motion.Blend b = new Motion.Blend();
        b.add(pose, shown);
        pose.set(0);
        b.cut(170);
        double last = 50;
        for (int i = 0; i < 12; i++) {
            b.tick(16);
            assertTrue(shown.get() <= last && last - shown.get() < 8, "from " + last + " to " + shown.get());
            last = shown.get();
        }
        assertEquals(0, last);
        assertFalse(b.isBusy());
        pose.set(20);
        b.tick(16);
        assertEquals(20, shown.get(), "without a cut it follows at once");
    }
}
