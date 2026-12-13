package Model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What one player achieved in all saved games (FR-5.13, CR-24). Names are matched without
 * caring about capitals, like the setup screen does (CR-15).
 *
 * @param name        the player's name, as written in their first saved game
 * @param games       how many saved games they played
 * @param wins        how many they won (1st place)
 * @param podiums     how many times they finished 1st, 2nd or 3rd
 * @param bestWinTime the shortest game they won, HH:MM:SS, or "-" if they never won
 */
public record PlayerStats(String name, int games, int wins, int podiums, String bestWinTime) {
    /** No win yet. */
    public static final String NO_WIN = "-";

    /** @return wins out of games, in whole percent */
    public int winRate() { return games == 0 ? 0 : Math.round(100f * wins / games); }

    /**
     * Adds up the history per player.
     *
     * @param records the saved games
     * @return one line per player: most wins first, then most top-3 places, then most games, then by name
     */
    public static List<PlayerStats> from(List<GameRecord> records) {
        Map<String, int[]> counts = new LinkedHashMap<>();   // games, wins, podiums
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, String> best = new LinkedHashMap<>();
        for (GameRecord r : records) {
            for (int place = 1; place <= r.places().size(); place++) {
                String name = r.place(place);
                String key = name.toLowerCase(Locale.ROOT);
                names.putIfAbsent(key, name);
                int[] c = counts.computeIfAbsent(key, k -> new int[3]);
                c[0]++;
                if (place == 1) {
                    c[1]++;
                    // HH:MM:SS with leading zeros, so comparing the text compares the times.
                    best.merge(key, r.duration(), (a, b) -> a.compareTo(b) <= 0 ? a : b);
                }
                if (place <= 3) c[2]++;
            }
        }
        List<PlayerStats> out = new ArrayList<>();
        for (var e : counts.entrySet()) {
            int[] c = e.getValue();
            out.add(new PlayerStats(names.get(e.getKey()), c[0], c[1], c[2], best.getOrDefault(e.getKey(), NO_WIN)));
        }
        out.sort(Comparator.comparingInt(PlayerStats::wins).reversed()
                .thenComparing(Comparator.comparingInt(PlayerStats::podiums).reversed())
                .thenComparing(Comparator.comparingInt(PlayerStats::games).reversed())
                .thenComparing(s -> s.name().toLowerCase(Locale.ROOT)));
        return out;
    }
}
