package atlas.simulation;

import atlas.CyclePlan;
import atlas.ScoredPhase;
import atlas.ScoringConfig;
import atlas.ScoringMode;
import atlas.SpeedDeficitScorer;
import atlas.SpeedSummary;
import atlas.TimingConfig;
import atlas.TrafficObservation;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * A plan made for one cycle from the queues at its start and the speeds measured during the cycle before,
 * with everything it is based on. Every lane that a phase serves gets a score of its own by the
 * experimental D03 model. The score of the phase combines them, giving most weight to its busiest lane.
 *
 * @param mode how all lanes were scored
 * @param fallbackReasons why only queues count, for display. Empty unless that is the mode. Unmodifiable.
 * @param lanes every lane of every phase, also the empty ones, in the order of the phases. Unmodifiable.
 */
public record AdaptivePlan(CyclePlan plan, ScoringMode mode, List<String> fallbackReasons, List<Lane> lanes) {
    /** The weight of the busiest lane. The mean of all lanes of the phase has the rest. */
    public static final double BUSIEST_LANE_WEIGHT = 0.7;

    /**
     * @param queueOnRoad waiting vehicles on the simulated road that the phase could release
     * @param queueOutside the known backlog behind them, which the sensors cannot see
     * @param speed the measurements of the cycle before, or empty in the first cycle
     */
    public record Lane(PhaseLane lane, int queueOnRoad, int queueOutside, Optional<SpeedSummary> speed,
            double score) {
        /** What the score is based on. */
        public int queue() {
            return queueOnRoad + queueOutside;
        }
    }

    public AdaptivePlan {
        fallbackReasons = List.copyOf(fallbackReasons);
        lanes = List.copyOf(lanes);
    }

    /**
     * @param lanes of all phases
     * @param queues one for each lane
     * @param measured during the cycle before, one for each lane, or empty if there was none
     */
    static AdaptivePlan of(List<SignalGroup> phases, List<PhaseLane> lanes, List<LaneQueue> queues,
            List<LaneCoverage> measured, ScoringConfig scoring, TimingConfig timing) {
        boolean hasPreviousCycle = !measured.isEmpty();
        List<TrafficObservation> observations = new ArrayList<>();
        for (int i = 0; i < lanes.size(); i++)
            observations.add(new TrafficObservation(lanes.get(i).label(), queues.get(i).total(),
                    hasPreviousCycle ? measured.get(i).speed().speed() : OptionalDouble.empty()));
        // All at once, so that one missing speed makes every lane of every phase fall back.
        var result = SpeedDeficitScorer.score(observations, scoring, hasPreviousCycle);

        List<Lane> scored = new ArrayList<>();
        for (int i = 0; i < lanes.size(); i++)
            scored.add(new Lane(lanes.get(i), queues.get(i).onRoad(), queues.get(i).outside(),
                    hasPreviousCycle ? Optional.of(measured.get(i).speed()) : Optional.empty(),
                    result.phases().get(i).score()));
        List<ScoredPhase> scores = phases.stream().map(phase -> new ScoredPhase(phase.label(),
                combined(scored.stream().filter(lane -> lane.lane().phase().equals(phase))
                        .mapToDouble(Lane::score).toArray()))).toList();
        return new AdaptivePlan(CyclePlan.from(scores, timing), result.mode(), result.fallbackReasons(), scored);
    }

    /** 0.7 of the highest score and 0.3 of the mean, written so that a single lane keeps its exact score. */
    static double combined(double... laneScores) {
        double mean = mean(laneScores);
        return mean + BUSIEST_LANE_WEIGHT * (highest(laneScores) - mean);
    }

    static double highest(double... laneScores) {
        double highest = 0;
        for (double score : laneScores) highest = Math.max(highest, score);
        return highest;
    }

    static double mean(double... laneScores) {
        double sum = 0;
        for (double score : laneScores) sum += score;
        return sum / laneScores.length;
    }
}
