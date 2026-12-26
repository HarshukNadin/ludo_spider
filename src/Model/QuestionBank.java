package Model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The question bank. In the game it is kept in the question database, data/questions.db (CR-22).
 * The old CSV file, data/questions.csv, is read once to fill an empty database.
 */
public class QuestionBank {
    public static final String HEADER = "id,difficulty,topic,question,answer1,answer2,answer3,answer4,correct";

    private final Path file;
    private final QuestionDatabase database;
    private final List<Question> questions = new ArrayList<>();
    private static final Logger LOG = Logger.getLogger(QuestionBank.class.getName());
    private final Set<Integer> usedThisGame = new HashSet<>();
    /** How each question did in games (FR-6.14); questions never asked are not in it. */
    private final Map<Integer, QuestionStats> stats = new HashMap<>();
    private QuestionLog log;

    /** @param file a questions CSV file; changes stay in memory until {@link #save} */
    public QuestionBank(Path file) {
        this.file = file;
        this.database = null;
    }

    /** @param database the question database; every change is saved there first (FR-6.08) */
    public QuestionBank(QuestionDatabase database) {
        this.file = null;
        this.database = database;
    }

    /**
     * Opens the question database in the data folder. When the database is new and empty, the
     * questions of data/questions.csv are copied into it once.
     *
     * @param dataDir the data folder
     * @return the bank, loaded
     * @throws IOException if the database cannot be opened, filled or read
     */
    public static QuestionBank openDatabase(Path dataDir) throws IOException {
        QuestionDatabase db = new QuestionDatabase(dataDir.resolve("questions.db"));
        Path csv = dataDir.resolve("questions.csv");
        if (db.count() == 0 && Files.exists(csv)) {
            QuestionBank old = new QuestionBank(csv);
            old.load();
            db.importAll(old.getAll());
        }
        QuestionBank bank = new QuestionBank(db);
        bank.load();
        bank.setLog(new QuestionLog(dataDir.resolve("question_log.csv")));
        return bank;
    }

    /**
     * Reads all questions from the database or the file; a missing file gives an empty bank.
     *
     * @throws IOException if they cannot be read
     */
    public void load() throws IOException {
        if (database != null) {
            List<Question> all = database.loadAll();
            Map<Integer, QuestionStats> saved = database.loadStats();
            questions.clear();
            questions.addAll(all);
            stats.clear();
            stats.putAll(saved);
            return;
        }
        questions.clear();
        if (!Files.exists(file)) return;
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).isBlank()) continue;
            List<String> f = CsvUtil.parseLine(lines.get(i));
            questions.add(new Question(Integer.parseInt(f.get(0).trim()), Difficulty.fromCsv(f.get(1)), f.get(2), f.get(3),
                    List.of(f.get(4), f.get(5), f.get(6), f.get(7)), Integer.parseInt(f.get(8).trim())));
        }
    }

    /**
     * Writes all questions back to the CSV file. A bank in the database saves each change at once.
     *
     * @throws IOException if the file cannot be written
     */
    public void save() throws IOException {
        if (database != null) return;
        List<String> lines = new ArrayList<>();
        lines.add(HEADER);
        for (Question q : questions) {
            List<String> f = new ArrayList<>(List.of(String.valueOf(q.getId()), q.getDifficulty().name(), q.getTopic(), q.getText()));
            f.addAll(q.getAnswers());
            f.add(String.valueOf(q.getCorrectAnswer()));
            lines.add(CsvUtil.join(f));
        }
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    /** @return every question, read only */
    public List<Question> getAll() { return Collections.unmodifiableList(questions); }

    /** Picks a random question of the given level, preferring ones not yet asked in this game. */
    public Optional<Question> randomQuestion(Difficulty level, Random random) {
        List<Question> pool = questions.stream().filter(q -> q.getDifficulty() == level && !usedThisGame.contains(q.getId())).toList();
        if (pool.isEmpty()) {
            // Every question of this level was asked: start a new round of this level only (FR-4.07).
            pool = questions.stream().filter(q -> q.getDifficulty() == level).toList();
            pool.forEach(q -> usedThisGame.remove(q.getId()));
        }
        if (pool.isEmpty()) return Optional.empty();
        Question q = pool.get(random.nextInt(pool.size()));
        usedThisGame.add(q.getId());
        return Optional.of(q);
    }

    /**
     * @param id a question id
     * @return how that question did in games so far; {@link QuestionStats#NONE} if it was never asked (FR-6.14)
     */
    public QuestionStats statsOf(int id) { return stats.getOrDefault(id, QuestionStats.NONE); }

    /**
     * Counts one answer to a question (FR-6.14, CR-34). The count is saved in the database. If that fails,
     * the game goes on: the count is kept until the application closes and the problem is written to the log.
     *
     * @param id    the question that was answered
     * @param right true if the answer was right; false also when the time ran out (FR-4.10)
     */
    public void recordAnswer(int id, boolean right) {
        stats.put(id, statsOf(id).plus(right));
        if (database == null) return;
        try {
            database.recordAnswer(id, right);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "The answer to question " + id + " could not be counted in the database", e);
        }
    }

    /** Forgets which questions were asked, for a new game (FR-4.07). */
    public void resetUsed() { usedThisGame.clear(); }

    /** @return the IDs asked in this game so far, so a saved game can keep them (FR-5.15) */
    Set<Integer> getUsed() { return Set.copyOf(usedThisGame); }

    /**
     * Marks questions as already asked, when a saved game is resumed (FR-5.15, FR-4.07).
     *
     * @param ids question IDs; IDs no longer in the bank are ignored
     */
    void restoreUsed(java.util.Collection<Integer> ids) {
        usedThisGame.clear();
        for (Question q : questions) if (ids.contains(q.getId())) usedThisGame.add(q.getId());
    }

    // Admin operations (SRS Feature 6). Access control is handled by the controller.
    // Each change is checked first (FR-6.06, FR-6.07). With a database, it is then saved, and the
    // bank in memory changes only if the save worked, so a failed save leaves both unchanged
    // (FR-6.08). Last, the change is written to the change log (FR-6.10).

    /**
     * @param log the change log that every add, edit and delete is written to, or null for none
     */
    public void setLog(QuestionLog log) { this.log = log; }

    /** @return a free id for a new question */
    public int nextId() { return questions.stream().mapToInt(Question::getId).max().orElse(0) + 1; }

    /**
     * @param level a difficulty level
     * @return how many questions the bank has on that level
     */
    public int count(Difficulty level) { return (int) questions.stream().filter(q -> q.getDifficulty() == level).count(); }

    /**
     * @param q     a new question
     * @param admin the administrator adding it, for the change log
     * @throws IllegalArgumentException if the question breaks a rule of FR-6.06; the message lists every problem
     * @throws IOException if the database cannot save it or the log cannot be written
     */
    public void add(Question q, String admin) throws IOException {
        mustBeValid(q);
        if (database != null) database.insert(q);
        questions.add(q);
        logChange(admin, QuestionLog.Action.ADD, null, q);
    }

    /**
     * Replaces the question that has the same id.
     *
     * @param q     the changed question
     * @param admin the administrator editing it, for the change log
     * @throws IllegalArgumentException if no question has that id, or the question breaks a rule of FR-6.06
     * @throws IllegalStateException if it moves the last {@value QuestionRules#MIN_PER_LEVEL} questions of a level away
     * @throws IOException if the database cannot save it or the log cannot be written
     */
    public void update(Question q, String admin) throws IOException {
        for (int i = 0; i < questions.size(); i++) {
            Question old = questions.get(i);
            if (old.getId() != q.getId()) continue;
            mustBeValid(q);
            if (old.getDifficulty() != q.getDifficulty()) mustKeepMinimum(old.getDifficulty());
            if (database != null) database.update(q);
            questions.set(i, q);
            logChange(admin, QuestionLog.Action.EDIT, old, q);
            return;
        }
        throw new IllegalArgumentException("No question with id " + q.getId());
    }

    /**
     * @param id    the question to remove
     * @param admin the administrator deleting it, for the change log
     * @return true if a question was removed, false if there was none with that id
     * @throws IllegalStateException if its level would drop below {@value QuestionRules#MIN_PER_LEVEL} questions (FR-6.07)
     * @throws IOException if the database cannot delete it or the log cannot be written
     */
    public boolean delete(int id, String admin) throws IOException {
        Optional<Question> old = questions.stream().filter(q -> q.getId() == id).findFirst();
        if (old.isEmpty()) return false;
        mustKeepMinimum(old.get().getDifficulty());
        if (database != null) database.delete(id);
        questions.removeIf(q -> q.getId() == id);
        stats.remove(id);
        logChange(admin, QuestionLog.Action.DELETE, old.get(), null);
        return true;
    }

    private void mustBeValid(Question q) {
        List<String> problems = QuestionRules.check(q, questions);
        if (!problems.isEmpty()) throw new IllegalArgumentException(String.join("\n", problems));
    }

    private void mustKeepMinimum(Difficulty level) {
        int n = count(level);
        if (n <= QuestionRules.MIN_PER_LEVEL)
            throw new IllegalStateException("Each level needs at least " + QuestionRules.MIN_PER_LEVEL + " questions, and "
                    + level.csvName() + " has " + n + ". Add another " + level.csvName() + " question first.");
    }

    private void logChange(String admin, QuestionLog.Action action, Question before, Question after) throws IOException {
        if (log == null) return;
        try {
            log.write(admin, action, before, after);
        } catch (IOException e) {
            throw new IOException("The change was saved, but the change log could not be written: " + e.getMessage(), e);
        }
    }
}
