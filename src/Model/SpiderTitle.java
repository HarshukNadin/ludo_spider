package Model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A name that one spider earned in a game (CR-59). Every title goes to at most one spider, and a spider gets at most one.
 *
 * @param owner the player it belongs to
 * @param piece its number, 1 to 4
 * @param title for example "the Fang"
 * @param why   for example "captured 3"
 */
public record SpiderTitle(Player owner, int piece, String title, String why) {

    /** What one spider did in the whole game. */
    private static final class Life {
        int caught, thrown, home = -1;
    }

    /**
     * @param c a game
     * @return the titles of this game, only those that somebody earned
     */
    public static List<SpiderTitle> of(Chronicle c) {
        List<Player> players = c.getGame().getPlayers();
        Life[] lives = lives(c, players);
        List<SpiderTitle> out = new ArrayList<>();
        Set<Integer> named = new HashSet<>();
        int fang = -1, swift = -1, returner = -1, unlucky = -1, untouched = -1;
        for (int i = 0; i < lives.length; i++) {
            Life x = lives[i];
            if (x.caught >= 2 && (fang < 0 || x.caught > lives[fang].caught)) fang = i;
            if (x.home >= 0 && (swift < 0 || x.home < lives[swift].home)) swift = i;
            if (x.thrown >= 2 && x.home >= 0 && (returner < 0 || x.thrown > lives[returner].thrown)) returner = i;
            if (x.thrown >= 3 && x.home < 0 && (unlucky < 0 || x.thrown > lives[unlucky].thrown)) unlucky = i;
        }
        if (fang >= 0) add(out, named, players, fang, "the Fang", "captured " + lives[fang].caught);
        if (returner >= 0) add(out, named, players, returner, "the Returner", "was thrown home " + lives[returner].thrown + " times and still arrived");
        if (swift >= 0) add(out, named, players, swift, "the Swift", "was the first at the Final Home");
        if (unlucky >= 0) add(out, named, players, unlucky, "the Unlucky", "was thrown home " + lives[unlucky].thrown + " times");
        for (int i = 0; i < lives.length; i++)
            if (untouched < 0 && lives[i].home >= 0 && lives[i].thrown == 0 && !named.contains(i)) untouched = i;
        if (untouched >= 0) add(out, named, players, untouched, "the Untouched", "arrived and was never thrown home");
        return out;
    }

    private static void add(List<SpiderTitle> out, Set<Integer> named, List<Player> players, int i, String title, String why) {
        if (named.add(i)) out.add(new SpiderTitle(players.get(i / Player.PIECES), i % Player.PIECES + 1, title, why));
    }

    private static Life[] lives(Chronicle c, List<Player> players) {
        Life[] lives = new Life[players.size() * Player.PIECES];
        for (int i = 0; i < lives.length; i++) lives[i] = new Life();
        List<Chronicle.Moment> all = c.getMoments();
        for (int m = 1; m < all.size(); m++) {
            int[][] then = all.get(m - 1).pieces(), now = all.get(m).pieces();
            int moved = -1, many = 0;
            for (int p = 0; p < now.length; p++)
                for (int k = 0; k < Player.PIECES; k++) {
                    int i = p * Player.PIECES + k;
                    if (then[p][k] >= 0 && now[p][k] < 0) lives[i].thrown++;
                    if (now[p][k] == players.get(p).getFinalIndex() && lives[i].home < 0) lives[i].home = m;
                    if (p == all.get(m).by() && now[p][k] >= 0 && now[p][k] != then[p][k]) {
                        moved = i;
                        many++;
                    }
                }
            if (many == 1) lives[moved].caught += c.caught(m, all.get(m).by());
        }
        return lives;
    }

    /** @return for example "Dana's spider 2" */
    public String who() { return owner.getName() + "'s spider " + piece; }
}
