package atlas.evaluation;

import java.util.OptionalDouble;

/**
 * How much the planned green of one phase changes from each cycle to the next.
 *
 * @param changes how many pairs of cycles follow each other
 * @param meanAbsolute in seconds, or empty if there is only one cycle
 * @param maxAbsolute in seconds, or empty if there is only one cycle
 * @param directionPairs how many pairs of changes follow each other, leaving out cycles without a change
 * @param reversals in how many of these pairs one is an increase and the other a decrease
 */
record GreenChanges(int changes, OptionalDouble meanAbsolute, OptionalDouble maxAbsolute, int directionPairs,
        int reversals) {
    /** Seconds. Anything smaller is a rounding error of the allocation. */
    static final double NO_CHANGE = 1e-9;

    /** @param greens in seconds, in the order of the cycles */
    static GreenChanges of(double... greens) {
        double sum = 0;
        double max = 0;
        int pairs = 0;
        int reversals = 0;
        double lastDirection = 0;
        for (int i = 1; i < greens.length; i++) {
            double change = change(greens[i - 1], greens[i]);
            sum += Math.abs(change);
            max = Math.max(max, Math.abs(change));
            if (change == 0) continue;
            double direction = Math.signum(change);
            if (lastDirection != 0) {
                pairs++;
                if (direction != lastDirection) reversals++;
            }
            lastDirection = direction;
        }
        int changes = Math.max(0, greens.length - 1);
        return new GreenChanges(changes, changes == 0 ? OptionalDouble.empty() : OptionalDouble.of(sum / changes),
                changes == 0 ? OptionalDouble.empty() : OptionalDouble.of(max), pairs, reversals);
    }

    static double change(double before, double after) {
        return Math.abs(after - before) <= NO_CHANGE ? 0 : after - before;
    }

    /** From 0 to 1, or empty if no two changes follow each other. */
    OptionalDouble reversalRate() {
        return directionPairs == 0 ? OptionalDouble.empty()
                : OptionalDouble.of((double) reversals / directionPairs);
    }
}
