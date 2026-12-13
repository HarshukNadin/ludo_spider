package Model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * The change log of the question bank, data/question_log.csv (FR-6.10). Each added, edited or
 * deleted question is one line: date and time, administrator, action, question id, and the
 * question before and after the change. The file is UTF-8, so Hebrew text is kept.
 */
public class QuestionLog {
    public static final String HEADER = "time,administrator,action,question_id,before,after";
    public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    /** What was done to the question. */
    public enum Action { ADD, EDIT, DELETE }

    private final Path file;
    private final Clock clock;

    /** @param file the log file; it is created on the first change */
    public QuestionLog(Path file) { this(file, Clock.systemDefaultZone()); }

    /**
     * @param file  the log file
     * @param clock where the time of each change comes from; tests pass a fixed clock
     */
    public QuestionLog(Path file, Clock clock) {
        this.file = file;
        this.clock = clock;
    }

    /**
     * Adds one line to the log.
     *
     * @param admin  the administrator who made the change
     * @param action add, edit or delete
     * @param before the question before the change, or null when it was added
     * @param after  the question after the change, or null when it was deleted
     * @throws IOException if the log cannot be written
     */
    public void write(String admin, Action action, Question before, Question after) throws IOException {
        int id = (after != null ? after : before).getId();
        String line = CsvUtil.join(List.of(TIME.format(LocalDateTime.now(clock)), admin == null ? "" : admin,
                action.name(), String.valueOf(id), describe(before), describe(after))) + "\n";
        String text = Files.exists(file) && Files.size(file) > 0 ? line : HEADER + "\n" + line;
        Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /**
     * @return every line of the log after the header, oldest first; empty if nothing was changed yet
     * @throws IOException if the log cannot be read
     */
    public List<List<String>> read() throws IOException {
        List<List<String>> out = new ArrayList<>();
        if (!Files.exists(file)) return out;
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++)
            if (!lines.get(i).isBlank()) out.add(CsvUtil.parseLine(lines.get(i)));
        return out;
    }

    /**
     * @param q a question, or null
     * @return all its fields on one line, or "-" for null
     */
    public static String describe(Question q) {
        if (q == null) return "-";
        List<String> a = q.getAnswers();
        return q.getDifficulty() + " | " + q.getTopic() + " | " + q.getText() + " | A: " + a.get(0) + " | B: " + a.get(1)
                + " | C: " + a.get(2) + " | D: " + a.get(3) + " | correct: " + "ABCD".charAt(q.getCorrectAnswer() - 1);
    }
}
