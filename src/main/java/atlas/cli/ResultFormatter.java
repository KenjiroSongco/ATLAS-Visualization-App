package atlas.cli;

import atlas.CyclePlan;
import atlas.PhaseInterval;
import atlas.ScoringConfig;
import atlas.SpeedDeficitScorer;
import atlas.TimingConfig;
import java.math.BigDecimal;
import java.util.Locale;

/** Turns simulation results into console text. Rounding happens only here. */
final class ResultFormatter {
    private static final double LARGE_SCORE = 1e6;
    private static final double SMALLEST_PLAIN_SCORE = 0.005;

    private ResultFormatter() {}

    static String results(CyclePlan plan) {
        int width = plan.intervals().stream()
                .mapToInt(i -> i.label().length()).reduce("Phase".length(), Math::max);
        StringBuilder out = new StringBuilder();
        append(out, "%nAllocation%n");
        append(out, "%-" + width + "s  %14s  %10s%n", "Phase", "Priority score", "Green (s)");
        for (PhaseInterval i : plan.intervals()) {
            append(out, "%-" + width + "s  %14s  %10.2f%n",
                    i.label(), score(i.score()), i.greenSeconds());
        }
        append(out, "%nCycle timeline (seconds from cycle start)%n");
        append(out, "%-" + width + "s  %11s  %9s  %13s%n",
                "Phase", "Green start", "Green end", "Clearance end");
        for (PhaseInterval i : plan.intervals()) {
            append(out, "%-" + width + "s  %11.2f  %9.2f  %13.2f%n",
                    i.label(), i.greenStart(), i.greenEnd(), i.clearanceEnd());
        }
        append(out, "%nTotal green time: %.2f s%n", plan.totalGreenSeconds());
        append(out, "Total clearance time: %.2f s%n", plan.totalClearanceSeconds());
        append(out, "Total cycle duration: %.2f s%n", plan.cycleSeconds());
        append(out, "Note: values are rounded for display and may differ slightly from exact totals.%n");
        return out.toString();
    }

    static String timing(TimingConfig timing) {
        StringBuilder out = new StringBuilder();
        append(out, "%nTiming configuration%n");
        append(out, "Cycle: %.2f s%n", timing.cycle());
        append(out, "Clearance per phase: %.2f s%n", timing.clearance());
        append(out, "Minimum green: %.2f s%n", timing.min());
        append(out, "Maximum green: %.2f s%n", timing.max());
        return out.toString();
    }

    /** Says which scoring behavior produced the traffic-mode scores. */
    static String scoring(SpeedDeficitScorer.Result result, ScoringConfig config) {
        StringBuilder out = new StringBuilder();
        // A switch expression, so that a new mode cannot be added without wording for it.
        return switch (result.mode()) {
            case QUEUE_ONLY_FALLBACK -> {
                append(out, "%nScoring: queue-only fallback; every score equals its queue length%n");
                for (String reason : result.fallbackReasons()) {
                    append(out, "Fallback reason: %s%n", reason);
                }
                yield out.toString();
            }
            case CONFIGURED_QUEUE_ONLY -> {
                append(out, "%nScoring: configured queue-only scoring (alpha = 0)%n");
                yield out.toString();
            }
            case SPEED_DEFICIT -> {
                append(out, "%nScoring: D03 speed-deficit model (experimental), "
                        + "reference speed %s km/h, alpha %s%n",
                        setting(config.referenceSpeed()), setting(config.alpha()));
                yield out.toString();
            }
        };
    }

    static String scoringSettings(ScoringConfig config) {
        StringBuilder out = new StringBuilder();
        append(out, "%nScoring configuration (traffic mode, experimental D03 model)%n");
        append(out, "Reference speed: %s km/h%n", setting(config.referenceSpeed()));
        append(out, "Speed sensitivity (alpha): %s%n", setting(config.alpha()));
        return out.toString();
    }

    /** A configured value in full, with at least two decimals. Independent of the locale. */
    private static String setting(double value) {
        BigDecimal exact = BigDecimal.valueOf(value).stripTrailingZeros();
        return exact.setScale(Math.max(2, exact.scale())).toPlainString();
    }

    static String score(double score) {
        boolean scientific = score >= LARGE_SCORE || (score > 0 && score < SMALLEST_PLAIN_SCORE);
        return String.format(Locale.ROOT, scientific ? "%.2e" : "%.2f", score);
    }

    private static void append(StringBuilder out, String format, Object... values) {
        out.append(String.format(Locale.ROOT, format, values));
    }
}
