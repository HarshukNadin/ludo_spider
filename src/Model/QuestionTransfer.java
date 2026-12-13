package Model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Exports the question bank to a CSV file and imports questions from one (FR-6.13, CR-28).
 * The file has the same columns as {@code data/questions.csv}, so it opens in Excel and can be
 * moved between computers.
 */
public final class QuestionTransfer {
    private QuestionTransfer() {}

    /**
     * What an import did.
     *
     * @param added   how many questions were added
     * @param skipped one line per row that was not added, for example "Line 4: Write the question."
     */
    public record ImportResult(int added, List<String> skipped) {}

    /**
     * Writes the questions to a CSV file, replacing it if it exists.
     *
     * @param file      the file to write
     * @param questions the questions to write, in this order
     * @return how many questions were written
     * @throws IOException if the file cannot be written
     */
    public static int export(Path file, List<Question> questions) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(QuestionBank.HEADER);
        for (Question q : questions) {
            List<String> f = new ArrayList<>(List.of(String.valueOf(q.getId()), q.getDifficulty().name(), q.getTopic(), q.getText()));
            f.addAll(q.getAnswers());
            f.add(String.valueOf(q.getCorrectAnswer()));
            lines.add(CsvUtil.join(f));
        }
        Files.write(file, lines, StandardCharsets.UTF_8);
        return questions.size();
    }

    /**
     * Adds every valid row of a CSV file to the bank, as a new question with the next free id.
     * The id column of the file is not used, so importing never replaces a question. A row is
     * skipped, with the reason, when it cannot be read or breaks a rule of FR-6.06; a question whose
     * text is already in the bank is skipped too, so importing the same file twice adds nothing.
     * The rows that are added go to the change log like any other new question (FR-6.10).
     *
     * @param file  the CSV file
     * @param bank  the question bank
     * @param admin the administrator importing, for the change log
     * @return how many were added and why the others were skipped
     * @throws IllegalArgumentException if the first line is not the questions header
     * @throws IOException if the file cannot be read, or the bank cannot save a question
     */
    public static ImportResult importInto(Path file, QuestionBank bank, String admin) throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        String header = lines.isEmpty() ? "" : lines.get(0).replace("﻿", "").strip();
        if (!header.equalsIgnoreCase(QuestionBank.HEADER))
            throw new IllegalArgumentException("This is not a questions file. Its first line has to be:\n" + QuestionBank.HEADER);
        int added = 0;
        List<String> skipped = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank()) continue;
            String where = "Line " + (i + 1) + ": ";
            Question q;
            try {
                q = parse(line, bank.nextId());
            } catch (IllegalArgumentException e) {
                skipped.add(where + e.getMessage());
                continue;
            }
            try {
                bank.add(q, admin);
                added++;
            } catch (IllegalArgumentException e) {
                skipped.add(where + e.getMessage().replace("\n", " "));
            }
        }
        return new ImportResult(added, skipped);
    }

    /**
     * @param line one CSV row
     * @param id   the id the new question gets
     * @return the question in the row; its rules are checked when it is added
     * @throws IllegalArgumentException if the row does not have 9 columns, the level is unknown, the correct answer is not 1 to 4, or a rule of FR-6.06 is broken
     */
    static Question parse(String line, int id) {
        List<String> f = CsvUtil.parseLine(line);
        if (f.size() != 9) throw new IllegalArgumentException("It has " + f.size() + " columns instead of 9.");
        Difficulty level;
        try {
            level = Difficulty.fromCsv(f.get(1));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("The level \"" + f.get(1).strip() + "\" is not easy, medium or hard.");
        }
        int correct;
        try {
            correct = Integer.parseInt(f.get(8).strip());
        } catch (NumberFormatException e) {
            correct = 0;
        }
        if (correct < 1 || correct > 4) throw new IllegalArgumentException("The correct answer has to be 1, 2, 3 or 4.");
        String topic = f.get(2).strip(), text = f.get(3).strip();
        List<String> answers = List.of(f.get(4).strip(), f.get(5).strip(), f.get(6).strip(), f.get(7).strip());
        // The same messages as the question form; a repeated text is found when it is added.
        List<String> problems = QuestionRules.check(id, level, topic, text, answers, correct, List.of());
        if (!problems.isEmpty()) throw new IllegalArgumentException(String.join(" ", problems));
        return new Question(id, level, topic, text, answers, correct);
    }
}
