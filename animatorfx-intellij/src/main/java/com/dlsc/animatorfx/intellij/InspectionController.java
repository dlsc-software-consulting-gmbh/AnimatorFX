package com.dlsc.animatorfx.intellij;

import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

final class InspectionController<T> {
    private final Executor worker;
    private final Executor ui;
    private final Callable<T> inspect;
    private final Consumer<T> success;
    private final Consumer<Exception> failure;
    private final AtomicLong generation = new AtomicLong();
    private volatile boolean disposed;

    InspectionController(Executor worker, Executor ui, Callable<T> inspect,
                         Consumer<T> success, Consumer<Exception> failure) {
        this.worker = worker;
        this.ui = ui;
        this.inspect = inspect;
        this.success = success;
        this.failure = failure;
    }

    void refresh() {
        long current = generation.incrementAndGet();
        worker.execute(() -> {
            try {
                T result = inspect.call();
                ui.execute(() -> {
                    if (!disposed && generation.get() == current) {
                        success.accept(result);
                    }
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                ui.execute(() -> {
                    if (!disposed && generation.get() == current) {
                        failure.accept(e);
                    }
                });
            }
        });
    }

    void dispose() {
        disposed = true;
        generation.incrementAndGet();
    }
}
