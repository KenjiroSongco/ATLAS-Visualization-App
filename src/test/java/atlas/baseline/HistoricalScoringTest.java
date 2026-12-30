package atlas.baseline;

import static org.junit.jupiter.api.Assertions.*;

import atlas.CyclePlan;
import atlas.PhaseInterval;
import atlas.TimingConfig;
import org.junit.jupiter.api.Test;

/**
 * Characterizes the original formula (queue weight 0.8, reference speed 40) through the M2
 * allocator. It is a comparison baseline for D03, not the scoring the CLI uses.
 */
class HistoricalScoringTest {
    private static final double SECONDS = 1e-6;

    private static CyclePlan plan(Phase... phases) {
        return CyclePlan.from(new TrafficLightAlgorithm().score(phases), TimingConfig.DEFAULT);
    }

    private static void assertPhase(CyclePlan plan, int index, double score, double green) {
        PhaseInterval interval = plan.intervals().get(index);
        assertEquals(score, interval.score(), 1e-12);
        assertEquals(green, interval.greenSeconds(), SECONDS);
    }

    @Test void dominantStoppedQueue() {
        CyclePlan plan = plan(new Phase("North", 97, 0), new Phase("East", 1, 0),
                new Phase("South", 1, 0), new Phase("West", 1, 0));
        assertPhase(plan, 0, 77.6, 55);
        for (int i = 1; i < 4; i++) assertPhase(plan, i, 0.8, 15);
    }

    @Test void fasterPhaseScoresHigherAndKeepsItsTimeline() {
        CyclePlan plan = plan(new Phase("North", 10, 20), new Phase("East", 10, 40));
        assertPhase(plan, 0, 8.1, 110 * 8.1 / 16.3);
        assertPhase(plan, 1, 8.2, 110 * 8.2 / 16.3);
        assertEquals(0, plan.intervals().get(0).greenStart());
        assertEquals(110 * 8.1 / 16.3 + 5, plan.intervals().get(1).greenStart(), SECONDS);
        assertEquals(115, plan.intervals().get(1).greenEnd(), SECONDS);
        assertEquals(120, plan.cycleSeconds(), SECONDS);
    }

    @Test void historicalRowForTheT12Pairs() {
        CyclePlan plan = plan(new Phase("North", 20, 20), new Phase("East", 10, 40),
                new Phase("South", 10, 0), new Phase("West", 8, 40));
        assertPhase(plan, 0, 16.1, 41.388175);
        assertPhase(plan, 1, 8.2, 21.079692);
        assertPhase(plan, 2, 8.0, 20.565553);
        assertPhase(plan, 3, 6.6, 16.966581);
    }
}
