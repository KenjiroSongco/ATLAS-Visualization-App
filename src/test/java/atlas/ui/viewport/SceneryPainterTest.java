package atlas.ui.viewport;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.IntersectionGeometry.Corner;
import atlas.road.IntersectionGeometry.Rect;
import atlas.road.Point;
import atlas.road.StandardUrban;
import atlas.ui.viewport.SceneryPainter.Plot;
import atlas.ui.viewport.SceneryPainter.Signal;
import atlas.ui.viewport.SceneryPainter.Tree;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Where the signals, roofs and trees go, in metres. JavaFX is never started. */
class SceneryPainterTest {
    private static final double EXACT = 1e-9;
    private static final IntersectionGeometry STANDARD = StandardUrban.GEOMETRY;
    /** One lane in and two out, so mixing up the sides of the road shows. */
    private static final IntersectionGeometry UNEVEN =
            new IntersectionGeometry(1, 2, 3.5, 4, 11, 14, 15);
    /** Where RoadPainter's sidewalk runs, from the curb line. Grass starts at 4.75. */
    private static final double SIDEWALK_FROM = 0.42;
    private static final double SIDEWALK_TO = 4.6;
    private static final double GRASS_FROM = 4.75;
    /** At least as far as any shadow reaches past what casts it. */
    private static final double SHADOW = 0.8;

    private static final double SCALE = 10;
    /** What every fitted camera shows. */
    private static final Rect SQUARE = new Rect(-30, -30, 30, 30);
    private static final Rect WIDE = new Rect(-90, -30, 90, 30);
    private static final Rect TALL = new Rect(-30, -90, 30, 90);

    private static Plot scenery(IntersectionGeometry geometry, Rect view) {
        return new SceneryPainter(geometry).inView(view, SCALE);
    }

    /** The bounds of every roof and tree. */
    private static List<Rect> areas(Plot plot) {
        List<Rect> areas = new ArrayList<>(plot.roofs());
        for (Tree tree : plot.trees()) areas.add(area(tree));
        return areas;
    }

    private static Rect area(Tree tree) {
        double radius = tree.radius();
        return new Rect(tree.centre().x() - radius, tree.centre().y() - radius,
                tree.centre().x() + radius, tree.centre().y() + radius);
    }

    private static boolean overlap(Rect a, Rect b) {
        return a.minX() < b.maxX() && a.maxX() > b.minX() && a.minY() < b.maxY() && a.maxY() > b.minY();
    }

    private static Rect withShadow(Rect area) {
        return new Rect(area.minX(), area.minY(), area.maxX() + SHADOW, area.maxY() + SHADOW);
    }

    private static double distance(Approach approach, Point point) {
        return approach.outward().x() * point.x() + approach.outward().y() * point.y();
    }

    /** How far a point is from an arm's centre line, positive on the inbound side. */
    private static double offset(Approach approach, Point point) {
        Point across = approach.pointAt(0, 1);
        return across.x() * point.x() + across.y() * point.y();
    }

    @ParameterizedTest
    @EnumSource(Approach.class)
    void eachSignalStandsByItsStopLineOnTheInboundSidewalk(Approach approach) {
        for (IntersectionGeometry geometry : List.of(STANDARD, UNEVEN)) {
            Rect housing = SceneryPainter.signal(geometry, approach).housing();
            Point a = new Point(housing.minX(), housing.minY());
            Point b = new Point(housing.maxX(), housing.maxY());
            double near = Math.min(distance(approach, a), distance(approach, b));
            double far = Math.max(distance(approach, a), distance(approach, b));
            double left = Math.min(offset(approach, a), offset(approach, b));
            double right = Math.max(offset(approach, a), offset(approach, b));

            assertEquals(geometry.stopLineDistance(), near, EXACT, "starts level with the stop line");
            assertTrue(near - SHADOW > geometry.crosswalkFar(), "clear of the crosswalk landing");
            assertTrue(left > geometry.inboundWidth() + SIDEWALK_FROM, "off the road and the curb");
            assertTrue(right < geometry.inboundWidth() + SIDEWALK_TO, "on the sidewalk");
            assertTrue(geometry.inboundWidth() + SIDEWALK_TO - right > 1.8, "room to walk past");
            assertTrue(far - near > 1.8 * (right - left), "lies along the curb");
        }
    }

    @ParameterizedTest
    @EnumSource(Approach.class)
    void everySignalHasThreeLensesEvenlySpacedInItsHousing(Approach approach) {
        Signal signal = SceneryPainter.signal(STANDARD, approach);
        Rect housing = signal.housing();
        assertEquals(3, signal.lenses().size());
        Point middle = signal.lenses().get(1);
        assertEquals((housing.minX() + housing.maxX()) / 2, middle.x(), EXACT);
        assertEquals((housing.minY() + housing.maxY()) / 2, middle.y(), EXACT);
        for (int i = 0; i < 3; i++) {
            Point lens = signal.lenses().get(i);
            assertEquals(distance(approach, middle) + (i - 1) * 1.05, distance(approach, lens), EXACT);
            assertEquals(offset(approach, middle), offset(approach, lens), EXACT);
        }
    }

    @Test void roofsAndTreesStandOnTheGrassOnly() {
        for (IntersectionGeometry geometry : List.of(STANDARD, UNEVEN))
            for (Rect view : List.of(SQUARE, WIDE, TALL))
                for (Rect area : areas(scenery(geometry, view))) {
                    boolean east = area.minX() > 0;
                    boolean south = area.minY() > 0;
                    Corner corner = geometry.corner(south
                            ? east ? Approach.SOUTH : Approach.WEST
                            : east ? Approach.EAST : Approach.NORTH);
                    double curbX = Math.abs(corner.centre().x()) - corner.radius();
                    double curbY = Math.abs(corner.centre().y()) - corner.radius();
                    // Shadows fall towards the road on the west and north blocks.
                    double fromCurbX = (east ? area.minX() : -area.maxX() - SHADOW) - curbX;
                    double fromCurbY = (south ? area.minY() : -area.maxY() - SHADOW) - curbY;
                    assertTrue(fromCurbX > GRASS_FROM, area + " is " + fromCurbX + " from the curb");
                    assertTrue(fromCurbY > GRASS_FROM, area + " is " + fromCurbY + " from the curb");
                }
    }

    /** The road tests look at the grass there, at down to 3 pixels per metre. */
    @Test void theGrassAtEighteenMetresIsLeftClear() {
        for (Rect view : List.of(SQUARE, WIDE, TALL))
            for (Rect area : areas(scenery(STANDARD, view)))
                for (int x : new int[] {-18, 18})
                    for (int y : new int[] {-18, 18})
                        assertFalse(overlap(withShadow(area), new Rect(x - 1, y - 1, x + 1, y + 1)),
                                area + " covers " + x + ", " + y);
    }

    @Test void theSquareEveryViewShowsHasOneWholeRoofAndSomeTreesPerBlock() {
        Plot plot = scenery(STANDARD, SQUARE);
        assertEquals(4, plot.roofs().size());
        for (Rect area : areas(plot)) {
            Rect whole = withShadow(area);
            assertTrue(whole.minX() >= -30 && whole.minY() >= -30
                    && whole.maxX() <= 30 && whole.maxY() <= 30, area + " is cut off");
        }
        for (int x : new int[] {-1, 1})
            for (int y : new int[] {-1, 1}) {
                assertEquals(1, plot.roofs().stream()
                        .filter(roof -> roof.minX() * x > 0 && roof.minY() * y > 0).count());
                long trees = plot.trees().stream()
                        .filter(tree -> tree.centre().x() * x > 0 && tree.centre().y() * y > 0).count();
                assertTrue(trees >= 2 && trees <= 4, "trees: " + trees);
            }
    }

    @Test void noTreeGrowsThroughARoof() {
        for (Rect view : List.of(WIDE, TALL)) {
            Plot plot = scenery(STANDARD, view);
            for (Rect roof : plot.roofs())
                for (Tree tree : plot.trees())
                    assertFalse(overlap(roof, area(tree)), roof + " and " + tree);
        }
    }

    @Test void longViewsAddSceneryAndMoveNothing() {
        Plot square = scenery(STANDARD, SQUARE);
        for (Rect view : List.of(WIDE, TALL)) {
            Plot longer = scenery(STANDARD, view);
            assertTrue(longer.roofs().containsAll(square.roofs()));
            assertTrue(longer.trees().containsAll(square.trees()));
            for (int end : new int[] {-1, 1})
                assertTrue(longer.roofs().stream().anyMatch(roof ->
                        (view == WIDE ? roof.minX() : roof.minY()) * end > 50), "roofs near both ends");
        }
        assertTrue(scenery(STANDARD, WIDE).roofs().size() <= 16, "stays sparse");
    }

    @Test void onlySceneryInViewIsPicked() {
        Rect corner = new Rect(40, -30, 90, 0);
        Plot all = scenery(STANDARD, WIDE);
        Plot some = scenery(STANDARD, corner);
        assertFalse(some.roofs().isEmpty());
        assertTrue(some.roofs().size() < all.roofs().size());
        for (Rect area : areas(some)) assertTrue(overlap(withShadow(area), corner), area + " is out of view");
        // What is left out does not show, not even its shadow.
        for (Rect area : areas(all))
            if (overlap(area, corner)) assertTrue(areas(some).contains(area), area + " is missing");

        assertEquals(List.of(), areas(scenery(STANDARD, new Rect(-6, -6, 6, 6))));
    }

    /** A viewport squeezed almost flat reaches very far, and must not fill up with tiny roofs. */
    @Test void aTinyScaleDoesNotRepeatTheScenery() {
        var painter = new SceneryPainter(STANDARD);
        assertEquals(painter.inView(SQUARE, SCALE), painter.inView(new Rect(-50_000, -30, 50_000, 30), 0.02));
    }
}
