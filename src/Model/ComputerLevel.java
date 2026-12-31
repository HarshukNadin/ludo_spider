package Model;

/** How a computer player plays (CR-47). All of them choose only between legal moves and roll the same dice as everybody. */
public enum ComputerLevel {
    /** Moves any piece that can move. */
    SPIDERLING("Spiderling", "A beginner: it moves any piece", 0, 0, 55, 35, 20),
    /** Goes for captures, whatever it costs. */
    HUNTER("Hunter", "Attacks whenever it can", 2.4, 0.3, 70, 50, 30),
    /** Weighs everything a little: the computer player of CR-36. */
    WEAVER("Weaver", "Careful and balanced", 1, 1, 80, 60, 40),
    /** Counts for every move how likely its pieces are to be captured before its next turn. */
    WIDOW("Black Widow", "The strongest: it counts the chances", 1.3, 0.3, 90, 75, 60);

    private final String title;
    private final String about;
    private final double attack;
    private final double care;
    private final int[] knows;

    ComputerLevel(String title, String about, double attack, double care, int... knows) {
        this.title = title;
        this.about = about;
        this.attack = attack;
        this.care = care;
        this.knows = knows;
    }

    /** @return the name on the screens */
    public String getTitle() { return title; }
    /** @return one line about how it plays */
    public String getAbout() { return about; }
    /** @return how much a capture is worth to it; 1 is normal */
    double getAttack() { return attack; }
    /** @return how much it minds danger; 1 is normal */
    double getCare() { return care; }
    /** @return how often it knows the answer to a question of this difficulty, in percent */
    int getKnows(Difficulty d) { return knows[d.ordinal()]; }
}
