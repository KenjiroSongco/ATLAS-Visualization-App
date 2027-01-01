package atlas.simulation;

import atlas.CyclePlan;
import atlas.ScoringConfig;
import atlas.TimingConfig;
import atlas.simulation.SpeedSensors.Reception;
import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;

/**
 * Cycle after cycle without an end. The next cycle starts in the very step in which the last clearance is
 * over, including any hold, and the traffic never notices. Of the past, only the last cycle is kept.
 */
final class ContinuousRun extends JunctionRun<ScenarioTraffic> {
    private final List<SignalGroup> phases;
    private final List<PhaseLane> lanes;
    /** For each cycle, or null if the first plan is repeated. */
    private final IntFunction<TimingConfig> timing;
    private final SpeedSensors sensors;

    private int cycle;
    /** The number of steps taken before the current cycle. */
    private long cycleStart;
    private AdaptivePlan adaptivePlan;
    private CompletedCycle previous;

    private ContinuousRun(CyclePlan plan, AdaptivePlan adaptivePlan, List<SignalGroup> phases,
            List<PhaseLane> lanes, ScenarioTraffic traffic, IntFunction<TimingConfig> timing, Reception reception) {
        super(plan, phases, traffic);
        this.adaptivePlan = adaptivePlan;
        this.phases = phases;
        this.lanes = lanes;
        this.timing = timing;
        sensors = new SpeedSensors(lanes, reception);
        sensors.start(cycle, traffic);
    }

    static ContinuousRun fixed(CyclePlan plan, List<SignalGroup> phases, List<PhaseLane> lanes,
            ScenarioTraffic traffic) {
        return new ContinuousRun(plan, null, phases, lanes, traffic, null, Reception.IDEAL);
    }

    /** @param timing for each cycle, counting from 0 */
    static ContinuousRun adaptive(List<SignalGroup> phases, List<PhaseLane> lanes, ScenarioTraffic traffic,
            IntFunction<TimingConfig> timing, Reception reception) {
        AdaptivePlan first = plan(phases, lanes, traffic, List.of(), timing.apply(0));
        return new ContinuousRun(first.plan(), first, phases, lanes, traffic, timing, reception);
    }

    private static AdaptivePlan plan(List<SignalGroup> phases, List<PhaseLane> lanes, ScenarioTraffic traffic,
            List<LaneCoverage> measured, TimingConfig timing) {
        List<LaneQueue> queues = lanes.stream().map(traffic::queue).toList();
        return AdaptivePlan.of(phases, lanes, queues, measured, ScoringConfig.DEFAULT, timing);
    }

    @Override void stepEnded() {
        long taken = steps() - cycleStart;
        // The end of a cycle is the start of the next one, so it is only measured there.
        if (complete()) startNextCycle(taken);
        else if (taken % TrafficSimulation.STEPS_PER_SECOND == 0) sensors.sample(traffic());
    }

    private void startNextCycle(long taken) {
        previous = new CompletedCycle(cycle, plan().cycleSeconds(), taken * ApproachTraffic.STEP);
        cycle++;
        cycleStart = steps();
        if (timing != null)
            adaptivePlan = plan(phases, lanes, traffic(), sensors.coverage(), timing.apply(cycle));
        startCycle(timing == null ? plan() : adaptivePlan.plan());
        sensors.start(cycle, traffic());
    }

    @Override public int cycleIndex() {
        return cycle;
    }

    @Override public long cycleNanos() {
        return nanos() - cycleStart * STEP_NANOS;
    }

    @Override public Optional<CompletedCycle> previousCycle() {
        return Optional.ofNullable(previous);
    }

    @Override public Optional<AdaptivePlan> adaptivePlan() {
        return Optional.ofNullable(adaptivePlan);
    }

    @Override public List<LaneCoverage> coverage() {
        return sensors.coverage();
    }
}
