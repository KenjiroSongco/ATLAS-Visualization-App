package atlas.road;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Lane.Flow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Lane positions and directions in metres, with +x east and +y south. */
class LaneTest {
    @ParameterizedTest(name = "{0} {1} lane {2} is centred on ({3}, {4})")
    @CsvSource({
        "NORTH, INBOUND, 0, -1.75, -20", "NORTH, INBOUND, 1, -5.25, -20",
        "NORTH, OUTBOUND, 0, 1.75, -20", "NORTH, OUTBOUND, 1, 5.25, -20",
        "EAST, INBOUND, 0, 20, -1.75", "EAST, INBOUND, 1, 20, -5.25",
        "EAST, OUTBOUND, 0, 20, 1.75", "EAST, OUTBOUND, 1, 20, 5.25",
        "SOUTH, INBOUND, 0, 1.75, 20", "SOUTH, INBOUND, 1, 5.25, 20",
        "SOUTH, OUTBOUND, 0, -1.75, 20", "SOUTH, OUTBOUND, 1, -5.25, 20",
        "WEST, INBOUND, 0, -20, 1.75", "WEST, INBOUND, 1, -20, 5.25",
        "WEST, OUTBOUND, 0, -20, -1.75", "WEST, OUTBOUND, 1, -20, -5.25"})
    void centrelinesFollowRightHandTraffic(
            Approach approach, Flow flow, int index, double x, double y) {
        assertEquals(new Point(x, y), new Lane(approach, flow, index, 3.5).centreAt(20));
    }

    @ParameterizedTest(name = "{0} {1} heads ({2}, {3})")
    @CsvSource({
        "NORTH, INBOUND, 0, 1", "NORTH, OUTBOUND, 0, -1",
        "EAST, INBOUND, -1, 0", "EAST, OUTBOUND, 1, 0",
        "SOUTH, INBOUND, 0, -1", "SOUTH, OUTBOUND, 0, 1",
        "WEST, INBOUND, 1, 0", "WEST, OUTBOUND, -1, 0"})
    void headingIsTheDirectionOfTravel(Approach approach, Flow flow, double x, double y) {
        assertEquals(new Point(x, y), new Lane(approach, flow, 0, 3.5).heading());
    }

    @ParameterizedTest
    @EnumSource(Approach.class)
    void inboundTrafficNearsTheCentreAndOutboundTrafficLeavesIt(Approach approach) {
        Lane inbound = new Lane(approach, Flow.INBOUND, 0, 3.5);
        Lane outbound = new Lane(approach, Flow.OUTBOUND, 0, 3.5);
        assertEquals(inbound.centreAt(19), oneMetreAlong(inbound, 20));
        assertEquals(outbound.centreAt(21), oneMetreAlong(outbound, 20));
    }

    private static Point oneMetreAlong(Lane lane, double distance) {
        Point from = lane.centreAt(distance);
        return new Point(from.x() + lane.heading().x(), from.y() + lane.heading().y());
    }

    @Test void positionsFollowTheLaneWidth() {
        assertEquals(new Point(-4.5, -10), new Lane(Approach.NORTH, Flow.INBOUND, 1, 3).centreAt(10));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -3.5, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsAnInvalidWidth(double width) {
        assertThrows(IllegalArgumentException.class,
                () -> new Lane(Approach.NORTH, Flow.INBOUND, 0, width));
    }

    @Test void rejectsANegativeIndexAndMissingValues() {
        assertThrows(IllegalArgumentException.class,
                () -> new Lane(Approach.NORTH, Flow.INBOUND, -1, 3.5));
        assertThrows(NullPointerException.class, () -> new Lane(null, Flow.INBOUND, 0, 3.5));
        assertThrows(NullPointerException.class, () -> new Lane(Approach.NORTH, null, 0, 3.5));
    }

    /** A negative distance would be on the opposite arm. */
    @ParameterizedTest
    @ValueSource(doubles = {-0.1, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsAnInvalidDistance(double distance) {
        Lane lane = new Lane(Approach.NORTH, Flow.INBOUND, 0, 3.5);
        assertThrows(IllegalArgumentException.class, () -> lane.centreAt(distance));
    }

    @Test void pointsAreFiniteAndTreatBothZerosAsEqual() {
        assertEquals(new Point(0.0, 0.0), new Point(-0.0, -0.0));
        assertThrows(IllegalArgumentException.class, () -> new Point(Double.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new Point(0, Double.NEGATIVE_INFINITY));
    }
}
