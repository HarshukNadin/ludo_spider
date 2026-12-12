package Model;

/**
 * The "push an opponent" surprise (CR-06): the current player has to choose which opponent is
 * pushed back before anything else can happen. Added after the TA review of the states.
 */
public class ChoosingOpponentState extends GameState {
    @Override
    public GamePhase getPhase() { return GamePhase.CHOOSING_OPPONENT; }

    @Override
    protected String whatToDo(Game game) {
        return game.getCurrentPlayer().getName() + " has to choose an opponent to push back first.";
    }

    @Override
    public void chooseOpponent(Game game, Player opponent) { game.applyPush(opponent); }
}
