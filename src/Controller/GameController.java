package Controller;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.Timer;

import Model.Advice;
import Model.Chronicle;
import Model.Explanations;
import Model.ComputerPlayer;
import Model.Game;
import Model.GameEvent;
import Model.GameHistory;
import Model.GamePhase;
import Model.HistoryRecorder;
import Model.Piece;
import Model.Progress;
import Model.Player;
import Model.Question;
import Model.QueenMood;
import Model.SavedGame;
import Model.Vision;
import View.GameView;
import View.Settings;
import View.Sound;
import View.Speed;

/** Turns button clicks into Model calls, and redraws the View when the Model changes. */
public class GameController {
    /** How long a single movable piece waits before it moves by itself, so the dice have stopped and can be read first (FR-3.14). */
    static final int AUTO_MOVE_DELAY = 1450;

    /** How long the computer seems to think before it rolls, picks or answers, so everybody can follow (CR-36). */
    static final int THINK_DELAY = 900;
    /** The same after a roll: the dice fly for almost a second. */
    static final int READ_DELAY = 1450;
    /** So many actions of instant computers are shown together, because drawing takes much longer than playing. */
    private static final int ACTIONS_AT_ONCE = 24;

    private final AppController app;
    private final Timer autoMove = new Timer(AUTO_MOVE_DELAY, e -> autoMoveNow());
    /** What the people learn, or null in a test (CR-54). */
    private Progress progress;
    /** Writes the game down for the report at the end (CR-53). */
    private Chronicle chronicle;
    private Explanations explanations;
    private QueenMood mood = QueenMood.CALM;
    private final Map<Player, Integer> advices = new HashMap<>();
    /** Spider Sense: how often each player may use it in a game, and how often it was used (CR-49). */
    static final int SENSES = 3;
    private final Map<Player, Integer> senses = new HashMap<>();
    /** What happened while somebody was away (CR-50). */
    private final List<String> meanwhile = new ArrayList<>();
    /** The seconds that are left for this action, if the clock is on (CR-51). */
    private int left;
    private final Timer clock = new Timer(1000, e -> tick());
    private final Timer computerTurn = new Timer(THINK_DELAY, e -> computerActs());
    private final ComputerPlayer computer = new ComputerPlayer(new SecureRandom());
    private final GameView view;
    private final GameHistory history;
    /** Where a game is kept when the players save it and leave (FR-5.15). */
    private final SavedGame saved;
    private Game game;
    private HistoryRecorder recorder;

    /** The messages of instant actions that are shown together, or null. */
    private StringBuilder together;
    /** True once this game was saved, so the saved file is an older state of it. */
    private boolean savedBefore;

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
        computerTurn.setRepeats(false);
        view.onRoll(e -> byPerson(() -> game.roll()));
        view.onNext(e -> byPerson(() -> game.passTurn()));
        view.onPiece(n -> byPerson(() -> game.move(game.getCurrentPlayer().getPiece(n))));
        view.onPause(e -> act(() -> {
            if (game == null) return;
            if (game.isPaused()) game.resume();
            else game.pause();
        }));
        view.onQuit(e -> {
            if (confirmLeave()) leave();
        });
        view.onSave(e -> {
            if (save()) view.showSaved();
        });
        view.onSaveAndLeave(e -> {
            if (save()) leave();
        });
        view.onLeave(e -> leave());
        view.onSense(e -> sense());
        view.onQueen(e -> askQueen());
        view.onAway(e -> stepAway());
        view.onClock(e -> restartClock());
    }

    /** Spider Sense tells the current player the chances of the next roll (CR-49). */
    private void sense() {
        if (game == null || game.getPhase() != GamePhase.WAITING_FOR_ROLL || game.getCurrentPlayer().isComputer()) return;
        Player p = game.getCurrentPlayer();
        int used = senses.getOrDefault(p, 0);
        if (used >= SENSES) return;
        senses.put(p, used + 1);
        clock.stop();
        view.showSense(p, new Vision(game).tell(), SENSES - used - 1);
        restartClock();
    }

    /** The queen says which piece she would move (CR-57). */
    private void askQueen() {
        if (game == null || game.getPhase() != GamePhase.CHOOSING_PIECE || game.getCurrentPlayer().isComputer()) return;
        Game g = game;
        Player p = g.getCurrentPlayer();
        int used = advices.getOrDefault(p, 0);
        if (used >= SENSES) return;
        advices.put(p, used + 1);
        view.showAdvicesLeft(SENSES - used - 1);
        Advice a = Advice.of(g);
        clock.stop();
        boolean move = view.showAdvice(p, a);
        restartClock();
        if (move && g == game && g.getPhase() == GamePhase.CHOOSING_PIECE && g.getCurrentPlayer() == p) byPerson(() -> g.move(a.piece()));
    }

    /** The computer plays for the current person until somebody clicks again; then they read what happened (CR-50). */
    private void stepAway() {
        if (game == null || game.getPhase() == GamePhase.GAME_OVER) return;
        List<Player> away = game.getPlayers().stream().filter(Player::isAway).toList();
        if (away.isEmpty()) {
            if (game.getCurrentPlayer().isComputer()) return;
            meanwhile.clear();
            game.getCurrentPlayer().setAway(true);
            autoMove.stop();
            view.render(game, game.getCurrentPlayer().getName() + " stepped away. The computer plays for them.");
        } else {
            away.forEach(p -> p.setAway(false));
            computerTurn.stop();
            view.render(game, away.get(0).getName() + " is back.");
            List<String> own = meanwhile.stream().filter(m -> away.stream().anyMatch(p -> m.contains(p.getName()))).toList();
            view.showMeanwhile(away.get(0), own.subList(Math.max(0, own.size() - 6), own.size()));
        }
        restartClock();
        letComputerPlay();
    }

    private boolean isPersonsMove() {
        return game != null && !game.getCurrentPlayer().isComputer()
                && (game.getPhase() == GamePhase.WAITING_FOR_ROLL || game.getPhase() == GamePhase.CHOOSING_PIECE || game.getPhase() == GamePhase.NO_MOVE);
    }

    /** The time for an action starts again, if the clock is on. */
    void restartClock() {
        left = view.getClockSeconds();
        view.showClock(left);
        if (left > 0) clock.restart();
        else clock.stop();
    }

    /** One second is over. When the time is up the computer does this one action, so nobody waits for ever (CR-51). */
    void tick() {
        if (game == null) {
            clock.stop();
            return;
        }
        if (view.getClockSeconds() == 0 || !isPersonsMove() || !view.areMovesDone()) return;
        view.showClock(--left);
        if (left > 0) return;
        Game g = game;
        byPerson(() -> play(g));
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
        // The computer waits while the question is open, or the game would go on behind it.
        computerTurn.stop();
        boolean leave = switch (view.askLeave()) {
            case STAY -> false;
            case LEAVE -> true;
            case SAVE -> save();
        };
        if (leave) autoMove.stop();
        else letComputerPlay();
        return leave;
    }

    /** Saves the game; another saved game is replaced only after asking, an older state of this game without asking. */
    private boolean save() {
        if (saved.exists() && !savedBefore) {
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
        savedBefore = true;
        return true;
    }

    /**
     * Starts showing a new game: listens to its changes and clears the old log.
     *
     * @param game the game to play
     */
    public void open(Game game) {
        open(game, "Game started on " + game.getDifficulty().csvName() + ". The draw chose " + game.getCurrentPlayer().getName() + " to go first.");
    }

    /** Shows on the open game screen how the first player is drawn; a computer waits until it is over (FR-1.10). */
    void showDraw() {
        Game g = game;
        computerTurn.stop();
        view.showDraw(g, () -> { if (game == g) letComputerPlay(); });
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
        savedBefore = false;
        senses.clear();
        advices.clear();
        mood = QueenMood.CALM;
        view.showMood(mood);
        meanwhile.clear();
        Speed.actionBy(false);
        // Two observers of the same game: the recorder saves it when it ends, the screen shows every event.
        recorder = new HistoryRecorder(history);
        chronicle = new Chronicle(game);
        game.addListener(recorder);
        game.addListener(chronicle);
        game.addListener(this::onGameChanged);
        view.clearLog();
        view.showSensesLeft(SENSES);
        view.showAdvicesLeft(SENSES);
        view.render(game, firstMessage);
        restartClock();
        letComputerPlay();
    }

    /** Back to the menu; a game that has just ended goes on to its end screen. */
    private void leave() {
        if (game != null && game.getPhase() == GamePhase.GAME_OVER) {
            finish();
            return;
        }
        close();
        app.showMenu();
    }

    /** Lets go of the game, so nothing that still waits for a walking piece opens over another screen. */
    void close() {
        autoMove.stop();
        computerTurn.stop();
        clock.stop();
        view.endDraw();
        game = null;
    }

    /** Runs something once the pieces have arrived; not in a game that was left, and after a pause only when it goes on. */
    private void whenArrived(Game g, Runnable r) {
        view.afterMoves(() -> {
            if (g != game) return;
            if (g.isPaused()) whenArrived(g, r);
            else r.run();
        });
    }

    /** A button, a key or a click on the board; during the computer's turn they do nothing. */
    private void byPerson(Runnable action) {
        if (game == null || game.getCurrentPlayer().isComputer()) return;
        Speed.actionBy(false);
        act(action);
    }

    // ---------- the computer's turns (CR-36) ----------

    /** Starts the computer's next action if it is its turn. A pause or the end of the game stops it. */
    private void letComputerPlay() { letComputerPlay(false); }

    private void letComputerPlay(boolean rolled) {
        computerTurn.stop();
        if (!isComputersTurn()) return;
        computerTurn.setInitialDelay(Speed.computers().of(rolled ? READ_DELAY : THINK_DELAY));
        computerTurn.start();
    }

    /** @return true while the computer is about to do something */
    boolean isComputerThinking() { return computerTurn.isRunning(); }

    /** One action of the computer, or several if the computers are instant. It waits until the pieces stand still. */
    void computerActs() {
        computerTurn.stop();
        if (!isComputersTurn()) return;
        if (!view.areMovesDone()) letComputerPlay();
        else if (Speed.computers() == Speed.INSTANT) instantActions();
        else computerAction(game);
    }

    /** Several actions, shown together in one picture. */
    private void instantActions() {
        Game g = game;
        StringBuilder messages = new StringBuilder();
        together = messages;
        try {
            for (int i = 0; i < ACTIONS_AT_ONCE && isComputersTurn(); i++) computerAction(g);
        } finally {
            together = null;
        }
        view.render(g, messages.toString());
    }

    private boolean isComputersTurn() {
        return game != null && game.getCurrentPlayer().isComputer() && !game.isPaused() && game.getPhase() != GamePhase.GAME_OVER;
    }

    /** A roll, a move, an answer or a choice. */
    private void computerAction(Game g) {
        Speed.actionBy(true);
        act(() -> {
            play(g);
        });
    }

    private void play(Game g) {
        switch (g.getPhase()) {
            case WAITING_FOR_ROLL -> g.roll();
            case NO_MOVE -> g.passTurn();
            case CHOOSING_PIECE -> g.move(computer.choosePiece(g));
            case ANSWERING_QUESTION -> answer(g, computer.answer(g.getPendingQuestion(), g.getCurrentPlayer()), true);
            case CHOOSING_OPPONENT -> g.chooseOpponent(computer.chooseOpponent(g));
            default -> { }   // paused or over
        }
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
        String text = event.message();
        QueenMood now = g == game ? QueenMood.of(chronicle) : mood;
        if (now != mood) {
            if (text != null && (now == QueenMood.CALM || now.compareTo(mood) > 0)) text += " " + now.getSaid();
            mood = now;
            view.showMood(now);
        }
        if (g == game) view.showAdvicesLeft(SENSES - advices.getOrDefault(g.getCurrentPlayer(), 0));
        if (together == null) view.render(g, text);
        else if (text != null && !text.isBlank()) together.insert(0, text + (together.isEmpty() ? "" : "\n\n"));
        // Every change cancels a waiting automatic move, so it never moves for a later turn.
        autoMove.stop();
        if (g == game) {
            restartClock();
            if (g.getPlayers().stream().anyMatch(Player::isAway) && event.message() != null) meanwhile.add(event.message());
            view.showSensesLeft(SENSES - senses.getOrDefault(g.getCurrentPlayer(), 0));
        }
        boolean person = !g.getCurrentPlayer().isComputer();
        if (g == game && person && onlyMove(g) != null) {
            autoMove.setInitialDelay(Speed.people().of(AUTO_MOVE_DELAY));
            autoMove.start();
        }
        if (g == game) letComputerPlay(event.type() == GameEvent.Type.ROLLED || event.type() == GameEvent.Type.NO_MOVE);
        switch (event.type()) {
            case ROLLED, NO_MOVE -> view.playSound(Sound.Effect.ROLL);
            // Ask once the piece has walked onto the Question square (EI-UI-10).
            case QUESTION -> whenArrived(g, () -> {
                view.playSound(Sound.Effect.QUESTION);
                if (person) ask(g);
            });
            // The push surprise (CR-06): ask after the piece arrived, like a question.
            case CHOOSE_OPPONENT -> whenArrived(g, () -> {
                if (person) act(() -> g.chooseOpponent(view.askOpponent(g.getCurrentPlayer(), g.pushTargets())));
            });
            case GAME_OVER -> whenArrived(g, () -> {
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
        int given = view.askQuestion(q);
        if (explanations != null && Settings.WHY.isOn()) {
            view.playSound(q.isCorrect(given) ? Sound.Effect.RIGHT : Sound.Effect.WRONG);
            view.explain(q, given, explanations.of(q));
            answer(g, given, false);
        } else answer(g, given, true);
    }

    /** @param explanations why the answers are right; without them nothing is explained */
    void setExplanations(Explanations explanations) { this.explanations = explanations; }

    /** @param progress counts the answers and games of the people */
    void setProgress(Progress progress) { this.progress = progress; }

    private void answer(Game g, int answer, boolean sound) {
        if (progress != null && !g.getCurrentPlayer().isComputer())
            try {
                progress.answered(g.getPendingQuestion(), g.getPendingQuestion().isCorrect(answer));
            } catch (IOException e) {
                view.showMessage("Your progress could not be saved: " + e.getMessage());
            }
        if (sound) view.playSound(g.getPendingQuestion().isCorrect(answer) ? Sound.Effect.RIGHT : Sound.Effect.WRONG);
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
        if (only != null) byPerson(() -> game.move(only));
    }

    /** @return true while a single movable piece is waiting to move by itself */
    boolean isAutoMoveWaiting() { return autoMove.isRunning(); }

    /** The game has ended: the recorder has already saved it, so show the end screen (FR-5.03). */
    private void finish() {
        if (savedBefore) {
            try {
                saved.delete();   // it would bring back a game that has ended
            } catch (IOException e) {
                view.showMessage("The saved game could not be removed: " + e.getMessage());
            }
        }
        try {
            if (progress != null) progress.finished(chronicle);
        } catch (IOException e) {
            view.showMessage("Your progress could not be saved: " + e.getMessage());
        }
        Game ended = game;
        close();
        app.showEnd(ended, recorder.getSaved(), recorder.getError(), chronicle);
    }
}
