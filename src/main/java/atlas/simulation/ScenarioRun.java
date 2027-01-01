package atlas.simulation;

import static atlas.simulation.ApproachTraffic.STEP;

import atlas.CyclePlan;
import java.util.List;
import java.util.Optional;

/** One cycle on an applied road, with a record of what happens. The record changes nothing in the run. */
class ScenarioRun extends JunctionRun<ScenarioTraffic> {
    private final EventLog events = new EventLog();
    private PlanExplanation explanation;

    /** @param explanation of the same plan */
    ScenarioRun(CyclePlan plan, PlanExplanation explanation, List<SignalGroup> phases, ScenarioTraffic traffic) {
        super(plan, phases, traffic);
        recordCycle(0, explanation);
    }

    /** To be called as a cycle starts. */
    final void recordCycle(int index, PlanExplanation explanation) {
        this.explanation = explanation;
        events.cycleStarted(index, steps() * STEP, explanation.fallbackReasons());
    }

    @Override void stepEnded() {
        double now = steps() * STEP;
        traffic().ledger().stepEnded(now);
        if (holding() && !events.overrunning()) events.overrunStarted(signal().phase().label(), now);
        else if (!holding() && events.overrunning()) events.overrunEnded(now);
        if (complete()) events.cycleEnded(now);
    }

    @Override public Optional<TrafficAnalytics> analytics() {
        return Optional.of(traffic().ledger().analytics());
    }

    @Override public UnfinishedPage unfinished(int offset, int limit) {
        return traffic().ledger().unfinished(offset, limit);
    }

    @Override public List<VehicleTrip> recentTrips() {
        return traffic().ledger().recentTrips();
    }

    @Override public List<RunEvent> events() {
        // The last step may not have ended yet.
        return events.events(nanos() / STEP_NANOS * STEP);
    }

    @Override public Optional<PlanExplanation> explanation() {
        return Optional.of(explanation);
    }
}
