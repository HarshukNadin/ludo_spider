package Model;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.IntSupplier;

/**
 * The game itself: turns, dice, legal moves, captures, Double Blocks, special squares and the finishing order.
 * Contains no UI code, so it can be tested on its own (Model in MVC).
 */
public class Game {
    public static final int MIN_PLAYERS = 2;
    public static final int MAX_PLAYERS = 4;
    /** Seconds a player has to answer a question (FR-4.10, CR-27). */
    public static final int QUESTION_SECONDS = 30;
    /** The answer given when the time for a question runs out; it counts as a wrong answer (FR-4.10). */
    public static final int TIME_UP = 0;

    private final Difficulty difficulty;
    private final GameMode mode;
    private final List<Player> players;
    private final Board board;
    private final Dice dice;
    /** How this level rolls: Normal, Boost or UltraBoost dice (Strategy pattern). */
    private final DiceStrategy diceStrategy;
    private final QuestionBank questionBank;
    private final Random random;
    private final List<GameListener> listeners = new ArrayList<>();
    private final List<Player> finishOrder = new ArrayList<>();
    /** Who was knocked out, the first one first (CR-48). */
    private final List<Player> out = new ArrayList<>();
    /** Rounds that are over, and the turns in the present one. */
    private int rounds, turnsInRound;
    /** Not final: a resumed game moves it back by the time already played (FR-5.15). */
    private LocalDateTime startedAt = LocalDateTime.now();
    private LocalDateTime endedAt;
    /** When the current pause started, or null while the game runs. */
    private LocalDateTime pausedAt;
    /** Time spent in earlier pauses; it is not part of the game time (FR-5.11). */
    private Duration pausedTime = Duration.ZERO;

    private int current;
    /** What the game is waiting for (State pattern); each state decides which actions it accepts. */
    private GameState state = new WaitingForRollState();
    private DiceResult lastRoll;
    private int sixesInRow;
    private boolean ultraBoostNext;
    /** What happened before the push surprise, finished once the opponent is chosen. */
    private String pushMessage;
    /** The Normal die for the push surprise; tests replace it to get a known value. */
    IntSupplier pushDie;
    private Question pendingQuestion;
    private Piece questionPiece;
    private String noMoveReason;

    /**
     * Starts a new game. Every player's pieces begin in their castle and the first player rolls first.
     *
     * @param difficulty   Easy, Medium or Hard
     * @param players      2 to 4 players with different names and colors
     * @param questionBank questions for Question squares, or null for no questions (tests)
     * @param random       source of randomness for the board and the dice
     * @throws IllegalArgumentException if the players are not valid
     */
    public Game(Difficulty difficulty, List<Player> players, QuestionBank questionBank, Random random) {
        this(difficulty, GameMode.CLASSIC, players, questionBank, random);
    }

    /**
     * Starts a new game in one of the modes (CR-48).
     *
     * @param difficulty   Easy, Medium or Hard
     * @param mode         when the game is won
     * @param players      2 to 4 players with different names and colors, enough for the mode
     * @param questionBank questions for Question squares, or null for no questions (tests)
     * @param random       source of randomness for the board and the dice
     * @throws IllegalArgumentException if the players are not valid
     */
    public Game(Difficulty difficulty, GameMode mode, List<Player> players, QuestionBank questionBank, Random random) {
        validatePlayers(players);
        if (mode.problemWith(players.size()) != null) throw new IllegalArgumentException(mode.problemWith(players.size()));
        this.difficulty = difficulty;
        this.mode = mode;
        this.players = List.copyOf(players);
        this.random = random;
        this.board = BoardFactory.createBoard(difficulty, random);
        for (Player p : this.players) {
            p.setBoard(board);
            p.setPiecesNeeded(mode.getPiecesNeeded());
        }
        this.dice = new Dice(random);
        this.pushDie = () -> 1 + random.nextInt(Dice.NORMAL_FACES);
        this.diceStrategy = Dice.strategyFor(difficulty);
        this.questionBank = questionBank;
        if (questionBank != null) questionBank.resetUsed();
    }

    /**
     * Checks the player list: 2 to 4 players, no repeated color, no repeated name (case is ignored).
     *
     * @param players the players of a new game
     * @throws IllegalArgumentException with a message saying what is wrong
     */
    public static void validatePlayers(List<Player> players) {
        if (players.size() < MIN_PLAYERS || players.size() > MAX_PLAYERS)
            throw new IllegalArgumentException("A game needs 2 to 4 players");
        Set<PlayerColor> colors = EnumSet.noneOf(PlayerColor.class);
        for (Player p : players)
            if (!colors.add(p.getColor())) throw new IllegalArgumentException("Each player needs a different color");
        if (players.stream().map(p -> p.getName().toLowerCase(Locale.ROOT)).distinct().count() != players.size())
            throw new IllegalArgumentException("Each player needs a different name");
    }

    /**
     * Draws who starts; every player has the same chance. The others follow in their usual order (FR-1.10).
     *
     * @return the player who rolls first
     * @throws IllegalStateException if somebody has already rolled
     */
    public Player drawStarter() {
        if (lastRoll != null) throw new IllegalStateException("The game has already begun");
        current = random.nextInt(players.size());
        return getCurrentPlayer();
    }

    // ---------- Observer ----------
    /** @param l called after every change of the game state */
    public void addListener(GameListener l) { listeners.add(l); }

    /**
     * Stops sending events to a listener.
     *
     * @param l a listener added before
     */
    public void removeListener(GameListener l) { listeners.remove(l); }

    private void fire(GameEvent.Type type, String message) {
        GameEvent event = new GameEvent(type, message, getCurrentPlayer());
        for (GameListener l : List.copyOf(listeners)) l.gameChanged(this, event);
    }

    // ---------- Getters ----------
    /** @return the level chosen in setup */
    public Difficulty getDifficulty() { return difficulty; }
    /** @return when this game is won (CR-48) */
    public GameMode getMode() { return mode; }
    /** @return who was knocked out, the first one first (CR-48) */
    public List<Player> getKnockedOut() { return Collections.unmodifiableList(out); }
    /** @return how many rounds are over; in a round everybody who still plays has one turn */
    public int getRounds() { return rounds; }
    int getTurnsInRound() { return turnsInRound; }
    /** @return the players in turn order */
    public List<Player> getPlayers() { return players; }
    /** @return how this game's level rolls the dice */
    public DiceStrategy getDiceStrategy() { return diceStrategy; }
    /** @return the board of this game */
    public Board getBoard() { return board; }
    /** @return the player whose turn it is */
    public Player getCurrentPlayer() { return players.get(current); }
    /** @return what the game is waiting for */
    public GamePhase getPhase() { return state.getPhase(); }
    /** @return the current state object */
    public GameState getState() { return state; }
    void setState(GameState state) { this.state = state; }
    /** @return the last roll, or null before the first roll */
    public DiceResult getLastRoll() { return lastRoll; }
    /** @return the question to answer, or null when there is none */
    public Question getPendingQuestion() { return pendingQuestion; }
    /** @return the players who finished, first place first */
    public List<Player> getFinishOrder() { return Collections.unmodifiableList(finishOrder); }
    /** @return when the game started */
    public LocalDateTime getStartedAt() { return startedAt; }
    /** @return when the game ended, or null while it is running */
    public LocalDateTime getEndedAt() { return endedAt; }
    /** @return the game time so far without the paused time, or the full time once the game is over */
    public Duration getDuration() {
        LocalDateTime end = endedAt != null ? endedAt : pausedAt != null ? pausedAt : LocalDateTime.now();
        return Duration.between(startedAt, end).minus(pausedTime);
    }
    /** @return true while the game is paused */
    public boolean isPaused() { return state instanceof PausedState; }

    // ---------- Save and resume (FR-5.15, CR-32); only SavedGame uses these ----------
    /** @return the question bank of this game, or null */
    QuestionBank getQuestionBank() { return questionBank; }
    /** @return the place of the current player in {@link #getPlayers()} */
    int getCurrentIndex() { return current; }
    /** @return how many 6s the current player rolled in a row this turn */
    int getSixesInRow() { return sixesInRow; }
    /** @return true if the next roll uses the UltraBoost die (CR-07) */
    boolean isUltraBoostNext() { return ultraBoostNext; }
    /** @return what the game waits for, looking through a pause */
    GamePhase getPhaseIgnoringPause() {
        return state instanceof PausedState p ? p.getPrevious().getPhase() : state.getPhase();
    }

    /**
     * Puts a saved game back: whose turn it is, the finishing order and the time played.
     * The turn starts from the roll; the game must still be at its start.
     *
     * @param currentIndex   the player whose turn it is
     * @param sixes          6s already rolled in this turn
     * @param ultraBoost     true if the next roll uses the UltraBoost die
     * @param finished       players who finished, first place first
     * @param played         game time before the save
     */
    void restore(int currentIndex, int sixes, boolean ultraBoost, List<Player> finished, Duration played) {
        current = currentIndex;
        sixesInRow = sixes;
        ultraBoostNext = ultraBoost;
        finishOrder.clear();
        finishOrder.addAll(finished);
        startedAt = LocalDateTime.now().minus(played);
        state = new WaitingForRollState();
    }

    /** Puts the part back that only some modes have (CR-48). */
    void restoreRounds(int over, int turns, List<Player> knockedOut) {
        rounds = over;
        turnsInRound = turns;
        out.clear();
        out.addAll(knockedOut);
    }

    /**
     * A second game in the same position, to try something out: it has no questions, no listeners and its own dice.
     *
     * @param dice the source of randomness of the copy
     * @return the copy, waiting for a roll or for a piece like this one
     */
    Game copy(Random dice) {
        List<Player> same = new ArrayList<>();
        for (Player p : players) {
            Player q = new Player(p.getName(), p.getColor(), p.getLevel() == null ? ComputerLevel.WEAVER : p.getLevel());
            same.add(q);
        }
        Game g = new Game(difficulty, mode, same, null, dice);
        for (int r = 0; r < board.getRoutes().size(); r++)
            for (Square s : board.getRoutes().get(r).getSquares()) {
                Square t = g.board.getRoutes().get(r).getSquare(s.getIndex());
                t.setType(s.getType());
                t.setQuestionLevel(s.getQuestionLevel());
            }
        for (int i = 0; i < same.size(); i++) {
            for (Piece x : players.get(i).getPieces()) same.get(i).getPiece(x.getNumber()).setProgress(x.getProgress());
            same.get(i).setSkipNextTurn(players.get(i).isSkipNextTurn());
        }
        g.restore(current, sixesInRow, ultraBoostNext, finishOrder.stream().map(p -> same.get(players.indexOf(p))).toList(), Duration.ZERO);
        g.restoreRounds(rounds, turnsInRound, out.stream().map(p -> same.get(players.indexOf(p))).toList());
        g.lastRoll = lastRoll;
        if (getPhaseIgnoringPause() == GamePhase.CHOOSING_PIECE) g.state = new ChoosingPieceState();
        return g;
    }

    // ---------- Pause ----------
    /**
     * Pauses the game: the timer stops and no action is accepted until {@link #resume()} (FR-5.11).
     *
     * @throws IllegalStateException if the game is already paused or over
     */
    public void pause() { state.pause(this); }

    /** Pausing itself; only the states call it. */
    void applyPause() {
        pausedAt = LocalDateTime.now();
        state = new PausedState(state);
        fire(GameEvent.Type.PAUSED, "Game paused.");
    }

    /**
     * Resumes a paused game in the state it was paused in.
     *
     * @throws IllegalStateException if the game is not paused
     */
    public void resume() { state.resume(this); }

    /**
     * Resuming itself; only {@link PausedState} calls it.
     *
     * @param previous the state the game was in when it was paused
     */
    void applyResume(GameState previous) {
        pausedTime = pausedTime.plus(Duration.between(pausedAt, LocalDateTime.now()));
        pausedAt = null;
        state = previous;
        fire(GameEvent.Type.RESUMED, "Game resumed.");
    }

    // ---------- Turn flow ----------
    /**
     * Rolls the dice for the current player.
     *
     * @throws IllegalStateException if the game is not waiting for a roll
     */
    public void roll() {
        roll(dice.roll(ultraBoostNext ? new UltraBoostDice() : diceStrategy));
    }

    /**
     * Uses a given roll for the current player; public so tests can control the dice.
     * Only the active player can roll, because the game always rolls for {@link #getCurrentPlayer()} (FR-3.01).
     *
     * @param result the dice values
     * @throws IllegalStateException if the game is not waiting for a roll
     */
    public void roll(DiceResult result) {
        state.roll(this, result);
    }

    /** The roll itself; only {@link WaitingForRollState} calls it. */
    void applyRoll(DiceResult result) {
        ultraBoostNext = false;
        lastRoll = result;
        Player p = getCurrentPlayer();
        if (result.isSix() && ++sixesInRow == 3) {
            nextTurn(p.getName() + " rolled a third 6 in a row. The roll is cancelled.");
            return;
        }
        if (legalMoves().isEmpty()) {
            // Nothing moves (FR-3.07). The game waits so the players can see why, then passTurn() moves on.
            noMoveReason = whyNoMove();
            state = new NoMoveState();
            fire(GameEvent.Type.NO_MOVE, p.getName() + " rolled " + result + ". " + noMoveReason);
            return;
        }
        state = new ChoosingPieceState();
        fire(GameEvent.Type.ROLLED, p.getName() + " rolled " + result + ". Choose a piece.");
    }

    /**
     * Ends a turn in which no piece could move (FR-3.07). Nothing on the board changes.
     *
     * @throws IllegalStateException if the last roll left a legal move
     */
    public void passTurn() {
        state.passTurn(this);
    }

    /** Passing the turn itself; only {@link NoMoveState} calls it. */
    void applyPassTurn() {
        noMoveReason = null;
        nextTurn(getCurrentPlayer().getName() + " passes the turn.");
    }

    /** @return why no piece can move with the last roll, or null when the game is not in {@link GamePhase#NO_MOVE} */
    public String getNoMoveReason() { return noMoveReason; }

    /** Explains, for the screen, why none of the current player's pieces can move. */
    private String whyNoMove() {
        boolean overshoot = false, blocked = false, onBoard = false;
        for (Piece piece : getCurrentPlayer().getPieces()) {
            PieceState state = piece.getState();
            if (state == PieceState.FINISHED || state == PieceState.IN_CASTLE) continue;
            onBoard = true;
            int steps = state == PieceState.IN_HOME_PATH ? lastRoll.normal() : lastRoll.total();
            if (piece.getProgress() + steps > piece.getOwner().getFinalIndex()) overshoot = true;
            else blocked = true;
        }
        if (!onBoard) return "You need a 6 to bring a piece out.";
        if (overshoot && !blocked) return "Your pieces need an exact roll to reach Final Home.";
        if (blocked && !overshoot) return "A Double Block is in front of your pieces.";
        return "Your pieces are blocked or need an exact roll to reach Final Home.";
    }

    /**
     * The pieces the current player may choose after the last roll (FR-3.05).
     * The player can pick any of them; a piece that is not in this list cannot move.
     *
     * @return the movable pieces, empty before the first roll or when nothing can move
     */
    public List<Piece> legalMoves() {
        List<Piece> out = new ArrayList<>();
        if (lastRoll == null) return out;
        for (Piece piece : getCurrentPlayer().getPieces()) if (targetOf(piece) != null) out.add(piece);
        return out;
    }

    /**
     * Where a piece would end up with the last roll.
     * <ul>
     * <li>From the castle: only with a 6 on the Normal die, to the start square (progress 0).
     *     The Boost or UltraBoost die is not used for leaving the castle (FR-3.04).</li>
     * <li>In the home path: the Normal die only (CR-01).</li>
     * <li>On the shared track: Normal die x extra die. The route turns into the home path
     *     after the color's arrow square, so no extra step is needed for the arrow (FR-3.05).</li>
     * </ul>
     *
     * @param piece one of the current player's pieces
     * @return the progress after the move, or null if this piece cannot move
     */
    public Integer targetOf(Piece piece) { return targetOf(piece, lastRoll); }

    /**
     * The same for any roll and any player's piece, for looking ahead.
     *
     * @param piece a piece of this game
     * @param with  the roll
     * @return the progress after the move, or null if this piece could not move
     */
    public Integer targetOf(Piece piece, DiceResult with) {
        switch (piece.getState()) {
            case FINISHED: return null;
            case IN_CASTLE: return with.isSix() && !blockedByOpponent(piece.getOwner(), 0) ? 0 : null;
            case IN_HOME_PATH: return walk(piece, with.normal()); // the home path uses the Normal die only
            default: return walk(piece, with.total());
        }
    }

    /**
     * Moves one of the current player's pieces by the last roll.
     *
     * @param piece a piece from {@link #legalMoves()}
     * @throws IllegalStateException    if the game is not waiting for a piece choice
     * @throws IllegalArgumentException if the piece is not the current player's or cannot move
     */
    public void move(Piece piece) {
        state.move(this, piece);
    }

    /** The move itself; only {@link ChoosingPieceState} calls it. */
    void applyMove(Piece piece) {
        Player p = getCurrentPlayer();
        if (piece.getOwner() != p)
            throw new IllegalArgumentException("It is " + p.getName() + "'s turn. Move one of " + p.getName() + "'s pieces.");
        Integer to = targetOf(piece);
        if (to == null) throw new IllegalArgumentException("Piece " + piece.getNumber() + " cannot move with this roll. Pick a glowing piece.");
        piece.setProgress(to);
        StringBuilder msg = new StringBuilder(piece.getOwner().getName() + " moved piece " + piece.getNumber() + ".");
        captureAt(piece, msg);
        applySquare(piece, msg);
    }

    /**
     * Answers the pending question and moves the piece forward or back by the difficulty's steps.
     *
     * @param answer the chosen answer, 1 to 4, or {@link #TIME_UP} when the time ran out
     * @throws IllegalStateException if no question is waiting for an answer
     */
    public void answerQuestion(int answer) {
        state.answerQuestion(this, answer);
    }

    /** Answering itself; only {@link AnsweringQuestionState} calls it. */
    void applyAnswer(int answer) {
        // Steps follow the question's own level: 1, 2 or 3 (FR-4.05).
        int steps = pendingQuestion.getDifficulty().getQuestionSteps();
        boolean right = pendingQuestion.isCorrect(answer);
        // Count the answer for the administrator's question statistics (FR-6.14, CR-34).
        // The computer does not read the question, so its answers would only spoil the numbers (CR-36).
        if (questionBank != null && !getCurrentPlayer().isComputer()) questionBank.recordAnswer(pendingQuestion.getId(), right);
        int from = questionPiece.getProgress();
        Integer to = walk(questionPiece, right ? steps : -steps);
        if (to != null) questionPiece.setProgress(to);
        String wrong = answer == TIME_UP ? "Time is up. " : "Wrong answer. ";
        StringBuilder msg = new StringBuilder(right ? "Correct! " : wrong + "The right answer was " + rightAnswer(pendingQuestion) + ". ");
        msg.append("Piece ").append(questionPiece.getNumber())
                .append(told(questionPiece, from, steps, to, right ? " forward." : " back."));
        if (to != null) captureAt(questionPiece, msg);
        pendingQuestion = null;
        questionPiece = null;
        endMove(msg.toString());
    }

    // ---------- Rules ----------
    private void applySquare(Piece piece, StringBuilder msg) {
        Square square = piece.getSquare();
        SquareType type = square == null ? SquareType.NORMAL : square.getType();
        if (type == SquareType.QUESTION && questionBank != null) {
            var q = questionBank.randomQuestion(square.getQuestionLevel(), random);
            if (q.isPresent()) {
                pendingQuestion = q.get();
                questionPiece = piece;
                state = new AnsweringQuestionState();
                fire(GameEvent.Type.QUESTION, msg + " Question square!");
                return;
            }
        }
        if (type == SquareType.SURPRISE) {
            Surprise s = Surprise.draw(random);
            msg.append(" Surprise: ");
            if (s == Surprise.PUSH_OPPONENT) {
                startPush(msg.toString());
                return;
            }
            msg.append(applySurprise(piece, s));
        }
        endMove(msg.toString());
    }

    /**
     * @param q a question
     * @return the right answer as shown on the buttons, for example "B (Observer)"
     */
    static String rightAnswer(Question q) {
        int n = q.getCorrectAnswer();
        return (char) ('A' + n - 1) + " (" + q.getAnswers().get(n - 1) + ")";
    }

    String applySurprise(Piece piece, Surprise s) {
        switch (s) {
            case GO_TO_FINAL_HOME -> piece.setProgress(piece.getOwner().getFinalIndex());
            case BACK_TO_CASTLE -> piece.sendToCastle();
            case THREE_STEPS_BACK -> {
                int from = piece.getProgress();
                Integer to = walk(piece, -3);
                StringBuilder more = new StringBuilder();
                if (to == null || from - to < 3) more.append(" It").append(told(piece, from, 3, to, " back."));
                if (to != null) {
                    piece.setProgress(to);
                    // Moving back follows the normal rules, so it can capture (FR-4.06).
                    captureAt(piece, more);
                }
                return s.getMessage() + more;
            }
            case SKIP_NEXT_TURN -> piece.getOwner().setSkipNextTurn(true);
            case ULTRABOOST_ROLL -> ultraBoostNext = true;
            case PUSH_OPPONENT -> throw new IllegalArgumentException("The push surprise needs a choice; use startPush.");
        }
        return s.getMessage();
    }

    // ---------- CR-06: push an opponent ----------

    /**
     * Starts the push surprise. If no opponent has a piece that can go back, nothing happens and the
     * move ends; otherwise the game waits for the current player to choose an opponent.
     *
     * @param message what happened in this move so far
     */
    void startPush(String message) {
        String text = message + Surprise.PUSH_OPPONENT.getMessage();
        if (pushTargets().isEmpty()) {
            endMove(text + " No opponent has a piece on the board, so nothing happens.");
            return;
        }
        pushMessage = text;
        state = new ChoosingOpponentState();
        fire(GameEvent.Type.CHOOSE_OPPONENT, text + " " + getCurrentPlayer().getName() + ", choose an opponent.");
    }

    /**
     * @return the opponents still playing who have a piece on the board that can go back:
     *     not in the castle, not finished and not on its start square
     */
    public List<Player> pushTargets() {
        return players.stream()
                .filter(o -> areOpponents(o, getCurrentPlayer()) && isPlaying(o) && leadingPiece(o) != null)
                .toList();
    }

    /** The piece of this player that is furthest along and can still go back, or null. */
    private static Piece leadingPiece(Player owner) {
        Piece best = null;
        for (Piece x : owner.getPieces()) {
            PieceState st = x.getState();
            if (st == PieceState.IN_CASTLE || st == PieceState.FINISHED || x.getProgress() == 0) continue;
            if (best == null || x.getProgress() > best.getProgress()) best = x;
        }
        return best;
    }

    /**
     * The current player chooses which opponent is pushed back (CR-06).
     *
     * @param opponent one of {@link #pushTargets()}
     * @throws IllegalStateException unless the game waits for an opponent to be chosen
     * @throws IllegalArgumentException if that opponent cannot be pushed back
     */
    public void chooseOpponent(Player opponent) { state.chooseOpponent(this, opponent); }

    /**
     * The push itself; only {@link ChoosingOpponentState} calls it. The Normal die is rolled, and
     * the opponent's leading piece walks back half of it, rounded up (5 gives 3). Walking back
     * follows the usual rules: it stops at a Double Block and on the start square, and it can
     * capture; the square it reaches has no effect of its own (FR-4.06, FR-3.13).
     */
    void applyPush(Player opponent) {
        if (!pushTargets().contains(opponent)) {
            throw new IllegalArgumentException(opponent.getName() + " has no piece that can be pushed back.");
        }
        Piece target = leadingPiece(opponent);
        int die = pushDie.getAsInt();
        int steps = (die + 1) / 2;
        StringBuilder msg = new StringBuilder(pushMessage).append(' ').append(getCurrentPlayer().getName())
                .append(" pushes ").append(opponent.getName()).append(": the die shows ").append(die)
                .append(", so piece ").append(target.getNumber()).append(" goes back ").append(steps)
                .append(steps == 1 ? " square." : " squares.");
        int from = target.getProgress();
        Integer to = walk(target, -steps);
        if (to == null) {
            msg.append(" A Double Block stops it, so it stays.");
        } else {
            if (from - to < steps) msg.append(" It").append(told(target, from, steps, to, " back."));
            target.setProgress(to);
            captureAt(target, msg);
        }
        pushMessage = null;
        endMove(msg.toString());
    }

    /**
     * Walks step by step, forward or back.
     * An opponent's Double Block stops the piece on the square before it, in both directions (CR-02).
     * Going back never goes behind the start square (CR-10). Going past the Final Home is not allowed (FR-3.10).
     *
     * @return the progress where the piece stops, or null if it cannot move at all
     */
    private Integer walk(Piece piece, int steps) {
        int pos = piece.getProgress(), dir = Integer.signum(steps);
        for (int i = 0; i < Math.abs(steps); i++) {
            int next = pos + dir;
            if (next > piece.getOwner().getFinalIndex()) return dir > 0 ? null : pos;
            if (next < 0) return pos;
            if (blockedByOpponent(piece.getOwner(), next)) return pos == piece.getProgress() ? null : pos;
            pos = next;
        }
        return pos == piece.getProgress() && steps != 0 ? null : pos;
    }

    /**
     * What a piece really did, because it can be stopped before it has made all its steps.
     *
     * @param piece the piece
     * @param from  its progress before
     * @param steps the steps it should make
     * @param to    where it stopped, or null if it could not move
     * @param way   " forward." or " back."
     */
    private static String told(Piece piece, int from, int steps, Integer to, String way) {
        int made = to == null ? 0 : Math.abs(to - from);
        if (made == steps) return " moves " + steps + way;
        String why = to != null && to == 0 ? "its start square"
                : from + steps > piece.getOwner().getFinalIndex() && " forward.".equals(way) ? "the Final Home, which needs an exact number"
                : "a Double Block";
        return made == 0 ? " stays, stopped by " + why + "." : " moves only " + made + way.replace(".", "") + ", stopped by " + why + ".";
    }

    private boolean blockedByOpponent(Player mover, int progress) {
        Square square = board.squareAt(mover.getColor(), progress);
        if (square == null) return false;
        for (Player other : players) {
            if (!areOpponents(other, mover)) continue;
            int there = 0;
            for (Piece x : other.getPieces()) if (x.getSquare() == square) there++;
            if (there >= 2) return true;
        }
        return false;
    }

    /** @return true if these two play against each other */
    boolean areOpponents(Player a, Player b) { return a != b && !mode.arePartners(a, b); }

    /** @return true while this player still has turns */
    public boolean isPlaying(Player p) { return !finishOrder.contains(p) && !out.contains(p); }

    private List<Piece> piecesAt(Player player, Square square) {
        return player.getPieces().stream().filter(x -> x.getSquare() == square).toList();
    }

    private void captureAt(Piece piece, StringBuilder msg) {
        Square square = piece.getSquare();
        if (square == null) return;
        for (Player other : players) {
            if (!areOpponents(other, piece.getOwner())) continue;
            List<Piece> there = piecesAt(other, square);
            if (square.getType().isSafe()) {
                // Two players on one square look like a mistake, so the players are told why (FR-4.02).
                if (!there.isEmpty()) msg.append(" This square is safe, so ").append(other.getName()).append("'s piece stays.");
                continue;
            }
            if (there.size() == 1) {
                there.get(0).sendToCastle();
                msg.append(" Captured ").append(other.getName()).append("'s piece!");
            }
        }
    }

    private void endMove(String message) {
        Player p = getCurrentPlayer();
        if (p.hasFinished() && !finishOrder.contains(p)) {
            finishOrder.add(p);
            message += " " + p.getName() + " finished in place " + finishOrder.size() + "!";
            // In a quick game some pieces are still out; they would only stand in the way.
            for (Piece x : p.getPieces()) if (x.getState() != PieceState.FINISHED) x.sendToCastle();
        }
        if (mode.isDecided(players, finishOrder, out)) {
            gameOver(message);
            return;
        }
        if (ultraBoostNext && !p.hasFinished()) {
            // UltraBoost surprise: the same player rolls again at once, whatever 6s came before (CR-07).
            sixesInRow = 0;
            state = new WaitingForRollState();
            fire(GameEvent.Type.TURN, message + " " + p.getName() + " gets an extra turn with the UltraBoost die.");
            return;
        }
        if (lastRoll != null && lastRoll.isSix() && !p.hasFinished()) {
            state = new WaitingForRollState();
            fire(GameEvent.Type.TURN, message + " A 6 gives " + p.getName() + " another roll.");
        } else {
            nextTurn(message);
        }
    }

    /** Everybody gets a place: the winners, then who is furthest, then who was knocked out, the last one first. */
    private void gameOver(String message) {
        if (mode == GameMode.TEAMS) {
            List<Player> home = List.copyOf(finishOrder);
            finishOrder.sort(java.util.Comparator.comparing(a -> home.stream().noneMatch(b -> mode.arePartners(a, b))));
        }
        players.stream().filter(this::isPlaying).sorted(java.util.Comparator.comparingInt(Player::getWay).reversed()).toList().forEach(finishOrder::add);
        for (int i = out.size() - 1; i >= 0; i--) finishOrder.add(out.get(i));
        endedAt = LocalDateTime.now();
        state = new GameOverState();
        fire(GameEvent.Type.GAME_OVER, message + " Game over.");
    }

    /** Counts the turns. @return what is said when somebody is knocked out now, or an empty text */
    private String countTurn() {
        long playing = players.stream().filter(this::isPlaying).count();
        if (++turnsInRound < playing) return "";
        turnsInRound = 0;
        rounds++;
        if (mode != GameMode.KNOCKOUT || rounds % GameMode.KNOCKOUT_ROUNDS != 0) return "";
        int least = players.stream().filter(this::isPlaying).mapToInt(Player::getWay).min().orElse(0);
        List<Player> last = players.stream().filter(p -> isPlaying(p) && p.getWay() == least).toList();
        // Nobody is further behind than the others: the dice decide.
        Player gone = last.get(random.nextInt(last.size()));
        out.add(gone);
        for (Piece x : gone.getPieces()) if (x.getState() != PieceState.FINISHED) x.sendToCastle();
        return " Round " + rounds + ": " + gone.getName() + " is furthest behind and is out!";
    }

    private void nextTurn(String said) {
        String message = said + countTurn();
        if (mode.isDecided(players, finishOrder, out)) {
            gameOver(message);
            return;
        }
        sixesInRow = 0;
        ultraBoostNext = false;
        do {
            current = (current + 1) % players.size();
            Player p = getCurrentPlayer();
            if (p.isSkipNextTurn() && isPlaying(p)) {
                p.setSkipNextTurn(false);
                message += " " + p.getName() + " skips this turn.";
                continue;
            }
            if (isPlaying(p)) break;
        } while (true);
        state = new WaitingForRollState();
        fire(GameEvent.Type.TURN, message + " " + getCurrentPlayer().getName() + "'s turn.");
    }
}
