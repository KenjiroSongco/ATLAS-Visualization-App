package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import atlas.ScoringConfig;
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

    @Test void textIgnoresTheSystemLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertEquals("0.50", StatusSidebarController.sensitivity(ScoringConfig.DEFAULT));
        } finally {
            Locale.setDefault(previous);
        }
    }
}
