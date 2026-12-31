package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.CyclePlan;
import atlas.ScoredPhase;
import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.Turn;
import atlas.simulation.SignalStatus.Stage;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Decision O-07, with the junction's state passed in by hand. */
class GroupSignalsTest {
    private static final double STEP = ApproachTraffic.STEP;
    /** Greens of 40, 20, 20 and 20 s. */
    private static final CyclePlan PLAN = CyclePlan.from(List.of(new ScoredPhase("NS thru", 2),
            new ScoredPhase("NS left", 1), new ScoredPhase("EW thru", 1), new ScoredPhase("EW left", 1)),
            TimingConfig.DEFAULT);

    private static GroupSignals signals() {
        return new GroupSignals(PLAN, AdvancedDemo.GROUPS);
    }

    private static void pass(GroupSignals signals, double seconds, boolean clear) {
        for (int i = 0; i < seconds / STEP; i++) signals.advance(clear);
    }

    private static void assertStatus(GroupSignals signals, Stage stage, double elapsed, double remaining) {
        SignalStatus status = signals.status();
        assertEquals(stage, status.stage());
        assertEquals(elapsed, status.elapsedSeconds(), 1e-6);
        assertEquals(remaining, status.remainingSeconds(), 1e-6);
    }

    @Test void aClearJunctionFollowsThePlanExactly() {
        GroupSignals signals = signals();
        assertStatus(signals, Stage.GREEN, 0, 40);
        pass(signals, 40, true);
        assertStatus(signals, Stage.YELLOW, 0, 3);
        pass(signals, 3, true);
        assertStatus(signals, Stage.ALL_RED, 0, 2);
        pass(signals, 2, true);
        assertEquals(1, signals.index());
        assertStatus(signals, Stage.GREEN, 0, 20);
        pass(signals, 75, true);
        assertTrue(signals.complete());
        assertEquals(SignalStatus.COMPLETE, signals.status());
        assertEquals(List.of(0.0, 0.0, 0.0, 0.0), signals.overruns());
        assertEquals(120, signals.planSeconds(), 1e-6);
    }

    @Test void timeBetweenStepsCountsForThePlanOrDuringAHoldForTheOverrun() {
        GroupSignals signals = signals();
        pass(signals, 45 - STEP, false);
        signals.passPart(STEP / 4);
        assertEquals(45 - STEP * 3 / 4, signals.planSeconds(), 1e-9);
        assertStatus(signals, Stage.ALL_RED, 2 - STEP * 3 / 4, STEP * 3 / 4);
        assertEquals(0, signals.overruns().getFirst());

        signals.advance(false);
        double frozen = signals.planSeconds();
        assertEquals(45, frozen, 1e-9);
        for (int step = 0; step < 3; step++) {
            for (double part = 0; part < 1; part += 0.25) {
                signals.passPart(part * STEP);
                assertEquals(frozen, signals.planSeconds());
                assertEquals((step + part) * STEP, signals.overruns().getFirst(), 1e-9);
                assertStatus(signals, Stage.ALL_RED, 2 + (step + part) * STEP, 0);
            }
            signals.advance(step == 2);
        }
        assertStatus(signals, Stage.GREEN, 0, 20);
        signals.passPart(STEP / 2);
        assertEquals(45 + STEP / 2, signals.planSeconds(), 1e-9);
        assertEquals(3 * STEP, signals.overruns().getFirst(), 1e-9);
        assertEquals(0, signals.overruns().get(1));
    }

    @Test void onlyTheMovementsOfTheGroupAreReleased() {
        GroupSignals signals = signals();
        for (int i = 0; i < 4; i++) {
            SignalStatus status = signals.status();
            for (Approach approach : Approach.values())
                for (Turn turn : Turn.values()) {
                    boolean northSouth = approach == Approach.NORTH || approach == Approach.SOUTH;
                    boolean served = northSouth == (i < 2) && (turn == Turn.LEFT) == (i % 2 == 1);
                    assertEquals(served ? SignalAspect.GREEN : SignalAspect.RED,
                            status.aspect(approach, turn), i + " " + approach + " " + turn);
                }
            pass(signals, i == 0 ? 45 : 25, true);
        }
    }

    @Test void anOccupiedJunctionHoldsAllRedAndLaterGreensStayWhole() {
        GroupSignals signals = signals();
        pass(signals, 45, false);
        assertTrue(signals.holding());
        assertEquals(0, signals.overruns().getFirst(), "the plan is only just used up");
        assertStatus(signals, Stage.ALL_RED, 2, 0);
        pass(signals, 1.5, false);
        assertTrue(signals.holding());
        assertStatus(signals, Stage.ALL_RED, 3.5, 0);
        assertEquals(SignalAspect.RED, signals.status().aspect(Approach.NORTH, Turn.STRAIGHT));
        assertEquals(45, signals.plannedEnd(), 1e-6);
        signals.advance(true);
        assertFalse(signals.holding());
        assertStatus(signals, Stage.GREEN, 0, 20);
        pass(signals, 75, true);
        assertTrue(signals.complete());
        assertEquals(List.of(1.5 + STEP, 0.0, 0.0, 0.0), signals.overruns());
        assertEquals(120, signals.plannedEnd(), 1e-6, "the plan itself does not change");
    }

    @Test void theLastClearanceIsHeldToo() {
        GroupSignals signals = signals();
        pass(signals, 120, false); // held after the first phase from 45 s on
        pass(signals, STEP, true);
        assertEquals(1, signals.index());
        pass(signals, 74, true);
        pass(signals, 2, false);
        assertTrue(signals.holding());
        assertFalse(signals.complete());
        assertEquals(1, signals.overruns().getLast(), 1e-6);
        signals.advance(true);
        assertTrue(signals.complete());
    }
}
