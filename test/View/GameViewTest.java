package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import Model.Difficulty;
import Model.Game;
import Model.GamePhase;
import Model.Player;
import Model.PlayerColor;

/** The Pause button on the game screen (FR-5.11). */
class GameViewTest {
    private Game game;
    private GameView view;

    @BeforeEach
    void setUp() {
        game = new Game(Difficulty.EASY, List.of(new Player("Dana", PlayerColor.RED), new Player("Omar", PlayerColor.BLUE)),
                null, new Random(1));
        view = new GameView();
        game.addListener((g, e) -> view.render(g, e.message()));
        view.render(game, null);
    }

    @Test
    void buttonSaysPauseWhileTheGameRuns() {
        assertEquals("Pause", view.getPauseText());
        assertTrue(view.isPauseEnabled());
    }

    @Test
    void buttonSaysResumeWhilePaused() {
        game.pause();
        assertEquals("Resume", view.getPauseText());
        game.resume();
        assertEquals("Pause", view.getPauseText());
    }

    @Test
    void finishedGameCannotBePaused() {
        Random pick = new Random(2);
        while (game.getPhase() != GamePhase.GAME_OVER) {
            switch (game.getPhase()) {
                case WAITING_FOR_ROLL -> game.roll();
                case NO_MOVE -> game.passTurn();
                case CHOOSING_PIECE -> game.move(game.legalMoves().get(pick.nextInt(game.legalMoves().size())));
                default -> throw new IllegalStateException("no questions without a question bank");
            }
        }
        assertFalse(view.isPauseEnabled());
    }
}
