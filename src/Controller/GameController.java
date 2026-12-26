package Controller;

import java.io.IOException;
import java.util.List;
import javax.swing.Timer;

import Model.Game;
import Model.GameEvent;
import Model.GameHistory;
import Model.GamePhase;
import Model.HistoryRecorder;
import Model.Piece;
import Model.Question;
import Model.SavedGame;
import View.GameView;
import View.Sound;

/** Turns button clicks into Model calls, and redraws the View when the Model changes. */
public class GameController {
    /** How long a single movable piece waits before it moves by itself, so the roll can be seen first (FR-3.14). */
    static final int AUTO_MOVE_DELAY = 700;

    private final AppController app;
    private final Timer autoMove = new Timer(AUTO_MOVE_DELAY, e -> autoMoveNow());
    private final GameView view;
    private final GameHistory history;
    /** Where a game is kept when the players save it and leave (FR-5.15). */
    private final SavedGame saved;
    private Game game;
    private HistoryRecorder recorder;

    /**
     * Connects the game screen's buttons and keys to the game.
     *
     * @param app     used to go back to the menu
     * @param view    the game screen
     * @param history where finished games are saved
     * @param saved   where a game is kept to be resumed later
     */
    public GameController(AppController app, GameView view, GameHistory history, SavedGame saved) {
        this.app = app;
        this.view = view;
        this.history = history;
        this.saved = saved;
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
     * Asks before a running game is left with Quit to menu, Esc or by closing the window (FR-5.12),
     * and saves it if the players want to finish it later (FR-5.15). A finished game, or no game,
     * is left without asking.
     *
     * @return true if it is fine to leave the game screen
     */
    public boolean confirmLeave() {
        if (game == null || game.getPhase() == GamePhase.GAME_OVER) return true;
        switch (view.askLeave()) {
            case STAY:
                return false;
            case LEAVE:
                autoMove.stop();
                return true;
            default:
                return saveAndLeave();
        }
    }

    /** Saves the game; an older saved game is replaced only after asking. */
    private boolean saveAndLeave() {
        if (saved.exists()) {
            String old;
            try {
                old = saved.describe();
            } catch (IOException e) {
                old = "it cannot be read";
            }
            if (!view.confirmReplaceSave(old)) return false;
        }
        try {
            saved.save(game);
        } catch (IOException | RuntimeException e) {
            view.showSaveError(e.getMessage());
            return false;
        }
        autoMove.stop();
        return true;
    }

    /**
     * Starts showing a new game: listens to its changes and clears the old log.
     *
     * @param game the game to play
     */
    public void open(Game game) {
        open(game, "Game started on " + game.getDifficulty().csvName() + ". " + game.getCurrentPlayer().getName() + " goes first.");
    }

    /**
     * Starts showing a game with a first line in the log, for example for a resumed game.
     *
     * @param game         the game to play
     * @param firstMessage the first line of the log
     */
    public void open(Game game, String firstMessage) {
        autoMove.stop();
        this.game = game;
        // Two observers of the same game: the recorder saves it when it ends, the screen shows every event.
        recorder = new HistoryRecorder(history);
        game.addListener(recorder);
        game.addListener(this::onGameChanged);
        view.clearLog();
        view.render(game, firstMessage);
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
        switch (event.type()) {
            case ROLLED, NO_MOVE -> view.playSound(Sound.Effect.ROLL);
            // Ask once the piece has walked onto the Question square (EI-UI-10).
            case QUESTION -> view.afterMoves(() -> { if (g == game) ask(g); });
            // The push surprise (CR-06): ask after the piece arrived, like a question.
            case CHOOSE_OPPONENT -> view.afterMoves(() -> {
                if (g == game) act(() -> g.chooseOpponent(view.askOpponent(g.getCurrentPlayer(), g.pushTargets())));
            });
            case GAME_OVER -> view.afterMoves(() -> {
                if (g != game) return;
                view.playSound(Sound.Effect.WIN);
                finish();
            });
            default -> { }
        }
    }

    /** Shows the waiting question, plays the right or wrong sound and gives the answer to the game. */
    private void ask(Game g) {
        Question q = g.getPendingQuestion();
        if (q == null) return;
        int answer = view.askQuestion(q);
        view.playSound(q.isCorrect(answer) ? Sound.Effect.RIGHT : Sound.Effect.WRONG);
        g.answerQuestion(answer);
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
