package com.carrental;

import java.io.PrintStream;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.io.IOException;

/** Background task: saves changed repositories every N seconds. */
public class AutoSaver {

    private final List<JsonRepository<?, ?>> repositories;
    private final PrintStream err;
    private final AtomicBoolean stopped = new AtomicBoolean(false);
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "auto-save");
        thread.setDaemon(true);
        return thread;
    });

    public AutoSaver(List<JsonRepository<?, ?>> repositories, PrintStream err) {
        this.repositories = repositories;
        this.err = err;
    }

    public void start(long periodSeconds) {
        scheduler.scheduleAtFixedRate(this::saveAll, periodSeconds, periodSeconds, TimeUnit.SECONDS);
    }

    /** Saves every repository that has unsaved changes. Errors are reported, never thrown. */
    public void saveAll() {
        for (JsonRepository<?, ?> repository : repositories) {
            try {
                repository.flush();
            } catch (IOException | RuntimeException e) {
                err.println("Error: could not save " + repository.getFile() + ": " + e.getMessage());
            }
        }
    }

    /** Stops the scheduler and does a final save. Safe to call more than once. */
    public void stop() {
        if (!stopped.compareAndSet(false, true)) {
            return;
        }
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
        saveAll();
    }

    public boolean isStopped() {
        return scheduler.isShutdown();
    }
}
