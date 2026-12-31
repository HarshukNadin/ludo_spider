package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The game modes and the computer characters (CR-47, CR-48). */
class GameModeTest {
    @TempDir
    Path dir;

    static Game game(GameMode mode, Random random, ComputerLevel... levels) {
        List<Player> players = new java.util.ArrayList<>();
        for (int i = 0; i < levels.length; i++) players.add(new Player("P" + i, PlayerColor.values()[i], levels[i]));
        return new Game(Difficulty.MEDIUM, mode, players, null, random);
    }

    /** Plays a game of computers to its end. */
    static Game play(Game g, Random random) {
        ComputerPlayer computer = new ComputerPlayer(random);
        for (int i = 0; i < 20_000 && g.getPhase() != GamePhase.GAME_OVER; i++) {
            switch (g.getPhase()) {
                case WAITING_FOR_ROLL -> g.roll();
                case NO_MOVE -> g.passTurn();
                case CHOOSING_PIECE -> g.move(computer.choosePiece(g));
                case CHOOSING_OPPONENT -> g.chooseOpponent(computer.chooseOpponent(g));
                default -> fail("unexpected " + g.getPhase());
            }
        }
        assertEquals(GamePhase.GAME_OVER, g.getPhase(), "every game ends");
        assertEquals(g.getPlayers().size(), new HashSet<>(g.getFinishOrder()).size(), "everybody has one place");
        return g;
    }

    private static ComputerLevel[] weavers(int n) { return java.util.stream.Stream.generate(() -> ComputerLevel.WEAVER).limit(n).toArray(ComputerLevel[]::new); }

    @Test
    void everyModeCanBePlayedToTheEnd() {
        for (GameMode m : GameMode.values())
            for (int n = m.getFewestPlayers(); n <= 4; n++)
                for (int seed = 0; seed < 15; seed++) {
                    Random r = new Random(seed);
                    Game g = play(game(m, r, weavers(n)), r);
                    Player first = g.getFinishOrder().get(0);
                    if (m == GameMode.CLASSIC || m == GameMode.TEAMS) assertEquals(4, first.getPiecesHome());
                    if (m == GameMode.QUICK) assertEquals(2, first.getPiecesHome());
                    if (m == GameMode.TEAMS) assertTrue(m.arePartners(first, g.getFinishOrder().get(1)), "the partners win together");
                    if (m == GameMode.KNOCKOUT && !g.getKnockedOut().isEmpty())
                        assertSame(g.getKnockedOut().get(0), g.getFinishOrder().get(n - 1), "who is out first is last");
                }
    }

    @Test
    void theLastOneIsOutAfterTenRounds() {
        Game g = game(GameMode.KNOCKOUT, new Random(1), weavers(3));
        g.getPlayers().get(0).getPiece(1).setProgress(20);
        g.getPlayers().get(2).getPiece(1).setProgress(30);
        g.getPlayers().get(1).getPiece(1).setProgress(3);
        g.restoreRounds(GameMode.KNOCKOUT_ROUNDS - 1, 2, List.of());
        g.restore(2, 0, false, List.of(), java.time.Duration.ZERO);
        g.roll(new DiceResult(1, 1));
        g.move(g.getPlayers().get(2).getPiece(1));
        assertEquals(List.of(g.getPlayers().get(1)), g.getKnockedOut());
        assertSame(g.getPlayers().get(0), g.getCurrentPlayer());
        g.roll(new DiceResult(1, 1));
        g.move(g.getPlayers().get(0).getPiece(1));
        assertSame(g.getPlayers().get(2), g.getCurrentPlayer(), "who is out has no turn");
    }

    @Test
    void partnersDoNotCaptureOrBlock() {
        Game g = game(GameMode.TEAMS, new Random(1), weavers(4));
        Player red = g.getPlayers().get(0), yellow = g.getPlayers().get(2), green = g.getPlayers().get(1);
        assertFalse(g.areOpponents(red, yellow));
        assertTrue(g.areOpponents(red, green));
        for (Square s : g.getBoard().getRoute(Route.STANDARD).getSquares()) if (!s.getType().isSafe()) s.setType(SquareType.NORMAL);
        int at = -1;
        for (int i = 3; i < 20 && at < 0; i++) {
            Square s = g.getBoard().squareAt(red.getColor(), i);
            for (int k = 0; k < yellow.getHomeStart() && at < 0; k++)
                if (s != null && s.getType() == SquareType.NORMAL && g.getBoard().squareAt(yellow.getColor(), k) == s) {
                    yellow.getPiece(1).setProgress(k);
                    at = i;
                }
        }
        red.getPiece(1).setProgress(at - 1);
        g.roll(new DiceResult(1, 1));
        g.move(red.getPiece(1));
        assertNotEquals(Piece.IN_CASTLE, yellow.getPiece(1).getProgress(), "the partner stays");
    }

    @Test
    void aModeWithTooFewPlayersIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> game(GameMode.TEAMS, new Random(1), weavers(3)));
        assertThrows(IllegalArgumentException.class, () -> game(GameMode.KNOCKOUT, new Random(1), weavers(2)));
        assertNull(GameMode.CLASSIC.problemWith(2));
    }

    @Test
    void theModeAndTheCharactersAreSaved() throws Exception {
        Game g = game(GameMode.KNOCKOUT, new Random(1), ComputerLevel.WIDOW, null, ComputerLevel.HUNTER);
        g.getPlayers().get(1).getPiece(1).setProgress(5);
        g.restoreRounds(10, 1, List.of(g.getPlayers().get(2)));
        SavedGame file = new SavedGame(dir.resolve("s.txt"));
        file.save(g);
        Game h = file.load(null, new Random(1));
        assertEquals(GameMode.KNOCKOUT, h.getMode());
        assertEquals(ComputerLevel.WIDOW, h.getPlayers().get(0).getLevel());
        assertNull(h.getPlayers().get(1).getLevel());
        assertEquals(10, h.getRounds());
        assertEquals("P2", h.getKnockedOut().get(0).getName());
    }

    @Test
    void onlyClassicGamesGoIntoTheCourseFile() throws Exception {
        GameHistory history = new GameHistory(dir.resolve("h.csv"));
        for (GameMode m : List.of(GameMode.QUICK, GameMode.CLASSIC)) {
            Random r = new Random(3);
            Game g = game(m, r, weavers(2));
            g.addListener(new HistoryRecorder(history));
            play(g, r);
        }
        assertEquals(1, history.load().size());
    }

    @Test
    void aStrongerCharacterWinsMoreOften() {
        assertTrue(wins(ComputerLevel.WEAVER, ComputerLevel.SPIDERLING, 300) > 165, "Weaver against Spiderling");
        assertTrue(wins(ComputerLevel.WIDOW, ComputerLevel.SPIDERLING, 300) > 165, "Black Widow against Spiderling");
    }

    static int wins(ComputerLevel a, ComputerLevel b, int games) {
        int won = 0;
        for (int i = 0; i < games; i++) {
            Random r = new Random(i);
            Game g = game(GameMode.CLASSIC, r, i % 2 == 0 ? new ComputerLevel[] {a, b} : new ComputerLevel[] {b, a});
            if (play(g, r).getFinishOrder().get(0).getLevel() == a) won++;
        }
        return won;
    }
}
