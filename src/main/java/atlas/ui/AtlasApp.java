package atlas.ui;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.text.Font;
import javafx.stage.Screen;
import javafx.stage.Stage;

/** Desktop entry point. Run it with {@code mvn javafx:run}. */
public class AtlasApp extends Application {
    static final String TITLE = "ATLAS - Signal simulator";
    static final String DASHBOARD = "dashboard.fxml";
    static final List<String> FONTS =
            List.of("Inter-Regular.ttf", "Inter-Medium.ttf", "Inter-SemiBold.ttf", "Inter-Bold.ttf");

    /** Content size of the approved design. */
    private static final double DESIGN_WIDTH = 1440;
    private static final double DESIGN_HEIGHT = 900;

    @Override
    public void start(Stage stage) throws IOException {
        List<String> missing = loadFonts();
        if (!missing.isEmpty())
            System.getLogger(AtlasApp.class.getName()).log(System.Logger.Level.WARNING,
                    "Using the system font where these did not load: " + missing);
        Parent root = FXMLLoader.load(resource(DASHBOARD));
        stage.setTitle(TITLE);
        stage.setScene(new Scene(root, DESIGN_WIDTH, DESIGN_HEIGHT));
        // Otherwise JavaFX focuses the first toggle on the first frame, before any focus ring shows:
        // Space would press it and the first Tab would pass it by. The root does nothing and is not a
        // Tab stop. This runs once, so focus is kept when the window is left and returned to.
        root.requestFocus();
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        if (screen.getWidth() < DESIGN_WIDTH || screen.getHeight() < DESIGN_HEIGHT)
            stage.setMaximized(true);
        stage.show();
    }

    /**
     * Registers the bundled Inter weights and returns the files that failed. A failure is not
     * fatal: atlas.css pairs each family with a weight, so JavaFX picks the system font instead.
     */
    static List<String> loadFonts() {
        List<String> missing = new ArrayList<>();
        for (String name : FONTS)
            try (InputStream in = AtlasApp.class.getResourceAsStream("fonts/" + name)) {
                if (in == null || Font.loadFont(in, 0) == null) missing.add(name);
            } catch (IOException e) {
                missing.add(name);
            }
        return missing;
    }

    /** Finds a file next to this class on the classpath, naming it if it is missing. */
    static URL resource(String name) {
        return Objects.requireNonNull(AtlasApp.class.getResource(name),
                () -> "Missing UI resource: " + name);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
