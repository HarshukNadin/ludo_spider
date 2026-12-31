package Model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Spider Sense (CR-49): what the next roll can bring. Every face of the dice is tried once, so the chances of the
 * next roll are exact. The danger to a piece counts one roll of each opponent and is therefore an estimate.
 */
public final class Vision {
    private final Game game;

    /** @param game the game to look at; it is never changed */
    public Vision(Game game) { this.game = game; }

    /**
     * @param d       the level
     * @param ultra   true if the next roll uses the UltraBoost die whatever the level is
     * @return every roll that is possible; all of them are equally likely
     */
    static List<DiceResult> rolls(Difficulty d, boolean ultra) {
        int faces = ultra || d == Difficulty.HARD ? UltraBoostDice.FACES : d == Difficulty.MEDIUM ? BoostDice.FACES : 1;
        List<DiceResult> out = new ArrayList<>();
        for (int n = 1; n <= Dice.NORMAL_FACES; n++) for (int m = 1; m <= faces; m++) out.add(new DiceResult(n, m));
        return out;
    }

    private List<DiceResult> rollsOf(Player p) {
        return rolls(game.getDifficulty(), p == game.getCurrentPlayer() && game.isUltraBoostNext());
    }

    /**
     * @param hunter the player who would roll
     * @param prey   a piece of an opponent
     * @return the chance, from 0 to 1, that one roll of the hunter can capture it
     */
    public double captureChance(Player hunter, Piece prey) {
        Square at = prey.getSquare();
        if (at == null || at.getType().isSafe() || !game.areOpponents(hunter, prey.getOwner())) return 0;
        for (Piece other : prey.getOwner().getPieces()) if (other != prey && other.getSquare() == at) return 0;   // a Double Block
        if (hunter.getPieces().stream().noneMatch(x -> x.getState() == PieceState.ON_TRACK || x.getState() == PieceState.IN_CASTLE)) return 0;
        List<DiceResult> rolls = rollsOf(hunter);
        int hits = 0;
        for (DiceResult r : rolls) if (reaches(hunter, r, at)) hits++;
        return (double) hits / rolls.size();
    }

    private boolean reaches(Player hunter, DiceResult r, Square at) {
        for (Piece x : hunter.getPieces()) {
            if (x.getState() == PieceState.FINISHED || x.getState() == PieceState.IN_HOME_PATH) continue;
            // First the cheap question: is the square there at all? Only then whether the way is free.
            int far = x.getState() == PieceState.IN_CASTLE ? 0 : x.getProgress() + r.total();
            if (far >= hunter.getHomeStart() || game.getBoard().squareAt(hunter.getColor(), far) != at) continue;
            Integer to = game.targetOf(x, r);
            if (to != null && game.getBoard().squareAt(hunter.getColor(), to) == at) return true;
        }
        return false;
    }

    /**
     * @param mine a piece
     * @return the chance, from 0 to 1, that one of the opponents captures it with their next roll; an estimate
     */
    public double danger(Piece mine) {
        double safe = 1;
        for (Player p : game.getPlayers()) if (p != mine.getOwner() && game.isPlaying(p)) safe *= 1 - captureChance(p, mine);
        return 1 - safe;
    }

    /** @return the chance that the current player can move at least one piece with the next roll */
    public double moveChance() {
        Player me = game.getCurrentPlayer();
        List<DiceResult> rolls = rollsOf(me);
        return rolls.stream().filter(r -> me.getPieces().stream().anyMatch(x -> game.targetOf(x, r) != null)).count() / (double) rolls.size();
    }

    /**
     * @param piece a piece of the current player
     * @return every place it can reach with the next roll and how likely that is, the most likely place first
     */
    public Map<Integer, Double> reach(Piece piece) {
        List<DiceResult> rolls = rollsOf(piece.getOwner());
        Map<Integer, Double> out = new LinkedHashMap<>();
        for (DiceResult r : rolls) {
            Integer to = game.targetOf(piece, r);
            if (to != null) out.merge(to, 1.0 / rolls.size(), Double::sum);
        }
        Map<Integer, Double> sorted = new LinkedHashMap<>();
        out.entrySet().stream().sorted(Map.Entry.<Integer, Double>comparingByValue().reversed()).forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    /** @return the shared squares the current player's pieces can reach with the next roll, for the board */
    public Set<Square> reachableSquares() {
        Set<Square> out = new LinkedHashSet<>();
        Player me = game.getCurrentPlayer();
        for (Piece p : me.getPieces())
            for (int to : reach(p).keySet()) {
                Square s = game.getBoard().squareAt(me.getColor(), to);
                if (s != null) out.add(s);
            }
        return out;
    }

    /** @return what the current player should know, one sentence each, the most important first */
    public List<String> tell() {
        List<String> out = new ArrayList<>();
        Player me = game.getCurrentPlayer();
        for (Player p : game.getPlayers()) {
            if (!game.areOpponents(me, p) || !game.isPlaying(p)) continue;
            for (Piece x : p.getPieces()) {
                double chance = captureChance(me, x);
                if (chance > 0) out.add(percent(chance) + " to capture " + p.getName() + "'s piece " + x.getNumber());
            }
        }
        for (Piece x : me.getPieces()) {
            double danger = danger(x);
            if (danger > 0) out.add("About " + percent(danger) + " danger for your piece " + x.getNumber());
        }
        out.add(percent(moveChance()) + " that you can move at all");
        return out;
    }

    /** @return for example "17%"; a small chance is never shown as 0 */
    static String percent(double part) { return Math.max(part > 0 ? 1 : 0, Math.round(part * 100)) + "%"; }
}
