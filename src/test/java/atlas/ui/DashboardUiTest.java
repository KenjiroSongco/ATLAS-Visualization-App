package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.text.Text;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Graphical checks. They need a display: mvn verify "-Datlas.ui.tests=true". */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class DashboardUiTest {
    private static final Path SHOTS = Path.of("target", "ui-screenshots");

    /** Figma frame 6:606 at 1440x900: id, x, y, width, height. */
    private static final Object[][] FIGMA = {
        {"topBar", 0, 0, 1440, 76}, {"roadLayouts", 432, 18, 154, 40},
        {"controlsToggle", 1072, 18, 160, 40}, {"analyticsToggle", 1246, 18, 160, 40},
        {"viewportHost", 32, 96, 1036, 612}, {"activePhaseCard", 1088, 96, 320, 158},
        {"allocationCard", 1088, 270, 320, 276}, {"scoringCard", 1088, 562, 320, 146},
        {"playbackCard", 32, 728, 1376, 148}, {"cycleTrack", 56, 781, 1328, 31},
        {"restartButton", 56, 824, 100, 40}, {"playButton", 166, 824, 110, 40},
        {"stepButton", 286, 824, 80, 40}, {"nextPhaseButton", 376, 824, 135, 40},
        {"speedButton", 521, 824, 122, 40}};

    private static Scene fallback;

    private static <T> T onFx(Callable<T> work) throws Exception {
        var result = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                result.complete(work.call());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(20, TimeUnit.SECONDS);
    }

    private static Scene scene(double width, double height) throws IOException {
        Parent root = FXMLLoader.load(AtlasApp.resource(AtlasApp.DASHBOARD));
        Scene scene = new Scene(root, width, height);
        scene.snapshot(null); // applies the CSS and the layout
        return scene;
    }

    private static Bounds bounds(Scene scene, String id) {
        Node node = scene.lookup("#" + id);
        assertNotNull(node, id);
        return node.localToScene(node.getLayoutBounds());
    }

    private static List<Labeled> labels(Scene scene) {
        return scene.getRoot().lookupAll("*").stream()
                .filter(Labeled.class::isInstance).map(Labeled.class::cast).toList();
    }

    private static void assertNothingIsCutOff(Scene scene) {
        for (Labeled label : labels(scene))
            if (label.lookup(".text") instanceof Text shown)
                assertEquals(label.getText(), shown.getText());
    }

    private static void save(Scene scene, String name) throws IOException {
        var image = scene.snapshot(null);
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        assertEquals(scene.getWidth(), width);
        assertEquals(scene.getHeight(), height);
        var copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        ImageIO.write(copy, "png", SHOTS.resolve(name).toFile());
    }

    @BeforeAll static void start() throws Exception {
        Files.createDirectories(SHOTS);
        var started = new CompletableFuture<Void>();
        Platform.startup(() -> started.complete(null));
        started.get(20, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
        // Built before Inter is loaded, so it shows what a font failure would look like.
        fallback = onFx(() -> scene(1440, 900));
        onFx(() -> { save(fallback, "fallback-font-1440x900.png"); return null; });
        assertEquals(List.of(), onFx(AtlasApp::loadFonts), "fonts that did not load");
    }

    @AfterAll static void stop() {
        Platform.exit();
    }

    @Test void theBaseStateMatchesFigmaWithinTwoPixels() throws Exception {
        onFx(() -> {
            Scene scene = scene(1440, 900);
            save(scene, "base-1440x900.png");
            var report = new StringBuilder();
            for (Object[] row : FIGMA) {
                Bounds actual = bounds(scene, (String) row[0]);
                report.append(String.format(Locale.ROOT, "%-18s figma %s,%s %sx%s  javafx %.1f,%.1f %.1fx%.1f%n",
                        row[0], row[1], row[2], row[3], row[4], actual.getMinX(), actual.getMinY(),
                        actual.getWidth(), actual.getHeight()));
            }
            report.append("\nText (position of the glyph box)\n");
            for (Labeled label : labels(scene))
                if (label.lookup(".text") instanceof Text shown) {
                    Bounds box = shown.localToScene(shown.getLayoutBounds());
                    report.append(String.format(Locale.ROOT, "%7.1f %7.1f  %6.1f x %5.1f  %-16s %4.0f  %s%n",
                            box.getMinX(), box.getMinY(), box.getWidth(), box.getHeight(),
                            shown.getFont().getName(), shown.getFont().getSize(), label.getText()));
                }
            Files.writeString(SHOTS.resolve("base-geometry.txt"), report);
            assertAll(java.util.Arrays.stream(FIGMA).map(row -> () -> {
                Bounds actual = bounds(scene, (String) row[0]);
                String id = (String) row[0];
                assertEquals((int) row[1], actual.getMinX(), 2, id + " x");
                assertEquals((int) row[2], actual.getMinY(), 2, id + " y");
                assertEquals((int) row[3], actual.getWidth(), 2, id + " width");
                assertEquals((int) row[4], actual.getHeight(), 2, id + " height");
            }));
            assertNothingIsCutOff(scene);
            return null;
        });
    }

    @Test void eachTextRoleUsesItsInterWeight() throws Exception {
        onFx(() -> {
            Scene scene = scene(1440, 900);
            assertEquals("Inter Bold", font(scene, ".brand-name"));
            assertEquals("Inter Medium", font(scene, ".brand-subtitle"));
            assertEquals("Inter SemiBold", font(scene, ".card-title"));
            assertEquals("Inter Regular", font(scene, ".field-name"));
            assertEquals("Inter SemiBold", font(scene, ".button"));
            return null;
        });
    }

    private static String font(Scene scene, String selector) {
        return ((Labeled) scene.lookup(selector)).getFont().getName();
    }

    @Test void withoutInterTheSystemFontIsUsedAndStillFits() throws Exception {
        onFx(() -> {
            assertEquals("System Bold", font(fallback, ".brand-name"));
            assertEquals("System Bold", font(fallback, ".card-title"));
            assertEquals("System Regular", font(fallback, ".field-name"));
            assertNothingIsCutOff(fallback);
            Node track = fallback.lookup(".phase-track");
            double gap = bounds(fallback, "activePhaseCard").getMaxY()
                    - track.localToScene(track.getLayoutBounds()).getMaxY();
            assertEquals(18, gap, 2, "space under the progress track");
            return null;
        });
    }

    @Test void theViewportTakesTheExtraSpace() throws Exception {
        onFx(() -> {
            Scene scene = scene(1920, 1000);
            save(scene, "base-1920x1000.png");
            assertEquals(1516, bounds(scene, "viewportHost").getWidth(), 2);
            assertEquals(712, bounds(scene, "viewportHost").getHeight(), 2);
            assertEquals(320, bounds(scene, "allocationCard").getWidth(), 2);
            assertEquals(1856, bounds(scene, "playbackCard").getWidth(), 2);
            return null;
        });
    }

    @Test void theScoringCardShowsTheRealDefaults() throws Exception {
        onFx(() -> {
            Scene scene = scene(1440, 900);
            assertEquals("40 km/h", ((Labeled) scene.lookup("#referenceSpeedLabel")).getText());
            assertEquals("0.50", ((Labeled) scene.lookup("#sensitivityLabel")).getText());
            return null;
        });
    }

    @Test void everyControlIsDisabledAtThisCheckpoint() throws Exception {
        onFx(() -> {
            for (Node node : scene(1440, 900).getRoot().lookupAll(".button, .toggle-button"))
                assertTrue(node.isDisabled(), node.toString());
            return null;
        });
    }
}
