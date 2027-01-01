package atlas.simulation;

/**
 * Who waits in one inbound lane for one phase, counted from the stop line back to the first gap, blocked
 * exit or vehicle that the phase does not release.
 *
 * @param onRoad those on the simulated road
 * @param outside the known backlog: those right behind them that have found no room on the road for at least
 *     as long as a vehicle on the road has to wait. Always 0 unless the queue reaches back to where the
 *     road begins.
 */
record LaneQueue(int onRoad, int outside) {
    /** 5 km/h in metres per second. */
    static final double MOST_SPEED = 5 / SpeedSensors.KMH;
    /** Two seconds. */
    static final int LEAST_STEPS = 2 * TrafficSimulation.STEPS_PER_SECOND;
    /** Metres from bumper to bumper, or from the stop line to the first vehicle. */
    static final double MOST_GAP = 8;

    int total() {
        return onRoad + outside;
    }
}
