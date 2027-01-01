package atlas.simulation;

import atlas.CyclePlan;
import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.RoadGeometry;
import atlas.simulation.QueueScore.Queued;
import atlas.simulation.SpeedSensors.Reception;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/**
 * Gives the runs of one scenario. Runs of the same kind are all the same, and all kinds start with the same
 * traffic. The schedule and the plan are made once. The plan comes from the vehicles that wait at the
 * start, counted as in decision O-03. Only adaptive runs make plans of their own.
 */
final class ScenarioRuns implements Supplier<JunctionRun<ScenarioTraffic>> {
    private final RoadScenario scenario;
    private final RoadGeometry geometry;
    private final List<SignalGroup> phases;
    private final List<PhaseLane> lanes;
    private final DemandSchedule schedule;
    private final CyclePlan plan;
    private final PlanExplanation explanation;

    ScenarioRuns(RoadScenario scenario) {
        this.scenario = scenario;
        geometry = new RoadGeometry(scenario.road());
        phases = scenario.phases();
        lanes = PhaseLane.of(scenario.road(), phases);
        schedule = DemandSchedule.of(scenario.road(), scenario.vehicles(), scenario.demand());
        List<List<Queued>> queues = schedule.queues(scenario.road());
        plan = CyclePlan.from(AdvancedSeeder.score(phases, queues), TimingConfig.DEFAULT);
        explanation = PlanExplanation.ofStartingQueue(plan, phases, lanes, lanes.stream()
                .map(lane -> QueueScore.of(lane.phase(), List.of(queues.get(place(lane))))).toList(),
                TimingConfig.DEFAULT);
    }

    /** Where the queues of the schedule, which come by approach and then by lane, have this lane. */
    private int place(PhaseLane lane) {
        int place = lane.lane();
        for (Approach approach : Approach.values())
            if (approach.ordinal() < lane.approach().ordinal()) place += scenario.road().arm(approach).inboundLanes();
        return place;
    }

    DemandSchedule schedule() {
        return schedule;
    }

    private ScenarioTraffic traffic(double lastArrival) {
        return new ScenarioTraffic(geometry, DemandSchedule.arrivals(
                scenario.road(), scenario.vehicles(), scenario.demand(), lastArrival));
    }

    /** A single cycle. */
    @Override public JunctionRun<ScenarioTraffic> get() {
        return new ScenarioRun(plan, explanation, phases, traffic(DemandSchedule.LAST_ARRIVAL));
    }

    /** The same plan again and again. */
    ContinuousRun fixed() {
        return ContinuousRun.fixed(plan, explanation, phases, lanes, traffic(Double.POSITIVE_INFINITY));
    }

    /** A new plan for every cycle. */
    ContinuousRun adaptive() {
        return adaptive(cycle -> TimingConfig.DEFAULT, Reception.IDEAL);
    }

    ContinuousRun adaptive(IntFunction<TimingConfig> timing, Reception reception) {
        return ContinuousRun.adaptive(phases, lanes, traffic(Double.POSITIVE_INFINITY), timing, reception);
    }
}
