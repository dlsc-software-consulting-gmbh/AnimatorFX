package com.dlsc.animatorfx.intellij;

import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.util.ui.UIUtil;

import javax.swing.JLabel;
import javax.swing.JTextArea;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

public class AfxBundledIntegrationTest extends BasePlatformTestCase {
    public void testBundledCliDisplaysRealSamplePreview() throws Exception {
        byte[] source = Files.readAllBytes(Path.of("../animatorfx-samples/animations/success.afx"));
        Path directory = Files.createTempDirectory("afx-ide-integration");
        Path sample = directory.resolve("success.afx");
        Files.write(sample, source);
        var file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(sample);
        assertNotNull(file);
        var editor = new AfxFileEditor(getProject(), file);
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
            while (System.nanoTime() < deadline) {
                UIUtil.dispatchAllInvocationEvents();
                String text = findText(editor.getComponent());
                if (text.contains("Validation:") || text.contains("inspection failed")) {
                    break;
                }
                Thread.sleep(25);
            }
            String text = findText(editor.getComponent());
            assertTrue(text, text.contains("\"name\": \"success\""));
            assertTrue(text, text.contains("\"valid\": true"));
            assertTrue("The sample preview must be displayed", hasImage(editor.getComponent()));
        } finally {
            editor.dispose();
            Files.delete(sample);
            Files.delete(directory);
        }
    }

    private static String findText(Component component) {
        if (component instanceof JTextArea text) {
            return text.getText();
        }
        if (component instanceof Container container) {
            var result = new StringBuilder();
            for (Component child : container.getComponents()) {
                result.append(findText(child));
            }
            return result.toString();
        }
        return "";
    }

    private static boolean hasImage(Component component) {
        if (component instanceof JLabel label && label.getIcon() != null) {
            return true;
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                if (hasImage(child)) {
                    return true;
                }
            }
        }
        return false;
    }
}
