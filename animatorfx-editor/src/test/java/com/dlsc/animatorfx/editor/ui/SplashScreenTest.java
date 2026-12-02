package com.dlsc.animatorfx.editor.ui;

import com.dlsc.animatorfx.player.AnimationPlayer;
import com.dlsc.animatorfx.player.AnimationView;
import javafx.event.Event;
import javafx.scene.SnapshotParameters;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.transform.Scale;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class SplashScreenTest {

    private Stage stage;
    private SplashScreen splash;

    @Start
    void start(Stage primaryStage) {
        stage = new Stage();
        splash = new SplashScreen(stage);
    }

    @AfterEach
    void close() throws Exception {
        WaitForAsyncUtils.asyncFx(splash::close).get();
    }

    @Test
    void escapeBeforeReadySkipsTheIntroButNeverRevealsAnUnpreparedEditor() throws Exception {
        AtomicInteger prepared = new AtomicInteger();
        AtomicInteger revealed = new AtomicInteger();
        CountDownLatch handoff = new CountDownLatch(1);
        AnimationView view = WaitForAsyncUtils.asyncFx(() -> {
            splash.show(prepared::incrementAndGet);
            escape();
            return artwork();
        }).get();
        assertNotNull(view.getAnimation(), "The splash must play its bundled .afx resource");
        WaitForAsyncUtils.waitFor(2, TimeUnit.SECONDS, () -> prepared.get() == 1);
        assertEquals(1, prepared.get());
        assertEquals(0, revealed.get());
        assertTrue(WaitForAsyncUtils.asyncFx(stage::isShowing).get());
        WaitForAsyncUtils.asyncFx(() -> {
            splash.ready(() -> {
                revealed.incrementAndGet();
                handoff.countDown();
            });
            escape();
            escape();
        }).get();
        assertTrue(handoff.await(1, TimeUnit.SECONDS), "Escape should bypass the four-second intro");
        awaitHidden();
        assertEquals(1, revealed.get());
        assertFalse(WaitForAsyncUtils.asyncFx(stage::isShowing).get());
        assertEquals(AnimationPlayer.Status.STOPPED, view.getStatus());
    }

    @Test
    void readyEditorWaitsFourSecondsThenOpensAutomaticallyAndStopsTheArtwork() throws Exception {
        CountDownLatch handoff = new CountDownLatch(1);
        AtomicLong shownAt = new AtomicLong();
        AtomicLong visibleFor = new AtomicLong();
        AnimationView view = WaitForAsyncUtils.asyncFx(() -> {
            stage.setOnShown(event -> shownAt.set(System.nanoTime()));
            splash.show(() -> splash.ready(() -> {
                visibleFor.set(System.nanoTime() - shownAt.get());
                handoff.countDown();
            }));
            AnimationView artwork = artwork();
            assertEquals(AnimationPlayer.INDEFINITE, artwork.getCycleCount());
            assertEquals(AnimationPlayer.Status.PLAYING, artwork.getStatus());
            return artwork;
        }).get();
        assertFalse(handoff.await(200, TimeUnit.MILLISECONDS), "Do not flash the splash for a single frame");
        WaitForAsyncUtils.asyncFx(() -> {
            var tagline = stage.getScene().lookup(".splash-tagline");
            var status = stage.getScene().lookup(".splash-status");
            assertTrue(tagline.localToScene(tagline.getBoundsInLocal()).getMaxY() + 8
                    <= status.localToScene(status.getBoundsInLocal()).getMinY(),
                    "Branding must not overlap startup status or skip instructions");
        }).get();
        saveScreenshotWhenRequested();
        assertTrue(handoff.await(6, TimeUnit.SECONDS), "Do not leave a ready editor behind the splash");
        assertTrue(visibleFor.get() >= TimeUnit.SECONDS.toNanos(4),
                "Automatic startup must show the splash for at least four seconds");
        awaitHidden();
        assertFalse(WaitForAsyncUtils.asyncFx(stage::isShowing).get());
        assertEquals(AnimationPlayer.Status.STOPPED, view.getStatus());
    }

    @Test
    void clickingSkipsTheIntroAndClosingCancelsDeferredStartup() throws Exception {
        CountDownLatch handoff = new CountDownLatch(1);
        WaitForAsyncUtils.asyncFx(() -> {
            splash.show(() -> splash.ready(handoff::countDown));
            Event.fireEvent(stage.getScene(), new MouseEvent(MouseEvent.MOUSE_CLICKED,
                    30, 30, 30, 30, MouseButton.PRIMARY, 1, false, false, false, false,
                    false, false, false, false, false, false, null));
        }).get();
        assertTrue(handoff.await(1, TimeUnit.SECONDS));

        CountDownLatch prepared = new CountDownLatch(1);
        AtomicInteger revealed = new AtomicInteger();
        WaitForAsyncUtils.asyncFx(() -> {
            splash = new SplashScreen(new Stage());
            splash.show(prepared::countDown);
            splash.close();
            splash.ready(revealed::incrementAndGet);
        }).get();
        assertFalse(prepared.await(200, TimeUnit.MILLISECONDS));
        assertEquals(0, revealed.get());
    }

    private AnimationView artwork() {
        return (AnimationView) stage.getScene().lookup(".animation-view");
    }

    private void escape() {
        Event.fireEvent(stage.getScene(), new KeyEvent(KeyEvent.KEY_PRESSED,
                "", "", KeyCode.ESCAPE, false, false, false, false));
    }

    private void awaitHidden() throws Exception {
        WaitForAsyncUtils.waitFor(2, TimeUnit.SECONDS,
                () -> !WaitForAsyncUtils.asyncFx(stage::isShowing).get());
    }

    private void saveScreenshotWhenRequested() throws Exception {
        String directory = System.getProperty("animatorfx.screenshots");
        if (directory == null || directory.isBlank()) return;
        byte[] png = WaitForAsyncUtils.asyncFx(() -> {
            SnapshotParameters parameters = new SnapshotParameters();
            parameters.setFill(Color.TRANSPARENT);
            parameters.setTransform(new Scale(2, 2));
            return PngEncoder.encode(stage.getScene().getRoot().snapshot(parameters, null));
        }).get();
        Files.createDirectories(Path.of(directory));
        Files.write(Path.of(directory, "splash.png"), png);
    }
}
