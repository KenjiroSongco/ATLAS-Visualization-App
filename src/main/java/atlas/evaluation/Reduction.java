package atlas.evaluation;

import atlas.simulation.VehicleTrip;
import java.util.List;
import java.util.OptionalDouble;

/**
 * By how many percent the mean wait is lower than with fixed signals. Negative if it is higher.
 *
 * @param percent empty unless the status is COMPUTED
 */
record Reduction(Status status, OptionalDouble percent) {
    enum Status {
        COMPUTED,
        /** These are the fixed signals themselves. */
        BASELINE,
        /** The two runs did not have the same vehicles. */
        UNMATCHED,
        /** At least one of the two runs had vehicles left at the deadline. */
        INCOMPLETE,
        NO_VEHICLES,
        /** Nobody waited with fixed signals, so there is nothing to compare with. */
        ZERO_BASELINE
    }

    static final Reduction BASELINE = none(Status.BASELINE);

    static Reduction none(Status status) {
        return new Reduction(status, OptionalDouble.empty());
    }

    /** @param matched whether both had the same vehicles, see {@link #matched} */
    static Reduction between(WaitSummary fixed, WaitSummary candidate, boolean matched) {
        if (!matched || fixed.generated() != candidate.generated()) return none(Status.UNMATCHED);
        if (!fixed.runComplete() || !candidate.runComplete()) return none(Status.INCOMPLETE);
        if (fixed.generated() == 0) return none(Status.NO_VEHICLES);
        double baseline = fixed.meanWait().orElseThrow();
        if (baseline == 0) return none(Status.ZERO_BASELINE);
        return new Reduction(Status.COMPUTED,
                OptionalDouble.of(100 * (baseline - candidate.meanWait().orElseThrow()) / baseline));
    }

    /** Whether the same vehicles arrived at the same times in the same lanes, in the same order. */
    static boolean matched(List<VehicleTrip> fixed, List<VehicleTrip> candidate) {
        if (fixed.size() != candidate.size()) return false;
        for (int i = 0; i < fixed.size(); i++) {
            VehicleTrip a = fixed.get(i);
            VehicleTrip b = candidate.get(i);
            if (a.id() != b.id() || a.approach() != b.approach() || a.turn() != b.turn() || a.lane() != b.lane()
                    || a.type() != b.type() || a.arrivalSeconds() != b.arrivalSeconds()) return false;
        }
        return true;
    }
}
