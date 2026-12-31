package Model;

/** How the mother spider feels (CR-58): every spider that is thrown home makes her angrier, and quiet turns calm her. */
public enum QueenMood {
    /** Nobody was captured lately. */
    CALM("The queen is calm again."),
    /** One capture. */
    RESTLESS("The queen grows restless."),
    /** Two captures close to each other. */
    ANGRY("The queen is angry!"),
    /** Three or more. */
    FURIOUS("The queen is furious!");

    /** So many events back she remembers a capture. */
    static final int MEMORY = 30;
    private final String said;

    QueenMood(String said) { this.said = said; }

    /** @return the sentence when her mood changes to this one */
    public String getSaid() { return said; }

    /**
     * @param c the game until now
     * @return her mood after the last event
     */
    public static QueenMood of(Chronicle c) {
        int last = c.getMoments().size() - 1, n = 0;
        for (int i = Math.max(1, last - MEMORY + 1); i <= last; i++) n += c.caught(i, c.getMoments().get(i).by());
        return values()[Math.min(n, values().length - 1)];
    }
}
