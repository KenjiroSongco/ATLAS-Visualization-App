package atlas.simulation;

import atlas.CyclePlan;
import atlas.ScoredPhase;
import atlas.ScoringConfig;
import atlas.SpeedDeficitScorer;
import atlas.TimingConfig;
import atlas.TrafficObservation;
import atlas.baseline.Phase;
import atlas.baseline.TrafficLightAlgorithm;
import java.util.List;

/**
 * Makes the plans of an evaluation run by one policy. The policies differ only in how a lane is scored. How
 * lanes are combined, when queues alone count and how green is shared out is the same as in
 * {@link AdaptivePlan}.
 *
 * @param lanes of all phases
 */
record EvaluationPlanner(List<SignalGroup> phases, List<PhaseLane> lanes, ControlPolicy policy) {
    /** @param fallbackReasons why only queues count, or empty if the plan was made as intended. Unmodifiable. */
    record Decision(CyclePlan plan, List<String> fallbackReasons) {
        Decision {
            fallbackReasons = List.copyOf(fallbackReasons);
        }
    }

    /** @param measured during the cycle before, or empty if there was none */
    Decision plan(ScenarioTraffic traffic, List<LaneCoverage> measured) {
        return plan(lanes.stream().map(traffic::queue).toList(), measured);
    }

    Decision plan(List<LaneQueue> queues, List<LaneCoverage> measured) {
        return switch (policy.method()) {
            case FIXED -> new Decision(CyclePlan.from(phases.stream()
                    .map(phase -> new ScoredPhase(phase.label(), 1)).toList(), TimingConfig.DEFAULT), List.of());
            case HISTORICAL -> historical(AdaptivePlan.observations(lanes, queues, measured), !measured.isEmpty());
            case D03 -> {
                AdaptivePlan plan = AdaptivePlan.of(phases, lanes, queues, measured,
                        ControlPolicy.scoring(policy.alpha().orElseThrow()), TimingConfig.DEFAULT);
                yield new Decision(plan.plan(), plan.fallbackReasons());
            }
        };
    }

    private Decision historical(List<TrafficObservation> observations, boolean hasPreviousCycle) {
        // Decides about the fallback, and gives the scores in that case. They do not depend on D03's settings.
        var check = SpeedDeficitScorer.score(observations, ScoringConfig.DEFAULT, hasPreviousCycle);
        // Without a fallback, only lanes that nobody waits in can lack a speed.
        List<ScoredPhase> laneScores = check.fallbackApplied() ? check.phases()
                : new TrafficLightAlgorithm().score(observations.stream()
                        .map(lane -> new Phase(lane.label(), lane.queue(), lane.speed().orElse(0)))
                        .toArray(Phase[]::new));
        return new Decision(CyclePlan.from(AdaptivePlan.phaseScores(phases, lanes, laneScores),
                TimingConfig.DEFAULT), check.fallbackReasons());
    }
}
