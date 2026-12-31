package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Spider titles (CR-59), the queen's tale (CR-60) and the web map (CR-61). */
class TaleTest {
    private static Chronicle played(Difficulty d, int seed) {
        Game g = new Game(d, List.of(new Player("Dana", PlayerColor.RED, ComputerLevel.HUNTER), new Player("Omar", PlayerColor.GREEN, ComputerLevel.WEAVER),
                new Player("Noa", PlayerColor.YELLOW, ComputerLevel.SPIDERLING)), null, new Random(seed));
        Chronicle c = new Chronicle(g);
        g.addListener(c);
        ComputerPlayer p = new ComputerPlayer(new Random(seed));
        for (int i = 0; i < 50_000 && g.getPhase() != GamePhase.GAME_OVER; i++)
            switch (g.getPhase()) {
                case WAITING_FOR_ROLL -> g.roll();
                case NO_MOVE -> g.passTurn();
                case CHOOSING_PIECE -> g.move(p.choosePiece(g));
                default -> g.chooseOpponent(p.chooseOpponent(g));
            }
        assertEquals(GamePhase.GAME_OVER, g.getPhase());
        return c;
    }

    @Test
    void theTaleFitsTheGame() {
        for (int seed = 1; seed <= 6; seed++) {
            Chronicle c = played(seed % 2 == 0 ? Difficulty.EASY : Difficulty.HARD, seed);
            List<String> tale = Tale.of(c);
            String all = String.join(" ", tale);
            assertTrue(tale.get(0).contains("Dana, Omar and Noa"), all);
            assertEquals("And so the night belonged to " + c.getGame().getFinishOrder().get(0).getName() + ".", tale.get(tale.size() - 1));
            int caught = c.caughtBy(0) + c.caughtBy(1) + c.caughtBy(2);
            assertTrue(all.contains(caught == 0 ? "No spider was captured" : "The queen threw " + caught + " "), all);
            assertTrue(tale.size() <= 8, "it has to fit the window");
        }
    }

    @Test
    void oneTitleForASpiderAndOneSpiderForATitle() {
        for (int seed = 1; seed <= 6; seed++) {
            Set<String> titles = new HashSet<>(), spiders = new HashSet<>();
            for (SpiderTitle t : SpiderTitle.of(played(Difficulty.EASY, seed))) {
                assertTrue(titles.add(t.title()));
                assertTrue(spiders.add(t.who()));
            }
            assertTrue(titles.size() >= 1, "somebody was the first at home");
        }
    }

    @Test
    void theHunterOfThreeIsTheFang() {
        Player red = new Player("Dana", PlayerColor.RED), blue = new Player("Omar", PlayerColor.BLUE);
        Game g = new Game(Difficulty.EASY, List.of(red, blue), null, new Random(1));
        g.restore(0, 0, false, List.of(), java.time.Duration.ZERO);
        Chronicle c = new Chronicle(g);
        GameEvent turn = new GameEvent(GameEvent.Type.TURN, "x", red);
        for (int i = 1; i <= 3; i++) {
            blue.getPiece(4).setProgress(7);
            c.gameChanged(g, turn);
            blue.getPiece(4).setProgress(-1);
            red.getPiece(2).setProgress(10 + i);
            c.gameChanged(g, turn);
        }
        List<SpiderTitle> t = SpiderTitle.of(c);
        assertEquals("Dana's spider 2 the Fang captured 3", t.get(0).who() + " " + t.get(0).title() + " " + t.get(0).why());
        assertEquals("Omar's spider 4 the Unlucky was thrown home 3 times", t.get(1).who() + " " + t.get(1).title() + " " + t.get(1).why());
        assertEquals(2, t.size());
    }

    @Test
    void theWebMapCountsEveryArrival() {
        Player red = new Player("Dana", PlayerColor.RED), blue = new Player("Omar", PlayerColor.BLUE);
        Game g = new Game(Difficulty.EASY, List.of(red, blue), null, new Random(1));
        Chronicle c = new Chronicle(g);
        assertTrue(c.visits().isEmpty());
        GameEvent turn = new GameEvent(GameEvent.Type.TURN, "x", red);
        for (int at : new int[] {0, 3, 0, 3, 3, red.getHomeStart(), -1}) {
            red.getPiece(1).setProgress(at);
            c.gameChanged(g, turn);
        }
        assertEquals(2, c.visits().size());
        assertTrue(c.visits().values().stream().allMatch(n -> n == 2), "standing still, the home path and the castle do not count");
    }
}
