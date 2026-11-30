package com.dlsc.animatorfx.editor.ui;

import com.dlsc.animatorfx.editor.doc.Commands;
import com.dlsc.animatorfx.editor.doc.EditorDocument;
import com.dlsc.animatorfx.model.Marker;
import com.dlsc.animatorfx.model.StateMachine;
import javafx.animation.PauseTransition;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.testfx.api.FxToolkit;
import org.testfx.util.WaitForAsyncUtils;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Run with Metal and {@code -Dprism.maxTextureSize=2048} to exercise HiDPI texture limits. */
@EnabledOnOs(OS.MAC)
@EnabledIfSystemProperty(named = "prism.order", matches = "mtl")
class StateMachineTextureTest {
    @BeforeAll
    static void startToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @Test
    void resizingAnOpenGraphDrawerDoesNotAllocateOversizedTextures() throws Exception {
        PrintStream original = System.err;
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        Stage stage = null;
        CompletableFuture<Void> rendered = new CompletableFuture<>();
        try (PrintStream captured = new PrintStream(errors)) {
            System.setErr(captured);
            stage = WaitForAsyncUtils.asyncFx(() -> {
                EditorDocument document = EditorDocument.untitled();
                StateMachine machine = new StateMachine("machine", "idle",
                        List.of(new StateMachine.State("idle", "marker", false, 50, 80),
                                new StateMachine.State("busy", "marker", false, 300, 100)),
                        List.of(new StateMachine.Transition("idle", "busy", "start")));
                document.execute(Commands.setDocument("Machine", animation -> animation
                        .withMarkers(List.of(new Marker("marker", 0, 1))).withStateMachines(List.of(machine))));
                StateMachineView editor = new StateMachineView();
                editor.setDocument(document);
                StateMachineDrawer drawer = new StateMachineDrawer();
                drawer.setSidePadding(100);
                drawer.setDrawerContent(editor);
                Scene scene = new Scene(new StackPane(drawer), 400, 300);
                scene.getStylesheets().add(StateMachineView.class
                        .getResource("/com/dlsc/animatorfx/editor/editor.css").toExternalForm());
                Stage window = new Stage();
                window.setScene(scene);
                window.show();
                drawer.setShowDrawer(true);
                PauseTransition resize = new PauseTransition(Duration.millis(100));
                resize.setOnFinished(event -> {
                    window.setWidth(1550);
                    window.setHeight(900);
                    PauseTransition settle = new PauseTransition(Duration.millis(600));
                    settle.setOnFinished(done -> {
                        drawer.setShowDrawer(false);
                        drawer.setShowDrawer(true);
                        window.setWidth(1450);
                        PauseTransition reopened = new PauseTransition(Duration.millis(600));
                        reopened.setOnFinished(end -> rendered.complete(null));
                        reopened.play();
                    });
                    settle.play();
                });
                resize.play();
                return window;
            }).get();
            rendered.get(5, TimeUnit.SECONDS);
            Stage window = stage;
            assertTrue(WaitForAsyncUtils.asyncFx(() -> window.getWidth() * window.getRenderScaleX() > 2048).get(),
                    "The window must exceed the configured physical texture limit");
            assertFalse(errors.toString().contains("Illegal texture dimensions"), errors::toString);
        } finally {
            System.setErr(original);
            if (stage != null) {
                Stage window = stage;
                WaitForAsyncUtils.asyncFx(window::close).get();
            }

        }
    }
}
