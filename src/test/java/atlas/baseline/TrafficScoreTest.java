package atlas.baseline;

import static org.junit.jupiter.api.Assertions.*;

import atlas.ScoredPhase;
import java.util.List;
import org.junit.jupiter.api.Test;

class TrafficScoreTest {
    @Test void exposesTheExistingPriorityScore() {
        List<ScoredPhase> scored = new TrafficLightAlgorithm()
                .score(new Phase[] {new Phase("N", 10, 20), new Phase("E", 0, 80)});
        assertEquals("N", scored.get(0).label());
        assertEquals(8.1, scored.get(0).score(), 1e-12);
        assertEquals(0.2, scored.get(1).score(), 1e-12);
    }

    @Test void rejectsInvalidObservations() {
        var algorithm = new TrafficLightAlgorithm();
        assertThrows(IllegalArgumentException.class,
                () -> algorithm.score(new Phase[] {new Phase("N", -1, 0)}));
        assertThrows(IllegalArgumentException.class, () -> algorithm.score(null));
    }
}
