package atlas.simulation;

import atlas.TimingConfig;
import java.util.List;

/**
 * A time in which more vehicles than usual arrive on every arm.
 *
 * @param from seconds after the start
 * @param to seconds after the start
 * @param extraPercent how many more arrive, or 0 for no surge
 */
public record Surge(int from, int to, int extraPercent) {
    /** In seconds. The planned end of the cycle. */
    public static final int LATEST = (int) TimingConfig.DEFAULT.cycle();
    public static final int MAX_EXTRA = 300;

    /** @throws IllegalArgumentException if a number is out of its range */
    public Surge {
        ArmDemand.requireRange(from, LATEST, "The start of the surge");
        ArmDemand.requireRange(to, LATEST, "The end of the surge");
        ArmDemand.requireRange(extraPercent, MAX_EXTRA, "The extra arrivals");
    }

    /** What the usual rate has to be multiplied by at a time. */
    double factor(double seconds) {
        return seconds >= from && seconds < to ? peakFactor() : 1;
    }

    double peakFactor() {
        return 1 + extraPercent / 100.0;
    }

    /** What has to change before it can be used, for display. */
    List<String> problems() {
        return from < to ? List.of()
                : List.of("The surge ends at " + to + " s, but starts at " + from + " s. It must end later.");
    }
}
