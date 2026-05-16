package com.devtools.gracefuldrain;

import java.time.Instant;
import java.util.concurrent.Future;

public class InFlightTask {
    private final String taskKey;
    private final Instant registeredAt;
    private final Future<?> future;
    private volatile boolean canceled;

    public InFlightTask(String taskKey, Future<?> future) {
        this.taskKey = taskKey;
        this.registeredAt = Instant.now();
        this.future = future;
        this.canceled = false;
    }

    public String getTaskKey() {
        return taskKey;
    }

    public Instant getRegisteredAt() {
        return registeredAt;
    }

    public Future<?> getFuture() {
        return future;
    }

    public boolean isCanceled() {
        return canceled;
    }

    public void setCanceled(boolean canceled) {
        this.canceled = canceled;
    }

    public boolean isCompleted() {
        return future != null && future.isDone();
    }
}
