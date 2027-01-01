package atlas.simulation;

import atlas.Allocator;
import atlas.CyclePlan;
import atlas.PhaseInterval;
import atlas.ScoredPhase;
import atlas.ScoringConfig;
import atlas.ScoringMode;
import atlas.SpeedSummary;
import atlas.TimingConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * How the plan of a cycle came about, from what was observed in each lane to the greens. There are two ways:
 * an adaptive plan scores each lane by the experimental D03 model, or by its queue alone as a fallback, and
 * combines the lanes of a phase as in {@link AdaptivePlan}. The plan of a single cycle or of the fixed mode
 * uses no speeds and no weights: each phase counts the vehicles of the starting queue that it could release.
 *
 * @param mode how an adaptive plan was scored, or empty for a plan from the starting queue
 * @param scoring the settings of the D03 model, or empty for a plan from the starting queue
 * @param fallbackReasons empty unless the mode is a fallback. Unmodifiable.
 * @param phases in the order of the cycle. Unmodifiable.
 * @param allocation how the budget of green was shared out. Its phases have the same order.
 */
public record PlanExplanation(Optional<ScoringMode> mode, Optional<ScoringConfig> scoring,
        List<String> fallbackReasons, TimingConfig timing, List<Phase> phases, Allocator.Trace allocation) {
    /**
     * @param queue the waiting vehicles that the phase could release, on the road and outside
     * @param queueOutside how many of them wait outside, or empty for a plan from the starting queue, which
     *     does not tell them apart
     * @param speed measured in the cycle before, or empty if there was none or the plan uses no speeds
     */
    public record Lane(PhaseLane lane, int queue, OptionalInt queueOutside, Optional<SpeedSummary> speed,
            double score) {
        /** What the score makes of each waiting vehicle, which is 1 if only queues count. Empty without a queue. */
        public OptionalDouble weight() {
            return queue == 0 ? OptionalDouble.empty() : OptionalDouble.of(score / queue);
        }
    }

    /**
     * @param lanes every lane that the phase serves, also the empty ones. Unmodifiable.
     * @param highestLaneScore weighted with {@link AdaptivePlan#BUSIEST_LANE_WEIGHT}, or empty for a plan from
     *     the starting queue, where the score is the sum of the lanes
     * @param meanLaneScore has the rest of the weight. Empty in the same case.
     * @param interval the score, the final green and the place in the cycle
     */
    public record Phase(SignalGroup group, List<Lane> lanes, OptionalDouble highestLaneScore,
            OptionalDouble meanLaneScore, PhaseInterval interval) {
        public Phase {
            lanes = List.copyOf(lanes);
        }
    }

    public PlanExplanation {
        fallbackReasons = List.copyOf(fallbackReasons);
        phases = List.copyOf(phases);
    }

    /** Seconds of green for all phases together: the cycle without its clearances. */
    public double greenBudget() {
        return allocation.budget();
    }

    /** What one phase got in each round of the allocation. */
    public List<Allocator.Share> shares(int phase) {
        return allocation.rounds().stream().map(round -> round.shares().get(phase)).toList();
    }

    static PlanExplanation of(AdaptivePlan plan, List<SignalGroup> groups, ScoringConfig scoring,
            TimingConfig timing) {
        List<Phase> phases = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            SignalGroup group = groups.get(i);
            List<Lane> lanes = plan.lanes().stream().filter(lane -> lane.lane().phase().equals(group))
                    .map(lane -> new Lane(lane.lane(), lane.queue(), OptionalInt.of(lane.queueOutside()),
                            lane.speed(), lane.score())).toList();
            double[] scores = lanes.stream().mapToDouble(Lane::score).toArray();
            phases.add(new Phase(group, lanes, OptionalDouble.of(AdaptivePlan.highest(scores)),
                    OptionalDouble.of(AdaptivePlan.mean(scores)), plan.plan().intervals().get(i)));
        }
        return new PlanExplanation(Optional.of(plan.mode()), Optional.of(scoring), plan.fallbackReasons(), timing,
                phases, trace(plan.plan(), timing));
    }

    /**
     * @param lanes of all phases
     * @param queues how many vehicles of the starting queue each of them counts
     */
    static PlanExplanation ofStartingQueue(CyclePlan plan, List<SignalGroup> groups, List<PhaseLane> lanes,
            List<Integer> queues, TimingConfig timing) {
        List<Phase> phases = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            List<Lane> served = new ArrayList<>();
            for (int j = 0; j < lanes.size(); j++)
                if (lanes.get(j).phase().equals(groups.get(i)))
                    served.add(new Lane(lanes.get(j), queues.get(j), OptionalInt.empty(), Optional.empty(),
                            queues.get(j)));
            phases.add(new Phase(groups.get(i), served, OptionalDouble.empty(), OptionalDouble.empty(),
                    plan.intervals().get(i)));
        }
        return new PlanExplanation(Optional.empty(), Optional.empty(), List.of(), timing, phases,
                trace(plan, timing));
    }

    /** By the allocator itself, from the scores in the plan, so the greens are exactly those of the plan. */
    private static Allocator.Trace trace(CyclePlan plan, TimingConfig timing) {
        return Allocator.trace(plan.intervals().stream()
                .map(phase -> new ScoredPhase(phase.label(), phase.score())).toList(), timing);
    }
}
