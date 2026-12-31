package Model;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/**
 * What the people on this computer have learned (CR-54): the questions they still get wrong, right
 * answers by topic, and trophies. It is kept in its own file; the course files are not touched.
 */
public class Progress {
    /** A question leaves the practice after this many right answers in a row. */
    public static final int KNOWN_AFTER = 2;

    /** Something that can be reached, with how far it is. */
    public enum Trophy {
        FIRST_WEB("First web", "Finish a game", "games", 1),
        REGULAR("At home in the web", "Finish 10 games", "games", 10),
        VICTOR("Queen's favourite", "A person wins a game", "wins", 1),
        CHAMPION("Champion", "People win 5 games", "wins", 5),
        HUNTER("Hunter", "Send 10 spiders back to their castle", "caught", 10),
        STUDENT("Good student", "Answer 10 questions right", "right", 10),
        PROFESSOR("Professor", "Answer 50 questions right", "right", 50),
        MENDER("Web mender", "Learn 5 questions you got wrong", "learned", 5),
        WIDOW("Widow's bane", "Win against the Black Widow", "widow", 1),
        NIGHT("Long night", "Play a game of 30 minutes", "long", 1);

        private final String title, about, counter;
        private final int needed;

        Trophy(String title, String about, String counter, int needed) {
            this.title = title;
            this.about = about;
            this.counter = counter;
            this.needed = needed;
        }

        /** @return the name of the trophy */
        public String getTitle() { return title; }
        /** @return what has to be done */
        public String getAbout() { return about; }
        /** @return how often it has to be done */
        public int getNeeded() { return needed; }
    }

    private final Path file;
    private final Map<String, Integer> counters = new TreeMap<>();
    /** Right answers in a row since the mistake, by question id; the oldest mistake first. */
    private final Map<Integer, Integer> mistakes = new LinkedHashMap<>();

    /**
     * Reads the file. If there is none, or it cannot be read, everything starts from zero.
     *
     * @param file normally data/progress.txt
     */
    public Progress(Path file) {
        this.file = file;
        if (!Files.isRegularFile(file)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(r);
            for (String key : p.stringPropertyNames()) if (key.startsWith("count.")) counters.put(key.substring(6), Math.max(0, Integer.parseInt(p.getProperty(key))));
            for (String m : p.getProperty("mistakes", "").split(",")) if (!m.isBlank()) mistakes.put(Integer.parseInt(m.split(":")[0]), Integer.parseInt(m.split(":")[1]));
        } catch (IOException | IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
            counters.clear();
            mistakes.clear();
        }
    }

    private void save() throws IOException {
        Properties p = new Properties();
        counters.forEach((k, v) -> p.setProperty("count." + k, String.valueOf(v)));
        List<String> open = new ArrayList<>();
        mistakes.forEach((id, row) -> open.add(id + ":" + row));
        p.setProperty("mistakes", String.join(",", open));
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
            p.store(w, "Spider Ludo: practice and trophies");
        }
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private void count(String what, int by) { if (by > 0) counters.merge(what, by, Integer::sum); }

    /** @return how often something was counted, for example "games" */
    int get(String counter) { return counters.getOrDefault(counter, 0); }

    /**
     * Counts the answer of a person, in a game or in the practice.
     *
     * @param q     the question
     * @param right whether the answer was right
     * @throws IOException if the file cannot be written; the answer still counts until the game closes
     */
    public void answered(Question q, boolean right) throws IOException {
        count("topic." + q.getTopic() + ".all", 1);
        if (right) {
            count("right", 1);
            count("topic." + q.getTopic() + ".right", 1);
            Integer row = mistakes.get(q.getId());
            if (row != null && row + 1 >= KNOWN_AFTER) {
                mistakes.remove(q.getId());
                count("learned", 1);
            } else if (row != null) mistakes.put(q.getId(), row + 1);
        } else {
            mistakes.remove(q.getId());   // it goes to the end of the row
            mistakes.put(q.getId(), 0);
        }
        save();
    }

    /**
     * Counts a finished game in which at least one person played.
     *
     * @param c the game as it was written down
     * @throws IOException if the file cannot be written
     */
    public void finished(Chronicle c) throws IOException {
        List<Player> players = c.getGame().getPlayers();
        if (players.stream().allMatch(p -> p.getLevel() != null)) return;   // only watched
        count("games", 1);
        for (int i = 0; i < players.size(); i++) if (players.get(i).getLevel() == null) count("caught", c.caughtBy(i));
        List<Player> order = c.getGame().getFinishOrder();
        if (!order.isEmpty() && order.get(0).getLevel() == null) {
            count("wins", 1);
            if (players.stream().anyMatch(p -> p.getLevel() == ComputerLevel.WIDOW)) count("widow", 1);
        }
        if (c.getGame().getDuration().toMinutes() >= 30) count("long", 1);
        save();
    }

    /**
     * @param all every question there is now
     * @return the questions to practise: the ones answered wrong, the oldest first; deleted ones are left out
     */
    public List<Question> toPractise(List<Question> all) {
        List<Question> open = new ArrayList<>();
        for (int id : mistakes.keySet()) all.stream().filter(q -> q.getId() == id).findFirst().ifPresent(open::add);
        return open;
    }

    /**
     * One topic of the course.
     *
     * @param name  the topic
     * @param right how many answers were right
     * @param all   how many answers there were
     */
    public record Topic(String name, int right, int all) {
        /** @return the share of right answers, 0 to 1 */
        public double share() { return all == 0 ? 0 : (double) right / all; }
    }

    /** @return the topics with at least one answer, the weakest first */
    public List<Topic> topics() {
        List<Topic> list = new ArrayList<>();
        for (String k : counters.keySet())
            if (k.startsWith("topic.") && k.endsWith(".all")) {
                String name = k.substring(6, k.length() - 4);
                list.add(new Topic(name, get("topic." + name + ".right"), counters.get(k)));
            }
        list.sort(Comparator.comparingDouble(Topic::share).thenComparing(Topic::name));
        return list;
    }

    /**
     * @param t a trophy
     * @return how far it is, never more than needed
     */
    public int reached(Trophy t) { return Math.min(t.needed, get(t.counter)); }

    /**
     * @param t a trophy
     * @return true if it is won
     */
    public boolean has(Trophy t) { return get(t.counter) >= t.needed; }
}
