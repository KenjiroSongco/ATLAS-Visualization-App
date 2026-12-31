package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import atlas.ScoringConfig;
import atlas.simulation.T12Demo;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class StatusSidebarControllerTest {
    @Test void defaultsReadAsInTheDesign() {
        assertEquals("40 km/h", StatusSidebarController.referenceSpeed(ScoringConfig.DEFAULT));
        assertEquals("0.50", StatusSidebarController.sensitivity(ScoringConfig.DEFAULT));
    }

    @Test void otherSettingsAreNotRounded() {
        var config = new ScoringConfig(35.75, 0.125);
        assertEquals("35.75 km/h", StatusSidebarController.referenceSpeed(config));
        assertEquals("0.125", StatusSidebarController.sensitivity(config));
    }

    @Test void wholeTensAndZeroStayPlain() {
        var config = new ScoringConfig(100, 0);
        assertEquals("100 km/h", StatusSidebarController.referenceSpeed(config));
        assertEquals("0.00", StatusSidebarController.sensitivity(config));
    }

    @Test void everyStageOfTheCycleHasItsOwnText() {
        assertEquals("North green", phaseStatus(0));
        assertEquals("North yellow", phaseStatus(42.5));
        assertEquals("All red", phaseStatus(45.5));
        assertEquals("East green", phaseStatus(47.5));
        assertEquals("West yellow", phaseStatus(117.9));
        assertEquals("Cycle complete", phaseStatus(120));
    }

    private static String phaseStatus(double seconds) {
        return StatusSidebarController.phaseStatus(T12Demo.SIGNALS.at(seconds));
    }

    @Test void theCountdownReachesZeroOnlyAtTheEnd() {
        assertEquals("42.5 s", StatusSidebarController.countdown(42.5));
        assertEquals("42.5 s", StatusSidebarController.countdown(42.41));
        assertEquals("0.1 s", StatusSidebarController.countdown(0.001));
        assertEquals("0.0 s", StatusSidebarController.countdown(0));
    }

    @Test void theTimeIsNeverAheadOfTheSimulation() {
        assertEquals("0.00", PlaybackBarController.time(0));
        assertEquals("41.20", PlaybackBarController.time(41_200_000_000L));
        assertEquals("119.99", PlaybackBarController.time(119_999_999_999L));
        assertEquals("120.00", PlaybackBarController.time(120_000_000_000L));
    }

    @Test void textIgnoresTheSystemLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertEquals("0.50", StatusSidebarController.sensitivity(ScoringConfig.DEFAULT));
            assertEquals("2.5 s", StatusSidebarController.countdown(2.5));
        } finally {
            Locale.setDefault(previous);
        }
    }
}
