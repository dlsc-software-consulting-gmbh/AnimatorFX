package com.dlsc.animatorfx.intellij;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.PathManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public final class NewAnimationAction extends AnAction {
    public NewAnimationAction() {
        super("AnimatorFX Animation");
    }

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    @Override
    public void update(@NotNull AnActionEvent event) {
        event.getPresentation().setEnabledAndVisible(event.getProject() != null);
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        if (project == null) {
            return;
        }
        Path directory = targetDirectory(event, project);
        if (directory == null) {
            Messages.showErrorDialog(project, "Select a project folder first.", "New AnimatorFX Animation");
            return;
        }

        String requestedName = Messages.showInputDialog(project, "Animation file name:", "New AnimatorFX Animation",
                null, "Untitled", null);
        if (requestedName == null) {
            return;
        }

        String fileName;
        try {
            fileName = fileName(requestedName);
        } catch (IllegalArgumentException e) {
            Messages.showErrorDialog(project, e.getMessage(), "New AnimatorFX Animation");
            return;
        }

        createAndOpen(project, directory.resolve(fileName), AnimatorSettings.getInstance().getState());
    }

    static String fileName(String requestedName) {
        String name = requestedName.trim();
        if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.equals(".") || name.equals("..")) {
            throw new IllegalArgumentException("Enter a file name without a path.");
        }
        if (name.toLowerCase(Locale.ROOT).endsWith(".afx")) {
            if (name.length() == 4) {
                throw new IllegalArgumentException("Enter a name for the animation.");
            }
            return name;
        }
        return name + ".afx";
    }

    private static Path targetDirectory(AnActionEvent event, Project project) {
        VirtualFile selected = event.getData(CommonDataKeys.VIRTUAL_FILE);
        VirtualFile directory = selected == null ? firstContentRoot(project)
                : selected.isDirectory() ? selected : selected.getParent();
        return directory == null ? null : Path.of(directory.getPath());
    }

    private static VirtualFile firstContentRoot(Project project) {
        VirtualFile[] roots = ProjectRootManager.getInstance(project).getContentRoots();
        return roots.length == 0 ? null : roots[0];
    }

    private static void createAndOpen(Project project, Path animation, AnimatorSettings.Data settings) {
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                Path root = PluginRuntime.root();
                Path temporaryDirectory = Path.of(System.getProperty("java.io.tmpdir"));
                var result = PluginRuntime.automation(root, temporaryDirectory)
                        .execute(List.of("create", animation.toString()));
                if (result.exitCode() != 0) {
                    String error = result.error().isBlank()
                            ? "Automation exited with code " + result.exitCode() : result.error().trim();
                    throw new IOException(error);
                }

                List<String> command;
                if (settings.useInstalledEditor) {
                    Path executable = settings.installedExecutable == null || settings.installedExecutable.isBlank()
                            ? null : Path.of(settings.installedExecutable);
                    if (executable == null || !java.nio.file.Files.isRegularFile(executable)) {
                        throw new IOException("Configure an installed editor executable in Settings | AnimatorFX.");
                    }
                    command = EditorCommand.installed(executable, animation);
                } else {
                    Path config = Path.of(PathManager.getConfigPath(), "animatorfx", "editor");
                    command = EditorCommand.bundled(root, config, animation);
                }
                Process launched = EditorLauncher.INSTANCE.start(command);
                launched.onExit().thenAccept(process -> {
                    if (process.exitValue() != 0 && !project.isDisposed()) {
                        showError(project, "AnimatorFX exited with code " + process.exitValue()
                                + ". Check the editor installation or whether its session is already in use.");
                    }
                });
            } catch (IOException | InterruptedException | RuntimeException e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                showError(project, "Could not create or open animation: "
                        + (e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        });
    }

    private static void showError(Project project, String message) {
        ApplicationManager.getApplication().invokeLater(() -> {
            if (!project.isDisposed()) {
                Messages.showErrorDialog(project, message, "AnimatorFX");
            }
        });
    }
}
