package Model;

import java.util.List;

/**
 * When a game is won (CR-48, Strategy). A turn has the same rules in every mode; only the end is different.
 * {@link #CLASSIC} is the game of the course, and only its games go into the game history file.
 */
public enum GameMode {
    /** All four pieces home; the others play on for the places. */
    CLASSIC("Classic", "All four spiders home", 2),
    /** Two pieces home are enough. */
    QUICK("Quick", "The first two spiders home win", 2),
    /** Every few rounds the player furthest behind is out. */
    KNOCKOUT("Knockout", "Every 10 rounds the last one is out", 3),
    /** Two against two: partners do not capture or block each other, and win when both are home. */
    TEAMS("2 against 2", "Partners sit in opposite corners", 4);

    /** After so many rounds somebody is out in {@link #KNOCKOUT}. */
    public static final int KNOCKOUT_ROUNDS = 10;

    private final String title;
    private final String about;
    private final int fewest;

    GameMode(String title, String about, int fewest) {
        this.title = title;
        this.about = about;
        this.fewest = fewest;
    }

    /** @return the name on the screens */
    public String getTitle() { return title; }
    /** @return one line about when the game is won */
    public String getAbout() { return about; }
    /** @return the smallest number of players this mode makes sense with */
    public int getFewestPlayers() { return fewest; }
    /** @return how many of its pieces a player has to bring home */
    public int getPiecesNeeded() { return this == QUICK ? 2 : Player.PIECES; }

    /**
     * @param players how many play
     * @return why this mode cannot be played with them, or null if it can
     */
    public String problemWith(int players) {
        return players >= fewest ? null : title + " needs " + fewest + (fewest == Game.MAX_PLAYERS ? " players." : " or more players.");
    }

    /**
     * @param a a player
     * @param b another player of the same game
     * @return true if they play together; opposite corners do in {@link #TEAMS}
     */
    public boolean arePartners(Player a, Player b) {
        return this == TEAMS && a != b && Math.abs(a.getColor().ordinal() - b.getColor().ordinal()) == 2;
    }

    /**
     * @param players  everybody in the game
     * @param finished who has brought all pieces home
     * @param out      who was knocked out
     * @return true if the winner is known and nobody plays on
     */
    boolean isDecided(List<Player> players, List<Player> finished, List<Player> out) {
        return switch (this) {
            case CLASSIC, QUICK -> finished.size() >= players.size() - 1;
            case KNOCKOUT -> !finished.isEmpty() || out.size() >= players.size() - 1;
            case TEAMS -> finished.stream().anyMatch(a -> finished.stream().anyMatch(b -> arePartners(a, b)));
        };
    }
}
