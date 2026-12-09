package com.dlsc.animatorfx.intellij;

import com.intellij.openapi.fileEditor.FileEditorProvider;
import com.intellij.openapi.fileTypes.FileTypeManager;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.vfs.VfsUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import javax.swing.JTextArea;
import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

public class AfxFileEditorTest extends BasePlatformTestCase {

    public void testAfxFilesHaveAnAnimatorEditor() {
        var file = myFixture.addFileToProject("animation.afx", "").getVirtualFile();

        assertEquals("AnimatorFX", FileTypeManager.getInstance().getFileTypeByFile(file).getName());
        assertTrue(FileEditorProvider.EP_FILE_EDITOR_PROVIDER.getExtensionList().stream()
                .anyMatch(provider -> "animatorfx".equals(provider.getEditorTypeId())
                        && provider.accept(getProject(), file)));
    }

    public void testOtherFilesAreNotAnimatorFiles() {
        var file = myFixture.addFileToProject("document.txt", "").getVirtualFile();

        assertFalse(FileEditorProvider.EP_FILE_EDITOR_PROVIDER.getExtensionList().stream()
                .anyMatch(provider -> "animatorfx".equals(provider.getEditorTypeId())
                        && provider.accept(getProject(), file)));
    }

    public void testInspectionIsShownInEditor() {
        var file = myFixture.addFileToProject("pulse.afx", "").getVirtualFile();
        var editor = new AfxFileEditor(getProject(), file, Runnable::run, Runnable::run,
                () -> new AutomationRunner.Inspection("{\"name\":\"Pulse\",\"width\":100}",
                        "{\"valid\":true}", null, "Preview unavailable"));
        try {
            assertTrue(textOf(editor.getComponent()).contains("Pulse"));
            assertTrue(textOf(editor.getComponent()).contains("Preview unavailable"));
        } finally {
            editor.dispose();
        }
    }

    public void testFileChangeTriggersReinspection() {
        var file = myFixture.addFileToProject("changed.afx", "").getVirtualFile();
        var inspections = new AtomicInteger();
        var editor = new AfxFileEditor(getProject(), file, Runnable::run, Runnable::run, () -> {
            inspections.incrementAndGet();
            return new AutomationRunner.Inspection("{}", "{}", null, null);
        });
        try {
            WriteCommandAction.runWriteCommandAction(getProject(), () -> {
                try {
                    VfsUtil.saveText(file, "changed");
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });
            assertEquals(2, inspections.get());
        } finally {
            editor.dispose();
        }
    }

    private static String textOf(Component component) {
        if (component instanceof JTextArea text) {
            return text.getText();
        }
        if (component instanceof Container container) {
            var result = new StringBuilder();
            for (Component child : container.getComponents()) {
                result.append(textOf(child));
            }
            return result.toString();
        }
        return "";
    }
}
