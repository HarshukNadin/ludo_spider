package Model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Remembers a game while it is played (CR-53): one {@link Moment} for every event. The report after
 * the game draws the race from it, finds the key moments and shows the board again at any of them.
 * It is one more {@link GameListener}, so the game does not know that somebody writes it down.
 */
public class Chronicle implements GameListener {
    /** The most actions one simulated game may take before it counts as nobody's win. */
    private static final int LONGEST = 20_000;

    /**
     * The game after one event.
     *
     * @param message what the players read
     * @param by      index of the player who acted
     * @param next    index of the player whose turn it is now
     * @param pieces  progress of every piece, by player and piece number
     * @param out     index of the players who are home or out, the finished ones in their order
     */
    public record Moment(String message, int by, int next, int[][] pieces, List<Integer> finished, List<Integer> out) { }

    /**
     * Something worth a line in the report.
     *
     * @param title  for example "Hunter of the night"
     * @param player who gets it
     * @param why    for example "sent 4 spiders back"
     */
    public record Award(String title, Player player, String why) { }

    private final Game game;
    /** The same board with pieces of its own, on which any moment can be shown again. */
    private final Game stage;
    private final List<Moment> moments = new ArrayList<>();
    private final int[] sixes, right, answered;
    private GameEvent.Type before;

    /** @param game a game that starts or goes on now; the caller adds this as its listener */
    public Chronicle(Game game) {
        this.game = game;
        stage = game.copy(new Random(1));
        int n = game.getPlayers().size();
        sixes = new int[n];
        right = new int[n];
        answered = new int[n];
        remember("The game starts.", game.getCurrentIndex());
    }

    @Override
    public void gameChanged(Game g, GameEvent event) {
        if (event.type() == GameEvent.Type.PAUSED || event.type() == GameEvent.Type.RESUMED) return;
        int by = moments.get(moments.size() - 1).next();
        String text = event.message() == null ? "" : event.message();
        if ((event.type() == GameEvent.Type.ROLLED || event.type() == GameEvent.Type.NO_MOVE) && g.getLastRoll() != null && g.getLastRoll().isSix()) sixes[by]++;
        if (before == GameEvent.Type.QUESTION) {
            answered[by]++;
            if (text.contains("Correct")) right[by]++;
        }
        before = event.type();
        remember(text, by);
    }

    private void remember(String text, int by) {
        List<Player> players = game.getPlayers();
        int[][] pieces = new int[players.size()][Player.PIECES];
        for (int p = 0; p < pieces.length; p++)
            for (int k = 0; k < Player.PIECES; k++) pieces[p][k] = players.get(p).getPiece(k + 1).getProgress();
        moments.add(new Moment(text, by, game.getCurrentIndex(), pieces, indexes(game.getFinishOrder()), indexes(game.getKnockedOut())));
    }

    private List<Integer> indexes(List<Player> of) { return of.stream().map(p -> game.getPlayers().indexOf(p)).toList(); }

    /** @return the game that was written down */
    public Game getGame() { return game; }

    /** @return everything that happened, the start first */
    public List<Moment> getMoments() { return Collections.unmodifiableList(moments); }

    /**
     * @param moment index in {@link #getMoments()}
     * @param player index of a player
     * @return how much of the whole way this player's pieces have done, 0 to 1
     */
    public double raceAt(int moment, int player) {
        int last = game.getPlayers().get(player).getFinalIndex(), sum = 0;
        for (int x : moments.get(moment).pieces()[player]) sum += Math.max(0, x + 1);
        return (double) sum / (Player.PIECES * (last + 1));
    }

    /**
     * Shows a moment on the second board. The real game does not change.
     *
     * @param moment index in {@link #getMoments()}
     * @return a game in that position, always the same object
     */
    public Game at(int moment) {
        put(stage, moments.get(moment));
        return stage;
    }

    private static void put(Game g, Moment m) {
        List<Player> players = g.getPlayers();
        for (int p = 0; p < m.pieces().length; p++)
            for (int k = 0; k < Player.PIECES; k++) players.get(p).getPiece(k + 1).setProgress(m.pieces()[p][k]);
        g.restore(m.next(), 0, false, m.finished().stream().map(players::get).toList(), java.time.Duration.ZERO);
        g.restoreRounds(g.getRounds(), g.getTurnsInRound(), m.out().stream().map(players::get).toList());
    }

    /**
     * How often each player wins when the game goes on from a moment many times without questions.
     * Computers play as their character does, and people are played by the Weaver. An estimate, not a promise.
     *
     * @param moment index in {@link #getMoments()}
     * @param games  how many games to play
     * @param random the dice
     * @return the share of wins of each player, 0 to 1
     */
    public double[] chancesFrom(int moment, int games, Random random) {
        Moment m = moments.get(moment);
        double[] wins = new double[game.getPlayers().size()];
        if (!m.finished().isEmpty()) {
            wins[m.finished().get(0)] = 1;
            return wins;
        }
        ComputerPlayer computer = new ComputerPlayer(random);
        for (int i = 0; i < games; i++) {
            Game g = game.copy(random);
            put(g, m);
            for (int k = 0; k < LONGEST && g.getFinishOrder().isEmpty() && g.getPhase() != GamePhase.GAME_OVER; k++)
                switch (g.getPhase()) {
                    case WAITING_FOR_ROLL -> g.roll();
                    case NO_MOVE -> g.passTurn();
                    case CHOOSING_PIECE -> g.move(computer.choosePiece(g));
                    case CHOOSING_OPPONENT -> g.chooseOpponent(computer.chooseOpponent(g));
                    default -> k = LONGEST;
                }
            if (!g.getFinishOrder().isEmpty()) wins[g.getPlayers().indexOf(g.getFinishOrder().get(0))] += 1.0 / games;
        }
        return wins;
    }

    /** @return how many spiders of others this player sent back to their castle in one moment */
    int caught(int moment, int player) {
        Moment now = moments.get(moment), then = moments.get(moment - 1);
        if (now.by() != player) return 0;
        int n = 0;
        for (int p = 0; p < now.pieces().length; p++)
            for (int k = 0; k < Player.PIECES; k++)
                if (p != player && then.pieces()[p][k] >= 0 && now.pieces()[p][k] < 0) n++;
        return n;
    }

    /**
     * @param player index of a player
     * @return how many spiders of others this player sent back in the whole game
     */
    public int caughtBy(int player) {
        int n = 0;
        for (int i = 1; i < moments.size(); i++) n += caught(i, player);
        return n;
    }

    /**
     * The web map (CR-61).
     *
     * @return how often a spider came to each shared square, on the board of {@link #at}
     */
    public Map<Square, Integer> visits() {
        Map<Square, Integer> out = new HashMap<>();
        for (int i = 1; i < moments.size(); i++) {
            int[][] then = moments.get(i - 1).pieces(), now = moments.get(i).pieces();
            for (int p = 0; p < now.length; p++) {
                Player owner = stage.getPlayers().get(p);
                for (int k = 0; k < Player.PIECES; k++) {
                    if (now[p][k] == then[p][k] || now[p][k] < 0 || now[p][k] >= owner.getHomeStart()) continue;
                    Square s = stage.getBoard().squareAt(owner.getColor(), now[p][k]);
                    if (s != null) out.merge(s, 1, Integer::sum);
                }
            }
        }
        return out;
    }

    /** @return the moments in which a spider was sent back or came home, for the marks in the race */
    public List<Integer> keyMoments() {
        List<Integer> key = new ArrayList<>();
        for (int i = 1; i < moments.size(); i++) if (caught(i, moments.get(i).by()) > 0 || cameHome(i)) key.add(i);
        return key;
    }

    private boolean cameHome(int i) {
        for (int p = 0; p < game.getPlayers().size(); p++) {
            int last = game.getPlayers().get(p).getFinalIndex();
            for (int k = 0; k < Player.PIECES; k++)
                if (moments.get(i).pieces()[p][k] == last && moments.get(i - 1).pieces()[p][k] != last) return true;
        }
        return false;
    }

    /** @return the awards of this game; one is left out if nobody earned it */
    public List<Award> awards() {
        int n = game.getPlayers().size();
        int[] hunted = new int[n];
        double[] behind = new double[n];
        for (int i = 1; i < moments.size(); i++) {
            double best = 0;
            for (int p = 0; p < n; p++) best = Math.max(best, raceAt(i, p));
            for (int p = 0; p < n; p++) {
                hunted[p] += caught(i, p);
                behind[p] = Math.max(behind[p], best - raceAt(i, p));
            }
        }
        List<Award> list = new ArrayList<>();
        add(list, "Hunter of the night", hunted, "sent %d back to the castle");
        add(list, "Sharp mind", right, "answered %d questions right");
        add(list, "Lucky legs", sixes, "rolled %d sixes");
        List<Player> order = game.getFinishOrder();
        if (!order.isEmpty()) {
            int w = game.getPlayers().indexOf(order.get(0));
            if (behind[w] >= 0.1) list.add(new Award("Comeback", order.get(0), "won after being " + Math.round(behind[w] * 100) + "% behind"));
        }
        return list;
    }

    /** The award goes to the one player with the most; two who are equal share nothing. */
    private void add(List<Award> list, String title, int[] count, String why) {
        int best = 0;
        for (int p = 1; p < count.length; p++) if (count[p] > count[best]) best = p;
        int most = count[best];
        if (most < 2 || java.util.Arrays.stream(count).filter(c -> c == most).count() > 1) return;
        list.add(new Award(title, game.getPlayers().get(best), String.format(java.util.Locale.ROOT, why, most)));
    }

    /** @return questions answered right and answered at all, for one player */
    public int[] answersOf(int player) { return new int[] {right[player], answered[player]}; }
}
