package atlas.simulation;

import atlas.CyclePlan;
import atlas.TimingConfig;
import atlas.road.RoadGeometry;
import java.util.List;
import java.util.function.Supplier;

/**
 * Gives the runs of one scenario, which are all the same. The schedule and the plan are made once. The plan
 * comes from the vehicles that wait at the start, counted as in decision O-03, and does not change later.
 */
final class ScenarioRuns implements Supplier<JunctionRun<ScenarioTraffic>> {
    private final RoadGeometry geometry;
    private final List<SignalGroup> phases;
    private final DemandSchedule schedule;
    private final CyclePlan plan;

    ScenarioRuns(RoadScenario scenario) {
        geometry = new RoadGeometry(scenario.road());
        phases = scenario.phases();
        schedule = DemandSchedule.of(scenario.road(), scenario.vehicles(), scenario.demand());
        plan = CyclePlan.from(AdvancedSeeder.score(phases, schedule.queues(scenario.road())), TimingConfig.DEFAULT);
    }

    DemandSchedule schedule() {
        return schedule;
    }

    @Override public JunctionRun<ScenarioTraffic> get() {
        return new JunctionRun<>(plan, phases, new ScenarioTraffic(geometry, schedule.trips()));
    }
}
