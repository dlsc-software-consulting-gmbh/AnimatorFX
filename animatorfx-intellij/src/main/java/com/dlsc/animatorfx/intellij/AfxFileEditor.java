package com.dlsc.animatorfx.intellij;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.PathManager;
import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorState;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.UserDataHolderBase;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.openapi.vfs.newvfs.BulkFileListener;
import com.intellij.openapi.vfs.newvfs.events.VFileEvent;
import com.intellij.util.messages.MessageBusConnection;
import org.jetbrains.annotations.NotNull;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.beans.PropertyChangeListener;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;

public final class AfxFileEditor extends UserDataHolderBase implements FileEditor {
    private final VirtualFile file;
    private final JPanel panel = new JPanel(new BorderLayout());
    private final JTextArea details = new JTextArea();
    private final JLabel preview = new JLabel();
    private final InspectionController<AutomationRunner.Inspection> controller;
    private final MessageBusConnection connection;
    private boolean disposed;

    public AfxFileEditor(Project project, VirtualFile file) {
        this(project, file, task -> ApplicationManager.getApplication().executeOnPooledThread(task),
                task -> ApplicationManager.getApplication().invokeLater(task), () -> inspectFile(file));
    }

    AfxFileEditor(Project project, VirtualFile file, Executor worker, Executor ui,
                  Callable<AutomationRunner.Inspection> inspect) {
        this.file = file;
        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        details.setText("Inspecting animation...");
        var open = new JButton("Open in AnimatorFX");
        open.addActionListener(event -> openEditor(project));
        panel.add(open, BorderLayout.NORTH);
        panel.add(new JScrollPane(details), BorderLayout.CENTER);
        panel.add(preview, BorderLayout.EAST);
        controller = new InspectionController<>(worker, ui, inspect, this::showInspection,
                error -> details.setText("AnimatorFX inspection failed: " + error.getMessage()));
        connection = project.getMessageBus().connect();
        connection.subscribe(VirtualFileManager.VFS_CHANGES, new BulkFileListener() {
            @Override
            public void after(@NotNull List<? extends VFileEvent> events) {
                if (events.stream().anyMatch(event -> file.getPath().equals(event.getPath()))) {
                    controller.refresh();
                }
            }
        });
        controller.refresh();
    }

    private static AutomationRunner.Inspection inspectFile(VirtualFile file) throws IOException, InterruptedException {
        Path temporaryDirectory = Path.of(System.getProperty("java.io.tmpdir"));
        return new AutomationRunner(PluginRuntime.automation(PluginRuntime.root(), temporaryDirectory),
                temporaryDirectory).inspect(Path.of(file.getPath()));
    }

    private void openEditor(Project project) {
        var settings = AnimatorSettings.getInstance().getState();
        boolean installed = settings.useInstalledEditor;
        String executable = settings.installedExecutable;
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                Path animation = Path.of(file.getPath());
                List<String> command;
                if (installed) {
                    if (executable == null || executable.isBlank() || !Files.isRegularFile(Path.of(executable))) {
                        throw new IOException("Configure an installed editor executable in Settings | AnimatorFX.");
                    }
                    command = EditorCommand.installed(Path.of(executable), animation);
                } else {
                    Path config = Path.of(PathManager.getConfigPath(), "animatorfx", "editor");
                    command = EditorCommand.bundled(PluginRuntime.root(), config, animation);
                }
                Process launched = EditorLauncher.INSTANCE.start(command);
                launched.onExit().thenAccept(process -> {
                    if (process.exitValue() != 0 && !project.isDisposed()) {
                        ApplicationManager.getApplication().invokeLater(() -> {
                            if (!project.isDisposed()) {
                                Messages.showErrorDialog(project,
                                        "AnimatorFX exited with code " + process.exitValue()
                                                + ". Check the editor installation or whether its session is already in use.",
                                        "AnimatorFX");
                            }
                        });
                    }
                });
            } catch (Exception e) {
                ApplicationManager.getApplication().invokeLater(() ->
                        Messages.showErrorDialog(project, e.getMessage(), "AnimatorFX"));
            }
        });
    }

    private void showInspection(AutomationRunner.Inspection inspection) {
        String text = "Metadata:\n" + inspection.metadata() + "\nValidation:\n" + inspection.validation();
        if (inspection.previewError() != null) {
            text += "\nPreview unavailable: " + inspection.previewError();
        }
        details.setText(text);
        preview.setIcon(inspection.preview() == null ? null : new ImageIcon(inspection.preview()));
    }

    @Override
    public @NotNull JComponent getComponent() {
        return panel;
    }

    @Override
    public JComponent getPreferredFocusedComponent() {
        return null;
    }

    @Override
    public @NotNull String getName() {
        return "AnimatorFX";
    }

    @Override
    public void setState(@NotNull FileEditorState state) {
    }

    @Override
    public boolean isModified() {
        return false;
    }

    @Override
    public boolean isValid() {
        return !disposed && file.isValid();
    }

    @Override
    public void addPropertyChangeListener(@NotNull PropertyChangeListener listener) {
    }

    @Override
    public void removePropertyChangeListener(@NotNull PropertyChangeListener listener) {
    }

    @Override
    public @NotNull VirtualFile getFile() {
        return file;
    }

    @Override
    public void dispose() {
        disposed = true;
        controller.dispose();
        connection.disconnect();
    }
}
