package atlas.simulation;

import atlas.PhaseInterval;
import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Makes up the traffic for a demonstration: who is waiting at the start and who arrives when. The same
 * seed always gives the same traffic.
 *
 * <p>The numbers are illustrative, not measured. Approaches with a higher phase score get more cars, so
 * that the plan suits what is seen on the road.
 */
final class TrafficSeeder {
    /** Shared out over all approaches. Each then gets up to MORE_WAITING extra. */
    private static final double WAITING_CARS = 14;
    private static final int MORE_WAITING = 2;
    private static final double MORE_STANDING_GAP = 0.8;
    /** Shared out over all approaches. */
    private static final double ARRIVALS_PER_SECOND = 0.45;
    private static final double MIN_SECONDS_BETWEEN_ARRIVALS = 2.2;

    private TrafficSeeder() {}

    static List<ApproachTraffic> seed(IntersectionGeometry geometry, SignalProgram signals, long seed) {
        var random = new Random(seed);
        List<PhaseInterval> phases = signals.plan().intervals();
        double totalScore = phases.stream().mapToDouble(PhaseInterval::score).sum();
        List<ApproachTraffic> traffic = new ArrayList<>();
        for (int i = 0; i < phases.size(); i++) {
            double share = totalScore > 0 ? phases.get(i).score() / totalScore : 1.0 / phases.size();
            traffic.add(approach(signals.approaches().get(i), geometry, share,
                    signals.plan().cycleSeconds(), random));
        }
        return traffic;
    }

    private static ApproachTraffic approach(Approach approach, IntersectionGeometry geometry,
            double share, double seconds, Random random) {
        List<Car> cars = new ArrayList<>();
        int firstId = approach.ordinal() * 1000;

        double front = ApproachTraffic.stopAt(geometry);
        long waiting = Math.max(1, Math.round(WAITING_CARS * share)) + random.nextInt(MORE_WAITING + 1);
        for (int i = 0; i < waiting; i++) {
            var car = new Car(firstId + cars.size(), 0, random);
            car.place(front, 0);
            cars.add(car);
            front -= car.length + ApproachTraffic.STANDING_GAP + random.nextDouble() * MORE_STANDING_GAP;
        }

        // One or two more are on their way to the queue.
        int approaching = 1 + random.nextInt(2);
        for (int i = 0; i < approaching; i++) {
            front -= 20 + 20 * random.nextDouble();
            if (front < ApproachTraffic.ENTRY + 10) break;
            Car leader = cars.getLast();
            var car = new Car(firstId + cars.size(), 0, random);
            car.place(front, Math.min(car.topSpeed, ApproachTraffic.followingSpeed(
                    front, leader.front - leader.length, leader.speed)));
            cars.add(car);
            front -= car.length + ApproachTraffic.STANDING_GAP;
        }
        int present = cars.size();

        double meanGap = 1 / (ARRIVALS_PER_SECOND * share);
        double meanExtra = Math.max(0.5, meanGap - MIN_SECONDS_BETWEEN_ARRIVALS);
        double arrival = random.nextDouble() * meanGap;
        while (arrival < seconds) {
            cars.add(new Car(firstId + cars.size(), arrival, random));
            arrival += MIN_SECONDS_BETWEEN_ARRIVALS - meanExtra * Math.log(1 - random.nextDouble());
        }
        return new ApproachTraffic(approach, geometry, cars, present);
    }
}
