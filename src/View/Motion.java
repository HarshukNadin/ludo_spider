package View;

import java.util.ArrayList;
import java.util.List;

import javafx.beans.property.DoubleProperty;
import javafx.geometry.Point3D;

/**
 * How things move on the 3D board (CR-35): the steps of eight legs, a body that springs, and falling and
 * bouncing. Only numbers, no drawing, so it can be tested without a screen.
 */
final class Motion {
    /** The part of a step during which the foot stands on the ground. */
    static final double STANCE = 0.62;

    private Motion() { }

    /** @return the part of the number behind the point, also for numbers below 0 */
    static double cycle(double v) { return v - Math.floor(v); }

    /** @return 0 to 1 for 0 to 1, slow at both ends */
    static double soft(double k) {
        double c = Math.max(0, Math.min(1, k));
        return c * c * (3 - 2 * c);
    }

    /**
     * Where a foot is while its spider walks. On the ground it goes back at an even speed, as the body passes
     * over it; then it swings forward quickly.
     *
     * @param step the time in the step, 0 to 1
     * @return 1 in front, -1 behind
     */
    static double reach(double step) {
        return step < STANCE ? 1 - 2 * step / STANCE : -1 + 2 * soft((step - STANCE) / (1 - STANCE));
    }

    /**
     * @param step the time in the step, 0 to 1
     * @return how high the foot is, 0 to 1; 0 the whole time it stands
     */
    static double lift(double step) { return step < STANCE ? 0 : Math.sin(Math.PI * (step - STANCE) / (1 - STANCE)); }

    /** What a falling thing does at one moment. */
    record Fall(double left, double height) { }

    /**
     * A thing that falls and bounces lower and lower.
     *
     * @param k       the time, 0 to 1
     * @param times   when it touches the ground, rising up to 1
     * @param heights how high it gets before each touch
     * @param lefts   which part of its way is left at each touch, down to 0
     * @param thrown  true if it starts on the ground, false if it starts at its highest point
     * @return which part of the way is left, and its height
     */
    static Fall fall(double k, double[] times, double[] heights, double[] lefts, boolean thrown) {
        double from = 0, left = 1;
        for (int i = 0; i < times.length; i++) {
            if (k < times[i]) {
                double t = (k - from) / (times[i] - from), high = i == 0 && !thrown ? 1 - t * t : 4 * t * (1 - t);
                return new Fall(left + (lefts[i] - left) * t, heights[i] * high);
            }
            from = times[i];
            left = lefts[i];
        }
        return new Fall(0, 0);
    }

    /**
     * The first square of a walk: it begins slowly and ends with the even speed of the squares after it, if it
     * takes {@link #GENTLE} times as long as they do. Backwards it is the last square.
     *
     * @param k the time, 0 to 1
     * @return the part of the way, 0 to 1
     */
    static double start(double k) { return k * k * (1.5 - 0.5 * k); }

    /** How much longer the first and the last square of a walk take. */
    static final double GENTLE = 1.5;

    /**
     * Goes over from one pose to the next. The poses are worked out as if there was nothing before them; what is
     * shown starts where the last pose was, and the difference fades away.
     */
    static final class Blend {
        private final List<DoubleProperty> poses = new ArrayList<>(), shown = new ArrayList<>();
        private double[] rest = new double[0];
        private double age, time;
        private boolean cut;

        /**
         * @param pose where the pose is worked out
         * @param show what is drawn
         */
        void add(DoubleProperty pose, DoubleProperty show) {
            poses.add(pose);
            shown.add(show);
            rest = new double[poses.size()];
        }

        /** @param ms how long the way to the pose that comes now takes */
        void cut(double ms) {
            cut = true;
            time = ms;
        }

        /** The pose is shown at once, for example when a new game begins. */
        void jump() {
            cut = false;
            age = time;
        }

        /** @return true while the pose is not reached */
        boolean isBusy() { return cut || age < time; }

        void tick(double ms) {
            if (cut) for (int i = 0; i < rest.length; i++) rest[i] = shown.get(i).get() - poses.get(i).get();
            age = cut ? 0 : Math.min(time, age + ms);
            cut = false;
            double left = age < time ? 1 - soft(age / time) : 0;
            for (int i = 0; i < rest.length; i++) shown.get(i).set(poses.get(i).get() + left * rest[i]);
        }
    }

    /** Something that swings back to 0 after a push, like the body of a spider after a landing. */
    static final class Spring {
        private final double pull, brake;
        private double value, speed;

        /**
         * @param perSecond how often it swings in a second
         * @param damping   0 swings for ever, 1 does not swing at all
         */
        Spring(double perSecond, double damping) {
            double w = 2 * Math.PI * perSecond;
            pull = w * w;
            brake = 2 * damping * w;
        }

        double get() { return value; }

        /** @param size how far it swings, about */
        void push(double size) { speed += size * Math.sqrt(pull); }

        void stop() {
            value = 0;
            speed = 0;
        }

        /** @return true while it still moves */
        boolean tick(double ms) {
            if (value == 0 && speed == 0) return false;
            for (double rest = ms; rest > 0; rest -= 4) {
                double s = Math.min(4, rest) / 1000;
                speed += (-pull * value - brake * speed) * s;
                value += speed * s;
            }
            if (Math.abs(value) < 0.001 && Math.abs(speed) < 0.02) stop();
            return true;
        }
    }

    /**
     * The direction in which a camera sees a point of its picture.
     *
     * @param x,y          the point, from the top left corner
     * @param width,height the size of the picture
     * @param field        how much the camera sees from top to bottom, in degrees
     * @return the direction, for a camera that looks along +z with y down
     */
    static Point3D through(double x, double y, double width, double height, double field) {
        double t = Math.tan(Math.toRadians(field / 2)) / (height / 2);
        return new Point3D((x - width / 2) * t, (y - height / 2) * t, 1);
    }

    /** @return where the line from the eye along the way meets the flat ground at this height, or null if it never does */
    static Point3D meet(Point3D eye, Point3D way, double height) {
        double k = (height - eye.getY()) / way.getY();
        return Double.isFinite(k) && k > 0 ? eye.add(way.multiply(k)) : null;
    }
}
