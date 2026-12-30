package atlas;

import java.util.ArrayList;
import java.util.List;

/**
 * The experimental D03 Multiplicative Speed-Deficit model:
 * D = 1 - min(V, V_ref) / V_ref and P = Q * (1 + alpha * D). Not validated against field data.
 */
public final class SpeedDeficitScorer {
    private SpeedDeficitScorer() {}

    /**
     * Scores in input order, with the behavior that produced them. There are fallback reasons
     * exactly when the mode is QUEUE_ONLY_FALLBACK, and then every phase was scored P = Q.
     */
    public record Result(List<ScoredPhase> phases, ScoringMode mode, List<String> fallbackReasons) {
        public Result {
            phases = List.copyOf(phases);
            fallbackReasons = List.copyOf(fallbackReasons);
            if (mode == null) throw new IllegalArgumentException("Missing scoring mode");
            if ((mode == ScoringMode.QUEUE_ONLY_FALLBACK) == fallbackReasons.isEmpty())
                throw new IllegalArgumentException(
                        "Fallback reasons do not match the scoring mode " + mode);
        }

        public boolean fallbackApplied() {
            return !fallbackReasons.isEmpty();
        }
    }

    public static Result score(List<TrafficObservation> observations, ScoringConfig config,
                               boolean hasPreviousCycle) {
        if (observations == null || config == null)
            throw new IllegalArgumentException("Missing input");
        // Check every observation before deciding anything about the scenario.
        for (TrafficObservation o : observations)
            if (o == null) throw new IllegalArgumentException("Missing observation");

        List<String> reasons = new ArrayList<>();
        if (!hasPreviousCycle) {
            reasons.add("no previous complete cycle");
        } else {
            for (TrafficObservation o : observations)
                if (o.queue() > 0 && o.speed().isEmpty())
                    reasons.add("missing speed for " + o.label() + " (queue " + o.queue() + ")");
        }

        List<ScoredPhase> scored = new ArrayList<>(observations.size());
        for (TrafficObservation o : observations) {
            double score = o.queue();
            if (reasons.isEmpty() && o.speed().isPresent()) {
                double reference = config.referenceSpeed();
                double deficit = 1 - Math.min(o.speed().getAsDouble(), reference) / reference;
                score *= 1 + config.alpha() * deficit;
            }
            scored.add(new ScoredPhase(o.label(), score));
        }
        ScoringMode mode = !reasons.isEmpty() ? ScoringMode.QUEUE_ONLY_FALLBACK
                : config.alpha() == 0 ? ScoringMode.CONFIGURED_QUEUE_ONLY
                : ScoringMode.SPEED_DEFICIT;
        return new Result(scored, mode, reasons);
    }
}
