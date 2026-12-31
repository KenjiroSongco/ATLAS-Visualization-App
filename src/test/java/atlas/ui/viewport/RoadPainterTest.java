package atlas.ui.viewport;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.IntersectionGeometry.Rect;
import atlas.road.Point;
import atlas.road.StandardUrban;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Where the painted bars go, in metres. JavaFX is never started. */
class RoadPainterTest {
    private static final double EXACT = 1e-9;
    private static final IntersectionGeometry STANDARD = StandardUrban.GEOMETRY;
    /** One lane in and two out, so mixing up the sides of the road shows. */
    private static final IntersectionGeometry UNEVEN =
            new IntersectionGeometry(1, 2, 3.5, 4, 11, 14, 15);

    /** A rectangle seen from its arm: distance from the centre, and offset towards the inbound side. */
    private record Span(double near, double far, double left, double right) {
        static Span of(Rect rect, Approach approach) {
            Point along = approach.pointAt(1, 0);
            Point across = approach.pointAt(0, 1);
            double d0 = along.x() * rect.minX() + along.y() * rect.minY();
            double d1 = along.x() * rect.maxX() + along.y() * rect.maxY();
            double o0 = across.x() * rect.minX() + across.y() * rect.minY();
            double o1 = across.x() * rect.maxX() + across.y() * rect.maxY();
            return new Span(Math.min(d0, d1), Math.max(d0, d1), Math.min(o0, o1), Math.max(o0, o1));
        }
    }

    private static List<Span> zebra(IntersectionGeometry geometry, Approach approach) {
        return RoadPainter.zebraBars(geometry, approach).stream()
                .map(bar -> Span.of(bar, approach))
                .sorted(Comparator.comparingDouble(Span::left)).toList();
    }

    @ParameterizedTest
    @EnumSource(Approach.class)
    void zebraBarsRunWithTheTrafficAndFillTheCrosswalkEvenly(Approach approach) {
        for (IntersectionGeometry geometry : List.of(STANDARD, UNEVEN)) {
            List<Span> bars = zebra(geometry, approach);
            assertTrue(bars.size() >= 5, "bars: " + bars.size());
            double width = bars.get(0).right() - bars.get(0).left();
            for (Span bar : bars) {
                assertEquals(geometry.crosswalkNear(), bar.near(), EXACT);
                assertEquals(geometry.crosswalkFar(), bar.far(), EXACT);
                assertEquals(width, bar.right() - bar.left(), EXACT, "equal widths");
                assertTrue(bar.far() - bar.near() > 2 * width, "longer in the direction of travel");
            }
            double leftMargin = bars.get(0).left() + geometry.outboundWidth();
            double rightMargin = geometry.inboundWidth() - bars.getLast().right();
            assertTrue(leftMargin > 0, "stays off the curb");
            assertEquals(leftMargin, rightMargin, EXACT, "centred between the curbs");
            for (int i = 1; i < bars.size(); i++)
                assertEquals(2 * leftMargin, bars.get(i).left() - bars.get(i - 1).right(), EXACT, "gap " + i);
        }
    }

    @ParameterizedTest
    @EnumSource(Approach.class)
    void stopBarsCoverTheInboundLanesOnly(Approach approach) {
        for (IntersectionGeometry geometry : List.of(STANDARD, UNEVEN)) {
            Span bar = Span.of(RoadPainter.stopBar(geometry, approach), approach);
            assertEquals(0, bar.left(), EXACT, "starts at the centre line");
            assertEquals(geometry.inboundWidth(), bar.right(), EXACT, "ends at the curb");
            assertEquals(geometry.stopLineDistance(), bar.near(), EXACT, "its front edge is the stop line");
            assertTrue(bar.far() > bar.near() && bar.far() < bar.near() + 1, "thickness");
        }
    }
}
