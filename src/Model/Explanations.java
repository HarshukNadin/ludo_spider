package Model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Why an answer is right (CR-56), from data/explanations.csv. An explanation belongs to a question and its right answer,
 * so after the administrator changes one of them the old explanation is no longer shown.
 */
public final class Explanations {
    private final Map<String, String> why = new HashMap<>();

    /** @param file normally data/explanations.csv; without a readable file nothing is explained */
    public Explanations(Path file) {
        try {
            if (!Files.isRegularFile(file)) return;
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (String line : lines.subList(Math.min(1, lines.size()), lines.size())) {
                List<String> f = CsvUtil.parseLine(line);
                if (f.size() == 3) why.put(key(f.get(0), f.get(1)), f.get(2).strip());
            }
        } catch (IOException | IllegalArgumentException e) {
            why.clear();   // the game goes on without them
        }
    }

    private static String key(String question, String answer) { return question.strip() + "\n" + answer.strip(); }

    /**
     * @param q a question
     * @return one or two sentences, or an empty text if there is none for this question and answer
     */
    public String of(Question q) { return why.getOrDefault(key(q.getText(), q.getAnswers().get(q.getCorrectAnswer() - 1)), ""); }

    /** @return how many explanations there are */
    public int size() { return why.size(); }
}
