package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Saving a game and resuming it later (FR-5.15, CR-32). Unit tests for SavedGame (T-20.1, Mahmoud Mokary). */
class SavedGameTest {
    @TempDir Path dir;
    private Path file;
    private QuestionBank bank;

    @BeforeEach
    void setUp() throws Exception {
        file = dir.resolve("saved_game.txt");
        bank = new QuestionBank(dir.resolve("questions.csv"));
        int id = 1;
        for (Difficulty d : Difficulty.values())
            for (int k = 0; k < 10; k++)
                bank.add(new Question(id++, d, "Testing", d + " question " + k, List.of("a", "b", "c", "d"), 1), "test");
    }

    private Game newGame(Difficulty level, String... names) {
        List<Player> players = new ArrayList<>();
        PlayerColor[] colors = PlayerColor.values();
        for (int i = 0; i < names.length; i++) players.add(new Player(names[i], colors[i]));
        return new Game(level, players, bank, new Random(7));
    }

    /** Every random special square, as text, so two boards can be compared. */
    private static List<String> specialSquares(Board b) {
        List<String> out = new ArrayList<>();
        for (Route r : b.getRoutes())
            for (Square s : r.getSquares())
                if (s.getType() != SquareType.NORMAL) out.add(s + " " + s.getQuestionLevel());
        return out;
    }

    @Test
    void SG01_saveAndLoadKeepTheWholeBoard() throws Exception {
        Game g = newGame(Difficulty.HARD, "Nadin", "David", "Bothyna");
        g.getPlayers().get(0).getPiece(1).setProgress(12);
        g.getPlayers().get(1).getPiece(3).setProgress(0);
        g.getPlayers().get(2).getPiece(2).setProgress(g.getPlayers().get(2).getHomeStart() + 2);
        g.getPlayers().get(1).setSkipNextTurn(true);
        g.restore(2, 1, true, List.of(), Duration.ofMinutes(3));
        SavedGame saved = new SavedGame(file);
        saved.save(g);

        Game back = saved.load(bank, new Random());
        assertEquals(Difficulty.HARD, back.getDifficulty());
        assertEquals(List.of("Nadin", "David", "Bothyna"), back.getPlayers().stream().map(Player::getName).toList());
        for (int i = 0; i < 3; i++) {
            assertEquals(g.getPlayers().get(i).getColor(), back.getPlayers().get(i).getColor());
            for (int k = 1; k <= Player.PIECES; k++)
                assertEquals(g.getPlayers().get(i).getPiece(k).getProgress(), back.getPlayers().get(i).getPiece(k).getProgress());
        }
        assertTrue(back.getPlayers().get(1).isSkipNextTurn());
        assertEquals(specialSquares(g.getBoard()), specialSquares(back.getBoard()), "the special squares stay where they were");
        assertEquals(g.getCurrentPlayer().getName(), back.getCurrentPlayer().getName());
        assertEquals(GamePhase.WAITING_FOR_ROLL, back.getPhase());
        assertEquals(1, back.getSixesInRow(), "a 6 rolled before, while waiting for the next roll, still counts");
        assertTrue(back.isUltraBoostNext());
    }

    @Test
    void SG02_gameTimeGoesOnFromTheSave() throws Exception {
        Game g = newGame(Difficulty.EASY, "A", "B");
        g.restore(0, 0, false, List.of(), Duration.ofMinutes(25));
        new SavedGame(file).save(g);
        Duration back = new SavedGame(file).load(bank, new Random()).getDuration();
        assertTrue(back.compareTo(Duration.ofMinutes(25)) >= 0 && back.compareTo(Duration.ofMinutes(25).plusSeconds(5)) < 0, back.toString());
    }

    @Test
    void SG03_questionsAlreadyAskedAreNotAskedAgain() throws Exception {
        Game g = newGame(Difficulty.MEDIUM, "A", "B");
        Random r = new Random(3);
        List<Integer> asked = new ArrayList<>();
        for (int k = 0; k < 9; k++) asked.add(bank.randomQuestion(Difficulty.EASY, r).orElseThrow().getId());
        new SavedGame(file).save(g);

        bank.resetUsed();
        new SavedGame(file).load(bank, new Random());
        int left = bank.randomQuestion(Difficulty.EASY, new Random()).orElseThrow().getId();
        assertFalse(asked.contains(left), "the one easy question not asked yet comes next (FR-4.07)");
    }

    @Test
    void SG04_aSaveInTheMiddleOfATurnStartsThatTurnFromTheRoll() throws Exception {
        Game g = newGame(Difficulty.EASY, "A", "B");
        g.roll(new DiceResult(6, 1));
        assertEquals(GamePhase.CHOOSING_PIECE, g.getPhase());
        new SavedGame(file).save(g);
        Game back = new SavedGame(file).load(bank, new Random());
        assertEquals("A", back.getCurrentPlayer().getName());
        assertEquals(GamePhase.WAITING_FOR_ROLL, back.getPhase());
        assertEquals(0, back.getSixesInRow(), "the roll before the save is not kept, so neither is its 6");
    }

    @Test
    void SG05_aPausedGameIsSavedAndComesBackRunning() throws Exception {
        Game g = newGame(Difficulty.EASY, "A", "B");
        g.pause();
        new SavedGame(file).save(g);
        Game back = new SavedGame(file).load(bank, new Random());
        assertFalse(back.isPaused());
        assertEquals(GamePhase.WAITING_FOR_ROLL, back.getPhase());
    }

    @Test
    void SG06_playersWhoFinishedKeepTheirPlace() throws Exception {
        Game g = newGame(Difficulty.EASY, "A", "B", "C");
        Player a = g.getPlayers().get(0);
        for (Piece p : a.getPieces()) p.setProgress(a.getFinalIndex());
        g.restore(1, 0, false, List.of(a), Duration.ZERO);
        new SavedGame(file).save(g);
        Game back = new SavedGame(file).load(bank, new Random());
        assertEquals(List.of("A"), back.getFinishOrder().stream().map(Player::getName).toList());
        assertEquals("B", back.getCurrentPlayer().getName());
    }

    @Test
    void SG07_namesInAnyLanguageAndCommasSurvive() throws Exception {
        Game g = newGame(Difficulty.EASY, "נדין", "Lee, Jr");
        new SavedGame(file).save(g);
        Game back = new SavedGame(file).load(bank, new Random());
        assertEquals(List.of("נדין", "Lee, Jr"), back.getPlayers().stream().map(Player::getName).toList());
    }

    @Test
    void SG08_existsDescribeAndDelete() throws Exception {
        SavedGame saved = new SavedGame(file);
        assertFalse(saved.exists());
        saved.save(newGame(Difficulty.MEDIUM, "A", "B", "C"));
        assertTrue(saved.exists());
        assertTrue(saved.describe().startsWith("Medium, 3 players, saved "), saved.describe());
        saved.delete();
        assertFalse(saved.exists());
        try (var files = Files.list(dir)) {
            assertTrue(files.noneMatch(p -> p.getFileName().toString().endsWith(".tmp")), "no temporary file is left");
        }
    }

    /** Saves a good game, changes one line of the file and expects a clear error instead of a broken game. */
    private String damaged(String key, String value) throws Exception {
        new SavedGame(file).save(newGame(Difficulty.MEDIUM, "A", "B"));
        List<String> lines = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8))
            lines.add(line.startsWith(key + "=") ? (value == null ? "" : key + "=" + value) : line);
        Files.write(file, lines, StandardCharsets.UTF_8);
        return assertThrows(java.io.IOException.class, () -> new SavedGame(file).load(bank, new Random())).getMessage();
    }

    @Test
    void SG09_aDamagedFileIsReportedAndNotUsed() throws Exception {
        assertTrue(damaged("version", "9").contains("another version"));
        assertTrue(damaged("difficulty", null).contains("difficulty is missing"));
        assertTrue(damaged("player.0.pieces", "1,2,3").contains("does not have 4 pieces"));
        assertTrue(damaged("player.1.pieces", "-1,-1,-1,500").contains("off the board"));
        assertTrue(damaged("current", "7").contains("whose turn"));
        assertTrue(damaged("squares", "").contains("do not match the medium level"));
        assertTrue(damaged("players", "two").startsWith("The saved game is damaged"));
    }

    @Test
    void SG10_computerPlayersStayComputersAndOldFilesHavePeople() throws Exception {
        Game g = new Game(Difficulty.EASY, List.of(new Player("Nadin", PlayerColor.RED), new Player("Computer 2", PlayerColor.BLUE, true)), bank, new Random(7));
        SavedGame saved = new SavedGame(file);
        saved.save(g);
        assertEquals(List.of(false, true), saved.load(bank, new Random()).getPlayers().stream().map(Player::isComputer).toList());
        java.nio.file.Files.write(file, java.nio.file.Files.readAllLines(file).stream().filter(l -> !l.contains("computer")).toList());
        assertEquals(List.of(false, false), saved.load(bank, new Random()).getPlayers().stream().map(Player::isComputer).toList());
    }

    @Test
    void SG11_theComputersAnswersAreNotInTheQuestionStatistics() {
        for (boolean computer : new boolean[] {true, false}) {
            Game g = new Game(Difficulty.HARD, List.of(new Player("One", PlayerColor.RED, computer), new Player("Two", PlayerColor.BLUE)), bank, new Random(7));
            Player one = g.getPlayers().get(0);
            int before = bank.getAll().stream().mapToInt(q -> bank.statsOf(q.getId()).asked()).sum();
            int at = 1;
            while (g.getBoard().squareAt(PlayerColor.RED, at).getType() != SquareType.QUESTION) at++;
            one.getPiece(1).setProgress(at - 1);
            g.roll(new DiceResult(1, 1));
            g.move(one.getPiece(1));
            g.answerQuestion(1);
            int after = bank.getAll().stream().mapToInt(q -> bank.statsOf(q.getId()).asked()).sum();
            assertEquals(computer ? 0 : 1, after - before);
        }
    }
}
