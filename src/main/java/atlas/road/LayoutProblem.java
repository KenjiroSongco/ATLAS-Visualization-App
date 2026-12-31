package atlas.road;

import java.util.List;

/**
 * Something about a {@link RoadLayout} that has to be changed before traffic can use it.
 *
 * @param lane index of the inbound lane to change
 * @param connections those involved, with the one from {@code lane} first. Empty for an unused lane.
 * @param message what is wrong and how to put it right, for display. It counts lanes from 1.
 */
public record LayoutProblem(Kind kind, Approach approach, int lane, List<Connection> connections,
        String message) {
    public enum Kind {
        /** A turn leads to an outbound lane that the exit arm does not have. */
        MISSING_EXIT_LANE,
        /** Two lanes of the same arm would cut across each other. */
        CROSSING,
        /** Two lanes of the same arm lead to the same outbound lane. */
        SAME_EXIT_LANE,
        /** Every turn is prohibited, so vehicles in the lane could never leave it. */
        UNUSED_LANE
    }

    public LayoutProblem {
        connections = List.copyOf(connections);
    }
}
