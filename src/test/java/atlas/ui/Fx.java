package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javafx.animation.Animation;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.util.Duration;

/** Shared by the graphical tests. JavaFX can be started only once in a test JVM. */
final class Fx {
    private static Scene fallback;

    private Fx() {}

    /** Starts the toolkit and loads Inter once. Returns a scene built before Inter was there. */
    static synchronized Scene start() throws Exception {
        if (fallback == null) {
            var started = new CompletableFuture<Void>();
            Platform.startup(() -> started.complete(null));
            started.get(20, TimeUnit.SECONDS);
            Platform.setImplicitExit(false);
            Scene early = on(() -> scene(1440, 900));
            assertEquals(List.of(), on(AtlasApp::loadFonts), "fonts that did not load");
            fallback = early;
        }
        return fallback;
    }

    static <T> T on(Callable<T> work) throws Exception {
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

    static void run(ThrowingRunnable work) throws Exception {
        on(() -> {
            work.run();
            return null;
        });
    }

    interface ThrowingRunnable {
        void run() throws Exception;
    }

    /** Waits for something the animation timer does, instead of guessing how long it takes. */
    static void await(String what, BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!on(condition::getAsBoolean)) {
            if (System.nanoTime() > deadline) fail("timed out waiting for " + what);
            Thread.sleep(5);
        }
    }

    static Scene scene(double width, double height) throws IOException {
        var loader = new FXMLLoader(AtlasApp.resource(AtlasApp.DASHBOARD));
        Parent root = loader.load();
        Scene scene = new Scene(root, width, height);
        scene.setUserData(loader.getController());
        layout(scene);
        return scene;
    }

    /** Applies the CSS and the layout, twice because scroll bars appear after a first pass. */
    static void layout(Scene scene) {
        scene.snapshot(null);
        scene.snapshot(null);
    }

    static DashboardController controller(Scene scene) {
        return (DashboardController) scene.getUserData();
    }

    static Node node(Scene scene, String id) {
        Node node = scene.lookup("#" + id);
        assertNotNull(node, id);
        return node;
    }

    static Bounds bounds(Scene scene, String id) {
        Node node = node(scene, id);
        return node.localToScene(node.getLayoutBounds());
    }

    static void fire(Scene scene, String id) {
        ((ButtonBase) node(scene, id)).fire();
    }

    /** Puts running transitions at their destination without waiting for them. */
    static void finishTransitions(Scene scene) {
        var controller = controller(scene);
        for (var transition : List.of(controller.controlsTransition(), controller.analyticsTransition())) {
            Animation animation = transition.animation();
            if (animation.getStatus() != Animation.Status.STOPPED)
                animation.jumpTo(animation.getRate() > 0 ? animation.getTotalDuration() : Duration.ZERO);
        }
    }

    /** Freezes a transition at a time on its timeline. */
    static void hold(Scene scene, PanelTransition transition, double millis) {
        transition.animation().pause();
        transition.animation().jumpTo(Duration.millis(millis));
        layout(scene);
    }
}
