package Controller;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Model.Difficulty;
import Model.Game;
import Model.GameHistory;
import Model.Player;
import Model.PlayerColor;
import Model.SavedGame;
import View.GameView;

/** Leaving a running game: save it, leave without saving, or stay (FR-5.12, FR-5.15, CR-32). */
class SaveAndLeaveTest {
    @TempDir Path dir;
    private SavedGame saved;
    private Path file;

    /** A game screen that answers the dialogs without showing them. */
    private static class AnsweringView extends GameView {
        private static final long serialVersionUID = 1L;
        LeaveChoice leave = LeaveChoice.STAY;
        boolean replace;
        final List<String> asked = new ArrayList<>();

        @Override public LeaveChoice askLeave() { asked.add("leave"); return leave; }
        @Override public boolean confirmReplaceSave(String old) { asked.add("replace " + old); return replace; }
        @Override public void showSaveError(String reason) { asked.add("error " + reason); }
    }

    private AnsweringView view;
    private GameController controller;

    @BeforeEach
    void setUp() {
        file = dir.resolve("saved_game.txt");
        saved = new SavedGame(file);
        view = new AnsweringView();
        controller = new GameController(null, view, new GameHistory(dir.resolve("history.csv")), saved);
    }

    private Game game(String a, String b) {
        return new Game(Difficulty.MEDIUM, List.of(new Player(a, PlayerColor.RED), new Player(b, PlayerColor.BLUE)), null, new Random(2));
    }

    @Test
    void noGameIsLeftWithoutAsking() {
        assertTrue(controller.confirmLeave());
        assertTrue(view.asked.isEmpty());
    }

    @Test
    void cancelKeepsThePlayersInTheGame() {
        controller.open(game("A", "B"));
        assertFalse(controller.confirmLeave());
        assertFalse(saved.exists());
    }

    @Test
    void leaveWithoutSavingSavesNothing() {
        controller.open(game("A", "B"));
        view.leave = GameView.LeaveChoice.LEAVE;
        assertTrue(controller.confirmLeave());
        assertFalse(saved.exists(), "FR-5.12: a game left this way is gone");
    }

    @Test
    void saveAndLeaveWritesTheSavedGame() throws Exception {
        controller.open(game("A", "B"));
        view.leave = GameView.LeaveChoice.SAVE;
        assertTrue(controller.confirmLeave());
        assertTrue(saved.exists());
        assertEquals(List.of("A", "B"), saved.load(null, new Random()).getPlayers().stream().map(Player::getName).toList());
        assertFalse(Files.exists(dir.resolve("history.csv")), "not written to the history (FR-5.12)");
    }

    @Test
    void anOlderSaveIsReplacedOnlyAfterAsking() throws Exception {
        saved.save(game("Old1", "Old2"));
        controller.open(game("New1", "New2"));
        view.leave = GameView.LeaveChoice.SAVE;

        view.replace = false;
        assertFalse(controller.confirmLeave(), "No: back to the game");
        assertTrue(view.asked.get(1).startsWith("replace Medium, 2 players"));
        assertEquals("Old1", saved.load(null, new Random()).getPlayers().get(0).getName());

        view.replace = true;
        assertTrue(controller.confirmLeave());
        assertEquals("New1", saved.load(null, new Random()).getPlayers().get(0).getName());
    }

    @Test
    void aFailedSaveIsReportedAndThePlayersStay() throws Exception {
        Files.createDirectory(file);   // a folder where the file should be, so the save cannot work
        controller.open(game("A", "B"));
        view.leave = GameView.LeaveChoice.SAVE;
        assertFalse(controller.confirmLeave());
        assertTrue(view.asked.get(view.asked.size() - 1).startsWith("error "), view.asked.toString());
    }
}
