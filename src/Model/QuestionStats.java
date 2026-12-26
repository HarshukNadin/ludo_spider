package Model;

/**
 * How one question did in games (FR-6.14, CR-34): how many times it was asked and how many
 * times it was answered correctly. A question that ran out of time counts as answered wrongly (FR-4.10).
 *
 * @param asked   times the question was asked in a game
 * @param correct times it was answered correctly, never more than asked
 */
public record QuestionStats(int asked, int correct) {
    /** A question that was never asked. */
    public static final QuestionStats NONE = new QuestionStats(0, 0);

    /**
     * @throws IllegalArgumentException if a count is negative or correct is more than asked
     */
    public QuestionStats {
        if (asked < 0 || correct < 0 || correct > asked) throw new IllegalArgumentException("Wrong question statistics: " + correct + " of " + asked);
    }

    /** @return the share answered correctly, 0 to 100 rounded to a whole number, or -1 if never asked */
    public int percentCorrect() { return asked == 0 ? -1 : Math.round(100f * correct / asked); }

    /**
     * @param right true if this answer was right
     * @return the counts with one more answer
     */
    public QuestionStats plus(boolean right) { return new QuestionStats(asked + 1, correct + (right ? 1 : 0)); }
}
