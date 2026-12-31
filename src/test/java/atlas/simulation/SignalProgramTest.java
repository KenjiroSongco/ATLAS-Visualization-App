package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.PhaseInterval;
import atlas.road.Approach;
import atlas.simulation.SignalStatus.Stage;
import java.util.List;
import org.junit.jupiter.api.Test;

class SignalProgramTest {
    private static final double TOLERANCE = 1e-9;
    private static final SignalProgram SIGNALS = T12Demo.SIGNALS;

    private static void assertStage(double time, Stage stage, Approach owner, double elapsed, double remaining) {
        SignalStatus status = SIGNALS.at(time);
        assertEquals(stage, status.stage(), "stage at " + time);
        assertEquals(owner, status.owner(), "owner at " + time);
        assertEquals(elapsed, status.elapsedSeconds(), TOLERANCE, "elapsed at " + time);
        assertEquals(remaining, status.remainingSeconds(), TOLERANCE, "remaining at " + time);
        for (Approach approach : Approach.values()) {
            SignalAspect expected = approach != owner ? SignalAspect.RED : switch (stage) {
                case GREEN -> SignalAspect.GREEN;
                case YELLOW -> SignalAspect.YELLOW;
                case ALL_RED, COMPLETE -> SignalAspect.RED;
            };
            assertEquals(expected, status.aspect(approach), approach + " at " + time);
        }
    }

    @Test void theDemonstrationHasTheGreensOfT12() {
        double[][] greens = {{0, 42.5}, {47.5, 64.5}, {69.5, 95}, {100, 115}};
        List<PhaseInterval> phases = T12Demo.PLAN.intervals();
        assertEquals(List.of("North", "East", "South", "West"),
                phases.stream().map(PhaseInterval::label).toList());
        for (int i = 0; i < greens.length; i++) {
            assertEquals(greens[i][0], phases.get(i).greenStart(), TOLERANCE);
            assertEquals(greens[i][1], phases.get(i).greenEnd(), TOLERANCE);
            assertEquals(greens[i][1] + 5, phases.get(i).clearanceEnd(), TOLERANCE);
        }
        assertEquals(120, T12Demo.PLAN.cycleSeconds(), TOLERANCE);
    }

    @Test void everyStageOwnsItsStartButNotItsEnd() {
        for (int i = 0; i < 4; i++) {
            PhaseInterval phase = T12Demo.PLAN.intervals().get(i);
            Approach owner = Approach.values()[i];
            double green = phase.greenSeconds();
            double allRed = phase.greenEnd() + 3;
            assertStage(phase.greenStart(), Stage.GREEN, owner, 0, green);
            assertStage(Math.nextDown(phase.greenEnd()), Stage.GREEN, owner, green, 0);
            assertStage(phase.greenEnd(), Stage.YELLOW, owner, 0, 3);
            assertStage(Math.nextDown(allRed), Stage.YELLOW, owner, 3, 0);
            assertStage(allRed, Stage.ALL_RED, owner, 0, 2);
            assertStage(Math.nextDown(phase.clearanceEnd()), Stage.ALL_RED, owner, 2, 0);
        }
    }

    @Test void afterTheCycleEverySignalIsRed() {
        for (double time : new double[] {120, Math.nextUp(120.0), 500}) {
            assertStage(time, Stage.COMPLETE, null, 0, 0);
            assertNull(SIGNALS.at(time).phase());
            assertEquals(1, SIGNALS.at(time).progress());
        }
    }

    @Test void progressFollowsTheStage() {
        assertEquals(0, SIGNALS.at(0).progress());
        assertEquals(0.5, SIGNALS.at(21.25).progress(), TOLERANCE);
        assertEquals(0.5, SIGNALS.at(44).progress(), TOLERANCE);
        assertEquals(0.5, SIGNALS.at(46.5).progress(), TOLERANCE);
    }

    @Test void invalidTimesAndApproachesAreRejected() {
        for (double time : new double[] {-1, Double.NaN, Double.NEGATIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> SIGNALS.at(time), "at " + time);
        assertThrows(IllegalArgumentException.class,
                () -> new SignalProgram(T12Demo.PLAN, List.of(Approach.NORTH)));
        assertThrows(IllegalArgumentException.class, () -> new SignalProgram(T12Demo.PLAN,
                List.of(Approach.NORTH, Approach.EAST, Approach.SOUTH, Approach.NORTH)));
    }
}
