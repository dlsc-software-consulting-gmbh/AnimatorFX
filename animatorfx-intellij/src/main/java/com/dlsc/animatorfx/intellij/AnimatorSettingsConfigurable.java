package com.dlsc.animatorfx.intellij;

import com.intellij.openapi.options.Configurable;
import org.jetbrains.annotations.Nls;

import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

public final class AnimatorSettingsConfigurable implements Configurable {
    private JCheckBox useInstalled;
    private JTextField executable;

    @Override
    public @Nls String getDisplayName() {
        return "AnimatorFX";
    }

    @Override
    public JComponent createComponent() {
        var panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        useInstalled = new JCheckBox("Use an installed AnimatorFX editor");
        executable = new JTextField();
        panel.add(useInstalled);
        panel.add(new JLabel("Installed editor executable path:"));
        panel.add(executable);
        reset();
        return panel;
    }

    @Override
    public boolean isModified() {
        var state = AnimatorSettings.getInstance().getState();
        return useInstalled.isSelected() != state.useInstalledEditor
                || !executable.getText().trim().equals(state.installedExecutable);
    }

    @Override
    public void apply() {
        var state = AnimatorSettings.getInstance().getState();
        state.useInstalledEditor = useInstalled.isSelected();
        state.installedExecutable = executable.getText().trim();
    }

    @Override
    public void reset() {
        var state = AnimatorSettings.getInstance().getState();
        useInstalled.setSelected(state.useInstalledEditor);
        executable.setText(state.installedExecutable);
    }

    @Override
    public void disposeUIResources() {
        useInstalled = null;
        executable = null;
    }
}
