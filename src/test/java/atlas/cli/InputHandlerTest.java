package atlas.cli;

import static org.junit.jupiter.api.Assertions.*;

import atlas.TimingConfig;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Scanner;
import org.junit.jupiter.api.Test;

class InputHandlerTest {
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

    private InputHandler input(String... lines) {
        return new InputHandler(new Scanner(lines.length == 0 ? "" : String.join("\n", lines) + "\n"), new PrintStream(bytes, true));
    }

    private long count(String message) {
        return bytes.toString().lines().filter(line -> line.contains(message)).count();
    }

    @Test void menuChoiceRecoversFromBadEntries() {
        assertEquals(2, input("", "x", "0", "5", "/cancel", " 2 ").menuChoice(4));
        assertEquals(5, count("Please choose 1-4."));
    }

    @Test void phaseCountRecoversFromInfeasibleValues() {
        assertEquals(3, input("", "two", "0", "1", "7", "3").phaseCount(TimingConfig.DEFAULT));
        assertEquals(2, count("whole number"));
        assertEquals(3, count("Please enter a number of phases from 2 to 6."));
    }

    @Test void phaseRangeMessageFollowsTheTimingConfiguration() {
        assertRange(new TimingConfig(90, 3.5, 10, 20), "from 4 to 6", 3, 4, 6, 7);
        assertRange(new TimingConfig(100, 0, 40, 60), "of exactly 2", 1, 2, 2, 3);
        assertRange(new TimingConfig(0.3, 0, 0.1, 0.1), "of exactly 3", 2, 3, 3, 4);
        assertRange(new TimingConfig(120, 0, 0, 50), "of at least 3", 2, 3, 1000, 0);
    }

    /** The message must name the same limits that TimingConfig.budget enforces. */
    private void assertRange(TimingConfig timing, String range, int below, int low, int high,
                             int above) {
        bytes.reset();
        assertEquals(low, input(Integer.toString(below), Integer.toString(low)).phaseCount(timing));
        assertEquals(1, count("Please enter a number of phases " + range + "."), bytes.toString());
        assertEquals(high, input(Integer.toString(high)).phaseCount(timing));
        assertThrows(IllegalArgumentException.class, () -> timing.budget(below));
        if (above > 0) assertThrows(IllegalArgumentException.class, () -> timing.budget(above));
    }

    @Test void saysWhenNoPhaseCountIsFeasible() {
        var timing = new TimingConfig(10, 0, 6, 8);
        assertThrows(InputHandler.Cancelled.class, () -> input("2", "/cancel").phaseCount(timing));
        assertEquals(1, count("No phase count is feasible with this timing configuration."));
    }

    @Test void emptyLabelTakesTheDefault() {
        assertEquals("Phase 2", input("").label("Phase 2", List.of()));
    }

    @Test void duplicateLabelsIgnoreCaseAndOuterSpace() {
        assertEquals("South", input(" north ", "South").label("Phase 2", List.of("North")));
        assertEquals(1, count("already used"));
    }

    @Test void duplicateGeneratedLabelIsPromptedAgain() {
        assertEquals("East", input("", "East").label("Phase 2", List.of("phase 2")));
        assertEquals(1, count("already used"));
    }

    @Test void queueLengthMustBeANonNegativeWholeNumber() {
        assertEquals(4, input("", "abc", "1.5", "99999999999", "-1", "4").nonNegativeInt("Queue: "));
        assertEquals(5, count("whole number, zero or greater"));
    }

    @Test void decimalMustBeFiniteAndNonNegative() {
        assertEquals(2.5, input("", "abc", "-1", "NaN", "Infinity", "1e999", "2.5")
                .nonNegativeDouble("Speed: "));
        assertEquals(6, count("finite number, zero or greater"));
    }

    @Test void negativeZeroBecomesZero() {
        assertEquals("0.0", Double.toString(input("-0").nonNegativeDouble("Score: ")));
    }

    @Test void blankOptionalDecimalMeansUnavailable() {
        assertEquals(OptionalDouble.empty(), input("  ").optionalNonNegativeDouble("Speed: "));
    }

    @Test void optionalDecimalStillRejectsInvalidValues() {
        assertEquals(OptionalDouble.of(0.0),
                input("abc", "-1", "NaN", "Infinity", "-0").optionalNonNegativeDouble("Speed: "));
        assertEquals(4, count("finite number, zero or greater"));
        assertThrows(InputHandler.Cancelled.class,
                () -> input("/cancel").optionalNonNegativeDouble("Speed: "));
        assertThrows(InputHandler.EndOfInput.class,
                () -> input().optionalNonNegativeDouble("Speed: "));
    }

    @Test void queueLengthIsLimitedToTheIntRange() {
        assertEquals(Integer.MAX_VALUE,
                input("2147483648", "2147483647").nonNegativeInt("Queue: "));
        assertEquals(1, count("whole number, zero or greater"));
    }

    @Test void cancelIsRecognisedAtEveryScenarioPrompt() {
        assertThrows(InputHandler.Cancelled.class,
                () -> input("/cancel").phaseCount(TimingConfig.DEFAULT));
        assertThrows(InputHandler.Cancelled.class,
                () -> input(" /CANCEL ").label("Phase 1", List.of()));
        assertThrows(InputHandler.Cancelled.class, () -> input("/cancel").nonNegativeInt("Q: "));
        assertThrows(InputHandler.Cancelled.class, () -> input("/cancel").nonNegativeDouble("S: "));
    }

    @Test void endOfInputIsSignalled() {
        assertThrows(InputHandler.EndOfInput.class, () -> input().menuChoice(4));
        assertThrows(InputHandler.EndOfInput.class, () -> input("bad").nonNegativeInt("Q: "));
    }
}
