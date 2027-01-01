package atlas;

import java.util.*;

public final class Allocator {
    /** The bound that a phase's proportional share would have broken. */
    public enum Bound { NONE, MINIMUM, MAXIMUM }

    /**
     * One phase in one round. All times are seconds of green.
     *
     * @param proportional its part of the time left by its score, or its green if it was settled before
     * @param green the proportional share within the bounds. Only final if settled.
     * @param bound which bound changed the share, now or in the round that settled it
     * @param settledBefore whether an earlier round settled it, so that it takes no part in this one
     * @param settled whether the green stays as it is from this round on
     */
    public record Share(double proportional, double green, Bound bound, boolean settledBefore,
            boolean settled) {}

    /**
     * One attempt to share out the time by score. If the bounds add more time than they take away, or the
     * other way round, the phases at the stronger bound are settled and the next round shares out the rest.
     *
     * @param remaining seconds of green for the phases that were not settled before
     * @param shares one for every phase, in input order. Unmodifiable.
     * @param deficit seconds by which shares are below the minimum, all together
     * @param excess seconds by which shares are above the maximum, all together
     */
    public record Round(double remaining, List<Share> shares, double deficit, double excess) {
        public Round {
            shares = List.copyOf(shares);
        }
    }

    /**
     * How an allocation came about.
     *
     * @param budget seconds of green for all phases together
     * @param rounds in order. The last one leads to the result. Unmodifiable.
     * @param greens the result, in input order. Unmodifiable.
     */
    public record Trace(double budget, List<Round> rounds, List<Double> greens) {
        public Trace {
            rounds = List.copyOf(rounds);
            greens = List.copyOf(greens);
        }
    }

    private Allocator() {}

    public static double[] allocate(List<ScoredPhase> phases, TimingConfig timing) {
        return allocate(phases, timing, null);
    }

    /** The same allocation as {@link #allocate}, made by the same steps, which are written down. */
    public static Trace trace(List<ScoredPhase> phases, TimingConfig timing) {
        List<Round> rounds = new ArrayList<>();
        double[] green = allocate(phases, timing, rounds);
        return new Trace(timing.budget(green.length), rounds, Arrays.stream(green).boxed().toList());
    }

    /** @param rounds where to write down the steps, or null */
    private static double[] allocate(List<ScoredPhase> phases, TimingConfig timing, List<Round> rounds) {
        if (phases == null || timing == null) throw new IllegalArgumentException("Missing input");
        double budget = timing.budget(phases.size());
        Set<String> labels = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        double[] scores = new double[phases.size()];
        int index = 0;
        for (ScoredPhase p : phases) {
            if (p == null || !labels.add(p.label()))
                throw new IllegalArgumentException("Missing phase or duplicate label");
            scores[index++] = p.score();
        }
        double[] green = compute(scores, budget, timing.min(), timing.max(), rounds);
        double total = Arrays.stream(green).sum() + phases.size() * timing.clearance();
        if (green.length != phases.size() || !Double.isFinite(total) ||
            Math.abs(total - timing.cycle()) > 1e-6 ||
            Arrays.stream(green).anyMatch(v -> !Double.isFinite(v) ||
                v < timing.min() - 1e-6 || v > timing.max() + 1e-6))
            throw new IllegalStateException("Invalid cycle");
        return green;
    }

    private static double[] compute(double[] scores, double budget, double min, double max, List<Round> rounds) {
        int n = scores.length;
        double[] green = new double[n];
        double[] share = new double[n];
        boolean[] fixed = new boolean[n];
        for (int round = 0; round < n; round++) {
            double remaining = budget, largest = 0;
            int active = 0;
            for (int i = 0; i < n; i++) {
                if (fixed[i]) remaining -= green[i];
                else {
                    active++;
                    largest = Math.max(largest, scores[i]);
                }
            }
            if (active == 0) return green;
            // Normalize from the original scores every round, even after a large score was capped.
            double sum = 0;
            if (largest > 0) {
                for (int i = 0; i < n; i++)
                    if (!fixed[i]) sum += scores[i] / largest;
            }
            double deficit = 0, excess = 0;
            for (int i = 0; i < n; i++) {
                if (fixed[i]) continue;
                share[i] = largest == 0 ? remaining / active :
                    remaining * ((scores[i] / largest) / sum);
                green[i] = Math.clamp(share[i], min, max);
                deficit += Math.max(0, min - share[i]);
                excess += Math.max(0, share[i] - max);
            }
            boolean done = Math.abs(deficit - excess) <= 1e-9;
            boolean[] before = rounds == null ? null : fixed.clone();
            // Freezing both sides can strand time. Fix only the dominant constraint.
            for (int i = 0; i < n && !done; i++) {
                if (!fixed[i] && (deficit > excess ? share[i] < min : share[i] > max))
                    fixed[i] = true;
            }
            if (rounds != null) {
                List<Share> shares = new ArrayList<>(n);
                for (int i = 0; i < n; i++)
                    shares.add(new Share(before[i] ? green[i] : share[i], green[i],
                            share[i] < min ? Bound.MINIMUM : share[i] > max ? Bound.MAXIMUM : Bound.NONE,
                            before[i], done || fixed[i]));
                rounds.add(new Round(remaining, shares, deficit, excess));
            }
            if (done) return green;
        }
        return green; // allocate checks all invariants before exposing the result.
    }
}
