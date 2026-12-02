package com.dlsc.animatorfx.importer;

import com.dlsc.animatorfx.model.SlotLayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;
import org.testfx.util.WaitForAsyncUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SafeFxmlImporterTest {
    private static final String NS = " xmlns:fx='http://javafx.com/fxml/1'";

    @BeforeAll
    static void startToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @Test
    void allowlistedLayoutsProduceNativeSlotsWithoutSnapshotsOrResourceLoading() throws Exception {
        var result = read("""
                <?import javafx.scene.layout.Pane?>
                <?import javafx.scene.control.Label?>
                <?import javafx.scene.shape.Rectangle?>
                <Pane xmlns="http://javafx.com/javafx/27" xmlns:fx="http://javafx.com/fxml/1"
                      prefWidth="300" prefHeight="200">
                  <children>
                    <Label fx:id="title" layoutX="10" layoutY="20" prefWidth="120" prefHeight="30" text="Hello"/>
                    <Rectangle fx:id="swatch" layoutX="50" layoutY="60" width="50" height="20" fill="#3366cc"/>
                  </children>
                </Pane>
                """);
        var animation = result.file().animation();
        assertEquals("Confined", animation.name());
        assertEquals(300, animation.width());
        assertEquals(200, animation.height());
        assertEquals(List.of("title", "swatch"), animation.layers().stream().map(layer -> ((SlotLayer) layer).slotName()).toList());
        SlotLayer title = (SlotLayer) animation.layers().getFirst();
        assertEquals(120, title.width());
        assertEquals(30, title.height());
        assertEquals(10, title.base().transform().position().at(0).x());
        assertEquals(20, title.base().transform().position().at(0).y());
        assertTrue(result.previews().isEmpty());
        assertTrue(result.warnings().stream().anyMatch(warning -> warning.toLowerCase(java.util.Locale.ROOT).contains("preview")));
        ImportChecks.assertSavesAndRenders(result.file());
    }

    @Test
    void preservesContainerLayoutAndRejectsDuplicateSlotNames() throws Exception {
        var result = read("<VBox" + NS + " prefWidth='100' prefHeight='80' spacing='5'>"
                + "<Rectangle fx:id='first' width='20' height='20'/>"
                + "<Rectangle fx:id='second' width='20' height='20'/></VBox>");
        SlotLayer second = (SlotLayer) result.file().animation().layers().get(1);
        assertEquals(25, second.base().transform().position().at(0).y());
        assertThrows(IOException.class, () -> read("<Pane" + NS + ">"
                + "<Rectangle fx:id='same' width='20' height='20'/>"
                + "<Rectangle fx:id='same' width='20' height='20'/></Pane>"));
    }

    @Test
    void supportsTheRemainingAllowlistedNodesAndFullyQualifiedNames() throws Exception {
        var result = read("""
                <javafx.scene.Group xmlns:fx="http://javafx.com/fxml/1">
                  <HBox fx:id="row" prefWidth="100" prefHeight="40" spacing="5">
                    <Button fx:id="button" prefWidth="40" prefHeight="30" text="Go"/>
                    <Circle fx:id="dot" radius="10"/>
                  </HBox>
                  <StackPane fx:id="stack" layoutY="50" prefWidth="50" prefHeight="40">
                    <Ellipse fx:id="ellipse" radiusX="10" radiusY="5"/>
                  </StackPane>
                  <Line fx:id="line" layoutX="100" startX="0" startY="0" endX="20" endY="20"/>
                  <Text fx:id="caption" layoutY="100" text="Caption"/>
                </javafx.scene.Group>
                """);
        assertEquals(List.of("row", "button", "dot", "stack", "ellipse", "line", "caption"),
                result.file().animation().layers().stream().map(layer -> ((SlotLayer) layer).slotName()).toList());
        assertTrue(result.file().animation().layers().stream().allMatch(layer ->
                ((SlotLayer) layer).width() > 0 && ((SlotLayer) layer).height() > 0));
        ImportChecks.assertSavesAndRenders(result.file());
    }

    @Test
    void supportsExplicitNamespaceUndeclaration() throws Exception {
        var result = read("<Pane xmlns='http://javafx.com/javafx/27' prefWidth='100' prefHeight='80'>"
                + "<Pane xmlns='' prefWidth='20' prefHeight='20'/></Pane>");
        assertEquals(100, result.file().animation().width());
    }

    @Test
    void rejectsExecutableAndResourceBearingMarkupWithoutRunningConstructors() {
        List<String> unsafe = List.of(
                "<?import com.dlsc.animatorfx.importer.FxmlTrap?><FxmlTrap/>",
                "<com.dlsc.animatorfx.importer.FxmlTrap/>",
                "<Pane" + NS + " fx:controller='com.example.Controller'/>",
                "<Pane onMouseClicked='#execute'/>",
                "<Button" + NS + " fx:factory='dangerous'/>",
                "<fx:root" + NS + " type='javafx.scene.layout.Pane'/>",
                "<Pane" + NS + "><fx:script>throw new Error('executed');</fx:script></Pane>",
                "<Label text='${controller.password}'/>",
                "<Label text='$someOtherNode'/>",
                "<Pane stylesheets='@external.css'/>",
                "<Pane style='-fx-background-image: url(file:/private/secret)'/>",
                "<ImageView image='file:/private/secret'/>",
                "<Rectangle fill='url(http://127.0.0.1/image)'/>",
                "<Pane><graphic><Rectangle/></graphic></Pane>",
                "<Pane xmlns='https://untrusted.example/nodes'/>",
                "<Pane><oops></Pane>");
        for (String xml : unsafe) assertThrows(IOException.class, () -> read(xml), xml);
        assertEquals(0, FxmlTrap.CONSTRUCTIONS.get());
    }

    @Test
    void rejectsDtdIncludesAndStylesheetInstructionsWithoutContactingTheirServer() throws Exception {
        var requests = new AtomicInteger();
        try (var listener = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))) {
            Thread peer = Thread.ofVirtual().start(() -> {
                while (!listener.isClosed()) {
                    try (Socket socket = listener.accept()) {
                        requests.incrementAndGet();
                        socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 7\r\nConnection: close\r\n\r\n<Pane/>"
                                .getBytes(StandardCharsets.US_ASCII));
                    } catch (IOException closed) {
                        break;
                    }
                }
            });
            try {
                String url = "http://127.0.0.1:" + listener.getLocalPort() + "/external";
                for (String xml : List.of(
                        "<!DOCTYPE Pane SYSTEM '" + url + "'><Pane/>",
                        "<!DOCTYPE Pane [<!ENTITY xxe SYSTEM '" + url + "'>]><Pane>&xxe;</Pane>",
                        "<Pane" + NS + "><fx:include source='" + url + "'/></Pane>",
                        "<?xml-stylesheet type='text/css' href='" + url + "'?><Pane/>")) {
                    assertThrows(IOException.class, () -> read(xml), xml);
                }
                assertEquals(0, requests.get());
            } finally {
                listener.close();
                peer.join(2000);
                assertFalse(peer.isAlive());
            }
        }
    }

    @Test
    void rejectsOversizedDeepOrInvalidScalarInputBeforeConversion() {
        for (String xml : List.of(
                "<!--" + "x".repeat(1024 * 1024) + "--><Pane/>",
                "<Pane>".repeat(65) + "</Pane>".repeat(65),
                "<Pane>" + "<Pane/>".repeat(2048) + "</Pane>",
                "<Pane prefWidth='Infinity'/>",
                "<Pane prefHeight='NaN'/>",
                "<Pane prefWidth='100000'/>",
                "<Rectangle width='-1' height='20'/>",
                "<Pane visible='sometimes'/>",
                "<Pane scaleX='1e200'/>")) {
            assertThrows(IOException.class, () -> read(xml));
        }
    }

    @Test
    void requiresTheFxThread() {
        assertThrows(IllegalStateException.class,
                () -> SafeFxmlImporter.read(new ByteArrayInputStream("<Pane/>".getBytes(StandardCharsets.UTF_8)), "Confined"));
    }

    private static FxmlImporter.Result read(String xml) throws Exception {
        try {
            return WaitForAsyncUtils.asyncFx(() -> SafeFxmlImporter.read(
                    new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "Confined")).get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof Exception cause) throw cause;
            throw e;
        }
    }
}
