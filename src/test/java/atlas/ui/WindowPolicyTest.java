package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import atlas.ui.WindowPolicy.Density;
import atlas.ui.WindowPolicy.Opening;
import atlas.ui.WindowPolicy.Size;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Sizing decisions in logical pixels. JavaFX is never started. */
class WindowPolicyTest {
    @ParameterizedTest(name = "{0}x{1} is {2}")
    @CsvSource({
        "1920, 1000, REGULAR", "1440, 900, REGULAR",
        "1536, 793, COMPACT", "1536, 784, COMPACT", "1366, 688, COMPACT", "1280, 640, COMPACT",
        "1229, 611, CONSTRAINED", "1093, 534, CONSTRAINED", "1024, 496, CONSTRAINED",
        "1008, 488, CONSTRAINED", "911, 432, CONSTRAINED", "853, 400, CONSTRAINED"})
    void everyTargetSizeHasItsDensity(double width, double height, Density expected) {
        assertEquals(expected, WindowPolicy.density(width, height));
    }

    @ParameterizedTest(name = "{0}x{1} is {2}")
    @CsvSource({
        "1400, 900, REGULAR", "1399, 900, COMPACT", "1400, 899, COMPACT",
        "1399.99, 900, COMPACT", "1400, 899.2, COMPACT", "1401, 901, REGULAR",
        "1000, 640, COMPACT", "999, 640, CONSTRAINED", "1000, 639, CONSTRAINED",
        "999.5, 640, CONSTRAINED", "1000, 639.8, CONSTRAINED", "1001, 641, COMPACT",
        "3000, 639, CONSTRAINED", "999, 3000, CONSTRAINED", "3000, 700, COMPACT", "0, 0, CONSTRAINED"})
    void bothDimensionsMustReachAThreshold(double width, double height, Density expected) {
        assertEquals(expected, WindowPolicy.density(width, height));
    }

    /** Every supported window keeps it, as the smallest scene is 1008 wide. */
    @Test void onlyUnsupportedWidthsLeaveOutTheSubtitle() {
        assertTrue(WindowPolicy.fitsSubtitle(1008));
        assertTrue(WindowPolicy.fitsSubtitle(1000));
        assertFalse(WindowPolicy.fitsSubtitle(999.5));
        assertFalse(WindowPolicy.fitsSubtitle(853));
    }

    /** Constrained only adjusts compact, so it carries both classes. */
    @Test void eachDensityNamesItsStyleClasses() {
        assertEquals(List.of(), Density.REGULAR.styleClasses());
        assertEquals(List.of("compact"), Density.COMPACT.styleClasses());
        assertEquals(List.of("compact", "constrained"), Density.CONSTRAINED.styleClasses());
    }

    @ParameterizedTest(name = "{0} high with a gap of {1} allows a dock of {2}")
    @CsvSource({
        "612, 18, 414", "436, 12, 244", "332, 8, 144", "324, 8, 136",
        "288, 8, 100", "287, 8, 100", "268, 8, 100", "0, 8, 100"})
    void theDockGivesWayToTheViewportUntilItReachesItsOwnMinimum(
            double available, double gap, double expected) {
        assertEquals(expected, WindowPolicy.dockLimit(available, gap));
    }

    @Test void theMinimumWindowIsCappedToTheScreen() {
        assertEquals(new Size(1024, 528), WindowPolicy.minimumWindow(1536, 816));
        assertEquals(new Size(1024, 528), WindowPolicy.minimumWindow(1024, 528));
        assertEquals(new Size(911, 464), WindowPolicy.minimumWindow(911, 464));
        assertEquals(new Size(1024, 432), WindowPolicy.minimumWindow(1280, 432));
    }

    @Test void theDesignSizeOpensWhereItFitsWithItsFrame() {
        assertEquals(new Opening(1440, 900, false), WindowPolicy.opening(1920, 1032));
        assertEquals(new Opening(1440, 900, false), WindowPolicy.opening(1456, 940));
    }

    @Test void otherwiseTheWindowOpensMaximizedAndRestoresToAWindowThatFits() {
        // Tall enough for the content alone, but not with a title bar.
        assertEquals(new Opening(1440, 899, true), WindowPolicy.opening(1920, 939));
        assertEquals(new Opening(1439, 900, true), WindowPolicy.opening(1455, 1000));
        assertEquals(new Opening(1440, 776, true), WindowPolicy.opening(1536, 816));
        assertEquals(new Opening(837, 392, true), WindowPolicy.opening(853, 432));
    }
}
