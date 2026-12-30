package atlas.cli;

import static org.junit.jupiter.api.Assertions.*;

import atlas.CyclePlan;
import atlas.ScoredPhase;
import atlas.ScoringConfig;
import atlas.TimingConfig;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ResultFormatterTest {
    private static final CyclePlan PLAN = CyclePlan.from(List.of(
            new ScoredPhase("North", 28), new ScoredPhase("East", 10),
            new ScoredPhase("South", 18), new ScoredPhase("A very long approach label", 8)),
            TimingConfig.DEFAULT);

    @Test void showsAllocationTimelineAndTotals() {
        String text = ResultFormatter.results(PLAN);
        assertTrue(text.matches("(?s).*North +28\\.00 +42\\.50.*"), text);
        assertTrue(text.matches("(?s).*East +10\\.00 +15\\.18.*"), text);
        assertTrue(text.matches("(?s).*North +0\\.00 +42\\.50 +47\\.50.*"), text);
        assertTrue(text.matches("(?s).*East +47\\.50 +62\\.68 +67\\.68.*"), text);
        assertTrue(text.contains("A very long approach label"));
        assertTrue(text.contains("Total green time: 100.00 s"), text);
        assertTrue(text.contains("Total clearance time: 20.00 s"), text);
        assertTrue(text.contains("Total cycle duration: 120.00 s"), text);
        assertTrue(text.contains("may differ slightly from exact totals"), text);
    }

    @Test void formatsTheSameInACommaDecimalLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            String results = ResultFormatter.results(PLAN);
            assertTrue(results.matches("(?s).*North +28\\.00 +42\\.50.*"), results);
            assertTrue(results.matches("(?s).*East +47\\.50 +62\\.68 +67\\.68.*"), results);
            assertTrue(results.contains("Total green time: 100.00 s"), results);
            assertTrue(results.contains("Total clearance time: 20.00 s"), results);
            assertTrue(results.contains("Total cycle duration: 120.00 s"), results);
            assertEquals("2.50", ResultFormatter.score(2.5));
            assertEquals("4.00e-03", ResultFormatter.score(0.004));
            assertEquals("1.50e+06", ResultFormatter.score(1.5e6));
            String timing = ResultFormatter.timing(new TimingConfig(90.5, 3.5, 10.25, 70.75));
            assertTrue(timing.contains("Cycle: 90.50 s"), timing);
            assertTrue(timing.contains("Clearance per phase: 3.50 s"), timing);
            assertTrue(timing.contains("Minimum green: 10.25 s"), timing);
            assertTrue(timing.contains("Maximum green: 70.75 s"), timing);
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test void switchesToScientificNotationForExtremeScores() {
        assertEquals("0.00", ResultFormatter.score(0));
        assertEquals("0.01", ResultFormatter.score(0.005));
        assertEquals("4.00e-03", ResultFormatter.score(0.004));
        assertEquals("1.00e-100", ResultFormatter.score(1e-100));
        assertEquals("999999.00", ResultFormatter.score(999999));
        assertEquals("1.00e+06", ResultFormatter.score(1e6));
        assertEquals("1.00e+308", ResultFormatter.score(1e308));
    }

    @Test void showsScoringSettingsWithoutRounding() {
        assertSettings(new ScoringConfig(40, 0.5), "40.00", "0.50");
        assertSettings(new ScoringConfig(35.75, 0.125), "35.75", "0.125");
        assertSettings(new ScoringConfig(40.125, 0.001), "40.125", "0.001");
        assertSettings(new ScoringConfig(1_000_000, 0.0001), "1000000.00", "0.0001");
    }

    @Test void scoringSettingsIgnoreACommaDecimalLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertSettings(new ScoringConfig(35.75, 0.125), "35.75", "0.125");
        } finally {
            Locale.setDefault(previous);
        }
    }

    private static void assertSettings(ScoringConfig config, String speed, String alpha) {
        List<String> lines = ResultFormatter.scoringSettings(config).lines().toList();
        assertTrue(lines.contains("Reference speed: " + speed + " km/h"), lines::toString);
        assertTrue(lines.contains("Speed sensitivity (alpha): " + alpha), lines::toString);
    }

    @Test void showsTimingFromTheSuppliedConfiguration() {
        String text = ResultFormatter.timing(new TimingConfig(90, 3.5, 10, 70));
        assertTrue(text.contains("Cycle: 90.00 s"), text);
        assertTrue(text.contains("Clearance per phase: 3.50 s"), text);
        assertTrue(text.contains("Minimum green: 10.00 s"), text);
        assertTrue(text.contains("Maximum green: 70.00 s"), text);
    }
}
