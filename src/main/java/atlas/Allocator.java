package atlas;

import java.util.*;

public final class Allocator {
    private Allocator() {}

    public static double[] allocate(List<ScoredPhase> phases, TimingConfig timing) {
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
        double[] green = compute(scores, budget, timing.min(), timing.max());
        double total = Arrays.stream(green).sum() + phases.size() * timing.clearance();
        if (green.length != phases.size() || !Double.isFinite(total) ||
            Math.abs(total - timing.cycle()) > 1e-6 ||
            Arrays.stream(green).anyMatch(v -> !Double.isFinite(v) ||
                v < timing.min() - 1e-6 || v > timing.max() + 1e-6))
            throw new IllegalStateException("Invalid cycle");
        return green;
    }

    static double[] compute(double[] scores, double budget, double min, double max) {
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
            if (Math.abs(deficit - excess) <= 1e-9) return green;
            // Freezing both sides can strand time. Fix only the dominant constraint.
            for (int i = 0; i < n; i++) {
                if (!fixed[i] && (deficit > excess ? share[i] < min : share[i] > max))
                    fixed[i] = true;
            }
        }
        return green; // allocate checks all invariants before exposing the result.
    }
}
