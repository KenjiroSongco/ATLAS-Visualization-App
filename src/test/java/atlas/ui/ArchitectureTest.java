package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Keeps JavaFX and the desktop UI out of the domain, CLI and baseline packages. */
class ArchitectureTest {
    private static final Path SOURCES = Path.of("src", "main", "java");
    private static final Path UI = SOURCES.resolve(Path.of("atlas", "ui"));

    private static List<Path> sourcesOutsideUi() throws IOException {
        try (var files = Files.walk(SOURCES)) {
            return files.filter(file -> file.toString().endsWith(".java"))
                    .filter(file -> !file.startsWith(UI)).toList();
        }
    }

    private static void assertNoneMention(String regex) throws IOException {
        Pattern pattern = Pattern.compile(regex);
        List<Path> files = sourcesOutsideUi();
        assertFalse(files.isEmpty(), "no sources found under " + SOURCES.toAbsolutePath());
        for (Path file : files)
            assertFalse(pattern.matcher(Files.readString(file)).find(), file + " mentions " + regex);
    }

    @Test void onlyTheUiPackageUsesJavaFx() throws IOException {
        assertNoneMention("\\bjavafx\\.");
    }

    @Test void nothingOutsideTheUiPackageDependsOnIt() throws IOException {
        assertNoneMention("\\batlas\\.ui\\b");
    }
}
