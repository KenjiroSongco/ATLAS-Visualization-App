package atlas.simulation;

import atlas.road.Approach;
import atlas.road.Connection;
import atlas.road.ConnectionPath;
import atlas.road.ConnectionPath.Pose;
import atlas.road.IntersectionGeometry.Corner;
import atlas.road.Movement;
import atlas.road.Point;
import atlas.road.RoadGeometry;
import atlas.road.RoadLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Tells whether vehicles fit a road that has no problems itself. Each one has to have room in its lane,
 * keep off the curbs on every permitted path and not touch vehicles on the paths beside it.
 *
 * <p>On a path, both axles are on the line and the body is rigid. In a bend the middle of a long vehicle
 * is therefore inside the line, and its ends swing out.
 */
final class VehicleFit {
    /** Metres that a lane has to leave free on each side of a vehicle. */
    static final double SIDE_ROOM = 0.25;
    /** Metres between the bodies of two vehicles. More than what sampling the paths can miss. */
    static final double LEAST_GAP = 0.05;
    /** Vehicles up to this size are what the spacing of {@link PathConflicts} is meant for. */
    private static final double SPACED_WIDTH = 1.9;
    private static final double SPACED_LENGTH = 5.5;

    private static final double STEP = 0.5;
    /** Points along each side of a vehicle, as parts of its length from the middle. */
    private static final double[] ALONG = {-0.5, -0.25, 0, 0.25, 0.5};
    private static final double[] SIDES = {-0.5, 0.5};

    /**
     * Something that does not fit.
     *
     * @param types the vehicles to blame
     * @param message what is wrong, for display. It does not say what to do about it.
     */
    record Fault(Set<VehicleType> types, String message) {}

    private final RoadLayout road;
    private final Set<VehicleType> types;
    private final List<ConnectionPath> paths;
    private final List<Corner> corners;
    private final List<VehicleType> largest;
    private final Map<ConnectionPath, Sweep> sweeps = new HashMap<>();

    private VehicleFit(RoadLayout road, Set<VehicleType> types) {
        this.road = road;
        this.types = types;
        var geometry = new RoadGeometry(road);
        paths = geometry.paths();
        corners = Stream.of(Approach.values()).map(geometry::corner).toList();
        List<VehicleType> big = types.stream()
                .filter(type -> type.width() > SPACED_WIDTH || type.length() > SPACED_LENGTH).toList();
        largest = big.stream().filter(type -> big.stream().noneMatch(other -> exceeds(other, type))).toList();
    }

    /** Whether one type needs more room everywhere, so that the other one need not be looked at. */
    private static boolean exceeds(VehicleType one, VehicleType other) {
        return one != other && one.length() >= other.length() && one.width() >= other.width()
                && one.wheelbase() >= other.wheelbase();
    }

    /** @param phases what is released together, or none to leave out what depends on that */
    static List<Fault> faults(RoadLayout road, List<SignalGroup> phases, Set<VehicleType> types) {
        var fit = new VehicleFit(road, types);
        List<Fault> faults = new ArrayList<>();
        fit.addTooWide(faults);
        fit.addOverCurb(faults);
        // Vehicles that cut corners also get too close to each other, which would only repeat the point.
        if (faults.isEmpty()) fit.addTooClose(faults, phases);
        return faults;
    }

    /** Such as "trucks and buses". */
    static String names(Collection<VehicleType> types) {
        List<String> names = types.stream().map(VehicleType::plural).toList();
        if (names.size() < 2) return String.join("", names);
        return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
    }

    private static String capitalizedNames(Collection<VehicleType> types) {
        String names = names(types);
        return Character.toUpperCase(names.charAt(0)) + names.substring(1);
    }

    private static double neededLaneWidth(VehicleType type) {
        return type.width() + 2 * SIDE_ROOM;
    }

    private void addTooWide(List<Fault> faults) {
        Set<VehicleType> wide = EnumSet.noneOf(VehicleType.class);
        for (VehicleType type : types) if (neededLaneWidth(type) > road.laneWidth()) wide.add(type);
        if (wide.isEmpty()) return;
        double needed = wide.stream().mapToDouble(VehicleFit::neededLaneWidth).max().orElseThrow();
        faults.add(new Fault(wide, capitalizedNames(wide) + " need lanes of at least "
                + RoadNames.metres(needed) + " m for room on both sides."));
    }

    private void addOverCurb(List<Fault> faults) {
        Set<VehicleType> over = EnumSet.noneOf(VehicleType.class);
        Set<Movement> where = new LinkedHashSet<>();
        for (ConnectionPath path : paths)
            for (VehicleType type : types)
                if (curbDistance(path, type) < 0) {
                    over.add(type);
                    where.add(path.connection().movement());
                }
        if (over.isEmpty()) return;
        int others = where.size() - 1;
        faults.add(new Fault(over, capitalizedNames(over) + " would drive over the curb at "
                + RoadNames.of(where.iterator().next())
                + (others == 0 ? "" : " and " + others + " other movement" + (others == 1 ? "" : "s")) + "."));
    }

    /** The least distance between a vehicle and any curb while it follows a path, negative if it is over one. */
    private double curbDistance(ConnectionPath path, VehicleType type) {
        double closest = Double.POSITIVE_INFINITY;
        double end = path.bendEnd() + type.length();
        for (double at = path.bendStart() - type.length(); at <= end; at += STEP) {
            Pose pose = path.poseAt(at, type.wheelbase());
            for (Corner corner : corners) closest = Math.min(closest, curbDistance(corner, pose, type));
        }
        return closest;
    }

    /**
     * The block at a corner is everything within the curb's radius of a quarter plane that starts at the
     * centre of the curb's circle. The place where it is closest to a rectangle is that centre or a corner
     * of the rectangle.
     */
    private static double curbDistance(Corner corner, Pose pose, VehicleType type) {
        Point block = corner.centre();
        double ahead = Math.abs(ahead(pose.centre(), pose.heading(), block)) - type.length() / 2;
        double aside = Math.abs(right(pose.centre(), pose.heading(), block)) - type.width() / 2;
        double closest = Math.hypot(Math.max(0, ahead), Math.max(0, aside));
        for (double end : SIDES)
            for (double side : SIDES) {
                Point point = point(pose, end * type.length(), side * type.width());
                double x = Math.max(0, Math.signum(block.x()) * (block.x() - point.x()));
                double y = Math.max(0, Math.signum(block.y()) * (block.y() - point.y()));
                closest = Math.min(closest, Math.hypot(x, y));
            }
        return closest - corner.radius();
    }

    /** Adds the first pair only, as one tight corner can cause many. */
    private void addTooClose(List<Fault> faults, List<SignalGroup> phases) {
        if (largest.isEmpty()) return;
        for (SignalGroup phase : phases) {
            List<ConnectionPath> released = paths.stream()
                    .filter(path -> phase.serves(path.connection().movement())).toList();
            for (int i = 0; i < released.size(); i++)
                for (int j = i + 1; j < released.size(); j++) {
                    Connection first = released.get(i).connection();
                    Connection second = released.get(j).connection();
                    // Vehicles in one lane follow each other, and further lanes have another one in between.
                    if (first.movement().approach() == second.movement().approach()
                            && Math.abs(first.lane() - second.lane()) != 1) continue;
                    Set<VehicleType> close = sweep(released.get(i)).tooCloseTo(sweep(released.get(j)));
                    if (close.isEmpty()) continue;
                    faults.add(new Fault(close, describe(phase, first.movement(), second.movement(), close)));
                    return;
                }
        }
    }

    private static String describe(SignalGroup phase, Movement first, Movement second, Set<VehicleType> close) {
        return phase.label() + " releases " + (first.equals(second) ? "two lanes for " + RoadNames.of(first)
                : RoadNames.of(first) + " and " + RoadNames.of(second) + " together")
                + ", where " + names(close) + " would come too close to each other.";
    }

    private Sweep sweep(ConnectionPath path) {
        return sweeps.computeIfAbsent(path, each -> new Sweep(each, largest));
    }

    /** How far ahead of a place a point is, seen in a direction. */
    private static double ahead(Point place, Point heading, Point point) {
        return (point.x() - place.x()) * heading.x() + (point.y() - place.y()) * heading.y();
    }

    /** How far to the right of a place a point is, seen in a direction. */
    private static double right(Point place, Point heading, Point point) {
        return (point.y() - place.y()) * heading.x() - (point.x() - place.x()) * heading.y();
    }

    /** A point of a vehicle, given by its distances ahead and to the right of the vehicle's middle. */
    private static Point point(Pose pose, double ahead, double right) {
        Point centre = pose.centre();
        Point heading = pose.heading();
        return new Point(centre.x() + heading.x() * ahead - heading.y() * right,
                centre.y() + heading.y() * ahead + heading.x() * right);
    }

    /** How far vehicles reach to both sides of a path between the stop line and the place where they are clear. */
    private static final class Sweep {
        /** Enough to find a point's place on the path to within a few centimetres. */
        private static final int CORRECTIONS = 6;
        /** Less than 1, as a whole correction would overshoot outside a bend. */
        private static final double CORRECTION = 0.8;

        private final ConnectionPath path;
        private final double from;
        private final double spacing;
        private final Point[] points;
        private final Point[] headings;
        private final double[] left;
        private final double[] right;
        private final VehicleType[] furthestLeft;
        private final VehicleType[] furthestRight;

        Sweep(ConnectionPath path, List<VehicleType> types) {
            this.path = path;
            from = path.stopLinePosition();
            double to = path.clearPosition();
            int count = (int) Math.ceil((to - from) / STEP) + 1;
            spacing = (to - from) / (count - 1);
            points = new Point[count];
            headings = new Point[count];
            for (int i = 0; i < count; i++) {
                points[i] = path.pointAt(from + i * spacing);
                headings[i] = path.headingAt(from + i * spacing);
            }
            left = new double[count];
            right = new double[count];
            furthestLeft = new VehicleType[count];
            furthestRight = new VehicleType[count];
            Arrays.fill(furthestLeft, types.getFirst());
            Arrays.fill(furthestRight, types.getFirst());
            for (VehicleType type : types)
                for (double at = from - type.length(); at <= to + type.length(); at += STEP) add(type, at);
        }

        private void add(VehicleType type, double middle) {
            Pose pose = path.poseAt(middle, type.wheelbase());
            for (double part : ALONG)
                for (double side : SIDES) {
                    double ahead = part * type.length();
                    add(type, point(pose, ahead, side * type.width()), middle + ahead);
                }
        }

        /** @param guess about where along the path the point is */
        private void add(VehicleType type, Point point, double guess) {
            double at = guess;
            for (int i = 0; i < CORRECTIONS; i++)
                at += CORRECTION * ahead(path.pointAt(at), path.headingAt(at), point);
            double reach = right(path.pointAt(at), path.headingAt(at), point);
            double index = (at - from) / spacing;
            widen((int) Math.floor(index), reach, type);
            widen((int) Math.ceil(index), reach, type);
        }

        /** @param reach to the right, or to the left if it is negative */
        private void widen(int index, double reach, VehicleType type) {
            if (index < 0 || index >= points.length) return;
            if (reach > right[index]) {
                right[index] = reach;
                furthestRight[index] = type;
            } else if (-reach > left[index]) {
                left[index] = -reach;
                furthestLeft[index] = type;
            }
        }

        /** The types that are too close where the vehicles on both paths are closest, or none. */
        Set<VehicleType> tooCloseTo(Sweep other) {
            double closest = LEAST_GAP;
            Set<VehicleType> close = EnumSet.noneOf(VehicleType.class);
            for (int i = 0; i < points.length; i++)
                for (int j = 0; j < other.points.length; j++) {
                    boolean onRight = isRight(i, other.points[j]);
                    boolean otherOnRight = other.isRight(j, points[i]);
                    double gap = Math.hypot(points[i].x() - other.points[j].x(), points[i].y() - other.points[j].y())
                            - (onRight ? right[i] : left[i]) - (otherOnRight ? other.right[j] : other.left[j]);
                    if (gap >= closest) continue;
                    closest = gap;
                    close = EnumSet.of(onRight ? furthestRight[i] : furthestLeft[i],
                            otherOnRight ? other.furthestRight[j] : other.furthestLeft[j]);
                }
            return close;
        }

        private boolean isRight(int index, Point point) {
            return right(points[index], headings[index], point) >= 0;
        }
    }
}
