package atlas.simulation;

import java.util.List;

/** Vehicles that obey the signals of a junction and in turn tell the signals when it is clear. */
interface JunctionTraffic {
    /** Moves everything on by one step from the given time. The signal is the one at that time. */
    void step(double now, SignalStatus signal);

    /** Whether everyone who committed to enter has their rear out of the conflict area. */
    boolean junctionClear();

    /** @param part how far to go from the last step but one (0) to the last step (1) */
    List<Vehicle> vehicles(double part);

    /** How many vehicles have arrived but found no room on the simulated road yet. */
    default int waitingOutside() {
        return 0;
    }
}
