package com.devtools.gracefuldrain.test;

import com.devtools.gracefuldrain.DrainResult;
import com.devtools.gracefuldrain.DrainState;
import com.devtools.gracefuldrain.GracefulDrainException;
import com.devtools.gracefuldrain.GracefulDrainService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

public class GracefulDrainServiceCoreTest {

    private GracefulDrainService service;

    @BeforeEach
    public void setUp() {
        service = new GracefulDrainService();
    }

    @Test
    public void testInitialStateIsIdle() {
        assertEquals(DrainState.IDLE, service.getCurrentState());
        assertTrue(service.isAcceptingNewTasks());
        assertEquals(0, service.getInFlightCount());
    }

    @Test
    public void testRegisterTask() {
        assertTrue(service.registerTask("task-1"));
        assertEquals(1, service.getInFlightCount());
        assertTrue(service.getInFlightTaskKeys().contains("task-1"));
    }

    @Test
    public void testCompleteTask() {
        service.registerTask("task-1");
        assertEquals(1, service.getInFlightCount());
        assertTrue(service.completeTask("task-1"));
        assertEquals(0, service.getInFlightCount());
    }

    @Test
    public void testDrainWithNoInFlightTasks() {
        DrainResult result = service.startDrain(null, null);
        assertTrue(result.isSuccess());
        assertEquals(DrainState.COMPLETED, result.getFinalState());
        assertEquals(0, result.getInitialInFlightCount());
        assertEquals(0, result.getRemainingInFlightCount());
    }

    @Test
    public void testDrainWithCompletedInFlightTasks() {
        service.registerTask("task-1");
        service.registerTask("task-2");
        service.completeTask("task-1");
        service.completeTask("task-2");

        DrainResult result = service.startDrain(null, null);
        assertTrue(result.isSuccess());
        assertEquals(DrainState.COMPLETED, result.getFinalState());
    }

    @Test
    public void testReset() {
        service.registerTask("task-1");
        service.startDrain(null, null);
        service.reset();

        assertEquals(DrainState.IDLE, service.getCurrentState());
        assertTrue(service.isAcceptingNewTasks());
        assertEquals(0, service.getInFlightCount());
    }

    @Test
    public void testStartDrainWhenAlreadyDraining() {
        service.registerTask("task-1");
        service.startDrain(null, null);

        assertThrows(GracefulDrainException.class, () -> service.startDrain(null, null));
    }

    @Test
    public void testRegisterTaskAfterStopAccepting() {
        service.startDrain(null, null);
        service.reset();
        assertTrue(service.registerTask("new-task"));
    }

    @Test
    public void testRegisterTaskWithFuture() {
        Future<?> future = CompletableFuture.completedFuture(null);
        assertTrue(service.registerTask("task-with-future", future));
        assertEquals(1, service.getInFlightCount());
        assertTrue(service.getInFlightTaskKeys().contains("task-with-future"));
    }

    @Test
    public void testRegisterTaskWithFutureAndNullKey() {
        Future<?> future = CompletableFuture.completedFuture(null);
        assertThrows(GracefulDrainException.class, () -> service.registerTask(null, future));
    }

    @Test
    public void testRegisterTaskWithFutureAndBlankKey() {
        Future<?> future = CompletableFuture.completedFuture(null);
        assertThrows(GracefulDrainException.class, () -> service.registerTask("   ", future));
    }
}
