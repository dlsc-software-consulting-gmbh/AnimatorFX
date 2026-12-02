package com.dlsc.animatorfx.importer;

import javafx.scene.layout.Pane;

import java.util.concurrent.atomic.AtomicInteger;

public final class FxmlTrap extends Pane {
    static final AtomicInteger CONSTRUCTIONS = new AtomicInteger();

    public FxmlTrap() {
        CONSTRUCTIONS.incrementAndGet();
    }
}
