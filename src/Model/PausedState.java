package Model;

/**
 * The players paused the game (FR-5.11, CR-12). The timer stops and every game action is
 * turned down until the game is resumed; then it goes back to the state it was paused in,
 * so a paused question or roll goes on exactly where it stopped.
 */
public class PausedState extends GameState {
    private final GameState previous;

    /** @param previous the state the game was in when it was paused */
    PausedState(GameState previous) { this.previous = previous; }

    /** @return the state the game goes back to on resume */
    public GameState getPrevious() { return previous; }

    @Override
    public GamePhase getPhase() { return GamePhase.PAUSED; }

    @Override
    protected String whatToDo(Game game) { return "The game is paused. Resume it to go on."; }

    /** A paused game cannot be paused again. */
    @Override
    public void pause(Game game) { throw notNow(game); }

    @Override
    public void resume(Game game) { game.applyResume(previous); }
}
