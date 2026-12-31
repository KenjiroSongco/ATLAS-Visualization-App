package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.PhaseInterval;
import atlas.road.Approach;
import atlas.road.Movement;
import atlas.road.Turn;
import atlas.simulation.QueueScore.Queued;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Decision O-03. */
class QueueScoreTest {
    private static final SignalGroup THROUGH = AdvancedDemo.GROUPS.get(0);
    private static final SignalGroup LEFT = AdvancedDemo.GROUPS.get(1);

    private static Queued car(int id, Turn turn) {
        return new Queued(id, new Movement(Approach.NORTH, turn), false);
    }

    @Test void countsEveryServedLane() {
        assertEquals(4, QueueScore.of(THROUGH, List.of(
                List.of(car(1, Turn.STRAIGHT), car(2, Turn.STRAIGHT)),
                List.of(car(3, Turn.RIGHT)),
                List.of(new Queued(4, new Movement(Approach.SOUTH, Turn.STRAIGHT), false)),
                List.of(new Queued(5, new Movement(Approach.EAST, Turn.STRAIGHT), false)))));
        assertEquals(0, QueueScore.of(THROUGH, List.of(List.of(), List.of())));
    }

    @Test void stopsAtTheFirstCarOfAnotherPhaseInASharedLane() {
        var lane = List.of(car(1, Turn.STRAIGHT), car(2, Turn.LEFT), car(3, Turn.STRAIGHT));
        assertEquals(1, QueueScore.of(THROUGH, List.of(lane)));
        assertEquals(0, QueueScore.of(LEFT, List.of(lane)), "the left turn is not first");
        assertEquals(2, QueueScore.of(LEFT, List.of(
                List.of(car(1, Turn.LEFT), car(2, Turn.LEFT), car(3, Turn.STRAIGHT), car(4, Turn.LEFT)))));
    }

    @Test void stopsAtABlockedCar() {
        assertEquals(1, QueueScore.of(THROUGH, List.of(List.of(car(1, Turn.STRAIGHT),
                new Queued(2, new Movement(Approach.NORTH, Turn.STRAIGHT), true), car(3, Turn.STRAIGHT)))));
    }

    /** A car changing lane is seen in both lanes. */
    @Test void countsNobodyTwiceWithinAPhase() {
        assertEquals(2, QueueScore.of(THROUGH, List.of(
                List.of(car(1, Turn.STRAIGHT), car(2, Turn.STRAIGHT)), List.of(car(2, Turn.STRAIGHT)))));
    }

    @Test void groupsMayNotReleaseConflicts() {
        assertThrows(IllegalArgumentException.class, () -> new SignalGroup("Bad", "", List.of(
                new Movement(Approach.NORTH, Turn.STRAIGHT), new Movement(Approach.SOUTH, Turn.LEFT))));
        assertThrows(IllegalArgumentException.class, () -> new SignalGroup("Empty", "", List.of()));
    }

    /** Counted again here from the cars themselves. */
    @Test void thePlanOfTheDemonstrationComesFromTheCarsThatWait() {
        for (long seed = 0; seed < 20; seed++) {
            AdvancedRun run = AdvancedDemo.run(seed);
            for (int i = 0; i < 4; i++) {
                SignalGroup group = AdvancedDemo.GROUPS.get(i);
                int expected = 0;
                for (Approach approach : Approach.values())
                    for (int lane = 0; lane < 2; lane++) {
                        int inLane = lane;
                        expected += (int) run.traffic().cars().stream()
                                .filter(car -> car.speed == 0 && car.approach == approach && car.lane() == inLane)
                                .sorted((a, b) -> Double.compare(b.front, a.front))
                                .takeWhile(car -> group.serves(car.movement())).count();
                    }
                PhaseInterval phase = run.plan().intervals().get(i);
                assertEquals(group.label(), phase.label());
                assertEquals(expected, phase.score(), "seed " + seed + " " + group.label());
                assertTrue(expected > 0, "seed " + seed + " " + group.label() + " has a queue");
                assertTrue(phase.greenSeconds() >= 15 - 1e-6 && phase.greenSeconds() <= 80 + 1e-6);
            }
            assertEquals(120, run.plan().cycleSeconds(), 1e-6);
            assertEquals(20, run.plan().totalClearanceSeconds(), 1e-6);
        }
    }
}
