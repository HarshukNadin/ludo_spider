package Model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * The question bank. In the game it is kept in the question database, data/questions.db (CR-22).
 * The old CSV file, data/questions.csv, is read once to fill an empty database.
 */
public class QuestionBank {
    public static final String HEADER = "id,difficulty,topic,question,answer1,answer2,answer3,answer4,correct";

    private final Path file;
    private final QuestionDatabase database;
    private final List<Question> questions = new ArrayList<>();
    private final Set<Integer> usedThisGame = new HashSet<>();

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
            questions.clear();
            questions.addAll(all);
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

    /** Forgets which questions were asked, for a new game (FR-4.07). */
    public void resetUsed() { usedThisGame.clear(); }

    // Admin operations (SRS Feature 6). Access control is handled by the controller.
    // With a database, the change is saved first and the bank in memory changes only if the
    // save worked, so a failed save leaves both unchanged (FR-6.08).

    /** @return a free id for a new question */
    public int nextId() { return questions.stream().mapToInt(Question::getId).max().orElse(0) + 1; }

    /**
     * @param q a new question
     * @throws IOException if the database cannot save it
     */
    public void add(Question q) throws IOException {
        if (database != null) database.insert(q);
        questions.add(q);
    }

    /**
     * Replaces the question that has the same id.
     *
     * @param q the changed question
     * @throws IllegalArgumentException if no question has that id
     * @throws IOException if the database cannot save it
     */
    public void update(Question q) throws IOException {
        for (int i = 0; i < questions.size(); i++) {
            if (questions.get(i).getId() == q.getId()) {
                if (database != null) database.update(q);
                questions.set(i, q);
                return;
            }
        }
        throw new IllegalArgumentException("No question with id " + q.getId());
    }

    /**
     * @param id the question to remove
     * @return true if a question was removed
     * @throws IOException if the database cannot delete it
     */
    public boolean delete(int id) throws IOException {
        if (questions.stream().noneMatch(q -> q.getId() == id)) return false;
        if (database != null) database.delete(id);
        return questions.removeIf(q -> q.getId() == id);
    }
}
