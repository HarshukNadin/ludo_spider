package Model;

/**
 * State pattern: what the game is waiting for, as an object.
 * <p>
 * {@link Game} hands every player action to its current state. Each state accepts only the
 * action that makes sense in it and turns the others down with a message that says what to do
 * instead. This replaces the checks of {@link GamePhase} that each action used to do, so a new
 * state (for example a paused game) is a new class and the actions stay the same.
 */
public abstract class GameState {

    /** @return the phase this state stands for, for the screen */
    public abstract GamePhase getPhase();

    /**
     * Says what the player has to do in this state; used when an action is not allowed.
     *
     * @param game the game
     * @return a message for the players
     */
    protected abstract String whatToDo(Game game);

    /**
     * The current player rolls.
     *
     * @param game   the game
     * @param result the dice values
     * @throws IllegalStateException unless the game waits for a roll
     */
    public void roll(Game game, DiceResult result) { throw notNow(game); }

    /**
     * The current player moves a piece.
     *
     * @param game  the game
     * @param piece the piece
     * @throws IllegalStateException unless the game waits for a piece to be chosen
     */
    public void move(Game game, Piece piece) { throw notNow(game); }

    /**
     * The current player passes a turn in which nothing can move.
     *
     * @param game the game
     * @throws IllegalStateException unless no piece can move
     */
    public void passTurn(Game game) { throw notNow(game); }

    /**
     * The current player answers the question.
     *
     * @param game   the game
     * @param answer 1 to 4
     * @throws IllegalStateException unless a question is waiting for an answer
     */
    public void answerQuestion(Game game, int answer) { throw notNow(game); }

    /**
     * The current player chooses the opponent to push back (the push surprise, CR-06).
     *
     * @param game     the game
     * @param opponent the opponent
     * @throws IllegalStateException unless the game waits for an opponent to be chosen
     */
    public void chooseOpponent(Game game, Player opponent) { throw notNow(game); }

    /**
     * The players pause the game (FR-5.11). Allowed in every state of a running game.
     *
     * @param game the game
     * @throws IllegalStateException if the game is already paused or over
     */
    public void pause(Game game) { game.applyPause(); }

    /**
     * The players resume a paused game.
     *
     * @param game the game
     * @throws IllegalStateException unless the game is paused
     */
    public void resume(Game game) { throw new IllegalStateException("The game is not paused."); }

    /**
     * @param game the game
     * @return the error for an action that is not allowed in this state
     */
    protected IllegalStateException notNow(Game game) { return new IllegalStateException(whatToDo(game)); }
}
