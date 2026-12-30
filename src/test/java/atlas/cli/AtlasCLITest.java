package atlas.cli;

import static org.junit.jupiter.api.Assertions.*;

import atlas.ScoringConfig;
import atlas.TimingConfig;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import org.junit.jupiter.api.Test;

class AtlasCLITest {
    private String output;

    private int run(TimingConfig timing, String... lines) {
        String input = lines.length == 0 ? "" : String.join("\n", lines) + "\n";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int status = new AtlasCLI(new Scanner(input), new PrintStream(bytes, true), timing).run();
        output = bytes.toString();
        return status;
    }

    private int run(String... lines) {
        return run(TimingConfig.DEFAULT, lines);
    }

    private int run(ScoringConfig scoring, String... lines) {
        String input = String.join("\n", lines) + "\n";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int status = new AtlasCLI(new Scanner(input), new PrintStream(bytes, true),
                TimingConfig.DEFAULT, scoring).run();
        output = bytes.toString();
        return status;
    }

    private long count(String text) {
        return output.lines().filter(line -> line.contains(text)).count();
    }

    private void assertAllocation(String label, String score, String green) {
        assertRow(label, score, green);
    }

    private void assertTimeline(String label, String start, String greenEnd, String clearanceEnd) {
        assertRow(label, start, greenEnd, clearanceEnd);
    }

    /** Matches one whole table row, so values cannot be borrowed from another line. */
    private void assertRow(String... cells) {
        String row = String.join(" +", cells).replace(".", "\\.");
        assertTrue(output.lines().anyMatch(line -> line.matches(row)),
                () -> "No row " + String.join(" | ", cells) + " in:\n" + output);
    }

    @Test void trafficMode() {
        assertEquals(0, run("1", "4", "North", "97", "0", "East", "1", "0",
                "South", "1", "0", "West", "1", "0", "4"));
        assertTrue(output.matches("(?s).*North +145\\.50 +55\\.00.*"), output);
        assertTrue(output.contains("Total cycle duration: 120.00 s"), output);
    }

    @Test void nonZeroSpeedsReachTheDisplayedScores() {
        assertEquals(0, run("1", "2", "North", "10", "20", "East", "10", "40", "4"));
        assertAllocation("North", "12.50", "61.11");
        assertAllocation("East", "10.00", "48.89");
    }

    @Test void scoreMode() {
        assertEquals(0, run("2", "2", "North", "1", "East", "0", "4"));
        assertTrue(output.matches("(?s).*North +1\\.00 +80\\.00.*"), output);
        assertTrue(output.matches("(?s).*East +0\\.00 +30\\.00.*"), output);
    }

    @Test void invalidFieldsAreRetriedAlone() {
        assertEquals(0, run("9", "2", "7", "2", "North", "-1", "1", " north ", "East", "NaN", "1", "4"));
        assertEquals(1, count("Please choose 1-4."));
        assertEquals(1, count("Please enter a number of phases from 2 to 6."));
        assertEquals(1, count("already used"));
        assertEquals(2, count("finite number"));
        assertEquals(1, count("Total cycle duration"));
        assertAllocation("North", "1.00", "55.00");
        assertAllocation("East", "1.00", "55.00");
    }

    @Test void trafficFieldsRecoverAndUseTheAcceptedValues() {
        assertEquals(0, run("1", "2", "North", "many", "-1", "10", "fast", "-5", "NaN", "20",
                "East", "1.5", "10", "Infinity", "40", "4"));
        assertEquals(3, count("whole number, zero or greater"));
        assertEquals(4, count("finite number, zero or greater"));
        assertAllocation("North", "12.50", "61.11");
        assertAllocation("East", "10.00", "48.89");
        assertTimeline("North", "0.00", "61.11", "66.11");
        assertTimeline("East", "66.11", "115.00", "120.00");
    }

    @Test void cancelAtTheQueuePromptReturnsToAWorkingMenu() {
        assertCancelledThenRecovers("1", "2", "North", "/cancel");
    }

    @Test void cancelAtTheSpeedPromptReturnsToAWorkingMenu() {
        assertCancelledThenRecovers("1", "2", "North", "10", "/cancel");
    }

    private void assertCancelledThenRecovers(String... abandoned) {
        List<String> lines = new ArrayList<>(List.of(abandoned));
        lines.addAll(List.of("1", "2", "North", "10", "20", "East", "10", "40", "4"));
        assertEquals(0, run(lines.toArray(String[]::new)));
        assertEquals(1, count("Scenario cancelled."));
        assertEquals(0, count("already used"));
        assertEquals(1, count("Total cycle duration"));
        assertAllocation("North", "12.50", "61.11");
        assertAllocation("East", "10.00", "48.89");
    }

    @Test void sixPhasesFillTheCycleAtTheMinimumGreen() {
        assertEquals(0, run("2", "6", "A", "6", "B", "5", "C", "4", "D", "3", "E", "2",
                "F", "1", "4"));
        assertAllocation("A", "6.00", "15.00");
        assertAllocation("F", "1.00", "15.00");
        assertTimeline("A", "0.00", "15.00", "20.00");
        assertTimeline("F", "100.00", "115.00", "120.00");
        assertEquals(1, count("Total green time: 90.00 s"));
        assertEquals(1, count("Total clearance time: 30.00 s"));
        assertEquals(1, count("Total cycle duration: 120.00 s"));
    }

    @Test void repeatedSimulationsDoNotShareState() {
        assertEquals(0, run("2", "2", "North", "1", "East", "1",
                "2", "2", "North", "1", "East", "0", "4"));
        assertEquals(0, count("already used"));
        assertEquals(2, count("Total cycle duration"));
        assertTrue(output.matches("(?s).*East +1\\.00 +55\\.00.*East +0\\.00 +30\\.00.*"), output);
    }

    @Test void cancelDiscardsTheScenarioAndReturnsToTheMenu() {
        assertEquals(0, run("1", "2", "North", "5", "/cancel",
                "2", "2", "North", "1", "East", "1", "4"));
        assertEquals(1, count("Scenario cancelled."));
        assertEquals(1, count("Total cycle duration"));
        assertEquals(0, count("already used"));
    }

    @Test void viewTimingUsesTheSuppliedConfiguration() {
        var timing = new TimingConfig(90, 3.5, 10, 70);
        assertEquals(0, run(timing, "3", "2", "2", "A", "1", "B", "1", "4"));
        assertEquals(1, count("Clearance per phase: 3.50 s"));
        assertEquals(1, count("Total clearance time: 7.00 s"));
        assertEquals(1, count("Total cycle duration: 90.00 s"));
    }

    @Test void exitSaysGoodbye() {
        assertEquals(0, run("4"));
        assertEquals(1, count("Goodbye."));
    }

    @Test void endOfInputAtTheMenuIsANormalExit() {
        assertEquals(0, run());
        assertEquals(1, count("Goodbye."));
    }

    @Test void endOfInputAtTheCountPromptDiscardsTheScenario() {
        assertEndedDuringScenario("2");
    }

    @Test void endOfInputAtTheLabelPromptDiscardsTheScenario() {
        assertEndedDuringScenario("2", "2");
    }

    private void assertEndedDuringScenario(String... lines) {
        assertEquals(1, run(lines));
        assertEquals(1, count("Input ended during a simulation; scenario discarded."));
        assertEquals(0, count("Total cycle duration"));
    }

    @Test void endOfInputDuringAScenarioDiscardsIt() {
        assertEquals(1, run("2", "2", "North", "1"));
        assertEquals(1, count("Input ended during a simulation; scenario discarded."));
        assertEquals(0, count("Total cycle duration"));
    }

    /** The T12 pairs, with the given answer at North's speed prompt. */
    private static String[] t12(String northSpeed) {
        return new String[] {"1", "4", "North", "20", northSpeed, "East", "10", "40",
                "South", "10", "0", "West", "8", "40", "4"};
    }

    @Test void trafficModeAppliesD03AndSaysSo() {
        assertEquals(0, run(t12("20")));
        assertEquals(1, count("Scoring: D03 speed-deficit model (experimental)"));
        assertEquals(0, count("fallback"));
        assertAllocation("North", "25.00", "42.50");
        assertAllocation("East", "10.00", "17.00");
        assertAllocation("South", "15.00", "25.50");
        assertAllocation("West", "8.00", "15.00");
    }

    @Test void speedPromptStatesThePreviousCycleAssumption() {
        assertEquals(0, run(t12("20")));
        assertTrue(output.contains(
                "Previous-cycle average speed (km/h, blank if unavailable): "), output);
    }

    @Test void blankSpeedFallsBackForEveryPhaseAndNamesTheReason() {
        assertEquals(0, run(t12("")));
        assertEquals(1, count("Scoring: queue-only fallback"));
        assertEquals(1, count("Fallback reason: missing speed for North (queue 20)"));
        assertEquals(0, count("D03 speed-deficit"));
        assertAllocation("North", "20.00", "41.67");
        assertAllocation("East", "10.00", "20.83");
        assertAllocation("South", "10.00", "20.83");
        assertAllocation("West", "8.00", "16.67");
    }

    @Test void blankSpeedForAnEmptyQueueDoesNotFallBack() {
        assertEquals(0, run("1", "2", "North", "0", "", "East", "10", "0", "4"));
        assertEquals(1, count("Scoring: D03 speed-deficit model"));
        assertEquals(0, count("fallback"));
        assertAllocation("East", "15.00", "80.00");
    }

    @Test void alphaZeroIsReportedAsConfiguredQueueOnly() {
        assertEquals(0, run(new ScoringConfig(40, 0), t12("20")));
        assertEquals(1, count("Scoring: configured queue-only scoring (alpha = 0)"));
        assertEquals(0, count("fallback"));
        assertAllocation("North", "20.00", "41.67");
    }

    @Test void alphaZeroWithAMissingSpeedIsReportedAsFallback() {
        assertEquals(0, run(new ScoringConfig(40, 0), t12("")));
        assertEquals(1, count("Scoring: queue-only fallback"));
        assertEquals(1, count("Fallback reason: missing speed for North (queue 20)"));
        assertEquals(0, count("configured queue-only scoring"));
        assertAllocation("North", "20.00", "41.67");
    }

    @Test void everyPhaseWithAMissingSpeedIsReported() {
        assertEquals(0, run("1", "3", "North", "20", "", "East", "10", "40",
                "South", "10", "", "4"));
        assertEquals(2, count("Fallback reason:"));
        assertEquals(1, count("Fallback reason: missing speed for North (queue 20)"));
        assertEquals(1, count("Fallback reason: missing speed for South (queue 10)"));
    }

    @Test void nonDefaultSettingsReachTheModeLineAndTheScores() {
        assertEquals(0, run(new ScoringConfig(60, 0.75), t12("20")));
        assertEquals(1, count("Scoring: D03 speed-deficit model (experimental), "
                + "reference speed 60.00 km/h, alpha 0.75"));
        assertAllocation("North", "30.00", "42.50");
        assertAllocation("East", "12.50", "17.71");
        assertAllocation("South", "17.50", "24.79");
        assertAllocation("West", "10.00", "15.00");
    }

    @Test void preciseSettingsAreNotRoundedInTheModeLine() {
        assertEquals(0, run(new ScoringConfig(35.75, 0.125), t12("20")));
        assertEquals(1, count("reference speed 35.75 km/h, alpha 0.125"));
    }

    /** T14 mixed modes: each menu choice prompts only for its own kind of input. */
    @Test void trafficAndScoreModesStaySeparateWithinOneSession() {
        assertEquals(0, run("2", "2", "North", "10", "East", "10",
                "1", "2", "North", "10", "0", "East", "10", "40",
                "2", "2", "North", "10", "East", "10", "4"));
        assertEquals(2, count("Queue length"));
        assertEquals(2, count("Previous-cycle average speed"));
        assertEquals(4, count("Priority score: "));
        assertEquals(1, count("Scoring:"));
        // Entered scores pass through unscaled, before and after a traffic scenario.
        assertEquals(4, output.lines().filter(l -> l.matches("(North|East) +10\\.00 +55\\.00")).count());
        assertAllocation("North", "15.00", "66.00");
    }

    @Test void invalidQueueLengthsAreRejected() {
        assertEquals(0, run("1", "2", "North", "2147483648", "1.5", "-1", "10", "20",
                "East", "10", "40", "4"));
        assertEquals(3, count("whole number, zero or greater"));
        assertEquals(1, count("Total cycle duration"));
    }

    @Test void explicitScoreModeHasNoTrafficPromptsOrScoringNote() {
        assertEquals(0, run("2", "2", "North", "1", "East", "0", "4"));
        assertEquals(0, count("Queue length"));
        assertEquals(0, count("speed"));
        assertEquals(0, count("Scoring:"));
    }

    @Test void viewConfigurationShowsScoringSettings() {
        assertEquals(0, run("3", "4"));
        assertEquals(1, count("Reference speed: 40.00 km/h"));
        assertEquals(1, count("Speed sensitivity (alpha): 0.50"));
    }
}
