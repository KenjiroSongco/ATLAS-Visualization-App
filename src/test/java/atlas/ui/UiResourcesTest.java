package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javafx.fxml.FXML;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

/** Checks that the FXML, CSS and font files fit together. JavaFX is never started. */
class UiResourcesTest {
    private static final List<String> INCLUDED = List.of("control-panel.fxml",
            "analytics-studio.fxml", "status-sidebar.fxml", "playback-bar.fxml");
    /**
     * The last four are loaded when the road editor is first opened, an applied road is first run or the
     * workspace is first switched on.
     */
    private static final List<String> VIEWS = Stream.of(List.of("dashboard.fxml"), INCLUDED,
            List.of("road-editor.fxml", "road-summary.fxml", "analytics-views.fxml", "workspace-tools.fxml"))
            .flatMap(List::stream).toList();
    private static final String FX = "http://javafx.com/fxml/1";

    private static byte[] bytes(String name) throws IOException {
        try (var in = AtlasApp.resource(name).openStream()) {
            return in.readAllBytes();
        }
    }

    private static String text(String name) throws IOException {
        return new String(bytes(name), StandardCharsets.UTF_8);
    }

    private static List<Element> elements(String view) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        try (var in = AtlasApp.resource(view).openStream()) {
            var nodes = factory.newDocumentBuilder().parse(in).getElementsByTagName("*");
            List<Element> elements = new ArrayList<>();
            for (int i = 0; i < nodes.getLength(); i++) elements.add((Element) nodes.item(i));
            return elements;
        }
    }

    private static Set<String> matches(String regex, String text) {
        Set<String> found = new HashSet<>();
        var matcher = Pattern.compile(regex).matcher(text);
        while (matcher.find()) found.add(matcher.group(1));
        return found;
    }

    @Test void everyViewImportsTheClassesItUses() throws Exception {
        for (String view : VIEWS) {
            Set<String> imports = matches("<\\?import ([\\w.]+)\\?>", text(view));
            Set<String> simpleNames = new HashSet<>();
            for (String name : imports) {
                assertDoesNotThrow(
                        () -> Class.forName(name, false, getClass().getClassLoader()), name);
                simpleNames.add(name.substring(name.lastIndexOf('.') + 1));
            }
            for (Element element : elements(view))
                if (Character.isUpperCase(element.getNodeName().charAt(0)))
                    assertTrue(simpleNames.contains(element.getNodeName()),
                            view + " does not import " + element.getNodeName());
        }
    }

    @Test void includesAndStylesheetsResolve() throws Exception {
        Set<String> included = new HashSet<>();
        int stylesheets = 0;
        for (String view : VIEWS)
            for (Element element : elements(view)) {
                if (element.getNodeName().equals("fx:include")) {
                    AtlasApp.resource(element.getAttribute("source"));
                    included.add(element.getAttribute("source"));
                }
                String sheet = element.getAttribute("stylesheets");
                if (!sheet.isEmpty()) {
                    assertTrue(sheet.startsWith("@"), view + " must use a relative stylesheet");
                    AtlasApp.resource(sheet.substring(1));
                    stylesheets++;
                }
            }
        assertEquals(Set.copyOf(INCLUDED), included);
        assertEquals(1, stylesheets);
    }

    @Test void controllerFieldsMatchTheirViews() throws Exception {
        int controllers = 0;
        for (String view : VIEWS) {
            List<Element> elements = elements(view);
            String name = elements.get(0).getAttributeNS(FX, "controller");
            if (name.isEmpty()) continue;
            controllers++;
            Set<String> ids = new HashSet<>();
            for (Element element : elements) {
                ids.add(element.getAttributeNS(FX, "id"));
                // FXMLLoader injects an included file's controller as "<fx:id>Controller".
                if (element.getNodeName().equals("fx:include"))
                    ids.add(element.getAttributeNS(FX, "id") + "Controller");
            }
            var controller = Class.forName(name, false, getClass().getClassLoader());
            for (var field : controller.getDeclaredFields())
                if (field.isAnnotationPresent(FXML.class))
                    assertTrue(ids.contains(field.getName()), view + " has no " + field.getName());
        }
        assertEquals(8, controllers);
    }

    @Test void everyActionHandlerExistsOnItsController() throws Exception {
        int handlers = 0;
        for (String view : VIEWS) {
            List<Element> elements = elements(view);
            for (Element element : elements) {
                String handler = element.getAttribute("onAction");
                if (handler.isEmpty()) continue;
                handlers++;
                var controller = Class.forName(elements.get(0).getAttributeNS(FX, "controller"),
                        false, getClass().getClassLoader());
                assertDoesNotThrow(() -> controller.getDeclaredMethod(handler.substring(1)),
                        view + " " + handler);
            }
        }
        assertEquals(21, handlers, "Hide, the five playback buttons, seven for the road and eight for the workspace");
    }

    @Test void theViewportHostIsReadyForTheRenderer() throws Exception {
        assertTrue(elements("dashboard.fxml").stream()
                .anyMatch(element -> element.getNodeName().equals("StackPane")
                        && element.getAttributeNS(FX, "id").equals("viewportHost")));
    }

    @Test void everyStyleClassAndColorIsDefined() throws Exception {
        String css = text("atlas.css").replaceAll("(?s)/\\*.*?\\*/", "");
        Set<String> classes = matches("\\.([a-z][\\w-]*)", css);
        for (String view : VIEWS)
            for (Element element : elements(view))
                for (String name : element.getAttribute("styleClass").split("[,\\s]+"))
                    assertTrue(name.isEmpty() || classes.contains(name),
                            view + " uses undefined style class " + name);
        Set<String> defined = matches("(?m)^\\s*(-atlas-[\\w-]+)\\s*:", css);
        for (String used : matches(":[^;]*?(-atlas-[\\w-]+)", css))
            assertTrue(defined.contains(used), "undefined color " + used);
    }

    /** Measured values stay "—" until a simulation supplies them. Settings come from Java. */
    @Test void noViewContainsAFabricatedNumber() throws Exception {
        for (String view : VIEWS)
            for (Element element : elements(view)) {
                String shown = element.getAttribute("text");
                String known = shown.replaceAll("\\bD03\\b|\\bM5\\.\\d+\\b|^\\+1 s$", "");
                assertFalse(known.matches(".*\\d.*"), view + " shows \"" + shown + "\"");
            }
    }

    /** Reads usWeightClass from each file's OS/2 table, so a swapped file is caught. */
    @Test void bundledFontsHaveTheExpectedWeights() throws Exception {
        var weights = Map.of("Inter-Regular.ttf", 400, "Inter-Medium.ttf", 500,
                "Inter-SemiBold.ttf", 600, "Inter-Bold.ttf", 700);
        assertEquals(weights.keySet(), new HashSet<>(AtlasApp.FONTS));
        for (String name : AtlasApp.FONTS) {
            ByteBuffer font = ByteBuffer.wrap(bytes("fonts/" + name));
            assertEquals(0x00010000, font.getInt(0), name + " is not a TrueType font");
            int weight = -1;
            for (int i = 0; i < font.getShort(4); i++) {
                byte[] tag = Arrays.copyOfRange(font.array(), 12 + 16 * i, 16 + 16 * i);
                if (new String(tag, StandardCharsets.US_ASCII).equals("OS/2"))
                    weight = font.getShort(font.getInt(12 + 16 * i + 8) + 4);
            }
            assertEquals(weights.get(name), weight, name);
        }
    }

    @Test void theFontLicenceIsBundled() throws Exception {
        String licence = text("fonts/OFL.txt");
        assertTrue(licence.contains("The Inter Project Authors"));
        assertTrue(licence.contains("SIL OPEN FONT LICENSE Version 1.1"));
    }
}
