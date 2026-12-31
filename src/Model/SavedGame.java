package Model;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;

/**
 * One unfinished game kept for later (FR-5.15, CR-32). It is its own file in the data folder and
 * never part of the game history (FR-5.12). The file is plain UTF-8 text with one value per line.
 *
 * <p>Everything that was random when the game started is stored as data: where the special squares are
 * and which questions were already asked. A resumed game starts the current player's turn from the roll.
 */
public class SavedGame {
    /** Format of the file; a file with another version is not used. */
    static final String VERSION = "1";
    /** How the save time is shown in the main menu. */
    public static final DateTimeFormatter SHOWN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final Path file;

    /** @param file where the saved game is kept, normally data/saved_game.txt */
    public SavedGame(Path file) { this.file = file; }

    /** @return true if a game is saved */
    public boolean exists() { return Files.isRegularFile(file); }

    /** Removes the saved game; nothing happens if there is none. */
    public void delete() throws IOException { Files.deleteIfExists(file); }

    /**
     * Saves a running game. The file is written to a temporary file first and then renamed,
     * so a failed save never leaves half a file (like the history, REL-2).
     *
     * @param game a game that has not ended
     * @throws IllegalStateException if the game is over
     * @throws IOException if the file cannot be written
     */
    public void save(Game game) throws IOException {
        if (game.getPhase() == GamePhase.GAME_OVER) throw new IllegalStateException("A finished game is not saved");
        Properties p = new Properties();
        p.setProperty("version", VERSION);
        p.setProperty("savedAt", LocalDateTime.now().format(SHOWN));
        p.setProperty("difficulty", game.getDifficulty().csvName());
        List<Player> players = game.getPlayers();
        p.setProperty("mode", game.getMode().name());
        p.setProperty("rounds", game.getRounds() + "," + game.getTurnsInRound());
        p.setProperty("players", String.valueOf(players.size()));
        for (int i = 0; i < players.size(); i++) {
            Player pl = players.get(i);
            p.setProperty("player." + i + ".name", pl.getName());
            p.setProperty("player." + i + ".color", pl.getColor().name());
            p.setProperty("player." + i + ".computer", String.valueOf(pl.getLevel() != null));
            if (pl.getLevel() != null) p.setProperty("player." + i + ".level", pl.getLevel().name());
            p.setProperty("player." + i + ".skip", String.valueOf(pl.isSkipNextTurn()));
            List<String> progress = new ArrayList<>();
            for (Piece piece : pl.getPieces()) progress.add(String.valueOf(piece.getProgress()));
            p.setProperty("player." + i + ".pieces", String.join(",", progress));
        }
        p.setProperty("current", String.valueOf(game.getCurrentIndex()));
        // The turn starts again from the roll. A roll made before the save is not kept, so neither are its 6s.
        boolean waiting = game.getPhaseIgnoringPause() == GamePhase.WAITING_FOR_ROLL;
        p.setProperty("sixes", String.valueOf(waiting ? game.getSixesInRow() : 0));
        p.setProperty("ultraBoost", String.valueOf(waiting && game.isUltraBoostNext()));
        List<String> finished = new ArrayList<>();
        for (Player pl : game.getFinishOrder()) finished.add(String.valueOf(players.indexOf(pl)));
        p.setProperty("finished", String.join(",", finished));
        List<String> gone = new ArrayList<>();
        for (Player pl : game.getKnockedOut()) gone.add(String.valueOf(players.indexOf(pl)));
        p.setProperty("out", String.join(",", gone));
        p.setProperty("playedSeconds", String.valueOf(game.getDuration().getSeconds()));
        List<String> squares = new ArrayList<>();
        for (Route r : game.getBoard().getRoutes())
            for (Square s : r.getSquares())
                if (isRandom(s.getType()))
                    squares.add(s.getRoute() + ":" + s.getIndex() + ":" + s.getType().name()
                            + (s.getQuestionLevel() != null ? ":" + s.getQuestionLevel().name() : ""));
        p.setProperty("squares", String.join(";", squares));
        List<String> used = new ArrayList<>();
        if (game.getQuestionBank() != null) for (int id : game.getQuestionBank().getUsed()) used.add(String.valueOf(id));
        p.setProperty("usedQuestions", String.join(",", used));

        Path dir = file.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path tmp = Files.createTempFile(dir, "saved_game", ".tmp");
        try {
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                p.store(w, "Spider Ludo saved game (FR-5.15). Do not edit.");
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /**
     * @return a short description for the main menu, such as "Medium, 3 players, saved 26/12/2026 18:40"
     * @throws IOException if the file cannot be read
     */
    public String describe() throws IOException {
        Properties p = read();
        String level = p.getProperty("difficulty", "?");
        String name = level.isEmpty() ? level : Character.toUpperCase(level.charAt(0)) + level.substring(1);
        return name + ", " + p.getProperty("players", "?") + " players, saved " + p.getProperty("savedAt", "?");
    }

    /**
     * Rebuilds the saved game. Every value is checked; a file that does not describe a valid game is not used.
     *
     * @param bank   the question bank of the application, or null
     * @param random used for the dice from now on
     * @return the game, waiting for the current player's roll
     * @throws IOException if the file cannot be read or is damaged; the message says what is wrong
     */
    public Game load(QuestionBank bank, Random random) throws IOException {
        Properties p = read();
        try {
            if (!VERSION.equals(p.getProperty("version"))) throw bad("it was saved by another version of the game");
            Difficulty level = Difficulty.fromCsv(need(p, "difficulty"));
            int count = Integer.parseInt(need(p, "players"));
            if (count < Game.MIN_PLAYERS || count > Game.MAX_PLAYERS) throw bad("the number of players is " + count);
            List<Player> players = new ArrayList<>();
            for (int i = 0; i < count; i++)
                players.add(new Player(need(p, "player." + i + ".name"), PlayerColor.valueOf(need(p, "player." + i + ".color")),
                        // Games saved before CR-36 do not have this line; people played them.
                        Boolean.parseBoolean(p.getProperty("player." + i + ".computer", "false"))
                                ? ComputerLevel.valueOf(p.getProperty("player." + i + ".level", ComputerLevel.WEAVER.name())) : null));
            // Games saved before CR-48 are classic games.
            Game game = new Game(level, GameMode.valueOf(p.getProperty("mode", GameMode.CLASSIC.name())), players, bank, random);

            for (int i = 0; i < count; i++) {
                Player pl = game.getPlayers().get(i);
                String[] progress = need(p, "player." + i + ".pieces").split(",");
                if (progress.length != Player.PIECES) throw bad(pl.getName() + " does not have 4 pieces");
                for (int k = 0; k < Player.PIECES; k++) {
                    int value = Integer.parseInt(progress[k].trim());
                    if (value < Piece.IN_CASTLE || value > pl.getFinalIndex()) throw bad("a piece of " + pl.getName() + " is off the board");
                    pl.getPiece(k + 1).setProgress(value);
                }
                pl.setSkipNextTurn(Boolean.parseBoolean(need(p, "player." + i + ".skip")));
            }

            List<Player> finished = new ArrayList<>();
            String f = p.getProperty("finished", "");
            if (!f.isBlank()) for (String s : f.split(",")) finished.add(game.getPlayers().get(Integer.parseInt(s.trim())));
            if (new HashSet<>(finished).size() != finished.size()) throw bad("a player finished twice");
            for (Player pl : game.getPlayers())
                if (pl.hasFinished() != finished.contains(pl)) throw bad("the finishing order does not match the pieces");
            List<Player> gone = new ArrayList<>();
            for (String s : p.getProperty("out", "").split(",")) if (!s.isBlank()) gone.add(game.getPlayers().get(Integer.parseInt(s.trim())));
            if (game.getMode().isDecided(game.getPlayers(), finished, gone)) throw bad("the game had already ended");

            int current = Integer.parseInt(need(p, "current"));
            if (current < 0 || current >= count || finished.contains(game.getPlayers().get(current)) || gone.contains(game.getPlayers().get(current)))
                throw bad("it is not clear whose turn it is");
            int sixes = Integer.parseInt(need(p, "sixes"));
            if (sixes < 0 || sixes > 2) throw bad("the number of 6s in a row is " + sixes);
            long seconds = Long.parseLong(need(p, "playedSeconds"));
            if (seconds < 0) throw bad("the game time is negative");

            restoreSquares(game.getBoard(), p.getProperty("squares", ""));
            String used = p.getProperty("usedQuestions", "");
            if (bank != null && !used.isBlank()) {
                Set<Integer> ids = new HashSet<>();
                for (String s : used.split(",")) ids.add(Integer.parseInt(s.trim()));
                bank.restoreUsed(ids);
            }
            String[] rounds = p.getProperty("rounds", "0,0").split(",");
            game.restoreRounds(Integer.parseInt(rounds[0].trim()), Integer.parseInt(rounds[1].trim()), gone);
            game.restore(current, sixes, Boolean.parseBoolean(need(p, "ultraBoost")), finished, Duration.ofSeconds(seconds));
            return game;
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            // NumberFormatException is an IllegalArgumentException too.
            throw new IOException("The saved game is damaged: " + (e.getMessage() == null ? e : e.getMessage()), e);
        }
    }

    /** The special squares of the saved game replace the ones the new board placed at random. */
    private static void restoreSquares(Board board, String text) {
        for (Route r : board.getRoutes())
            for (Square s : r.getSquares()) if (isRandom(s.getType())) s.setType(SquareType.NORMAL);
        Map<SquareType, Integer> counts = new EnumMap<>(SquareType.class);
        if (!text.isBlank()) {
            for (String item : text.split(";")) {
                String[] f = item.split(":");
                if (f.length < 3) throw bad("a special square is written wrongly");
                Square s = board.getRoute(Integer.parseInt(f[0])).getSquare(Integer.parseInt(f[1]));
                SquareType type = SquareType.valueOf(f[2]);
                if (!isRandom(type) || s.getType() != SquareType.NORMAL) throw bad("two special squares are in one place");
                s.setType(type);
                if (type == SquareType.QUESTION) {
                    if (f.length < 4) throw bad("a question square has no level");
                    s.setQuestionLevel(Difficulty.valueOf(f[3]));
                }
                counts.merge(type, 1, Integer::sum);
            }
        }
        Difficulty d = board.getDifficulty();
        if (counts.getOrDefault(SquareType.PROTECTION, 0) != d.getProtectionSquares()
                || counts.getOrDefault(SquareType.QUESTION, 0) != d.getQuestionSquares()
                || counts.getOrDefault(SquareType.SURPRISE, 0) != d.getSurpriseSquares())
            throw bad("the special squares do not match the " + d.csvName() + " level");
    }

    /** Protection, Question and Surprise squares are placed at random; Start and Arrow squares are fixed. */
    private static boolean isRandom(SquareType t) {
        return t == SquareType.PROTECTION || t == SquareType.QUESTION || t == SquareType.SURPRISE;
    }

    private Properties read() throws IOException {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IllegalArgumentException e) {
            throw new IOException("The saved game is damaged: " + e.getMessage(), e);
        }
        return p;
    }

    private static String need(Properties p, String key) {
        String v = p.getProperty(key);
        if (v == null || v.isBlank()) throw bad(key + " is missing");
        return v.trim();
    }

    private static IllegalArgumentException bad(String why) { return new IllegalArgumentException(why); }
}
