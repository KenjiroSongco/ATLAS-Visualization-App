package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.animation.Animation;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.util.Duration;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Panel animation, positioned on the timeline where possible so results do not depend on speed. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class PanelTransitionUiTest {
    @BeforeAll static void start() throws Exception {
        Fx.start();
    }

    private static PanelTransition controls(Scene scene) {
        return controller(scene).controlsTransition();
    }

    private static PanelTransition analytics(Scene scene) {
        return controller(scene).analyticsTransition();
    }

    private static void assertShown(Scene scene, String id, boolean shown) {
        assertEquals(shown, node(scene, id).isVisible(), id + " visible");
        assertEquals(shown, node(scene, id).isManaged(), id + " managed");
    }

    @Test void aWholeTransitionTakes250msAndEasesBothEnds() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            fire(scene, "controlsToggle");
            var transition = controls(scene);
            assertEquals(Duration.millis(250), transition.animation().getTotalDuration());
            hold(scene, transition, 62.5);
            double quarter = transition.progressProperty().get();
            hold(scene, transition, 125);
            double half = transition.progressProperty().get();
            hold(scene, transition, 187.5);
            double threeQuarters = transition.progressProperty().get();
            assertTrue(quarter > 0 && quarter < 0.22, "slow start, got " + quarter);
            assertEquals(0.5, half, 0.01);
            assertTrue(threeQuarters > 0.78 && threeQuarters < 1, "slow end, got " + threeQuarters);
        });
    }

    @Test void theControlPanelSlidesInFromTheLeftAtItsFullSize() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            fire(scene, "controlsToggle");
            hold(scene, controls(scene), 125);
            assertShown(scene, "controlPanel", true);
            Bounds panel = bounds(scene, "controlPanel");
            assertEquals(304, panel.getWidth(), 1);
            assertEquals(612, panel.getHeight(), 1);
            assertEquals(32 + 152, panel.getMaxX(), 2, "half of the panel is showing");
            assertEquals(32 + 162, bounds(scene, "viewportHost").getMinX(), 2, "half the space taken");
            Parent reveal = node(scene, "controlPanel").getParent();
            assertNotNull(reveal.getClip(), "the part still outside is clipped");
            assertEquals(12, ((javafx.scene.shape.Rectangle) reveal.getClip()).getArcWidth() / 2,
                    "rounded like the panel");

            finishTransitions(scene);
            layout(scene);
            assertEquals(32, bounds(scene, "controlPanel").getMinX(), 2);
            assertEquals(356, bounds(scene, "viewportHost").getMinX(), 2);
            assertNull(reveal.getClip(), "nothing is clipped once open");
        });
    }

    @Test void analyticsRisesFromTheBottomAtItsFullHeight() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            fire(scene, "analyticsToggle");
            hold(scene, analytics(scene), 125);
            Bounds dock = bounds(scene, "analyticsStudio");
            assertEquals(218, dock.getHeight(), 1);
            assertEquals(1376, dock.getWidth(), 1);
            assertEquals(612 - 118, bounds(scene, "viewportHost").getHeight(), 2, "half the space taken");
            assertEquals(96 + 494 + 9, dock.getMinY(), 2, "leading edge; the rest is below the clip");
            assertEquals(728, bounds(scene, "playbackCard").getMinY(), 1);
            assertNotNull(node(scene, "analyticsStudio").getParent().getClip());

            finishTransitions(scene);
            layout(scene);
            assertEquals(490, bounds(scene, "analyticsStudio").getMinY(), 2);
            assertNull(node(scene, "analyticsStudio").getParent().getClip());
        });
    }

    @Test void closingReversesTheMovementAndThenReleasesTheSpace() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            fire(scene, "controlsToggle");
            finishTransitions(scene);
            layout(scene);
            fire(scene, "controlsToggle");
            hold(scene, controls(scene), 125);
            assertShown(scene, "controlPanel", true);
            assertEquals(32 + 152, bounds(scene, "controlPanel").getMaxX(), 2);
            hold(scene, controls(scene), 0);
            assertShown(scene, "controlPanel", false);
            assertEquals(32, bounds(scene, "viewportHost").getMinX(), 1);
            assertEquals(1036, bounds(scene, "viewportHost").getWidth(), 1);
        });
    }

    @Test void aSecondClickMidwayReversesFromTheSamePlace() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var transition = controls(scene);
            fire(scene, "controlsToggle");
            hold(scene, transition, 100);
            double reached = transition.progressProperty().get();
            double viewport = bounds(scene, "viewportHost").getMinX();

            fire(scene, "controlsToggle");
            layout(scene);
            assertEquals(reached, transition.progressProperty().get(), 1e-9, "no jump on reversal");
            assertEquals(viewport, bounds(scene, "viewportHost").getMinX(), 1e-9);
            assertTrue(transition.animation().getRate() < 0);
            assertEquals(Animation.Status.RUNNING, transition.animation().getStatus());

            hold(scene, transition, 50);
            double lower = transition.progressProperty().get();
            assertTrue(lower < reached);
            fire(scene, "controlsToggle");
            assertEquals(lower, transition.progressProperty().get(), 1e-9, "no jump on the way back");
            assertTrue(transition.animation().getRate() > 0);
        });
    }

    @Test void bothPanelsCanMoveAtOnce() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            fire(scene, "controlsToggle");
            fire(scene, "analyticsToggle");
            hold(scene, controls(scene), 125);
            hold(scene, analytics(scene), 125);
            Bounds viewport = bounds(scene, "viewportHost");
            assertEquals(1036 - 162, viewport.getWidth(), 2);
            assertEquals(612 - 118, viewport.getHeight(), 2);
            assertEquals(viewport.getMinX(), bounds(scene, "analyticsStudio").getMinX(), 1);
            finishTransitions(scene);
            layout(scene);
            assertEquals(712, bounds(scene, "viewportHost").getWidth(), 2);
            assertEquals(376, bounds(scene, "viewportHost").getHeight(), 2);
        });
    }

    @Test void noTextIsSqueezedWhileThePanelsMove() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            fire(scene, "controlsToggle");
            fire(scene, "analyticsToggle");
            for (double millis : new double[] {25, 75, 125, 175, 225}) {
                hold(scene, controls(scene), millis);
                hold(scene, analytics(scene), millis);
                for (String panel : new String[] {"controlPanel", "analyticsStudio"})
                    for (Node found : ((Parent) ((ScrollPane) node(scene, panel)).getContent()).lookupAll("*"))
                        if (found instanceof Labeled label && label.lookup(".text") instanceof Text shown)
                            assertEquals(label.getText(), shown.getText(), panel + " at " + millis);
            }
        });
    }

    @Test void theChartColumnsTightenGraduallyBesideTheControlPanel() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            fire(scene, "analyticsToggle");
            finishTransitions(scene);
            var name = (Region) scene.getRoot().lookup(".green-name");
            var value = (Region) scene.getRoot().lookup(".green-value");
            assertEquals(85, name.getMinWidth(), 0.01);
            assertEquals(93, value.getMinWidth(), 0.01);
            fire(scene, "controlsToggle");
            hold(scene, controls(scene), 125);
            assertEquals(74.5, name.getMinWidth(), 0.5);
            assertEquals(74, value.getMinWidth(), 0.5);
            finishTransitions(scene);
            layout(scene);
            assertEquals(64, name.getMinWidth(), 0.01);
            assertEquals(55, value.getMinWidth(), 0.01);
        });
    }

    @Test void theSidebarNeverFlashesAScrollBarWhileAnalyticsMoves() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var sidebar = (ScrollPane) node(scene, "statusSidebar");
            for (boolean opening : new boolean[] {true, false}) {
                fire(scene, "analyticsToggle");
                assertEquals(opening, node(scene, "cycleSummaryCard").isVisible(), "cards follow the state");
                for (double millis : new double[] {25, 125, 225}) {
                    hold(scene, analytics(scene), millis);
                    Node bar = sidebar.lookup(".scroll-bar:vertical");
                    assertFalse(bar.isVisible(), "scroll bar at " + millis);
                }
                analytics(scene).animation().play();
                finishTransitions(scene);
                layout(scene);
                assertEquals(ScrollPane.ScrollBarPolicy.AS_NEEDED, sidebar.getVbarPolicy());
            }
        });
    }

    @Test void theSidebarKeepsItsScrollBarThroughATransitionInAShortWindow() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 700);
            var sidebar = (ScrollPane) node(scene, "statusSidebar");
            fire(scene, "analyticsToggle");
            hold(scene, analytics(scene), 25);
            double early = node(scene, "activePhaseCard").getLayoutBounds().getWidth();
            analytics(scene).animation().play();
            finishTransitions(scene);
            layout(scene);
            assertEquals(early, node(scene, "activePhaseCard").getLayoutBounds().getWidth(), 0.5,
                    "cards do not change width when the movement ends");
        });
    }

    /** Also writes the frames to target/ui-screenshots/checkpoint4 for visual review. */
    @Test void eachStepOfATransitionMovesFurtherThanTheLast() throws Exception {
        Path folder = Files.createDirectories(Path.of("target", "ui-screenshots", "checkpoint4"));
        run(() -> {
            for (String panel : new String[] {"controls", "analytics"}) {
                Scene scene = scene(1440, 900);
                fire(scene, panel + "Toggle");
                var transition = panel.equals("controls") ? controls(scene) : analytics(scene);
                double last = Double.MAX_VALUE;
                for (int millis = 0; millis <= 250; millis += 25) {
                    hold(scene, transition, millis);
                    Bounds viewport = bounds(scene, "viewportHost");
                    double left = panel.equals("controls") ? viewport.getWidth() : viewport.getHeight();
                    assertTrue(left <= last, panel + " at " + millis + " ms");
                    last = left;
                    save(scene, folder.resolve(String.format("sequence-%s-%03dms.png", panel, millis)));
                }
            }
        });
    }

    private static void save(Scene scene, Path file) throws IOException {
        var image = scene.snapshot(null);
        var copy = new BufferedImage((int) image.getWidth(), (int) image.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < copy.getHeight(); y++)
            for (int x = 0; x < copy.getWidth(); x++)
                copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        ImageIO.write(copy, "png", file.toFile());
    }

    @Test void theTimerRunsTheTransitionToTheEndThroughIntermediateFrames() throws Exception {
        var between = new int[1];
        Scene scene = on(() -> {
            Scene built = scene(1440, 900);
            controls(built).progressProperty().addListener((p, was, now) -> {
                if (now.doubleValue() > 0 && now.doubleValue() < 1) between[0]++;
            });
            fire(built, "controlsToggle");
            return built;
        });
        await("the panel to open", () -> controls(scene).progressProperty().get() == 1);
        await("the timeline to stop",
                () -> controls(scene).animation().getStatus() == Animation.Status.STOPPED);
        assertTrue(on(() -> between[0]) >= 3, "intermediate frames");
        run(() -> fire(scene, "controlsToggle"));
        await("the panel to close", () -> !node(scene, "controlPanel").isVisible());
    }

    @Test void rapidClickingEndsInTheStateLastAskedFor() throws Exception {
        Scene scene = on(() -> {
            Scene built = scene(1440, 900);
            fire(built, "controlsToggle");
            finishTransitions(built);
            fire(built, "controlsToggle");
            finishTransitions(built);
            layout(built);
            return built;
        });
        int nodes = on(() -> scene.getRoot().lookupAll("*").size());
        for (int i = 0; i < 25; i++) {
            run(() -> fire(scene, "controlsToggle"));
            if (i % 3 == 0) run(() -> fire(scene, "analyticsToggle"));
            if (i % 4 == 0) Thread.sleep(20); // let some frames run between clicks
        }
        boolean wantControls = true;  // 25 clicks
        boolean wantAnalytics = true; // 9 clicks
        await("both to settle", () -> controls(scene).animation().getStatus() == Animation.Status.STOPPED
                && analytics(scene).animation().getStatus() == Animation.Status.STOPPED);
        run(() -> {
            layout(scene);
            assertEquals(wantControls, controller(scene).panels().controlsOpenProperty().get());
            assertEquals(wantAnalytics, controller(scene).panels().analyticsOpenProperty().get());
            assertEquals(1, controls(scene).progressProperty().get());
            assertEquals(1, analytics(scene).progressProperty().get());
            assertEquals(712, bounds(scene, "viewportHost").getWidth(), 2);
            assertEquals(376, bounds(scene, "viewportHost").getHeight(), 2);
            fire(scene, "controlsToggle");
            fire(scene, "analyticsToggle");
        });
        await("both to close", () -> !node(scene, "controlPanel").isVisible()
                && !node(scene, "analyticsStudio").isVisible());
        run(() -> {
            layout(scene);
            assertEquals(nodes, scene.getRoot().lookupAll("*").size(), "no nodes accumulate");
        });
    }

    @Test void resizingTheWindowMidwayStillEndsInTheRightLayout() throws Exception {
        Stage stage = on(() -> {
            Scene built = scene(1300, 650);
            var window = new Stage();
            window.setScene(built);
            window.show();
            fire(built, "controlsToggle");
            hold(built, controls(built), 125);
            window.setWidth(window.getWidth() - 40);
            return window;
        });
        try {
            Scene scene = on(stage::getScene);
            await("the resize", () -> Math.abs(scene.getRoot().getLayoutBounds().getWidth() - scene.getWidth()) < 1
                    && scene.getWidth() < 1290);
            run(() -> {
                layout(scene);
                assertEquals(scene.getWidth() - 32 - 340, bounds(scene, "viewportHost").getMaxX(), 2);
                controls(scene).animation().play();
            });
            await("the panel to open", () -> controls(scene).progressProperty().get() == 1);
            run(() -> {
                layout(scene);
                assertEquals(356, bounds(scene, "viewportHost").getMinX(), 2);
                assertEquals(scene.getWidth() - 32 - 340, bounds(scene, "viewportHost").getMaxX(), 2);
                assertEquals(304, bounds(scene, "controlPanel").getWidth(), 1);
            });
        } finally {
            run(stage::close);
        }
    }
}
