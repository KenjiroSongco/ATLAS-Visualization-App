package atlas.ui.viewport;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.Point;
import atlas.road.RoadGeometry;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.road.StandardUrban;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** How an edited road is measured and fitted for drawing. JavaFX is never started. */
class RoadPreviewPainterTest {
    private static final double EXACT = 1e-9;
    private static final RoadLayout STANDARD = RoadPreset.STANDARD_URBAN.layout();

    private static Camera fitted(RoadLayout road) {
        return new RoadPreviewPainter(road, null).camera(Camera.fit(900, 600));
    }

    /** The painters see no difference, so the preview looks like the demonstrations. */
    @Test void standardUrbanIsTheRoadOfTheDemonstrations() {
        assertEquals(ArmShape.of(StandardUrban.GEOMETRY), ArmShape.of(new RoadGeometry(STANDARD)));
        assertEquals(Camera.fit(900, 600), fitted(STANDARD));
    }

    /** Widening one arm moves the curbs beside it on both neighbours, and nothing else. */
    @Test void everyArmHasItsOwnShape() {
        List<ArmShape> before = ArmShape.of(new RoadGeometry(STANDARD));
        List<ArmShape> after = ArmShape.of(new RoadGeometry(STANDARD.withLaneCounts(Approach.NORTH, 4, 3)));
        ArmShape north = after.get(Approach.NORTH.ordinal());
        assertEquals(14, north.inboundWidth());
        assertEquals(10.5, north.outboundWidth());
        assertEquals(7, north.rightCurb());
        assertEquals(7, north.leftCurb());
        assertEquals(10.5, after.get(Approach.EAST.ordinal()).rightCurb(), "beside the lanes that leave north");
        assertEquals(14, after.get(Approach.WEST.ordinal()).leftCurb(), "beside the lanes that arrive from north");
        assertEquals(before.get(Approach.SOUTH.ordinal()), after.get(Approach.SOUTH.ordinal()));
    }

    @ParameterizedTest
    @EnumSource(RoadPreset.class)
    void aFittedViewShowsEveryStopLineAndTheArrowsBehindIt(RoadPreset preset) {
        RoadGeometry road = new RoadGeometry(preset.layout());
        Camera camera = fitted(preset.layout());
        for (Approach approach : Approach.values()) {
            Point behind = approach.pointAt(road.arm(approach).stopLineDistance() + 11.9, 0);
            double x = camera.screenX(behind.x());
            double y = camera.screenY(behind.y());
            assertTrue(x > 0 && y > 0 && x < 900 && y < 600, approach + " at " + x + ", " + y);
        }
    }

    @Test void zoomingAndPanningAWideRoadMoveItAsUsual() {
        var painter = new RoadPreviewPainter(RoadPreset.MAJOR_INTERSECTION.layout(), Approach.NORTH);
        Camera view = new Camera(900, 600, new Point(6, -3), 25);
        Camera camera = painter.camera(view);
        double reach = view.pixelsPerMetre() / camera.pixelsPerMetre();
        assertTrue(reach > 1, "shown smaller");
        assertEquals(view.screenX(0), camera.screenX(0), EXACT, "the centre is where it always is");
        assertEquals(view.screenY(0), camera.screenY(0), EXACT);
        assertEquals(view.screenX(10), camera.screenX(10 * reach), EXACT);
    }
}
