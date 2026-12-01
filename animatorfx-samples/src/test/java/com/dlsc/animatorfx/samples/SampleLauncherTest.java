package com.dlsc.animatorfx.samples;

import com.dlsc.animatorfx.player.AnimationPlayer;
import com.dlsc.animatorfx.player.AnimationView;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Slider;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SampleLauncherTest {

    private Stage launcher;
    private SampleBrowser browser;

    @BeforeEach
    void start() throws Exception {
        Fx.run(() -> {
            System.setProperty(SampleApp.MUTED_PROPERTY, "true");
            launcher = new Stage();
            new SampleApp().start(launcher);
            browser = (SampleBrowser) launcher.getScene().getRoot();
        });
    }

    @AfterEach
    void close() throws Exception {
        Fx.run(launcher::close);
    }

    private Stage open(String id) throws Exception {
        return Fx.call(() -> {
            var before = List.copyOf(Window.getWindows());
            browser.getList().getSelectionModel().select(id);
            Button open = (Button) browser.lookup("#run-sample");
            assertNotNull(open);
            open.fire();
            return Window.getWindows().stream().filter(window -> !before.contains(window))
                    .map(Stage.class::cast).findFirst().orElseThrow();
        });
    }

    @Test
    void allAnimationsAndInteractiveDemosUseTheSameLauncher() throws Exception {
        Fx.run(() -> {
            assertEquals(StageStyle.EXTENDED, launcher.getStyle());
            assertNotNull(browser.lookup(".sample-header"));
            assertNull(browser.lookup(".launcher-title"));
            assertEquals(List.of("loader", "success", "morph", "card", "orbit",
                    "in-place", "live-elements", "login", "state-machine", "smart-home", "music-player"), browser.getList().getItems());
            assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof Stage stage
                    && stage.getOwner() == launcher));
        });
        Stage demo = open("loader");
        Fx.run(() -> {
            assertEquals(launcher, demo.getOwner());
            assertTrue(launcher.isShowing());
            assertNotNull(demo.getScene().lookup("#sample-showcase"));
        });
        Path screenshots = Fx.screenshots();
        if (screenshots != null) {
            Fx.writePng(Fx.call(() -> Fx.snapshot(browser, Color.TRANSPARENT)),
                    screenshots.resolve("sample-launcher.png"));
            Fx.writePng(Fx.call(() -> Fx.snapshot(demo.getScene().getRoot(), Color.TRANSPARENT)),
                    screenshots.resolve("sample-window.png"));
        }
    }

    @Test
    void everySampleWindowUsesAnExtendedStageWithAHeaderBar() throws Exception {
        for (String id : List.copyOf(Fx.call(() -> browser.getList().getItems()))) {
            Stage demo = open(id);
            Fx.run(() -> {
                assertEquals(StageStyle.EXTENDED, demo.getStyle(), id);
                Node header = demo.getScene().lookup(".sample-header");
                assertTrue(header instanceof HeaderBar, id);
                assertEquals(((HeaderBar) header).getHeight(), HeaderBar.getSystemButtonHeight(demo), 1e-9, id);
                demo.close();
            });
        }
    }

    @Test
    void selectedSampleCellsUseTheAtlantaFxCellSelectionColors() throws Exception {
        Fx.run(() -> {
            browser.getList().getSelectionModel().select("loader");
            browser.getList().requestFocus();
            browser.applyCss();
            browser.layout();
            ListCell<?> cell = browser.getList().lookupAll(".list-cell").stream()
                    .filter(node -> node instanceof ListCell<?> item && "loader".equals(item.getItem()))
                    .map(ListCell.class::cast).findFirst().orElseThrow();
            assertTrue(cell.isSelected());
            ListCell<?> other = browser.getList().lookupAll(".list-cell").stream()
                    .filter(node -> node instanceof ListCell<?> item && "success".equals(item.getItem()))
                    .map(ListCell.class::cast).findFirst().orElseThrow();
            assertEquals(Color.web("#57606a"), ((Label) other.lookup(".sample-description")).getTextFill());
            var fills = cell.getBackground().getFills();
            assertEquals(Color.web("#eaeef2"), fills.get(fills.size() - 1).getFill());
            for (String style : List.of(".sample-name", ".sample-description")) {
                assertEquals(Color.web("#24292f"), ((Label) cell.lookup(style)).getTextFill(), style);
            }
        });
    }

    @Test
    void openInEditorIsOfferedOnlyWithAHandlerAndPassesTheSampleAnimation() throws Exception {
        Fx.run(() -> {
            Button run = (Button) browser.lookup("#run-sample");
            assertEquals("Run Sample", run.getText());
            Button edit = (Button) browser.lookup("#open-sample-in-editor");
            assertNotNull(edit);
            assertFalse(edit.isVisible());
            assertFalse(edit.isManaged());

            List<String> opened = new ArrayList<>();
            browser.setOnOpenInEditor(file -> opened.add(file.animation().name()));
            assertTrue(edit.isVisible());
            assertTrue(edit.isManaged());
            browser.getList().getSelectionModel().select("state-machine");
            edit.fire();
            assertEquals(List.of(Samples.load(Samples.DOWNLOAD_WORKFLOW).animation().name()), opened);
            assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof Stage stage
                    && stage.getOwner() == launcher));
        });
    }

    @Test
    void repeatedOpensHaveIndependentPlaybackAndCloseWithTheLauncher() throws Exception {
        Stage first = open("loader");
        Stage second = open("loader");
        Fx.run(() -> {
            AnimationView firstView = ((SampleShowcase) first.getScene().lookup("#sample-showcase")).getView();
            AnimationView secondView = ((SampleShowcase) second.getScene().lookup("#sample-showcase")).getView();
            assertNotSame(firstView, secondView);
            firstView.pause();
            assertEquals(AnimationPlayer.Status.PAUSED, firstView.getStatus());
            assertEquals(AnimationPlayer.Status.PLAYING, secondView.getStatus());
            first.close();
            assertEquals(AnimationPlayer.Status.STOPPED, firstView.getStatus());
            assertTrue(second.isShowing());
            launcher.close();
            assertFalse(second.isShowing());
            assertEquals(AnimationPlayer.Status.STOPPED, secondView.getStatus());
        });
    }

    @Test
    void sharedSoundAndBackdropSettingsReachOpenAndLaterWindows() throws Exception {
        Stage first = open("loader");
        Fx.run(() -> {
            CheckBox mute = (CheckBox) browser.lookup("#global-mute");
            Slider volume = (Slider) browser.lookup("#global-volume");
            CheckBox dark = (CheckBox) browser.lookup("#dark");
            assertTrue(mute.isSelected());
            volume.setValue(0.35);
            mute.setSelected(false);
            dark.setSelected(false);
        });
        Stage second = open("in-place");
        Fx.run(() -> {
            AnimationView view = ((SampleShowcase) first.getScene().lookup("#sample-showcase")).getView();
            InPlaceDemo inPlace = (InPlaceDemo) second.getScene().lookup("#in-place-demo");
            assertFalse(view.isMuted());
            assertEquals(0.35, view.getVolume(), 1e-9);
            assertFalse(inPlace.getPlayer().isMuted());
            assertEquals(0.35, inPlace.getPlayer().getVolume(), 1e-9);
            assertTrue(first.getScene().getRoot().getStyleClass().contains("light"));
            assertTrue(second.getScene().getRoot().getStyleClass().contains("light"));
        });
    }

    @Test
    void doubleClickOpensTheSelectedSample() throws Exception {
        Fx.run(() -> {
            browser.applyCss();
            browser.layout();
            browser.getList().layout();
            ListCell<?> cell = browser.getList().lookupAll(".list-cell").stream()
                    .filter(node -> node instanceof ListCell<?> item && "loader".equals(item.getItem()))
                    .map(ListCell.class::cast).findFirst().orElseThrow();
            cell.lookup(".sample-preview").fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 1, 1, 1, 1,
                    MouseButton.PRIMARY, 2, false, false, false, false,
                    true, false, false, false, false, false, null));
            assertTrue(Window.getWindows().stream().anyMatch(window -> window instanceof Stage stage
                    && stage.getOwner() == launcher && stage.isShowing()));
        });
    }

    @Test
    void everySampleHasADistinctStaticPreviewWithoutOpeningWindows() throws Exception {
        Set<Integer> previews = new HashSet<>();
        for (String id : List.copyOf(browser.getList().getItems())) {
            Fx.run(() -> {
                browser.getList().scrollTo(id);
                if (id.equals("state-machine")) {
                    browser.getList().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                            KeyCode.END, false, false, false, false));
                }
                browser.applyCss();
                browser.layout();
                browser.getList().layout();
            });
            WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> Fx.call(() ->
                    browser.getList().lookupAll(".list-cell").stream()
                            .anyMatch(node -> node instanceof ListCell<?> cell && id.equals(cell.getItem()))));
            Fx.run(() -> {
                ListCell<?> cell = browser.getList().lookupAll(".list-cell").stream()
                        .filter(node -> node instanceof ListCell<?> item && id.equals(item.getItem()))
                        .map(ListCell.class::cast).findFirst().orElseThrow(() ->
                                new AssertionError("No visible cell for " + id));
                ImageView thumbnail = (ImageView) cell.lookup(".sample-preview");
                assertNotNull(thumbnail, "Missing preview for " + id);
                Region frame = (Region) cell.lookup(".sample-preview-frame");
                assertNotNull(frame, "Missing preview frame for " + id);
                assertSame(frame, thumbnail.getParent());
                assertNotNull(frame.getBorder(), "Missing preview border for " + id);
                assertFalse(frame.getBorder().getStrokes().isEmpty());
                assertEquals(Color.web("#d0d7de"), frame.getBorder().getStrokes().get(0).getTopStroke(), id);
                Image image = thumbnail.getImage();
                assertNotNull(image);
                Set<Integer> colors = new HashSet<>();
                int hash = 1;
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int pixel = image.getPixelReader().getArgb(x, y);
                        colors.add(pixel);
                        hash = 31 * hash + pixel;
                    }
                }
                assertTrue(colors.size() > 20, "Empty preview for " + id);
                assertTrue(previews.add(hash), "Duplicate preview for " + id);
                assertTrue(cell.lookupAll(".animation-view").isEmpty());
                assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof Stage stage
                        && stage.getOwner() == launcher));
            });
            Path screenshots = Fx.screenshots();
            if (screenshots != null && id.equals("state-machine")) {
                Fx.writePng(Fx.call(() -> Fx.snapshot(browser, Color.TRANSPARENT)),
                        screenshots.resolve("sample-launcher-interactive.png"));
            }
        }
    }

    @Test
    void interactiveDemosFollowSharedSoundSettingsAndClosingUnbindsThem() throws Exception {
        Stage live = open("live-elements");
        Stage login = open("login");
        Stage machine = open("state-machine");
        Fx.run(() -> {
            AnimationPlayer livePlayer = ((AnimationView) live.getScene().lookup("#live-elements-view")).getPlayer();
            AnimationPlayer loginPlayer = ((AnimationView) login.getScene().lookup("#login-view")).getPlayer();
            AnimationPlayer machinePlayer = ((AnimationView) machine.getScene().lookup("#state-machine-view")).getPlayer();
            assertTrue(livePlayer.isMuted());
            assertTrue(loginPlayer.isMuted());
            assertTrue(machinePlayer.isMuted());
            browser.setVolume(0.25);
            browser.setMuted(false);
            assertEquals(0.25, livePlayer.getVolume(), 1e-9);
            assertEquals(0.25, loginPlayer.getVolume(), 1e-9);
            assertEquals(0.25, machinePlayer.getVolume(), 1e-9);
            assertFalse(livePlayer.isMuted());
            assertFalse(loginPlayer.isMuted());
            assertFalse(machinePlayer.isMuted());
            machine.close();
            browser.setMuted(true);
            assertFalse(machinePlayer.isMuted());
            assertTrue(livePlayer.isMuted());
            assertTrue(loginPlayer.isMuted());
        });
    }

    @Test
    void closingAnInPlaceDemoRestoresItsBoundButton() throws Exception {
        Stage window = open("in-place");
        Fx.run(() -> {
            InPlaceDemo demo = (InPlaceDemo) window.getScene().lookup("#in-place-demo");
            demo.getButton().setRotate(3);
            demo.getButton().fire();
            demo.getPlayer().pause();
            demo.getPlayer().seek(0.1);
            assertEquals(-7, demo.getButton().getRotate(), 1e-9);
            window.close();
            assertTrue(demo.getPlayer().getBoundSlots().isEmpty());
            assertEquals(3, demo.getButton().getRotate(), 1e-9);
        });
    }
}
