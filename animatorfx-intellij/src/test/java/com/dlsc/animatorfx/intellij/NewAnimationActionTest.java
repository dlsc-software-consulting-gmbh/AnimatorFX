package com.dlsc.animatorfx.intellij;

import junit.framework.TestCase;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

public class NewAnimationActionTest extends TestCase {
    public void testFileNameAddsAfxExtensionOnce() {
        assertEquals("New Scene.afx", NewAnimationAction.fileName("New Scene"));
        assertEquals("New Scene.AFX", NewAnimationAction.fileName("New Scene.AFX"));
    }

    public void testFileNameRejectsEmptyNamesAndPaths() {
        for (String name : new String[]{"", "  ", "../animation", "folder\\animation"}) {
            try {
                NewAnimationAction.fileName(name);
                fail("Expected an invalid file name to be rejected: " + name);
            } catch (IllegalArgumentException expected) {
                assertFalse(expected.getMessage().isBlank());
            }
        }
    }

    public void testActionIsRegisteredInFileAndProjectViewNewMenus() throws Exception {
        try (var descriptor = getClass().getResourceAsStream("/META-INF/plugin.xml")) {
            assertNotNull(descriptor);
            String xml = new String(descriptor.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(xml.contains("id=\"com.dlsc.animatorfx.newAnimation\""));
            assertTrue(xml.contains("group-id=\"NewGroup\""));
            assertTrue(xml.contains("group-id=\"ProjectViewPopupMenu\""));
            var document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            var actions = document.getElementsByTagName("actions").item(0);
            assertNotNull(actions);
            assertEquals("idea-plugin", actions.getParentNode().getNodeName());
        }
    }

    public void testPluginDescriptionIncludesFeatureOverviewAndPreviewImage() throws Exception {
        try (var descriptor = getClass().getResourceAsStream("/META-INF/plugin.xml")) {
            assertNotNull(descriptor);
            String xml = new String(descriptor.readAllBytes(), StandardCharsets.UTF_8);
            var document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            String description = document.getElementsByTagName("description").item(0).getTextContent();

            assertTrue(description.contains("Inspect and create native AnimatorFX animations in IntelliJ IDEA."));
            assertTrue(description.contains("<h2>Features</h2>"));
            assertTrue(description.contains("<img"));
            assertTrue(description.contains(
                    "https://raw.githubusercontent.com/dlemmermann/AnimatorFX/main/docs/images/editor-light.png"));
        }
    }
}
