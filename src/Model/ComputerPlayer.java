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

    private final Random random;

    /** @param random decides whether it knows an answer */
    public ComputerPlayer(Random random) { this.random = random; }

    /**
     * @param game a game that waits for the current player to choose a piece
     * @return the best piece to move
     * @throws IllegalStateException if no piece can move
     */
    public Piece choosePiece(Game game) { return choosePiece(game, levelOf(game.getCurrentPlayer())); }

    /**
     * @param game  a game that waits for the current player to choose a piece
     * @param level the character that chooses
     * @return the piece this character would move
     * @throws IllegalStateException if no piece can move
     */
    Piece choosePiece(Game game, ComputerLevel level) {
        Piece best = null;
        int most = Integer.MIN_VALUE;
        List<Piece> moves = game.legalMoves();
        if (level == ComputerLevel.SPIDERLING && !moves.isEmpty()) return moves.get(random.nextInt(moves.size()));
        for (Piece p : moves) {
            int worth = worth(game, p, level) - (level == ComputerLevel.WIDOW ? risk(game, p) : 0);
            if (worth > most) {
                most = worth;
                best = p;
            }
        }
        if (best == null) throw new IllegalStateException("No piece can move");
        return best;
    }

    /** A person whose turn the computer plays for a while is played like the balanced character. */
    private static ComputerLevel levelOf(Player p) { return p.getLevel() == null ? ComputerLevel.WEAVER : p.getLevel(); }

    /**
     * What this move puts at stake: for every own piece its way so far, times the chance that it is captured next.
     * The pieces are put there to look, and back again before anybody can see it.
     */
    private static int risk(Game game, Piece piece) {
        int from = piece.getProgress();
        Piece victim = null;
        int victimAt = 0;
        try {
            piece.setProgress(game.targetOf(piece));
            victim = alone(game, piece);
            if (victim != null) {
                victimAt = victim.getProgress();
                victim.sendToCastle();   // it is captured, so it is no danger any more
            }
            Vision vision = new Vision(game);
            double sum = 0;
            for (Piece x : piece.getOwner().getPieces()) if (x.getState() == PieceState.ON_TRACK) sum += vision.danger(x) * (30 + x.getProgress());
            return (int) (25 * sum);
        } finally {
            piece.setProgress(from);
            if (victim != null) victim.setProgress(victimAt);
        }
    }

    /** @return the single opposing piece on the square of this one, or null */
    private static Piece alone(Game game, Piece piece) {
        Square goal = piece.getSquare();
        if (goal == null || goal.getType().isSafe()) return null;
        for (Player p : game.getPlayers())
            if (game.areOpponents(p, piece.getOwner())) for (Piece x : p.getPieces()) if (x.getSquare() == goal) return x;
        return null;
    }

    static int worth(Game game, Piece piece) { return worth(game, piece, ComputerLevel.WEAVER); }

    /**
     * How good a move is: reaching the Final Home and capturing come first, then leaving the castle and safety.
     *
     * @param game  the game after a roll
     * @param piece a piece that can move
     * @param level the character that chooses
     * @return a number that is higher for a better move
     */
    static int worth(Game game, Piece piece, ComputerLevel level) {
        int from = piece.getProgress(), to = game.targetOf(piece);
        Player me = piece.getOwner();
        if (to == me.getFinalIndex()) return 1000;
        if (from == Piece.IN_CASTLE) return 500;
        Square goal = game.getBoard().squareAt(me.getColor(), to);
        // Further along is better, as that piece has more to lose and is closer to home.
        int worth = to;
        if (from < me.getHomeStart() && to >= me.getHomeStart()) worth += 300;
        // In danger where it stands: a reason to go.
        if (from < me.getHomeStart() && isInDanger(game, me, from)) worth += (int) (150 * level.getCare());
        if (goal == null || to >= me.getHomeStart()) return worth;
        int victim = victimProgress(game, me, goal);
        if (victim > 0) worth += (int) (level.getAttack() * (victim * 5 + 600));
        if (goal.getType().isSafe()) worth += (int) (120 * level.getCare());
        else if (isInDanger(game, me, to)) worth -= (int) (180 * level.getCare());
        // Two pieces on one square are a Double Block.
        for (Piece other : me.getPieces()) if (other != piece && other.getSquare() == goal) worth += 100;
        return worth;
    }

    /** @return how far the piece is that would be captured on this square, or 0 if none is; at least 1 for a capture */
    private static int victimProgress(Game game, Player me, Square goal) {
        if (goal.getType().isSafe()) return 0;
        for (Player other : game.getPlayers()) {
            if (!game.areOpponents(me, other)) continue;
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
            if (!game.areOpponents(me, other)) continue;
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
     * @param q     the question to answer
     * @param p the player who answers
     * @return an answer, 1 to 4
     */
    public int answer(Question q, Player p) {
        if (random.nextInt(100) < levelOf(p).getKnows(q.getDifficulty())) return q.getCorrectAnswer();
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
