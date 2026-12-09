package com.dlsc.animatorfx.intellij;

import junit.framework.TestCase;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class InspectionControllerTest extends TestCase {
    public void testOldResultsCannotReplaceNewerResults() {
        var workers = new ArrayDeque<Runnable>();
        var ui = new ArrayDeque<Runnable>();
        var count = new AtomicInteger();
        List<String> displayed = new ArrayList<>();
        var controller = new InspectionController<>(workers::add, ui::add,
                () -> "result " + count.incrementAndGet(), displayed::add, error -> fail(error.toString()));

        controller.refresh();
        controller.refresh();
        workers.removeLast().run();
        workers.removeFirst().run();
        ui.removeFirst().run();
        ui.removeFirst().run();

        assertEquals(List.of("result 1"), displayed);
    }

    public void testDisposeSuppressesPendingResults() {
        var workers = new ArrayDeque<Runnable>();
        var ui = new ArrayDeque<Runnable>();
        List<String> displayed = new ArrayList<>();
        var controller = new InspectionController<>(workers::add, ui::add,
                () -> "result", displayed::add, error -> fail(error.toString()));

        controller.refresh();
        workers.removeFirst().run();
        controller.dispose();
        ui.removeFirst().run();

        assertTrue(displayed.isEmpty());
    }
}
