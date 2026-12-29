package legacy;

import java.util.Arrays;
import java.util.Locale;

/** Characterization tests for the original ATLAS snapshot, runnable without JUnit. */
public final class Baseline {
    private static final double CLEARANCE_PER_PHASE = 5.0;
    private static final double TARGET = 120.0;
    private static final double EPS = 1e-6;

    public static void main(String[] args) {
        b01();
        b02();
    }

    static void b01() {
        check("B01", new double[]{97, 1, 1, 1}, new double[]{80, 15, 15, 15}, 145.0);
    }

    static void b02() {
        check("B02", new double[]{28, 10, 18, 8}, new double[]{43.75, 15.625, 28.125, 15}, 122.5);
    }

    private static void check(String id, double[] scores, double[] expected, double expectedCycle) {
        Phase[] phases = Arrays.stream(scores).mapToObj(Phase::new).toArray(Phase[]::new);
        double[] actual = new TrafficLightAlgorithm().calculateGreenTimes(phases);
        if (actual.length != expected.length) {
            throw new AssertionError(id + " returned " + actual.length + " phases");
        }
        for (int i = 0; i < actual.length; i++) {
            compare(id + " phase " + (i + 1), expected[i], actual[i]);
        }
        double green = Arrays.stream(actual).sum();
        double clearance = phases.length * CLEARANCE_PER_PHASE;
        double cycle = green + clearance;
        compare(id + " total", expectedCycle, cycle);
        System.out.printf(Locale.ROOT,
            "%s reproduced | greens %s | %.1f s green + %.1f s clearance = %.1f s | over by %.1f s%n",
            id, Arrays.toString(actual), green, clearance, cycle, cycle - TARGET);
    }

    private static void compare(String label, double expected, double actual) {
        if (!Double.isFinite(actual) || Math.abs(expected - actual) > EPS) {
            throw new AssertionError(label + " expected " + expected + ", got " + actual);
        }
    }
}
