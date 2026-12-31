package atlas.road;

import atlas.road.LayoutProblem.Kind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * An editable description of a perpendicular four-way intersection for right-hand traffic, in which every
 * arm has its own lanes. It is immutable: each {@code with} method returns a changed copy.
 *
 * <p>An edit changes only the arm it names. It can therefore leave a connection from another arm without
 * its outbound lane, for example. Such a layout can still be drawn, and {@link #problems()} says what to
 * change. Traffic needs a layout without problems.
 *
 * @param arms one for every approach. Unmodifiable.
 * @param laneWidth in metres, the same everywhere
 * @param cornerRadius in metres, of the curb at all four corners. Long vehicles need wide corners.
 */
public record RoadLayout(Map<Approach, ArmLayout> arms, double laneWidth, double cornerRadius) {
    public static final double MIN_LANE_WIDTH = 2.75;
    public static final double MAX_LANE_WIDTH = 4.5;
    public static final double MIN_CORNER_RADIUS = 3;
    public static final double MAX_CORNER_RADIUS = 15;

    public RoadLayout {
        EnumMap<Approach, ArmLayout> copy = new EnumMap<>(Approach.class);
        copy.putAll(arms);
        for (Approach approach : Approach.values())
            if (copy.get(approach) == null) throw new IllegalArgumentException("No layout for " + approach);
        arms = Collections.unmodifiableMap(copy);
        requireRange(laneWidth, MIN_LANE_WIDTH, MAX_LANE_WIDTH, "Lane width");
        requireRange(cornerRadius, MIN_CORNER_RADIUS, MAX_CORNER_RADIUS, "Corner radius");
    }

    private static void requireRange(double value, double min, double max, String name) {
        if (!(value >= min && value <= max))
            throw new IllegalArgumentException(name + " must be " + min + " to " + max + " m: " + value);
    }

    /** Opposite arms are alike and have as many inbound as outbound lanes. Connections are the defaults. */
    static RoadLayout symmetric(int northSouth, int eastWest, double laneWidth, double cornerRadius) {
        Map<Approach, ArmLayout> arms = new EnumMap<>(Approach.class);
        for (Approach approach : Approach.values()) {
            int lanes = approach.outward().x() == 0 ? northSouth : eastWest;
            arms.put(approach, new ArmLayout(Collections.nCopies(lanes, LaneUse.CLOSED), lanes));
        }
        RoadLayout layout = new RoadLayout(arms, laneWidth, cornerRadius);
        for (Approach approach : Approach.values()) layout = layout.withDefaultConnections(approach);
        return layout;
    }

    public ArmLayout arm(Approach approach) {
        return arms.get(approach);
    }

    public RoadLayout withArm(Approach approach, ArmLayout arm) {
        Map<Approach, ArmLayout> changed = new EnumMap<>(arms);
        changed.put(approach, arm);
        return new RoadLayout(changed, laneWidth, cornerRadius);
    }

    /**
     * Changes how many lanes an arm has. A new number of inbound lanes gives this arm its default
     * connections. Otherwise its connections stay as they are.
     */
    public RoadLayout withLaneCounts(Approach approach, int inbound, int outbound) {
        ArmLayout arm = arm(approach);
        if (inbound == arm.inboundLanes()) return withArm(approach, new ArmLayout(arm.inbound(), outbound));
        ArmLayout.requireLanes(inbound, "inbound");
        return withArm(approach, new ArmLayout(Collections.nCopies(inbound, LaneUse.CLOSED), outbound))
                .withDefaultConnections(approach);
    }

    public RoadLayout withLaneUse(Approach approach, int lane, LaneUse use) {
        ArmLayout arm = arm(approach);
        if (lane < 0 || lane >= arm.inboundLanes())
            throw new IllegalArgumentException("No inbound lane " + lane + " on " + approach);
        List<LaneUse> inbound = new ArrayList<>(arm.inbound());
        inbound.set(lane, use);
        return withArm(approach, new ArmLayout(inbound, arm.outboundLanes()));
    }

    /**
     * Gives an arm the usual connections for its number of lanes: one lane for everything, two that share
     * straight on with a turn each, or dedicated turning lanes on either side of those going straight on.
     * Left turns lead to the lane beside the centre line and right turns to the one beside the curb.
     *
     * <p>The result has no problems on this arm, except that four inbound lanes do not fit an opposite arm
     * with a single outbound lane.
     */
    public RoadLayout withDefaultConnections(Approach approach) {
        int lanes = arm(approach).inboundLanes();
        int firstStraight = lanes <= 2 ? 0 : 1;
        int lastStraight = lanes <= 2 ? lanes - 1 : lanes - 2;
        int opposite = arm(Turn.STRAIGHT.exit(approach)).outboundLanes();
        List<LaneUse> inbound = new ArrayList<>();
        for (int lane = 0; lane < lanes; lane++) {
            LaneUse use = LaneUse.CLOSED;
            if (lane == 0) use = use.with(Turn.LEFT, 0);
            if (lane == lanes - 1)
                use = use.with(Turn.RIGHT, arm(Turn.RIGHT.exit(approach)).outboundLanes() - 1);
            if (lane >= firstStraight && lane <= lastStraight) {
                // The same index if possible, but leaving a lane for each of those further out.
                int target = Math.min(lane, opposite - 1 - (lastStraight - lane));
                if (target >= 0 || use.targets().isEmpty())
                    use = use.with(Turn.STRAIGHT, Math.max(0, target));
            }
            inbound.add(use);
        }
        return withArm(approach, new ArmLayout(inbound, arm(approach).outboundLanes()));
    }

    public RoadLayout withLaneWidth(double metres) {
        return new RoadLayout(arms, metres, cornerRadius);
    }

    public RoadLayout withCornerRadius(double metres) {
        return new RoadLayout(arms, laneWidth, metres);
    }

    /** Every permitted connection, including those with problems. Unmodifiable. */
    public List<Connection> connections() {
        List<Connection> all = new ArrayList<>();
        for (Approach approach : Approach.values())
            for (int lane = 0; lane < arm(approach).inboundLanes(); lane++)
                all.addAll(connections(approach, lane));
        return List.copyOf(all);
    }

    private List<Connection> connections(Approach approach, int lane) {
        return arm(approach).inbound().get(lane).targets().entrySet().stream()
                .map(use -> new Connection(new Movement(approach, use.getKey()), lane, use.getValue()))
                .toList();
    }

    /** Whether both lanes of a connection exist. */
    public boolean hasLanesFor(Connection connection) {
        Movement movement = connection.movement();
        return connection.lane() < arm(movement.approach()).inboundLanes()
                && connection.target() < arm(movement.exit()).outboundLanes();
    }

    /** What has to change before traffic can use this layout. Empty if nothing does. Unmodifiable. */
    public List<LayoutProblem> problems() {
        List<LayoutProblem> problems = new ArrayList<>();
        for (Approach approach : Approach.values())
            for (int lane = 0; lane < arm(approach).inboundLanes(); lane++) {
                List<Connection> connections = connections(approach, lane);
                if (connections.isEmpty())
                    problems.add(new LayoutProblem(Kind.UNUSED_LANE, approach, lane, List.of(),
                            describe(approach, lane) + " has no permitted movement. "
                                    + "Permit at least one or remove the lane."));
                for (Connection connection : connections) {
                    if (!hasLanesFor(connection)) problems.add(missingExitLane(connection));
                    for (int inner = 0; inner < lane; inner++)
                        for (Connection other : connections(approach, inner))
                            addConflict(problems, connection, other);
                }
            }
        return List.copyOf(problems);
    }

    private LayoutProblem missingExitLane(Connection connection) {
        Approach exit = connection.movement().exit();
        int available = arm(exit).outboundLanes();
        return problem(Kind.MISSING_EXIT_LANE, List.of(connection), describe(connection) + " leads to "
                + name(exit) + " outbound lane " + (connection.target() + 1) + ", which does not exist. Choose "
                + (available == 1 ? "lane 1" : "lane 1 to " + available)
                + ", add an outbound lane or prohibit the movement.");
    }

    /** @param inner from a lane of the same arm that is closer to the centre line */
    private static void addConflict(List<LayoutProblem> problems, Connection outer, Connection inner) {
        // Turns are listed from left to right, and outbound lanes are too for every turn.
        int order = inner.movement().turn().compareTo(outer.movement().turn());
        if (order == 0) order = Integer.compare(inner.target(), outer.target());
        if (order < 0) return;
        List<Connection> both = List.of(outer, inner);
        if (order == 0)
            problems.add(problem(Kind.SAME_EXIT_LANE, both, describe(outer) + " and "
                    + describe(inner) + " lead to the same outbound lane. "
                    + "Choose another lane for one of them or prohibit it."));
        else
            problems.add(problem(Kind.CROSSING, both, describe(outer) + " crosses " + describe(inner) + ". "
                    + (outer.movement().equals(inner.movement()) ? "Swap their outbound lanes or prohibit one."
                            : "Prohibit one of them.")));
    }

    private static LayoutProblem problem(Kind kind, List<Connection> connections, String message) {
        Connection first = connections.getFirst();
        return new LayoutProblem(kind, first.movement().approach(), first.lane(), connections, message);
    }

    private static String describe(Connection connection) {
        String turn = switch (connection.movement().turn()) {
            case LEFT -> " turning left";
            case STRAIGHT -> " going straight";
            case RIGHT -> " turning right";
        };
        return describe(connection.movement().approach(), connection.lane()) + turn;
    }

    private static String describe(Approach approach, int lane) {
        return name(approach) + " lane " + (lane + 1);
    }

    private static String name(Approach approach) {
        return switch (approach) {
            case NORTH -> "North";
            case EAST -> "East";
            case SOUTH -> "South";
            case WEST -> "West";
        };
    }
}
