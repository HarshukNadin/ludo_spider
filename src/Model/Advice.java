package Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Ask the queen (CR-57): the piece the strongest computer character would move, and why. It looks only at what
 * everybody can see; the dice that come next and what a Question or Surprise square brings are not known.
 *
 * @param piece the piece to move
 * @param why   the reason, a part of a sentence such as "it captures Dana's piece 2"
 */
public record Advice(Piece piece, String why) {

    /**
     * @param game a game that waits for the current player to choose a piece; it is not changed
     * @return the best move and the reason for it
     * @throws IllegalStateException if no piece can move
     */
    public static Advice of(Game game) {
        Piece best = new ComputerPlayer(new Random(1)).choosePiece(game, ComputerLevel.WIDOW);
        return new Advice(best, String.join(" and ", reasons(game, best)));
    }

    private static List<String> reasons(Game game, Piece p) {
        Player me = p.getOwner();
        int from = p.getProgress(), to = game.targetOf(p);
        if (to == me.getFinalIndex()) return List.of("it reaches the Final Home");
        List<String> why = new ArrayList<>();
        if (from == Piece.IN_CASTLE) why.add("it gets out of the castle");
        if (from < me.getHomeStart() && to >= me.getHomeStart()) why.add("nobody can capture it in your home path");
        Square goal = to >= me.getHomeStart() ? null : game.getBoard().squareAt(me.getColor(), to);
        if (goal != null) {
            Piece victim = victimOn(game, me, goal);
            if (victim != null) why.add("it captures " + victim.getOwner().getName() + "'s piece " + victim.getNumber());
            Piece friend = me.getPieces().stream().filter(x -> x != p && x.getSquare() == goal).findFirst().orElse(null);
            if (friend != null) why.add("it makes a Double Block with piece " + friend.getNumber());
            else if (goal.getType().isSafe() && from != Piece.IN_CASTLE) why.add("it is safe on that square");
        }
        double danger = new Vision(game).danger(p);
        if (why.isEmpty() && danger > 0) why.add("it is in danger where it stands, about " + Vision.percent(danger));
        if (why.isEmpty()) why.add(game.legalMoves().size() == 1 ? "it is the only one that can move" : "it gains the most for the least risk");
        return why.subList(0, Math.min(2, why.size()));
    }

    private static Piece victimOn(Game game, Player me, Square goal) {
        if (goal.getType().isSafe()) return null;
        for (Player p : game.getPlayers()) {
            if (!game.areOpponents(me, p)) continue;
            List<Piece> there = p.getPieces().stream().filter(x -> x.getSquare() == goal).toList();
            if (there.size() == 1) return there.get(0);
        }
        return null;
    }
}
