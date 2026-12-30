package Model;

import java.util.List;
import java.util.Random;

/**
 * Decides for a player that the computer plays (CR-36): which piece moves, which answer it gives and which
 * opponent it pushes back. It sees only what the players see on the board, and it never changes the game itself.
 */
public final class ComputerPlayer {
    /** An opponent this many squares behind or closer can capture the piece with one Normal die. */
    private static final int NEAR = 6;
    /** How often the computer knows the answer, in percent, for an Easy, a Medium and a Hard question. */
    private static final int[] KNOWS = {80, 60, 40};

    private final Random random;

    /** @param random decides whether it knows an answer */
    public ComputerPlayer(Random random) { this.random = random; }

    /**
     * @param game a game that waits for the current player to choose a piece
     * @return the best piece to move
     * @throws IllegalStateException if no piece can move
     */
    public Piece choosePiece(Game game) {
        Piece best = null;
        int most = Integer.MIN_VALUE;
        for (Piece p : game.legalMoves()) {
            int worth = worth(game, p);
            if (worth > most) {
                most = worth;
                best = p;
            }
        }
        if (best == null) throw new IllegalStateException("No piece can move");
        return best;
    }

    /**
     * How good a move is: reaching the Final Home and capturing come first, then leaving the castle and safety.
     *
     * @param game  the game after a roll
     * @param piece a piece that can move
     * @return a number that is higher for a better move
     */
    static int worth(Game game, Piece piece) {
        int from = piece.getProgress(), to = game.targetOf(piece);
        Player me = piece.getOwner();
        if (to == me.getFinalIndex()) return 1000;
        if (from == Piece.IN_CASTLE) return 500;
        Square goal = game.getBoard().squareAt(me.getColor(), to);
        // Further along is better, as that piece has more to lose and is closer to home.
        int worth = to;
        if (from < me.getHomeStart() && to >= me.getHomeStart()) worth += 300;
        // In danger where it stands: a reason to go.
        if (from < me.getHomeStart() && isInDanger(game, me, from)) worth += 150;
        if (goal == null || to >= me.getHomeStart()) return worth;
        worth += victimProgress(game, me, goal) * 5 + (victimProgress(game, me, goal) > 0 ? 600 : 0);
        if (goal.getType().isSafe()) worth += 120;
        else if (isInDanger(game, me, to)) worth -= 180;
        // Two pieces on one square are a Double Block.
        for (Piece other : me.getPieces()) if (other != piece && other.getSquare() == goal) worth += 100;
        return worth;
    }

    /** @return how far the piece is that would be captured on this square, or 0 if none is; at least 1 for a capture */
    private static int victimProgress(Game game, Player me, Square goal) {
        if (goal.getType().isSafe()) return 0;
        for (Player other : game.getPlayers()) {
            if (other == me) continue;
            List<Piece> there = other.getPieces().stream().filter(x -> x.getSquare() == goal).toList();
            if (there.size() == 1) return 1 + there.get(0).getProgress();
        }
        return 0;
    }

    /** @return true if an opponent could capture a single piece at this progress with its next Normal die */
    private static boolean isInDanger(Game game, Player me, int progress) {
        Square square = game.getBoard().squareAt(me.getColor(), progress);
        if (square == null || square.getType().isSafe()) return false;
        for (Player other : game.getPlayers()) {
            if (other == me) continue;
            for (Piece x : other.getPieces()) {
                if (x.getState() != PieceState.ON_TRACK) continue;
                for (int d = 1; d <= NEAR && x.getProgress() + d < other.getHomeStart(); d++)
                    if (game.getBoard().squareAt(other.getColor(), x.getProgress() + d) == square) return true;
            }
        }
        return false;
    }

    /**
     * The computer cannot read, so it is right as often as a player who learned: less often for harder questions.
     *
     * @param q the question to answer
     * @return an answer, 1 to 4
     */
    public int answer(Question q) {
        if (random.nextInt(100) < KNOWS[q.getDifficulty().ordinal()]) return q.getCorrectAnswer();
        int other = 1 + random.nextInt(q.getAnswers().size() - 1);
        return other < q.getCorrectAnswer() ? other : other + 1;
    }

    /**
     * @param game a game that waits for an opponent to be chosen
     * @return the opponent who is closest to winning
     */
    public Player chooseOpponent(Game game) {
        Player best = null;
        int most = Integer.MIN_VALUE;
        for (Player p : game.pushTargets()) {
            int sum = p.getPieces().stream().mapToInt(Piece::getProgress).sum();
            if (sum > most) {
                most = sum;
                best = p;
            }
        }
        if (best == null) throw new IllegalStateException("No opponent can be pushed back");
        return best;
    }
}
