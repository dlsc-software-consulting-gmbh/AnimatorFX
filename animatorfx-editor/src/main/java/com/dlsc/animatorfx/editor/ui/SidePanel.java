package com.dlsc.animatorfx.editor.ui;

import com.dlsc.animatorfx.editor.doc.EditorDocument;
import com.dlsc.animatorfx.editor.inspector.AssetsView;
import com.dlsc.animatorfx.editor.inspector.DocumentView;
import com.dlsc.animatorfx.editor.inspector.InspectorView;
import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.DragEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;

import java.io.File;

/**
 * The tabbed panel at the right: Inspector ({@link InspectorView}), Assets ({@link AssetsView})
 * and Document ({@link DocumentView}), all following the document of the panel.
 */
public final class SidePanel extends StackPane {

    public static final String INSPECTOR = "inspector";
    public static final String ASSETS = "assets";
    public static final String DOCUMENT = "document";
    static final String AI_CONSOLE = "ai-console";

    private final ObjectProperty<EditorDocument> document = new SimpleObjectProperty<>(this, "document");
    private final ObjectProperty<Runnable> onClose = new SimpleObjectProperty<>(this, "onClose");
    private final TabPane tabs = new TabPane();
    private final InspectorView inspector = new InspectorView();
    private final AssetsView assets = new AssetsView();
    private final DocumentView documentView = new DocumentView();
    private Tab aiConsoleTab;
    private boolean selectAiConsoleWhenAvailable;

    public SidePanel() {
        getStyleClass().add("side-panel");
        tabs.setId("side-panel-tabs");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(tab(INSPECTOR, "Inspector", inspector), tab(ASSETS, "Assets", assets),
                tab(DOCUMENT, "Document", documentView));
        tabs.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) ->
                selectAiConsoleWhenAvailable = false);
        Button close = new Button(null, new FontIcon(Material2AL.CLOSE));
        close.setId("side-panel-close");
        close.getStyleClass().addAll("icon-button", "panel-close");
        close.setFocusTraversable(false);
        close.setTooltip(new Tooltip("Hide Side Panel"));
        close.setOnAction(event -> { if (getOnClose() != null) getOnClose().run(); });
        StackPane.setAlignment(close, Pos.TOP_RIGHT);
        StackPane.setMargin(close, new Insets(8, 4, 0, 0));
        getChildren().addAll(tabs, close);
        addEventHandler(DragEvent.DRAG_OVER, event -> {
            if (isAssetDropTarget(event) && event.getDragboard().hasFiles()) {
                if (getDocument() != null) event.acceptTransferModes(TransferMode.COPY);
                event.consume();
            }
        });
        addEventHandler(DragEvent.DRAG_DROPPED, event -> {
            if (isAssetDropTarget(event) && event.getDragboard().hasFiles()) {
                boolean accepted = getDocument() != null;
                if (accepted) {
                    setActiveTab(ASSETS);
                    assets.addFiles(event.getDragboard().getFiles().stream().map(File::toPath).toList());
                }
                event.setDropCompleted(accepted);
                event.consume();
            }
        });
        // Wider tab titles, e.g. after a font change, do not always ask the panel for a new layout,
        // so the panel learns from the headers (laid out at their preferred width) to recompute its min width
        tabs.skinProperty().addListener((obs, oldSkin, skin) -> {
            if (tabs.lookup("#side-panel-tabs > .tab-header-area > .headers-region") instanceof Region headers) {
                headers.widthProperty().addListener((o, oldWidth, width) -> Platform.runLater(this::requestLayout));
            }
        });
        // Delete and Backspace that a control of the panel did not use must not reach the canvas,
        // where they would delete the selected layers
        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE) {
                event.consume();
            }
        });
        inspector.documentProperty().bind(document);
        assets.documentProperty().bind(document);
        documentView.documentProperty().bind(document);
    }

    private boolean isAssetDropTarget(DragEvent event) {
        if (!(event.getTarget() instanceof Node node)) return false;
        for (Node current = node; current != null && current != this; current = current.getParent()) {
            if (current == assets || ASSETS.equals(current.getId())) return true;
        }
        return false;
    }

    /**
     * The document that the panel describes.
     *
     * @return the document property
     */
    public final ObjectProperty<EditorDocument> documentProperty() {
        return document;
    }

    public final EditorDocument getDocument() {
        return document.get();
    }

    public final void setDocument(EditorDocument value) {
        document.set(value);
    }

    /**
     * What the close button of the panel does, usually hiding the panel.
     *
     * @return the on-close property
     */
    public final ObjectProperty<Runnable> onCloseProperty() {
        return onClose;
    }

    public final Runnable getOnClose() {
        return onClose.get();
    }

    public final void setOnClose(Runnable value) {
        onClose.set(value);
    }

    // Only the tab titles bound the width, not the content, so that they are never clipped even
    // with fonts that are wider than the macOS system font.
    @Override
    protected double computeMinWidth(double height) {
        Node header = tabs.lookup("#side-panel-tabs > .tab-header-area");
        return header == null ? 0 : snappedLeftInset() + header.prefWidth(-1) + snappedRightInset();
    }

    public InspectorView getInspector() {
        return inspector;
    }

    public AssetsView getAssets() {
        return assets;
    }

    public DocumentView getDocumentView() {
        return documentView;
    }

    /**
     * The id of the selected tab: {@link #INSPECTOR}, {@link #ASSETS} or {@link #DOCUMENT}.
     */
    public String getActiveTab() {
        return tabs.getSelectionModel().getSelectedItem().getId();
    }

    /**
     * Selects the tab with that id; an unknown id leaves the selection as it is.
     */
    public void setActiveTab(String tabId) {
        Tab match = tabs.getTabs().stream().filter(t -> t.getId().equals(tabId)).findFirst().orElse(null);
        selectAiConsoleWhenAvailable = match == null && AI_CONSOLE.equals(tabId);
        if (match != null) tabs.getSelectionModel().select(match);
    }

    /**
     * Replaces the content of one of the tabs.
     *
     * @throws IllegalArgumentException if there is no tab with that id
     */
    public void setTabContent(String tabId, Node content) {
        Tab tab = tabs.getTabs().stream().filter(t -> t.getId().equals(tabId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No such tab: " + tabId));
        tab.setContent(content);
    }

    /**
     * The tab pane, for listening to tab changes.
     */
    public TabPane getTabPane() {
        return tabs;
    }

    void setAiConsoleAvailable(Node content, boolean available) {
        if (available) {
            if (aiConsoleTab == null) aiConsoleTab = tab(AI_CONSOLE, "AI Console", content);
            if (!tabs.getTabs().contains(aiConsoleTab)) tabs.getTabs().add(aiConsoleTab);
            if (selectAiConsoleWhenAvailable) {
                selectAiConsoleWhenAvailable = false;
                tabs.getSelectionModel().select(aiConsoleTab);
            }
        } else if (aiConsoleTab != null) {
            tabs.getTabs().remove(aiConsoleTab);
        }
    }

    private static Tab tab(String id, String title, Node content) {
        Tab tab = new Tab(title, content);
        tab.setId(id);
        return tab;
    }
}
