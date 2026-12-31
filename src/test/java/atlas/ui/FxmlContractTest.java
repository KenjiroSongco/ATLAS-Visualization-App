package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** Checks the FXML as plain XML. JavaFX is never started, so no display is needed. */
class FxmlContractTest {
    private static Document dashboard() throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        try (InputStream in = AtlasApp.resource(AtlasApp.DASHBOARD).openStream()) {
            return factory.newDocumentBuilder().parse(in);
        }
    }

    private static Set<String> imports(Document document) {
        Set<String> names = new HashSet<>();
        for (Node node = document.getFirstChild(); node != null; node = node.getNextSibling())
            if (node.getNodeType() == Node.PROCESSING_INSTRUCTION_NODE
                    && node.getNodeName().equals("import"))
                names.add(node.getNodeValue().strip());
        return names;
    }

    @Test void missingResourcesAreNamed() {
        var error = assertThrows(NullPointerException.class, () -> AtlasApp.resource("absent.fxml"));
        assertTrue(error.getMessage().contains("absent.fxml"), error.getMessage());
    }

    @Test void everyImportNamesAnExistingClass() throws Exception {
        Set<String> imports = imports(dashboard());
        assertFalse(imports.isEmpty());
        for (String name : imports)
            assertDoesNotThrow(() -> Class.forName(name, false, getClass().getClassLoader()), name);
    }

    @Test void everyObjectElementIsImported() throws Exception {
        Document document = dashboard();
        Set<String> imported = new HashSet<>();
        for (String name : imports(document)) imported.add(name.substring(name.lastIndexOf('.') + 1));
        var elements = document.getElementsByTagName("*");
        for (int i = 0; i < elements.getLength(); i++) {
            String name = elements.item(i).getNodeName();
            if (Character.isUpperCase(name.charAt(0)))
                assertTrue(imported.contains(name), name + " is not imported");
        }
    }

    /** The controller adds the drawing. Anything declared here would cover it. */
    @Test void theViewportHostIsLeftEmptyForTheDrawing() throws Exception {
        var panes = dashboard().getElementsByTagName("StackPane");
        int hosts = 0;
        for (int i = 0; i < panes.getLength(); i++) {
            Element pane = (Element) panes.item(i);
            if (!pane.getAttribute("fx:id").equals("viewportHost")) continue;
            hosts++;
            assertEquals(0, pane.getElementsByTagName("*").getLength(), "elements in the viewport host");
        }
        assertEquals(1, hosts);
    }
}
