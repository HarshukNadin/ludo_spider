package Model;

import java.util.ArrayList;
import java.util.List;

/**
 * The rules a question has to meet before it is saved (FR-6.06), and the smallest number of
 * questions each level keeps (FR-6.07).
 */
public final class QuestionRules {
    /** Longest question text, in characters. */
    public static final int MAX_TEXT = 300;
    /** Longest answer, in characters. */
    public static final int MAX_ANSWER = 100;
    /** Each difficulty level keeps at least this many questions (FR-6.07). */
    public static final int MIN_PER_LEVEL = 10;

    private static final String LETTERS = "ABCD";

    private QuestionRules() {}

    /**
     * Checks a question as the administrator typed it.
     *
     * @param id         the question's id; another question with the same id is the one being edited
     * @param difficulty the level, or null if none was chosen
     * @param topic      the course topic
     * @param text       the question
     * @param answers    the four answers, A to D
     * @param correct    the number of the right answer, 1 to 4
     * @param bank       the questions already in the bank
     * @return every problem found, in the order of the form; empty if the question is valid
     */
    public static List<String> check(int id, Difficulty difficulty, String topic, String text, List<String> answers,
                                     int correct, List<Question> bank) {
        List<String> problems = new ArrayList<>();
        if (difficulty == null) problems.add("Choose a difficulty.");
        if (topic == null || topic.isBlank()) problems.add("Write the topic.");
        if (text == null || text.isBlank()) problems.add("Write the question.");
        else if (text.strip().length() > MAX_TEXT)
            problems.add("The question has " + text.strip().length() + " characters. The limit is " + MAX_TEXT + ".");
        if (answers == null || answers.size() != 4) {
            problems.add("A question needs exactly 4 answers.");
        } else {
            for (int i = 0; i < 4; i++) {
                String a = answers.get(i);
                if (a == null || a.isBlank()) problems.add("Answer " + LETTERS.charAt(i) + " is empty.");
                else if (a.strip().length() > MAX_ANSWER)
                    problems.add("Answer " + LETTERS.charAt(i) + " has " + a.strip().length() + " characters. The limit is " + MAX_ANSWER + ".");
            }
            for (int i = 0; i < 4; i++)
                for (int j = i + 1; j < 4; j++)
                    if (same(answers.get(i), answers.get(j)))
                        problems.add("Answers " + LETTERS.charAt(i) + " and " + LETTERS.charAt(j) + " are the same.");
        }
        if (correct < 1 || correct > 4) problems.add("Choose the correct answer, A to D.");
        if (text != null && !text.isBlank())
            for (Question q : bank)
                if (q.getId() != id && same(q.getText(), text)) {
                    problems.add("Question " + q.getId() + " already has this text.");
                    break;
                }
        return problems;
    }

    /**
     * @param q    a question
     * @param bank the questions already in the bank
     * @return every problem found; empty if the question is valid
     */
    public static List<String> check(Question q, List<Question> bank) {
        return check(q.getId(), q.getDifficulty(), q.getTopic(), q.getText(), q.getAnswers(), q.getCorrectAnswer(), bank);
    }

    /** Two texts are the same if they only differ in capitals or spaces at the ends. */
    private static boolean same(String a, String b) {
        return a != null && b != null && !a.isBlank() && a.strip().equalsIgnoreCase(b.strip());
    }
}
