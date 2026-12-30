package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Plays many whole games at random and checks the rules of Features 3 and 4 after every step, without the code of Game. */
class RandomGamesTest {
    private static final int GAMES = 300, MOST_STEPS = 60_000;

    private Game game;
    private String told = "";
    private final List<String> log = new ArrayList<>();

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void everyStepFollowsTheRules(Difficulty level) {
        for (int seed = 0; seed < GAMES; seed++) play(level, seed);
    }

    private void play(Difficulty level, int seed) {
        Random random = new Random(seed);
        List<Player> players = new ArrayList<>();
        for (int i = 0; i < 2 + seed % 3; i++) players.add(new Player("P" + i, PlayerColor.values()[i]));
        game = new Game(level, players, bank(), random);
        game.addListener((g, e) -> told = e.message());
        log.clear();
        int steps = 0;
        while (game.getPhase() != GamePhase.GAME_OVER) {
            assertTrue(++steps < MOST_STEPS, level + " game " + seed + " never ends");
            step(random);
            log.add(told);
            if (log.size() > 6) log.remove(0);
            check(level + " game " + seed + ": " + log);
        }
        assertEquals(players.size(), game.getFinishOrder().size());
    }

    private void step(Random random) {
        Player p = game.getCurrentPlayer();
        assertFalse(game.getFinishOrder().contains(p), "a finished player has no turn");
        switch (game.getPhase()) {
            case WAITING_FOR_ROLL -> game.roll();
            case NO_MOVE -> game.passTurn();
            case ANSWERING_QUESTION -> answer(1 + random.nextInt(4));
            case CHOOSING_OPPONENT -> game.chooseOpponent(game.pushTargets().get(random.nextInt(game.pushTargets().size())));
            case CHOOSING_PIECE -> {
                List<Piece> can = game.legalMoves();
                Piece piece = can.get(random.nextInt(can.size()));
                moveAndCompare(p, piece);
            }
            default -> fail("unexpected " + game.getPhase());
        }
    }

    /** The steps that are told must be the steps that were walked. */
    private void answer(int n) {
        Map<Piece, Integer> before = places();
        Player p = game.getCurrentPlayer();
        game.answerQuestion(n);
        Integer walked = null;
        for (Piece x : p.getPieces()) if (x.getProgress() != before.get(x)) walked = Math.abs(x.getProgress() - before.get(x));
        if (walked == null) assertFalse(told.matches(".*Piece \\d moves .*"), "it says it moved: " + told);
        else assertTrue(told.matches(".*moves (only )?" + walked + " .*"), "it walked " + walked + ": " + told);
    }

    private void moveAndCompare(Player p, Piece piece) {
        Map<Piece, Integer> before = places();
        boolean castle = piece.getState() == PieceState.IN_CASTLE;
        int dice = piece.getState() == PieceState.IN_HOME_PATH ? game.getLastRoll().normal() : game.getLastRoll().total();
        int from = piece.getProgress(), to = game.targetOf(piece);
        if (castle) assertTrue(game.getLastRoll().isSix() && to == 0);
        else {
            // It stops earlier only in front of a Double Block, and never jumps over one.
            for (int k = from + 1; k <= to; k++) assertFalse(blocked(p, k, before), "through a Double Block at " + k);
            assertTrue(to - from == dice || to - from < dice && blocked(p, to + 1, before), "wrong number of steps");
        }
        game.move(piece);
        Square there = game.getBoard().squareAt(p.getColor(), to);
        boolean safe = there == null || List.of(SquareType.START, SquareType.PROTECTION, SquareType.SURPRISE).contains(there.getType());
        for (Map.Entry<Piece, Integer> e : before.entrySet()) {
            Piece x = e.getKey();
            if (x.getOwner() == p || e.getValue() < 0) continue;
            boolean met = there != null && game.getBoard().squareAt(x.getOwner().getColor(), e.getValue()) == there;
            if (met && safe) assertTrue(told.contains("This square is safe"), "nobody says why both stay: " + told);
            if (met && !safe) assertEquals(Piece.IN_CASTLE, x.getProgress(), "a piece was not captured");
            else if (there == null || there.getType() != SquareType.SURPRISE)
                assertEquals(e.getValue(), x.getProgress(), "a piece was moved without a reason");
        }
    }

    private boolean blocked(Player p, int progress, Map<Piece, Integer> before) {
        Square s = game.getBoard().squareAt(p.getColor(), progress);
        if (s == null) return false;
        for (Player o : game.getPlayers()) {
            if (o == p) continue;
            if (o.getPieces().stream().filter(x -> game.getBoard().squareAt(o.getColor(), before.get(x)) == s).count() > 1) return true;
        }
        return false;
    }

    private Map<Piece, Integer> places() {
        Map<Piece, Integer> m = new HashMap<>();
        for (Player p : game.getPlayers()) for (Piece x : p.getPieces()) m.put(x, x.getProgress());
        return m;
    }

    /** Two players share a square only where nobody can be captured. */
    private void check(String where) {
        Map<Square, Player> owner = new HashMap<>();
        for (Player p : game.getPlayers()) for (Piece x : p.getPieces()) {
            assertTrue(x.getProgress() >= -1 && x.getProgress() <= p.getFinalIndex(), where);
            Square s = x.getSquare();
            if (s == null) continue;
            Player other = owner.putIfAbsent(s, p);
            if (other != null && other != p) assertTrue(s.getType().isSafe(), "two players on a " + s.getType() + " square, " + where);
        }
    }

    private static QuestionBank bank() {
        QuestionBank bank = new QuestionBank(java.nio.file.Path.of("data", "questions.csv"));
        assertDoesNotThrow(bank::load);
        assertFalse(bank.getAll().isEmpty());
        return bank;
    }
}
