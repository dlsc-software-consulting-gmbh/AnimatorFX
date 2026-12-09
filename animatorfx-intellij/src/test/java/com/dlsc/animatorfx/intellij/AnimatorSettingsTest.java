package com.dlsc.animatorfx.intellij;

import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import javax.swing.JCheckBox;
import javax.swing.JTextField;
import java.awt.Component;
import java.awt.Container;

public class AnimatorSettingsTest extends BasePlatformTestCase {
    public void testSettingsSelectInstalledEditorAndPersistItsPath() {
        var settings = AnimatorSettings.getInstance();
        var original = settings.getState();
        settings.loadState(new AnimatorSettings.Data());
        var configurable = new AnimatorSettingsConfigurable();
        try {
            Component panel = configurable.createComponent();
            find(panel, JCheckBox.class).setSelected(true);
            find(panel, JTextField.class).setText("  /path with spaces/animatorfx  ");
            assertTrue(configurable.isModified());
            configurable.apply();
            assertTrue(settings.getState().useInstalledEditor);
            assertEquals("/path with spaces/animatorfx", settings.getState().installedExecutable);
            assertFalse(configurable.isModified());
        } finally {
            configurable.disposeUIResources();
            settings.loadState(original);
        }
    }

    private static <T extends Component> T find(Component root, Class<T> type) {
        if (type.isInstance(root)) {
            return type.cast(root);
        }
        if (root instanceof Container container) {
            for (Component child : container.getComponents()) {
                T result = find(child, type);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }
}
