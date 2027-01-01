package atlas.evaluation;

import atlas.simulation.VehicleTrip;
import java.util.List;
import java.util.OptionalDouble;

/**
 * How long a group of vehicles waited. The wait of a vehicle is its time outside the simulated road plus its
 * time at 5 km/h or less on it. The two never overlap, and standing still is part of the second.
 *
 * <p>Nobody who arrived is left out. While a run is incomplete, some waits are not over, so that only the
 * counts can be used and everything else is empty.
 *
 * @param generated everyone who arrived, including the starting queue
 * @param runComplete whether all vehicles of the run have left, also those of other groups
 */
record WaitSummary(int generated, int completed, int outside, int onRoad, boolean runComplete,
        double externalSum, double externalMax, double slowSum, double slowMax, double waitSum, double waitMax) {
    static final WaitSummary NOTHING = new WaitSummary(0, 0, 0, 0, true, 0, 0, 0, 0, 0, 0);

    /** Of one vehicle, in seconds. */
    static double wait(VehicleTrip trip) {
        return trip.externalWaitSeconds() + trip.slowSeconds();
    }

    static WaitSummary of(List<VehicleTrip> trips, boolean runComplete) {
        int completed = 0;
        int outside = 0;
        double externalSum = 0;
        double externalMax = 0;
        double slowSum = 0;
        double slowMax = 0;
        double waitSum = 0;
        double waitMax = 0;
        for (VehicleTrip trip : trips) {
            if (trip.finished()) completed++;
            else if (trip.waitingOutside()) outside++;
            externalSum += trip.externalWaitSeconds();
            externalMax = Math.max(externalMax, trip.externalWaitSeconds());
            slowSum += trip.slowSeconds();
            slowMax = Math.max(slowMax, trip.slowSeconds());
            waitSum += wait(trip);
            waitMax = Math.max(waitMax, wait(trip));
        }
        return new WaitSummary(trips.size(), completed, outside, trips.size() - completed - outside, runComplete,
                externalSum, externalMax, slowSum, slowMax, waitSum, waitMax);
    }

    /** Of both groups together. Every vehicle has the same weight. */
    WaitSummary plus(WaitSummary other) {
        return new WaitSummary(generated + other.generated, completed + other.completed, outside + other.outside,
                onRoad + other.onRoad, runComplete && other.runComplete, externalSum + other.externalSum,
                Math.max(externalMax, other.externalMax), slowSum + other.slowSum, Math.max(slowMax, other.slowMax),
                waitSum + other.waitSum, Math.max(waitMax, other.waitMax));
    }

    private OptionalDouble known(double value) {
        return runComplete && generated > 0 ? OptionalDouble.of(value) : OptionalDouble.empty();
    }

    OptionalDouble totalWait() {
        return known(waitSum);
    }

    OptionalDouble meanWait() {
        return known(waitSum / generated);
    }

    OptionalDouble maxWait() {
        return known(waitMax);
    }

    OptionalDouble meanExternal() {
        return known(externalSum / generated);
    }

    OptionalDouble maxExternal() {
        return known(externalMax);
    }

    OptionalDouble meanSlow() {
        return known(slowSum / generated);
    }

    OptionalDouble maxSlow() {
        return known(slowMax);
    }
}
