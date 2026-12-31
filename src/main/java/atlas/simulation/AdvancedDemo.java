package atlas.simulation;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.Movement;
import atlas.road.StandardUrban;
import atlas.road.Turn;
import java.util.List;
import java.util.stream.Stream;

/**
 * The demonstration of turns, shared lanes and lane changes on Standard Urban. The plan is derived from
 * the seeded queues, so unlike in {@link T12Demo} it depends on the seed.
 */
public final class AdvancedDemo {
    public static final String NAME = "Advanced";
    public static final String TITLE = NAME + " / Turning lanes";

    public static final IntersectionGeometry GEOMETRY = StandardUrban.GEOMETRY;

    /** Opposing arms go together. Left turns have a phase of their own, so none has to give way. */
    public static final List<SignalGroup> GROUPS = List.of(
            group("NS thru", "Straight and right, N and S", Approach.NORTH, Turn.STRAIGHT, Turn.RIGHT),
            group("NS left", "Protected left, N and S", Approach.NORTH, Turn.LEFT),
            group("EW thru", "Straight and right, E and W", Approach.EAST, Turn.STRAIGHT, Turn.RIGHT),
            group("EW left", "Protected left, E and W", Approach.EAST, Turn.LEFT));

    private static final long SEED = 55;

    private AdvancedDemo() {}

    private static SignalGroup group(String label, String description, Approach approach, Turn... turns) {
        return new SignalGroup(label, description, Stream.of(approach, Turn.STRAIGHT.exit(approach))
                .flatMap(arm -> Stream.of(turns).map(turn -> new Movement(arm, turn))).toList());
    }

    /** A new playback, paused at the start. All of them show the same traffic. */
    public static DemoPlayback playback() {
        return new DemoPlayback(() -> run(SEED));
    }

    static AdvancedRun run(long seed) {
        return AdvancedSeeder.run(GEOMETRY, GROUPS, seed);
    }
}
