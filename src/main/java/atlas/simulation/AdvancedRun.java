package atlas.simulation;

import atlas.CyclePlan;
import java.util.List;

/** A run of the advanced demonstration. */
final class AdvancedRun extends JunctionRun<AdvancedTraffic> {
    AdvancedRun(CyclePlan plan, List<SignalGroup> groups, AdvancedTraffic traffic) {
        super(plan, groups, traffic);
    }
}
