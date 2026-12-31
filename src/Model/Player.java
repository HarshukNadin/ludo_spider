package Model;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A player with a name, a unique color and four pieces. */
public class Player {
    public static final int PIECES = 4;
    public static final int MAX_NAME_LENGTH = 15;

    private final String name;
    private final PlayerColor color;
    private final boolean computer;
    private final List<Piece> pieces = new ArrayList<>();
    private boolean skipNextTurn;
    /** The board of the game this player is in; null before a game is set up, which means the Easy route. */
    private Board board;

    /**
     * Creates a player with four pieces, all in the castle (FR-1.06).
     *
     * @param name  the player's name, trimmed, 1 to 15 characters
     * @param color the player's color, unique in the game
     * @throws IllegalArgumentException if the name is empty or too long
     */
    public Player(String name, PlayerColor color) { this(name, color, false); }

    /**
     * Creates a player that a person or the computer plays (CR-36).
     *
     * @param name     the player's name, trimmed, 1 to 15 characters
     * @param color    the player's color, unique in the game
     * @param computer true if the computer plays this player's turns
     * @throws IllegalArgumentException if the name is empty or too long
     */
    public Player(String name, PlayerColor color, boolean computer) {
        this.name = cleanName(name);
        if (this.name.isEmpty()) throw new IllegalArgumentException("Name is required");
        if (nameLength(this.name) > MAX_NAME_LENGTH) throw new IllegalArgumentException("Name is too long");
        this.color = color;
        this.computer = computer;
        for (int i = 1; i <= PIECES; i++) pieces.add(new Piece(this, i));
    }

    /** @return the trimmed name */
    public String getName() { return name; }

    /**
     * @param typed a name as it was typed, or null
     * @return the name without spaces around it, with every letter written in one way: "é" can be typed as one character or as two
     */
    public static String cleanName(String typed) { return typed == null ? "" : Normalizer.normalize(typed.trim(), Normalizer.Form.NFC); }

    /**
     * @param name a clean name
     * @return how many characters it has; rare letters that Java keeps in two places count once
     */
    public static int nameLength(String name) { return name.codePointCount(0, name.length()); }

    /** @return the player's color */
    public PlayerColor getColor() { return color; }

    /** @return true if the computer plays this player's turns (CR-36) */
    public boolean isComputer() { return computer; }

    /** @return the four pieces, in order 1 to 4 (read only) */
    public List<Piece> getPieces() { return Collections.unmodifiableList(pieces); }

    /**
     * @param number piece number, 1 to 4
     * @return that piece
     */
    public Piece getPiece(int number) { return pieces.get(number - 1); }

    /** @return true when all four pieces reached the Final Home */
    public boolean hasFinished() {
        return pieces.stream().allMatch(p -> p.getState() == PieceState.FINISHED);
    }

    /** @return the board this player's pieces walk on, or null before the game is set up */
    public Board getBoard() { return board; }
    void setBoard(Board board) { this.board = board; }

    /** @return the progress where this player's home path starts (51 on the Easy board) */
    public int getHomeStart() { return board == null ? Board.TRACK_LENGTH - 1 : board.getHomeStart(); }

    /** @return the progress of this player's Final Home (56 on the Easy board) */
    public int getFinalIndex() { return getHomeStart() + Board.HOME_PATH_LENGTH - 1; }

    /** @return true if a Surprise square made this player lose the next turn */
    public boolean isSkipNextTurn() { return skipNextTurn; }
    void setSkipNextTurn(boolean skip) { this.skipNextTurn = skip; }

    @Override
    public String toString() { return name + " (" + color + ")"; }
}
