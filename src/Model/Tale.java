package Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** The queen's tale (CR-60): a game told in a few sentences. Everything in it happened; nothing is made up. */
public final class Tale {
    private Tale() { }

    /**
     * @param c a game that has ended
     * @return the sentences in their order
     */
    public static List<String> of(Chronicle c) {
        Game g = c.getGame();
        List<Player> players = g.getPlayers();
        List<String> out = new ArrayList<>();
        out.add("Night fell on the " + g.getDifficulty().name().toLowerCase(Locale.ROOT) + " board, and " + names(players) + " woke the queen.");
        String first = firstOut(c, players);
        if (first != null) out.add(first + " was the first to leave its castle.");
        out.add(captures(c, players));
        for (SpiderTitle t : SpiderTitle.of(c).stream().limit(3).toList()) out.add(t.who() + " " + t.why() + ". They call it " + t.title() + ".");
        if (!g.getFinishOrder().isEmpty()) {
            Player winner = g.getFinishOrder().get(0);
            out.add(lead(c, players, players.indexOf(winner)));
            out.add("And so the night belonged to " + (g.getMode() == GameMode.TEAMS ? "the team of " : "") + winner.getName() + ".");
        }
        return out;
    }

    private static String names(List<Player> players) {
        String last = players.get(players.size() - 1).getName();
        return players.subList(0, players.size() - 1).stream().map(Player::getName).collect(Collectors.joining(", ")) + " and " + last;
    }

    /** @return the first spider that got out, or null if some were out already when the game went on */
    private static String firstOut(Chronicle c, List<Player> players) {
        for (int m = 0; m < c.getMoments().size(); m++) {
            int[][] at = c.getMoments().get(m).pieces();
            for (int i = 0; i < players.size() * Player.PIECES; i++)
                if (at[i / Player.PIECES][i % Player.PIECES] >= 0)
                    return m == 0 ? null : players.get(i / Player.PIECES).getName() + "'s spider " + (i % Player.PIECES + 1);
        }
        return null;
    }

    private static String captures(Chronicle c, List<Player> players) {
        int all = 0, most = 0, best = -1;
        boolean shared = false;
        for (int p = 0; p < players.size(); p++) {
            int n = c.caughtBy(p);
            all += n;
            shared = n == most || n < most && shared;
            if (n > most) {
                most = n;
                best = p;
            }
        }
        if (all == 0) return "No spider was captured, so the queen kept still.";
        String queen = "The queen threw " + all + (all == 1 ? " spider" : " spiders") + " home";
        return shared || best < 0 ? queen + "." : queen + ", " + (all == most ? "all for " : most + " of them for ") + players.get(best).getName() + ".";
    }

    /** When the winner took the lead for good. */
    private static String lead(Chronicle c, List<Player> players, int winner) {
        int last = c.getMoments().size() - 1, behind = -1, ahead = -1;
        for (int m = 0; m <= last; m++)
            for (int p = 0; p < players.size(); p++)
                if (p != winner && c.raceAt(m, p) > c.raceAt(m, winner)) {
                    behind = m;
                    ahead = p;
                }
        String name = players.get(winner).getName();
        if (behind < 0) return name + " was never behind.";
        if (behind == last) return players.get(ahead).getName() + " was further on the way, but " + name + " won.";
        double when = (double) behind / Math.max(1, last);
        return name + " passed " + players.get(ahead).getName() + (when < 0.34 ? " early" : when < 0.67 ? " in the middle of the night" : " shortly before dawn") + " and stayed in front.";
    }
}
