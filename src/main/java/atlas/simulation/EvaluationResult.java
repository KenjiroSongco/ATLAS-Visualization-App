package atlas.simulation;

import java.util.List;

/**
 * What came of one evaluation run.
 *
 * @param trips one for every generated vehicle, in the order of {@link EvaluationCase#arrivals}. The times of
 *     those that have not finished go up to the end of the run. Unmodifiable.
 * @param endSeconds when everyone had left, but not before arrivals ended, or else the deadline
 * @param cycles all that took any time. Unmodifiable.
 */
public record EvaluationResult(List<VehicleTrip> trips, double endSeconds, List<EvaluatedCycle> cycles) {
    public EvaluationResult {
        trips = List.copyOf(trips);
        cycles = List.copyOf(cycles);
    }

    /** Whether everyone has left. */
    public boolean complete() {
        return trips.stream().allMatch(VehicleTrip::finished);
    }
}
