package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import Model.Piece;

/** Pieces walk square by square to where the Model put them (EI-UI-10, CR-33). */
class WalkTest {
    private static final int CASTLE = Piece.IN_CASTLE;
    /** Where the "Model" has each piece. */
    private final Map<String, Integer> model = new HashMap<>();
    private Walk<String> walk;

    @BeforeEach
    void setUp() {
        model.put("red", 3);
        model.put("blue", 10);
        model.put("green", CASTLE);
        walk = new Walk<>(model::get);
        walk.reset(List.of("red", "blue", "green"));
    }

    @Test
    void aNewGameIsDrawnAsItIs() {
        assertTrue(walk.isStill());
        assertEquals(3, walk.shown("red"));
        assertEquals(CASTLE, walk.shown("green"));
    }

    @Test
    void aMoveIsWalkedOneSquareAtATime() {
        model.put("red", 7);
        assertFalse(walk.isStill());
        assertEquals(4, walk.longestWalk());
        for (int expected = 4; expected <= 7; expected++) {
            walk.step();
            assertEquals(expected, walk.shown("red"));
        }
        assertTrue(walk.isStill());
    }

    @Test
    void aPushBackWalksBackwards() {
        model.put("blue", 7);
        walk.step();
        assertEquals(9, walk.shown("blue"));
    }

    @Test
    void leavingTheCastleIsOneJump() {
        model.put("green", 0);
        walk.step();
        assertEquals(0, walk.shown("green"));
        assertTrue(walk.isStill());
    }

    @Test
    void aCapturedPieceGoesHomeOnlyWhenTheOtherPieceArrives() {
        model.put("red", 10);       // red lands on blue's square
        model.put("blue", CASTLE);  // and blue is captured
        for (int k = 0; k < 7; k++) {
            assertFalse(walk.step(), "no capture while red is still walking");
            assertEquals(10, walk.shown("blue"), "blue stays on the board until red arrives");
        }
        assertEquals(10, walk.shown("red"));
        assertTrue(walk.step(), "the capture is shown in the next step");
        assertEquals(CASTLE, walk.shown("blue"));
        assertTrue(walk.isStill());
    }

    @Test
    void finishPutsEveryPieceInPlaceAtOnce() {
        model.put("red", 40);
        model.put("blue", CASTLE);
        walk.finish();
        assertTrue(walk.isStill());
        assertEquals(40, walk.shown("red"));
        assertEquals(CASTLE, walk.shown("blue"));
    }

    @Test
    void noWalkTakesLongerThanTwoSeconds() {
        assertEquals(Walk.STEP_MS, Walk.delayFor(5), "a short walk: 0.1 s per square");
        assertEquals(Walk.STEP_MS, Walk.delayFor(20));
        assertEquals(Walk.MAX_WALK_MS / 40, Walk.delayFor(40), "a long walk goes faster");
        assertTrue(Walk.delayFor(40) * 40 <= Walk.MAX_WALK_MS);
        assertTrue(Walk.delayFor(5000) >= 1);
    }

    @Test
    void aPieceNotKnownYetIsDrawnWhereTheModelHasIt() {
        model.put("yellow", 12);
        assertEquals(12, walk.shown("yellow"));
    }
}
