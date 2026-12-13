package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The question rules of FR-6.06. */
class QuestionRulesTest {
    private static final List<Question> BANK = List.of(
            new Question(1, Difficulty.EASY, "Testing", "What does a unit test check?", List.of("a", "b", "c", "d"), 1));
    private static final List<String> GOOD = List.of("Waterfall", "Scrum", "Spiral", "Kanban");

    private static List<String> check(String text, List<String> answers, int correct) {
        return QuestionRules.check(2, Difficulty.MEDIUM, "Process", text, answers, correct, BANK);
    }

    @Test
    void validQuestionHasNoProblems() {
        assertEquals(List.of(), check("Which method works in fixed sprints?", GOOD, 2));
    }

    @ParameterizedTest(name = "text of {0} characters -> {1} problems")
    @CsvSource({"1,0", "300,0", "301,1"})
    void textLengthLimitIs300(int length, int problems) {
        assertEquals(problems, check("x".repeat(length), GOOD, 1).size());
    }

    @Test
    void emptyTextIsRejected() {
        assertEquals(List.of("Write the question."), check("   ", GOOD, 1));
    }

    @ParameterizedTest(name = "answer of {0} characters -> {1} problems")
    @CsvSource({"100,0", "101,1"})
    void answerLengthLimitIs100(int length, int problems) {
        assertEquals(problems, check("Long answers?", List.of("y".repeat(length), "b", "c", "d"), 1).size());
    }

    @Test
    void emptyAnswerIsNamedByLetter() {
        assertEquals(List.of("Answer C is empty."), check("Empty answer?", List.of("a", "b", " ", "d"), 1));
    }

    @Test
    void duplicateAnswersAreRejectedIgnoringCapitals() {
        assertEquals(List.of("Answers A and D are the same."), check("Twice?", List.of("Scrum", "b", "c", " scrum "), 1));
    }

    @ParameterizedTest(name = "correct answer {0}")
    @CsvSource({"0", "5"})
    void correctAnswerMustBe1To4(int correct) {
        assertEquals(List.of("Choose the correct answer, A to D."), check("Which one?", GOOD, correct));
    }

    @Test
    void missingDifficultyIsRejected() {
        assertEquals(List.of("Choose a difficulty."),
                QuestionRules.check(2, null, "Process", "No level?", GOOD, 1, BANK));
    }

    @Test
    void sameTextAsAnotherQuestionIsRejected() {
        assertEquals(List.of("Question 1 already has this text."), check("what does a UNIT test check? ", GOOD, 1));
    }

    @Test
    void editingAQuestionDoesNotClashWithItself() {
        assertEquals(List.of(), QuestionRules.check(1, Difficulty.EASY, "Testing", "What does a unit test check?",
                GOOD, 1, BANK));
    }

    @Test
    void everyProblemIsListed() {
        assertEquals(3, QuestionRules.check(2, null, "", "", GOOD, 1, BANK).size());
    }
}
