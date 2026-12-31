package Controller;

import java.io.IOException;
import java.util.List;
import java.util.Random;

import Model.Explanations;
import Model.Progress;
import Model.Question;
import Model.QuestionBank;
import View.PracticeView;

/** Chooses the questions of the practice and counts the answers (CR-54). */
public class PracticeController {
    private final PracticeView view;
    private final QuestionBank bank;
    private final Progress progress;
    private final Explanations explanations;
    private final Random random;
    private Question now;
    private boolean answered;

    /**
     * @param view     the practice screen
     * @param bank     all questions
     * @param progress what was learned until now
     * @param explanations why the answers are right
     * @param random   chooses between equally good questions
     */
    public PracticeController(PracticeView view, QuestionBank bank, Progress progress, Explanations explanations, Random random) {
        this.view = view;
        this.bank = bank;
        this.progress = progress;
        this.explanations = explanations;
        this.random = random;
        view.onAnswer(n -> answer(n));
        view.onNext(e -> next());
    }

    /** Starts with the first question. */
    public void open() {
        now = null;
        next();
        view.showProgress(progress);
    }

    /** The oldest mistake, but not the same question twice if there is another one; without mistakes the weakest topic. */
    private void next() {
        List<Question> open = progress.toPractise(bank.getAll());
        List<Question> from = open.isEmpty() ? weakest() : open.subList(0, 1);
        if (open.size() > 1 && open.get(0) == now) from = open.subList(1, 2);
        now = from.isEmpty() ? null : from.get(random.nextInt(from.size()));
        answered = false;
        view.ask(now, open.size());
    }

    private List<Question> weakest() {
        for (Progress.Topic t : progress.topics()) {
            List<Question> of = bank.getAll().stream().filter(q -> q.getTopic().equals(t.name()) && q != now).toList();
            if (!of.isEmpty()) return of;
        }
        return bank.getAll();
    }

    private void answer(int n) {
        if (now == null || answered) return;
        answered = true;
        view.showAnswer(now, n, explanations.of(now));
        try {
            progress.answered(now, now.isCorrect(n));
        } catch (IOException e) {
            view.showError("Your progress could not be saved: " + e.getMessage());
        }
        view.showProgress(progress);
    }

    /** @return the question on the screen, for tests */
    Question getQuestion() { return now; }
}
