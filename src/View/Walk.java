package View;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

import Model.Piece;

/**
 * Where each piece is drawn while it walks to the square the Model already moved it to (EI-UI-10, CR-33).
 * Each step moves every walking piece one square. A captured piece goes back to its castle only after
 * nobody walks any more, so the capture is seen when the other piece arrives. Leaving the castle is one jump.
 * Only the drawing follows; the game rules and the order of events stay as they are.
 *
 * @param <K> the pieces (Model pieces in the game; anything in the tests)
 */
final class Walk<K> {
    /** Longest time one step takes, and the longest a whole walk may take, in milliseconds. */
    static final int STEP_MS = 100, MAX_WALK_MS = 2000;
    private static final int CASTLE = Piece.IN_CASTLE;

    private final Map<K, Integer> shown = new LinkedHashMap<>();
    private final ToIntFunction<K> target;

    /** @param target where the Model has each piece now (its progress, or the castle) */
    Walk(ToIntFunction<K> target) { this.target = target; }

    /**
     * Forgets the old positions and draws every piece where the Model has it, for a new game.
     *
     * @param pieces all pieces of the game
     */
    void reset(Collection<K> pieces) {
        shown.clear();
        for (K k : pieces) shown.put(k, target.applyAsInt(k));
    }

    /** @return the most steps any piece still has to walk */
    int longestWalk() {
        int most = 0;
        for (Map.Entry<K, Integer> e : shown.entrySet()) {
            int from = e.getValue(), to = target.applyAsInt(e.getKey());
            if (from != CASTLE && to != CASTLE) most = Math.max(most, Math.abs(to - from));
        }
        return most;
    }

    /**
     * @param steps how many steps the longest walk has
     * @return the time of one step: 0.1 s, or less so that no walk takes more than 2 s
     */
    static int delayFor(int steps) { return steps <= 0 ? STEP_MS : Math.max(1, Math.min(STEP_MS, MAX_WALK_MS / steps)); }

    /**
     * One step for every piece that is not where the Model has it.
     *
     * @return true if captured pieces went back to their castle in this step
     */
    boolean step() {
        boolean walking = false;
        for (Map.Entry<K, Integer> e : shown.entrySet()) {
            int from = e.getValue(), to = target.applyAsInt(e.getKey());
            if (from == to || to == CASTLE) continue;
            e.setValue(from == CASTLE ? to : from + Integer.signum(to - from));
            walking = true;
        }
        if (walking) return false;
        boolean captured = false;
        for (Map.Entry<K, Integer> e : shown.entrySet())
            if (target.applyAsInt(e.getKey()) == CASTLE && e.getValue() != CASTLE) {
                e.setValue(CASTLE);
                captured = true;
            }
        return captured;
    }

    /** @return true when every piece is drawn where the Model has it */
    boolean isStill() {
        for (Map.Entry<K, Integer> e : shown.entrySet()) if (e.getValue() != target.applyAsInt(e.getKey())) return false;
        return true;
    }

    /** Puts every piece where the Model has it at once. */
    void finish() { shown.replaceAll((k, v) -> target.applyAsInt(k)); }

    /**
     * @param piece a piece
     * @return the progress it is drawn at now; a piece not known yet is drawn where the Model has it
     */
    int shown(K piece) { return shown.getOrDefault(piece, target.applyAsInt(piece)); }
}
