package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Exporting and importing questions (FR-6.13, CR-28). */
class QuestionTransferTest {
    @TempDir Path dir;
    QuestionBank bank;

    @BeforeEach
    void setUp() throws Exception {
        bank = new QuestionBank(dir.resolve("bank.csv"));
        for (Difficulty d : Difficulty.values())
            for (int i = 1; i <= 10; i++)
                bank.add(new Question(bank.nextId(), d, "Testing", d + " question " + i, List.of("a", "b", "c", "d"), 2), "setup");
    }

    private Path file(String... lines) throws Exception {
        List<String> all = new ArrayList<>(List.of(QuestionBank.HEADER));
        all.addAll(List.of(lines));
        Path f = dir.resolve("in.csv");
        Files.write(f, all);
        return f;
    }

    @Test
    void exportWritesTheHeaderAndEveryQuestion() throws Exception {
        Path out = dir.resolve("out.csv");
        assertEquals(30, QuestionTransfer.export(out, bank.getAll()));
        List<String> lines = Files.readAllLines(out);
        assertEquals(QuestionBank.HEADER, lines.get(0));
        assertEquals(31, lines.size());
        assertEquals("1,EASY,Testing,EASY question 1,a,b,c,d,2", lines.get(1));
    }

    @Test
    void importAddsValidRowsWithNewIds() throws Exception {
        QuestionTransfer.ImportResult r = QuestionTransfer.importInto(
                file("5,hard,Requirements,\"What does SRS stand for, in short?\",A,B,C,D,3"), bank, "Mahmoud");
        assertEquals(1, r.added());
        assertTrue(r.skipped().isEmpty());
        Question q = bank.getAll().get(30);
        assertEquals(31, q.getId(), "the id in the file is not used");
        assertEquals(Difficulty.HARD, q.getDifficulty());
        assertEquals("What does SRS stand for, in short?", q.getText());
        assertEquals(3, q.getCorrectAnswer());
    }

    @Test
    void badRowsAreSkippedWithTheLineAndTheReason() throws Exception {
        QuestionTransfer.ImportResult r = QuestionTransfer.importInto(file(
                "1,easy,Testing,Good one?,a,b,c,d,1",
                "2,extreme,Testing,Bad level?,a,b,c,d,1",
                "3,easy,Testing,,a,b,c,d,1",
                "4,easy,Testing,Wrong answer number?,a,b,c,d,7",
                "5,easy,Testing,Too few columns?,a,b,c",
                "6,easy,Testing,Same answers?,a,a,c,d,1"), bank, "Mahmoud");
        assertEquals(1, r.added());
        assertEquals(List.of(
                "Line 3: The level \"extreme\" is not easy, medium or hard.",
                "Line 4: Write the question.",
                "Line 5: The correct answer has to be 1, 2, 3 or 4.",
                "Line 6: It has 7 columns instead of 9.",
                "Line 7: Answers A and B are the same."), r.skipped());
    }

    @Test
    void importingTheSameFileTwiceAddsNothingTheSecondTime() throws Exception {
        Path f = file("1,medium,Testing,A brand new question?,a,b,c,d,4");
        assertEquals(1, QuestionTransfer.importInto(f, bank, "Mahmoud").added());
        QuestionTransfer.ImportResult again = QuestionTransfer.importInto(f, bank, "Mahmoud");
        assertEquals(0, again.added());
        assertTrue(again.skipped().get(0).startsWith("Line 2: Question 31 already has this text."), again.skipped().get(0));
    }

    @Test
    void exportThenImportIntoAnEmptyBankGivesTheSameQuestions() throws Exception {
        Path out = dir.resolve("out.csv");
        QuestionTransfer.export(out, bank.getAll());
        QuestionBank other = new QuestionBank(dir.resolve("other.csv"));
        assertEquals(30, QuestionTransfer.importInto(out, other, "Mahmoud").added());
        assertEquals(bank.getAll().stream().map(Question::getText).toList(), other.getAll().stream().map(Question::getText).toList());
    }

    @Test
    void aFileWithoutTheHeaderIsRefused() throws Exception {
        Path f = dir.resolve("other.csv");
        Files.writeString(f, "name,score\nDana,3\n");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> QuestionTransfer.importInto(f, bank, "Mahmoud"));
        assertTrue(e.getMessage().startsWith("This is not a questions file."));
        assertEquals(30, bank.getAll().size());
    }

    @Test
    void aHeaderWithAByteOrderMarkFromExcelIsAccepted() throws Exception {
        Path f = dir.resolve("excel.csv");
        Files.writeString(f, "﻿" + QuestionBank.HEADER + "\n1,easy,Testing,Saved from Excel?,a,b,c,d,2\n");
        assertEquals(1, QuestionTransfer.importInto(f, bank, "Mahmoud").added());
    }
}
