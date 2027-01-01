package atlas.simulation;

import static atlas.simulation.ApproachTraffic.STEP;

import atlas.road.Approach;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.function.Consumer;

/**
 * Keeps the books on all vehicles of one run. It only watches: nothing in the simulation reads it.
 *
 * <p>The traffic takes a whole step as soon as any part of it is shown. What it reports during the step is
 * therefore set aside until {@link #stepEnded}. Each step costs time only for the vehicles on the road,
 * however many wait outside.
 */
final class TrafficLedger {
    /** A vehicle that has not finished. */
    private static final class Entry {
        final ScenarioCar car;
        /** Where and how fast it would begin if nobody was in its way. */
        double freeFront = ApproachTraffic.ENTRY;
        double freeSpeed;
        /** Or NaN while it waits outside. */
        double admitted = Double.NaN;
        double speed;
        long slowSteps;
        long stoppedSteps;
        long movingSteps;
        int stops;

        Entry(ScenarioCar car) {
            this.car = car;
            freeSpeed = car.topSpeed;
        }

        boolean outside() {
            return Double.isNaN(admitted);
        }

        VehicleTrip trip(double now, OptionalDouble exit, OptionalDouble unimpeded) {
            return new VehicleTrip(car.id, car.approach(), car.movement().turn(), car.lane(), car.type(), car.arrival,
                    outside() ? OptionalDouble.empty() : OptionalDouble.of(admitted), exit,
                    (outside() ? now : admitted) - car.arrival, slowSteps * STEP, stoppedSteps * STEP,
                    movingSteps * STEP, stops, unimpeded);
        }
    }

    /** One approach. */
    private static final class Tally {
        long generated;
        int outside;
        int onRoad;
        long completed;
        int slowNow;
        int stoppedNow;
        /** The sum of the arrival times of those outside, so that their waits need not be added up one by one. */
        double arrivalsOutside;
        /** Of those who have been admitted. */
        double externalWait;
        long slowSteps;
        long stoppedSteps;
        long movingSteps;
        long stops;
        double travel;
        double delay;

        TrafficTotals totals(double now) {
            return new TrafficTotals(generated, outside, onRoad, completed, slowNow, stoppedNow,
                    externalWait + outside * now - arrivalsOutside, slowSteps * STEP, stoppedSteps * STEP,
                    movingSteps * STEP, stops, travel, delay);
        }
    }

    /** As the vehicle was when it was placed on the road. */
    private record Admission(ScenarioCar car, double front, double speed) {}

    private final List<ScenarioCar> newArrivals = new ArrayList<>();
    private final List<Admission> newAdmissions = new ArrayList<>();

    private final Map<Approach, Tally> tallies = new EnumMap<>(Approach.class);
    /** By id, in the order of arrival. */
    private final Map<Integer, Entry> unfinished = new LinkedHashMap<>();
    private final List<Entry> onRoad = new ArrayList<>();
    private final Deque<VehicleTrip> recent = new ArrayDeque<>();
    private Consumer<VehicleTrip> completions = trip -> {};
    /** The end of the last whole step, in seconds since the start of the run. */
    private double time;

    /** Made when they are asked for, and null once they are out of date. */
    private TripSample sample;
    private TrafficAnalytics analytics;

    TrafficLedger() {
        for (Approach approach : Approach.values()) tallies.put(approach, new Tally());
    }

    private Tally tally(Entry entry) {
        return tallies.get(entry.car.approach());
    }

    void arrived(ScenarioCar car) {
        newArrivals.add(car);
    }

    /** Called once the vehicle has been placed on the road. */
    void admitted(ScenarioCar car) {
        newAdmissions.add(new Admission(car, car.front, car.speed));
    }

    /** Called once, after the starting queue has been reported and before anything moves. */
    void start() {
        // Unimpeded, those on the road set out from where they stand. The others would drive in at 0 s.
        for (Admission admission : takeOver(0)) {
            Entry entry = unfinished.get(admission.car().id);
            entry.freeFront = admission.front();
            entry.freeSpeed = admission.speed();
        }
        for (Entry entry : onRoad) countNow(entry, tally(entry));
    }

    /** Called at the end of every step, when the vehicles are where they are shown. */
    void stepEnded(double now) {
        takeOver(now - STEP);
        for (Tally tally : tallies.values()) tally.slowNow = tally.stoppedNow = 0;
        for (Iterator<Entry> entries = onRoad.iterator(); entries.hasNext();) {
            Entry entry = entries.next();
            Tally tally = tally(entry);
            moved(entry, tally);
            if (ScenarioTraffic.hasLeft(entry.car)) {
                entries.remove();
                complete(entry, tally, now);
            } else countNow(entry, tally);
        }
        time = now;
        analytics = null;
    }

    /** Books what was reported since the last time. Returns who got onto the road. */
    private List<Admission> takeOver(double stepStart) {
        for (ScenarioCar car : newArrivals) {
            Entry entry = new Entry(car);
            unfinished.put(car.id, entry);
            Tally tally = tally(entry);
            tally.generated++;
            tally.outside++;
            tally.arrivalsOutside += car.arrival;
        }
        newArrivals.clear();
        if (newAdmissions.isEmpty()) return List.of();
        List<Admission> admissions = List.copyOf(newAdmissions);
        newAdmissions.clear();
        for (Admission admission : admissions) {
            Entry entry = unfinished.get(admission.car().id);
            entry.admitted = stepStart;
            entry.speed = admission.speed();
            onRoad.add(entry);
            Tally tally = tally(entry);
            tally.onRoad++;
            tally.outside--;
            tally.externalWait += stepStart - entry.car.arrival;
            // Starting again from 0 keeps rounding errors from adding up.
            tally.arrivalsOutside = tally.outside == 0 ? 0 : tally.arrivalsOutside - entry.car.arrival;
        }
        return admissions;
    }

    /** A vehicle has one speed during each step, so the whole step counts as slow or as moving. */
    private static void moved(Entry entry, Tally tally) {
        double speed = entry.car.speed;
        if (speed <= LaneQueue.MOST_SPEED) {
            entry.slowSteps++;
            tally.slowSteps++;
        } else {
            entry.movingSteps++;
            tally.movingSteps++;
        }
        if (speed == 0) {
            entry.stoppedSteps++;
            tally.stoppedSteps++;
            if (entry.speed > 0) {
                entry.stops++;
                tally.stops++;
            }
        }
        entry.speed = speed;
    }

    private static void countNow(Entry entry, Tally tally) {
        if (entry.speed <= LaneQueue.MOST_SPEED) tally.slowNow++;
        if (entry.speed == 0) tally.stoppedNow++;
    }

    private void complete(Entry entry, Tally tally, double now) {
        unfinished.remove(entry.car.id);
        VehicleTrip trip = entry.trip(now, OptionalDouble.of(now),
                OptionalDouble.of(entry.car.unimpededSteps(entry.freeFront, entry.freeSpeed) * STEP));
        tally.onRoad--;
        tally.completed++;
        tally.travel += trip.elapsedSeconds();
        tally.delay += trip.delaySeconds().orElseThrow();
        recent.add(trip);
        if (recent.size() > TripSample.MOST_TRIPS) recent.remove();
        sample = null;
        completions.accept(trip);
    }

    /** Whom to tell about every vehicle that finishes from now on, as only the latest are kept here. */
    void onCompletion(Consumer<VehicleTrip> completions) {
        this.completions = completions;
    }

    private long nanos() {
        return (long) (time * TrafficSimulation.NANOS_PER_SECOND);
    }

    TrafficAnalytics analytics() {
        if (analytics != null) return analytics;
        Map<Approach, TrafficTotals> approaches = new EnumMap<>(Approach.class);
        tallies.forEach((approach, tally) -> approaches.put(approach, tally.totals(time)));
        TrafficTotals all = approaches.values().stream().reduce(TrafficTotals::plus).orElseThrow();
        if (sample == null) sample = TripSample.of(recent, all.completed());
        analytics = new TrafficAnalytics(nanos(), all, approaches, sample);
        return analytics;
    }

    /** The latest completed trips, oldest first. */
    List<VehicleTrip> recentTrips() {
        return List.copyOf(recent);
    }

    /** @throws IllegalArgumentException if the offset is negative or the limit is not a possible page size */
    UnfinishedPage unfinished(int offset, int limit) {
        if (offset < 0 || limit < 0 || limit > UnfinishedPage.MOST_TRIPS)
            throw new IllegalArgumentException("No page of " + limit + " vehicles from " + offset);
        return new UnfinishedPage(nanos(), unfinished.size(), offset, unfinished.values().stream()
                .skip(offset).limit(limit)
                .map(entry -> entry.trip(time, OptionalDouble.empty(), OptionalDouble.empty())).toList());
    }
}
