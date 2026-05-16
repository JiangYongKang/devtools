package com.devtools.gracefuldrain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

public class InFlightTaskRegistry {
    private final Map<String, InFlightTask> tasks;
    private final AtomicBoolean acceptingNewTasks;

    public InFlightTaskRegistry() {
        this.tasks = new ConcurrentHashMap<>();
        this.acceptingNewTasks = new AtomicBoolean(true);
    }

    public boolean registerTask(String taskKey, Future<?> future) {
        if (taskKey == null || taskKey.isBlank()) {
            throw new GracefulDrainException("NULL_INPUT", "任务键不能为空");
        }
        if (taskKey.length() > GracefulDrainConfig.MAX_TASK_KEY_LENGTH) {
            throw new GracefulDrainException("TASK_KEY_TOO_LONG",
                    "任务键长度超过上限 " + GracefulDrainConfig.MAX_TASK_KEY_LENGTH);
        }
        if (!acceptingNewTasks.get()) {
            return false;
        }
        if (tasks.size() >= GracefulDrainConfig.MAX_IN_FLIGHT_TASKS) {
            throw new GracefulDrainException("TOO_MANY_IN_FLIGHT",
                    "在途任务数量超过上限 " + GracefulDrainConfig.MAX_IN_FLIGHT_TASKS);
        }
        tasks.put(taskKey, new InFlightTask(taskKey, future));
        return true;
    }

    public boolean completeTask(String taskKey) {
        InFlightTask task = tasks.remove(taskKey);
        return task != null;
    }

    public int getInFlightCount() {
        return tasks.size();
    }

    public List<String> getInFlightTaskKeys() {
        return new ArrayList<>(tasks.keySet());
    }

    public void stopAcceptingNewTasks() {
        acceptingNewTasks.set(false);
    }

    public boolean isAcceptingNewTasks() {
        return acceptingNewTasks.get();
    }

    public int forceCancelAll() {
        int canceledCount = 0;
        for (InFlightTask task : tasks.values()) {
            if (task.getFuture() != null && !task.getFuture().isDone()) {
                task.getFuture().cancel(true);
                task.setCanceled(true);
                canceledCount++;
            }
        }
        return canceledCount;
    }

    public List<String> getStuckTaskKeys(long timeoutMs) {
        List<String> stuckKeys = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (InFlightTask task : tasks.values()) {
            if (!task.isCompleted()) {
                long elapsed = now - task.getRegisteredAt().toEpochMilli();
                if (elapsed > timeoutMs) {
                    stuckKeys.add(task.getTaskKey());
                }
            }
        }
        return stuckKeys;
    }

    public void clearCompleted() {
        tasks.entrySet().removeIf(entry -> entry.getValue().isCompleted());
    }

    public void clear() {
        tasks.clear();
        acceptingNewTasks.set(true);
    }

    public InFlightTask getTask(String taskKey) {
        return tasks.get(taskKey);
    }
}
