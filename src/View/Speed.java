package View;

/**
 * How fast the game goes (CR-37): the walking, the die, the queen, and the time the computer thinks.
 * The players change it at any time; it is kept until the application closes. The time to answer a question stays the same.
 * The computer players have their own speed (CR-42), so a game against them does not take long.
 */
public enum Speed {
    SLOW("Slow", 1.7), NORMAL("Normal", 1), FAST("Fast", 0.5), FASTEST("Very fast", 0.2),
    /** Only for computer players: almost no waiting and no walking. */
    INSTANT("Instant", 0.15);

    private static volatile Speed people = NORMAL, computers = FAST;
    private static volatile boolean computerMoves;
    private final String shown;
    private final double factor;

    Speed(String shown, double factor) {
        this.shown = shown;
        this.factor = factor;
    }

    /** @return the speed of what happens now: the last action was made by a person or by a computer */
    public static Speed current() { return computerMoves ? computers : people; }

    /** @return the speed of the people's turns */
    public static Speed people() { return people; }

    /** @return the speed of the computer players' turns */
    public static Speed computers() { return computers; }

    /** @param s the speed of the people's turns from now on */
    public static void set(Speed s) { people = s; }

    /** @param s the speed of the computer players' turns from now on */
    public static void setComputers(Speed s) { computers = s; }

    /** @param computer true if the action that starts now is made by a computer player */
    public static void actionBy(boolean computer) { computerMoves = computer; }

    /** @return the next faster speed for people; after the fastest one the slowest */
    public Speed next() { return this == FASTEST || this == INSTANT ? SLOW : values()[ordinal() + 1]; }

    /** @return the next faster speed for computer players; after Instant the slowest */
    public Speed nextForComputers() { return values()[(ordinal() + 1) % values().length]; }

    /** @return how the speed is called on the screen */
    public String shown() { return shown; }

    /** @return how long everything takes, compared with the normal speed */
    double factor() { return factor; }

    /**
     * @param ms how long something takes at the normal speed
     * @return how long it takes now, at least 1 ms
     */
    public static int scaled(int ms) { return current().of(ms); }

    /**
     * @param ms how long something takes at the normal speed
     * @return how long it takes at this speed, at least 1 ms
     */
    public int of(int ms) { return Math.max(1, (int) Math.round(ms * factor)); }
}
