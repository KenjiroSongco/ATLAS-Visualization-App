package atlas.simulation;

import static atlas.simulation.ApproachTraffic.STEP;

import atlas.simulation.EvaluationPlanner.Decision;
import atlas.simulation.SpeedSensors.Reception;
import java.util.ArrayList;
import java.util.List;

/**
 * Cycle after cycle like a {@link ContinuousRun}, but under any policy and with a record of every cycle
 * instead of events and explanations for display.
 */
final class EvaluationRun extends JunctionRun<ScenarioTraffic> {
    private final EvaluationPlanner planner;
    private final SpeedSensors sensors;
    /** Those that are over. */
    private final List<EvaluatedCycle> cycles = new ArrayList<>();
    private Decision decision;
    /** The number of steps taken before the current cycle. */
    private long cycleStart;

    private EvaluationRun(EvaluationPlanner planner, Decision first, ScenarioTraffic traffic, Reception reception) {
        super(first.plan(), planner.phases(), traffic);
        this.planner = planner;
        decision = first;
        sensors = new SpeedSensors(planner.lanes(), reception);
        sensors.start(0, traffic);
    }

    static EvaluationRun start(EvaluationPlanner planner, ScenarioTraffic traffic, Reception reception) {
        return new EvaluationRun(planner, planner.plan(traffic, List.of()), traffic, reception);
    }

    @Override void stepEnded() {
        traffic().ledger().stepEnded(steps() * STEP);
        if (complete()) {
            cycles.add(currentCycle());
            cycleStart = steps();
            decision = planner.plan(traffic(), sensors.coverage());
            startCycle(decision.plan());
            sensors.start(cycles.size(), traffic());
        } else if ((steps() - cycleStart) % TrafficSimulation.STEPS_PER_SECOND == 0) sensors.sample(traffic());
    }

    private EvaluatedCycle currentCycle() {
        return new EvaluatedCycle(cycles.size(), cycleStart * STEP, (steps() - cycleStart) * STEP, complete(),
                plan(), overruns(), decision.fallbackReasons());
    }

    /** All so far. One that is only about to begin is left out. */
    List<EvaluatedCycle> cycles() {
        List<EvaluatedCycle> all = new ArrayList<>(cycles);
        if (steps() > cycleStart) all.add(currentCycle());
        return all;
    }

    @Override public int cycleIndex() {
        return cycles.size();
    }

    @Override public long cycleNanos() {
        return nanos() - cycleStart * STEP_NANOS;
    }
}
