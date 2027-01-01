package atlas.simulation;

import atlas.SpeedSummary;
import java.util.List;
import java.util.OptionalDouble;
import java.util.stream.IntStream;

/**
 * Measures the speeds on all inbound lanes once per second of a cycle. The sensors see every vehicle on the
 * simulated road before the stop line, but nobody who waits outside. They only read the traffic. What they
 * measure is pooled at once, so no samples are kept.
 */
final class SpeedSensors {
    /** Metres before the stop line. The simulated road is shorter than this now. */
    static final double RANGE = 200;
    /** Kilometres per hour in one metre per second. */
    static final double KMH = 3.6;

    /** Decides which samples arrive. */
    interface Reception {
        /** Every sample arrives. */
        Reception IDEAL = (cycle, second, lane) -> true;

        /** @param second since the start of the cycle */
        boolean arrives(int cycle, int second, PhaseLane lane);
    }

    /** The samples of one lane and phase, added up in the same way as by {@link SpeedSummary#from}. */
    private static final class Pool {
        int valid;
        int empty;
        long vehicles;
        double mean;

        void add(PhaseLane lane, List<ScenarioCar> cars) {
            long before = vehicles;
            for (ScenarioCar car : cars)
                if (car.detected() && lane.phase().serves(car.movement()))
                    mean += (car.speed * KMH - mean) / ++vehicles;
            valid++;
            if (vehicles == before) empty++;
        }

        SpeedSummary summary(int expected) {
            return new SpeedSummary(vehicles == 0 ? OptionalDouble.empty() : OptionalDouble.of(mean),
                    expected, valid, empty, vehicles);
        }
    }

    private final List<PhaseLane> lanes;
    private final Reception reception;
    private List<Pool> pools;
    private int cycle;
    private int expected;

    SpeedSensors(List<PhaseLane> lanes, Reception reception) {
        this.lanes = lanes;
        this.reception = reception;
    }

    /** Forgets the last cycle and takes the first sample of the next one, before anything moves in it. */
    void start(int cycle, ScenarioTraffic traffic) {
        this.cycle = cycle;
        expected = 0;
        pools = lanes.stream().map(lane -> new Pool()).toList();
        sample(traffic);
    }

    /** Takes the sample of the next second. */
    void sample(ScenarioTraffic traffic) {
        int second = expected++;
        for (int i = 0; i < pools.size(); i++) {
            PhaseLane lane = lanes.get(i);
            if (reception.arrives(cycle, second, lane))
                pools.get(i).add(lane, traffic.inbound(lane.approach(), lane.lane()));
        }
    }

    /** The cycle so far, in the order of the lanes. */
    List<LaneCoverage> coverage() {
        return IntStream.range(0, pools.size())
                .mapToObj(i -> new LaneCoverage(lanes.get(i), pools.get(i).summary(expected))).toList();
    }
}
