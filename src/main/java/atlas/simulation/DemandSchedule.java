package atlas.simulation;

import atlas.road.Approach;
import atlas.road.Connection;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.simulation.QueueScore.Queued;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Every vehicle that a demand brings to a road during one cycle: when it arrives, where it goes and what it
 * is like. All of this is drawn from the seed, so it depends on nothing that happens on the road. Runs of
 * several cycles draw the same vehicles and then go on, see {@link #arrivals}.
 *
 * <p>Each arm has random numbers of its own. Changing one arm's demand leaves the traffic of the others
 * as it was.
 *
 * @param trips by arm and then in the order of arrival. Unmodifiable.
 */
record DemandSchedule(List<Trip> trips) {
    /**
     * Arrivals are planned up to this many seconds. Longer than the cycle, because overruns make a run
     * longer than its plan.
     */
    static final int LAST_ARRIVAL = 300;

    /**
     * One vehicle.
     *
     * @param arrival in seconds, or 0 if it waits at the start
     * @param connection the lanes it uses, which permit its turn
     * @param extraGap metres that it leaves to the vehicle ahead at the start, on top of the usual gap
     */
    record Trip(int id, double arrival, Connection connection, VehicleType type, double topSpeed,
            double acceleration, int variant, double extraGap) {
        Movement movement() {
            return connection.movement();
        }

        boolean waitsAtStart() {
            return arrival == 0;
        }
    }

    /** Gives the vehicles of one arm one by one. */
    interface Source {
        /** The next vehicle, in the order of arrival, or null if there will be no more. */
        Trip next();
    }

    DemandSchedule {
        trips = List.copyOf(trips);
    }

    /** @param demand without problems on the road */
    static DemandSchedule of(RoadLayout road, VehicleMix vehicles, Demand demand) {
        List<Trip> trips = new ArrayList<>();
        for (ArmArrivals arm : arrivals(road, vehicles, demand, LAST_ARRIVAL))
            for (Trip trip = arm.next(); trip != null; trip = arm.next()) trips.add(trip);
        return new DemandSchedule(trips);
    }

    /**
     * The same vehicles, but drawn only when they are needed. There is one source for every approach.
     *
     * @param until nobody arrives from this many seconds on. May be infinity.
     */
    static List<ArmArrivals> arrivals(RoadLayout road, VehicleMix vehicles, Demand demand, double until) {
        return Stream.of(Approach.values())
                .map(approach -> new ArmArrivals(road, vehicles, demand, approach, until)).toList();
    }

    /** Who waits in each inbound lane at the start, front to back, whether or not all fit on the road. */
    List<List<Queued>> queues(RoadLayout road) {
        List<List<Queued>> lanes = new ArrayList<>();
        for (Approach approach : Approach.values())
            for (int i = 0; i < road.arm(approach).inboundLanes(); i++) {
                int lane = i;
                // Every exit is open at the start.
                lanes.add(trips.stream().filter(Trip::waitsAtStart)
                        .filter(trip -> trip.movement().approach() == approach && trip.connection().lane() == lane)
                        .map(trip -> new Queued(trip.id(), trip.movement(), false)).toList());
            }
        return lanes;
    }
}
