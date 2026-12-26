package Model;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The question bank in an embedded SQLite database file, data/questions.db (CR-22, EI-SW-3).
 * There is no database server: the database is one file next to the history file (DC-4).
 * <p>
 * Every change is one transaction. If saving fails, the database keeps the bank it had before
 * and the caller gets an {@link IOException} (FR-6.08).
 */
public class QuestionDatabase {
    private static final String CREATE = "CREATE TABLE IF NOT EXISTS questions ("
            + "id INTEGER PRIMARY KEY, "
            + "difficulty TEXT NOT NULL CHECK (difficulty IN ('EASY','MEDIUM','HARD')), "
            + "topic TEXT NOT NULL, "
            + "text TEXT NOT NULL UNIQUE, "
            + "answer1 TEXT NOT NULL, answer2 TEXT NOT NULL, answer3 TEXT NOT NULL, answer4 TEXT NOT NULL, "
            + "correct INTEGER NOT NULL CHECK (correct BETWEEN 1 AND 4))";
    /** How each question did in games (FR-6.14, CR-34); one row per question that was asked at least once. */
    private static final String CREATE_STATS = "CREATE TABLE IF NOT EXISTS question_stats ("
            + "id INTEGER PRIMARY KEY, "
            + "asked INTEGER NOT NULL CHECK (asked >= 0), "
            + "correct INTEGER NOT NULL CHECK (correct BETWEEN 0 AND asked))";
    private static final String RECORD = "INSERT INTO question_stats (id, asked, correct) VALUES (?, 1, ?) "
            + "ON CONFLICT(id) DO UPDATE SET asked = asked + 1, correct = correct + excluded.correct";
    private static final String INSERT = "INSERT INTO questions "
            + "(id, difficulty, topic, text, answer1, answer2, answer3, answer4, correct) VALUES (?,?,?,?,?,?,?,?,?)";
    private static final String UPDATE = "UPDATE questions SET difficulty=?, topic=?, text=?, "
            + "answer1=?, answer2=?, answer3=?, answer4=?, correct=? WHERE id=?";

    private final Path file;

    /**
     * Opens the database file and creates the questions and statistics tables when they are not there yet.
     * A database made by an older version simply gets the new statistics table.
     *
     * @param file the database file, data/questions.db
     * @throws IOException if the database cannot be opened
     */
    public QuestionDatabase(Path file) throws IOException {
        this.file = file;
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.executeUpdate(CREATE);
            s.executeUpdate(CREATE_STATS);
        } catch (SQLException e) {
            throw new IOException("Could not open the question database: " + e.getMessage(), e);
        }
    }

    /** @return the database file */
    public Path getFile() { return file; }

    private Connection connect() throws SQLException {
        try {
            // Load the SQLite driver by name; some class loaders (the test runner) do not find it by itself.
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("The SQLite driver (lib/sqlite-jdbc) is missing.", e);
        }
        return DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
    }

    /**
     * @return every question, in id order
     * @throws IOException if the database cannot be read
     */
    public List<Question> loadAll() throws IOException {
        List<Question> out = new ArrayList<>();
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT * FROM questions ORDER BY id")) {
            while (r.next()) {
                out.add(new Question(r.getInt("id"), Difficulty.valueOf(r.getString("difficulty")),
                        r.getString("topic"), r.getString("text"),
                        List.of(r.getString("answer1"), r.getString("answer2"), r.getString("answer3"), r.getString("answer4")),
                        r.getInt("correct")));
            }
        } catch (SQLException | IllegalArgumentException e) {
            throw new IOException("Could not read the question database: " + e.getMessage(), e);
        }
        return out;
    }

    /**
     * @return how many questions the database holds
     * @throws IOException if the database cannot be read
     */
    public int count() throws IOException {
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT COUNT(*) FROM questions")) {
            return r.getInt(1);
        } catch (SQLException e) {
            throw new IOException("Could not read the question database: " + e.getMessage(), e);
        }
    }

    /**
     * Copies the questions of the old CSV file into an empty database, all in one transaction:
     * either every question is copied or none is.
     *
     * @param questions the questions read from questions.csv
     * @throws IOException if the database already holds questions or the copy fails
     */
    public void importAll(List<Question> questions) throws IOException {
        if (count() > 0) throw new IOException("The question database is not empty.");
        inTransaction(c -> {
            try (PreparedStatement p = c.prepareStatement(INSERT)) {
                for (Question q : questions) {
                    fillInsert(p, q);
                    p.addBatch();
                }
                p.executeBatch();
            }
        });
    }

    /**
     * Saves a new question.
     *
     * @param q the question; its id must be free
     * @throws IOException if it cannot be saved, for example because the id or the text is taken
     */
    public void insert(Question q) throws IOException {
        inTransaction(c -> {
            try (PreparedStatement p = c.prepareStatement(INSERT)) {
                fillInsert(p, q);
                p.executeUpdate();
            }
        });
    }

    /**
     * Saves a changed question.
     *
     * @param q the question, with the id of the one it replaces
     * @throws IOException if there is no question with that id or it cannot be saved
     */
    public void update(Question q) throws IOException {
        inTransaction(c -> {
            try (PreparedStatement p = c.prepareStatement(UPDATE)) {
                p.setString(1, q.getDifficulty().name());
                p.setString(2, q.getTopic());
                p.setString(3, q.getText());
                for (int i = 0; i < 4; i++) p.setString(4 + i, q.getAnswers().get(i));
                p.setInt(8, q.getCorrectAnswer());
                p.setInt(9, q.getId());
                if (p.executeUpdate() != 1) throw new SQLException("No question with id " + q.getId());
            }
        });
    }

    /**
     * Deletes a question.
     *
     * @param id the question's id
     * @throws IOException if there is no question with that id or it cannot be deleted
     */
    public void delete(int id) throws IOException {
        inTransaction(c -> {
            try (PreparedStatement p = c.prepareStatement("DELETE FROM questions WHERE id=?")) {
                p.setInt(1, id);
                if (p.executeUpdate() != 1) throw new SQLException("No question with id " + id);
            }
            // Its statistics go with it, in the same transaction.
            try (PreparedStatement p = c.prepareStatement("DELETE FROM question_stats WHERE id=?")) {
                p.setInt(1, id);
                p.executeUpdate();
            }
        });
    }

    /**
     * @return the statistics of every question that was asked at least once, by question id (FR-6.14)
     * @throws IOException if the database cannot be read
     */
    public Map<Integer, QuestionStats> loadStats() throws IOException {
        Map<Integer, QuestionStats> out = new HashMap<>();
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT id, asked, correct FROM question_stats")) {
            while (r.next()) out.put(r.getInt("id"), new QuestionStats(r.getInt("asked"), r.getInt("correct")));
        } catch (SQLException | IllegalArgumentException e) {
            throw new IOException("Could not read the question statistics: " + e.getMessage(), e);
        }
        return out;
    }

    /**
     * Counts one answer to a question (FR-6.14).
     *
     * @param id    the question
     * @param right true if it was answered correctly
     * @throws IOException if it cannot be saved
     */
    public void recordAnswer(int id, boolean right) throws IOException {
        inTransaction(c -> {
            try (PreparedStatement p = c.prepareStatement(RECORD)) {
                p.setInt(1, id);
                p.setInt(2, right ? 1 : 0);
                p.executeUpdate();
            }
        });
    }

    private static void fillInsert(PreparedStatement p, Question q) throws SQLException {
        p.setInt(1, q.getId());
        p.setString(2, q.getDifficulty().name());
        p.setString(3, q.getTopic());
        p.setString(4, q.getText());
        for (int i = 0; i < 4; i++) p.setString(5 + i, q.getAnswers().get(i));
        p.setInt(9, q.getCorrectAnswer());
    }

    /** Work to do inside one transaction. */
    private interface Work { void run(Connection c) throws SQLException; }

    /** Runs the work as one transaction and rolls it back if anything fails (FR-6.08). */
    private void inTransaction(Work work) throws IOException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                work.run(c);
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IOException("Could not save the question: " + e.getMessage(), e);
        }
    }
}
