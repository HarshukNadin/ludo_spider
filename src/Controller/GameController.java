package Controller;

import java.util.List;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import Model.Game;
import Model.GameEvent;
import Model.GameHistory;
import Model.GamePhase;
import Model.HistoryRecorder;
import Model.Piece;
import View.GameView;

/** Turns button clicks into Model calls, and redraws the View when the Model changes. */
public class GameController {
    /** How long a single movable piece waits before it moves by itself, so the roll can be seen first (FR-3.14). */
    static final int AUTO_MOVE_DELAY = 700;

    private final AppController app;
    private final Timer autoMove = new Timer(AUTO_MOVE_DELAY, e -> autoMoveNow());
    private final GameView view;
    private final GameHistory history;
    private Game game;
    private HistoryRecorder recorder;

    /**
     * Connects the game screen's buttons and keys to the game.
     *
     * @param app     used to go back to the menu
     * @param view    the game screen
     * @param history where finished games are saved
     */
    public GameController(AppController app, GameView view, GameHistory history) {
        this.app = app;
        this.view = view;
        this.history = history;
        autoMove.setRepeats(false);
        view.onRoll(e -> act(() -> game.roll()));
        view.onNext(e -> act(() -> game.passTurn()));
        view.onPiece(n -> act(() -> game.move(game.getCurrentPlayer().getPiece(n))));
        view.onPause(e -> act(() -> {
            if (game.isPaused()) game.resume();
            else game.pause();
        }));
        view.onQuit(e -> {
            if (confirmLeave()) app.showMenu();
        });
    }

    /**
     * Asks before a running game is left with Quit to menu or by closing the window (FR-5.12).
     * A finished game, or no game, is left without asking.
     *
     * @return true if it is fine to leave the game screen
     */
    public boolean confirmLeave() {
        if (game == null || game.getPhase() == GamePhase.GAME_OVER) return true;
        return view.confirmLeave();
    }

    /**
     * Starts showing a new game: listens to its changes and clears the old log.
     *
     * @param game the game to play
     */
    public void open(Game game) {
        autoMove.stop();
        this.game = game;
        // Two observers of the same game: the recorder saves it when it ends, the screen shows every event.
        recorder = new HistoryRecorder(history);
        game.addListener(recorder);
        game.addListener(this::onGameChanged);
        view.clearLog();
        view.render(game, "Game started on " + game.getDifficulty().csvName() + ". " + game.getCurrentPlayer().getName() + " goes first.");
    }

    private void act(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException | IllegalArgumentException ex) {
            view.showMessage(ex.getMessage());
        }
    }

    @SuppressWarnings("PMD.UnusedPrivateMethod") // used as this::onGameChanged, which PMD 7.7 does not see
    private void onGameChanged(Game g, GameEvent event) {
        view.render(g, event.message());
        // Every change cancels a waiting automatic move, so it never moves for a later turn.
        autoMove.stop();
        if (g == game && onlyMove(g) != null) autoMove.start();
        if (event.type() == GameEvent.Type.QUESTION) {
            // Ask after this event finishes, so the board is drawn first.
            SwingUtilities.invokeLater(() -> g.answerQuestion(view.askQuestion(g.getPendingQuestion())));
        } else if (event.type() == GameEvent.Type.CHOOSE_OPPONENT) {
            // The push surprise (CR-06): ask after the board is drawn, like a question.
            SwingUtilities.invokeLater(() -> act(() -> g.chooseOpponent(view.askOpponent(g.getCurrentPlayer(), g.pushTargets()))));
        } else if (event.type() == GameEvent.Type.GAME_OVER) {
            SwingUtilities.invokeLater(this::finish);
        }
    }

    /**
     * @param g a game
     * @return the only piece the current player can move, or null if there is a choice, no move, or no piece to choose now
     */
    private static Piece onlyMove(Game g) {
        if (g.getPhase() != GamePhase.CHOOSING_PIECE) return null;
        List<Piece> moves = g.legalMoves();
        return moves.size() == 1 ? moves.get(0) : null;
    }

    /**
     * Moves the only piece that can move (FR-3.14, CR-31). It checks again first, so nothing
     * happens if the game was paused or the player already moved.
     */
    void autoMoveNow() {
        autoMove.stop();
        if (game == null) return;
        Piece only = onlyMove(game);
        if (only != null) act(() -> game.move(only));
    }

    /** @return true while a single movable piece is waiting to move by itself */
    boolean isAutoMoveWaiting() { return autoMove.isRunning(); }

    /** The game has ended: the recorder has already saved it, so show the end screen (FR-5.03). */
    private void finish() {
        app.showEnd(game, recorder.getSaved(), recorder.getError());
    }
}
