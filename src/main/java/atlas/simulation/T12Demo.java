package atlas.simulation;

import atlas.CyclePlan;
import atlas.ScoredPhase;
import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.StandardUrban;
import java.util.List;

/**
 * The demonstration of specification T12: four phases with greens of 42.5, 17, 25.5 and 15 s, which the
 * allocator derives from their scores. The plan is real; the traffic is made up and seeded.
 */
public final class T12Demo {
    public static final String NAME = "T12";
    public static final String TITLE = NAME + " / Four-way junction";

    public static final CyclePlan PLAN = CyclePlan.from(List.of(
            new ScoredPhase("North", 25), new ScoredPhase("East", 10),
            new ScoredPhase("South", 15), new ScoredPhase("West", 8)), TimingConfig.DEFAULT);

    /** Standard Urban with a single lane each way, so that every approach is one queue. */
    public static final IntersectionGeometry GEOMETRY = new IntersectionGeometry(1, 1,
            StandardUrban.GEOMETRY.laneWidth(), StandardUrban.GEOMETRY.cornerRadius(),
            StandardUrban.GEOMETRY.crosswalkNear(), StandardUrban.GEOMETRY.crosswalkFar(),
            StandardUrban.GEOMETRY.stopLineDistance());

    public static final SignalProgram SIGNALS = new SignalProgram(PLAN,
            List.of(Approach.NORTH, Approach.EAST, Approach.SOUTH, Approach.WEST));

    private static final long SEED = 12;

    private T12Demo() {}

    /** A new playback, paused at the start. All of them show the same traffic. */
    public static DemoPlayback playback() {
        return new DemoPlayback(GEOMETRY, SIGNALS, SEED);
    }
}
