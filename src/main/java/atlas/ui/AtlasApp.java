package atlas.ui;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** Desktop entry point. Run it with {@code mvn javafx:run}. */
public class AtlasApp extends Application {
    static final String TITLE = "ATLAS - Signal simulator";
    static final String DASHBOARD = "dashboard.fxml";

    @Override
    public void start(Stage stage) throws IOException {
        Parent root = FXMLLoader.load(resource(DASHBOARD));
        stage.setTitle(TITLE);
        stage.setScene(new Scene(root));
        stage.show();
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
