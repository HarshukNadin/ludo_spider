package View;

/**
 * How fast the game goes (CR-37): the walking, the die, the queen, and the time the computer thinks.
 * The players change it at any time; it is kept until the application closes. The time to answer a question stays the same.
 */
public enum Speed {
    SLOW("Slow", 1.7), NORMAL("Normal", 1), FAST("Fast", 0.5), FASTEST("Very fast", 0.2);

    private static volatile Speed current = NORMAL;
    private final String shown;
    private final double factor;

    Speed(String shown, double factor) {
        this.shown = shown;
        this.factor = factor;
    }

    /** @return the speed the game has now */
    public static Speed current() { return current; }

    /** @param s the speed from now on */
    public static void set(Speed s) { current = s; }

    /** @return the next faster speed; after the fastest one the slowest */
    public Speed next() { return values()[(ordinal() + 1) % values().length]; }

    /** @return how the speed is called on the screen */
    public String shown() { return shown; }

    /** @return how long everything takes, compared with the normal speed */
    double factor() { return factor; }

    /**
     * @param ms how long something takes at the normal speed
     * @return how long it takes now, at least 1 ms
     */
    public static int scaled(int ms) { return Math.max(1, (int) Math.round(ms * current.factor)); }
}
