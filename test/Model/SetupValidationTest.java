package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class SetupValidationTest {
    private static final List<PlayerColor> FOUR_COLORS = List.of(PlayerColor.values());

    private static SetupValidation check(String... names) {
        return new SetupValidation(names.length, Difficulty.EASY, Arrays.asList(names), FOUR_COLORS);
    }

    @Test
    void validFormPasses() {
        assertTrue(check("Nadin", "David", "Bothyna", "Mahmoud").isValid());
    }

    @Test
    void nameLengthBoundaries() {
        assertNotNull(check("", "David").getNameError(0), "0 characters");
        assertNull(check("N", "David").getNameError(0), "1 character");
        assertNull(check("a".repeat(15), "David").getNameError(0), "15 characters");
        assertEquals("This name has 16 characters. Use 15 or fewer.", check("a".repeat(16), "David").getNameError(0));
    }

    @Test
    void spacesAroundTheNameDontCount() {
        assertNull(check("  Nadin  ", "David").getNameError(0));
        assertNotNull(check("   ", "David").getNameError(0));
    }

    @Test
    void onlyLettersDigitsSpaceDashUnderscore() {
        assertNull(check("נדין", "David_2", "Bo-thyna", "Mah moud").getNameError(0));
        assertTrue(check("נדין", "David_2", "Bo-thyna", "Mah moud").isValid());
        assertEquals("Use letters, digits, spaces, - or _ only.", check("Nadin!", "David").getNameError(0));
        assertNotNull(check("Nadin", "a,b").getNameError(1), "a comma would break the CSV");
    }

    @Test
    void sameNameTwiceIsRejectedIgnoringCase() {
        SetupValidation v = check("Nadin", "nadin");
        assertNull(v.getNameError(0));
        assertNotNull(v.getNameError(1));
        assertFalse(v.isValid());
    }

    @Test
    void colorsMustBeDifferent() {
        SetupValidation v = new SetupValidation(3, Difficulty.EASY, List.of("A", "B", "C"),
                Arrays.asList(PlayerColor.RED, PlayerColor.GREEN, PlayerColor.RED));
        assertNull(v.getColorError(0));
        assertEquals("Player 1 has this color. Pick another one.", v.getColorError(2));
        assertFalse(v.isValid());
    }

    @Test
    void missingChoicesHaveMessages() {
        SetupValidation v = new SetupValidation(null, null, List.of(), List.of());
        assertNotNull(v.getPlayerCountError());
        assertNotNull(v.getDifficultyError());
        assertFalse(v.isValid());
        SetupValidation noColor = new SetupValidation(2, Difficulty.HARD, List.of("A", "B"), Arrays.asList(PlayerColor.RED, null));
        assertEquals("Pick a color.", noColor.getColorError(1));
    }

    @Test
    void unusedRowsAreIgnored() {
        SetupValidation v = new SetupValidation(2, Difficulty.MEDIUM, Arrays.asList("A", "B", "", null),
                Arrays.asList(PlayerColor.RED, PlayerColor.BLUE, PlayerColor.RED, null));
        assertTrue(v.isValid());
    }

    @Test
    void lettersWithVowelMarksAreLettersToo() {
        for (String name : List.of("\u0645\u062d\u0645\u0651\u062f", "\u05e0\u05b8\u05d3\u05b4\u05d9\u05df", "\u092a\u094d\u0930\u093f\u092f\u093e"))
            assertNull(check(name, "David").getNameError(0), name);
        assertNotNull(check("\u0301", "David").getNameError(0), "a mark without a letter");
    }

    @Test
    void aFractionIsNotADigitAndEmojiAreNotLetters() {
        assertNotNull(check("\u00bd", "David").getNameError(0));
        assertNotNull(check("Dana \ud83d\udd77", "David").getNameError(0));
        assertNull(check("\u0661\u0662", "David").getNameError(0), "Arabic digits are digits");
    }

    @Test
    void theSameLetterTypedInTwoWaysIsTheSameName() {
        assertNotNull(check("Jos\u00e9", "Jose\u0301").getNameError(1));
        assertEquals("Jos\u00e9", new Player("Jose\u0301", PlayerColor.RED).getName());
    }

    @Test
    void aRareLetterCountsAsOneCharacter() {
        String letter = "\ud801\udc00";
        assertNull(check(letter.repeat(15), "David").getNameError(0));
        assertNotNull(check(letter.repeat(16), "David").getNameError(0));
        assertEquals(15, Player.nameLength(new Player(letter.repeat(15), PlayerColor.RED).getName()));
    }
}
