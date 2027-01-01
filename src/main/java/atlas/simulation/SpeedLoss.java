package atlas.simulation;

import atlas.simulation.SpeedSensors.Reception;
import java.util.SplittableRandom;

/**
 * Loses a share of the speed samples. Whether a sample arrives depends only on the seed, the lane, the cycle
 * and the second in it. No random numbers are shared with the demand, so the vehicles stay the same.
 */
final class SpeedLoss {
    /** Keeps these numbers apart from those that the seeds give elsewhere. */
    private static final long SALT = 0x5E4508D0A7EDL;

    private SpeedLoss() {}

    static Reception of(int percent, long seed) {
        if (percent == 0) return Reception.IDEAL;
        return (cycle, second, lane) -> new SplittableRandom(SALT ^ key(seed, cycle, second, lane))
                .nextInt(ControlPolicy.ALL_LOST) >= percent;
    }

    /** Different for all samples: a cycle has far less than 2^20 seconds and a run less than 2^14 cycles. */
    private static long key(long seed, int cycle, int second, PhaseLane lane) {
        return seed << 40 | (long) cycle << 26 | (long) second << 6 | (long) lane.approach().ordinal() << 4
                | lane.lane();
    }
}
