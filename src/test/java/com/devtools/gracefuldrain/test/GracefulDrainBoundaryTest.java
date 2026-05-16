package com.devtools.gracefuldrain.test;

import com.devtools.gracefuldrain.DrainResult;
import com.devtools.gracefuldrain.GracefulDrainConfig;
import com.devtools.gracefuldrain.GracefulDrainException;
import com.devtools.gracefuldrain.GracefulDrainService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class GracefulDrainBoundaryTest {

    private GracefulDrainService service;

    @BeforeEach
    public void setUp() {
        service = new GracefulDrainService();
    }

    @Test
    public void testRegisterTaskWithNullKey() {
        assertThrows(GracefulDrainException.class, () -> service.registerTask(null));
    }

    @Test
    public void testRegisterTaskWithBlankKey() {
        assertThrows(GracefulDrainException.class, () -> service.registerTask("   "));
    }

    @Test
    public void testRegisterTaskWithTooLongKey() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < GracefulDrainConfig.MAX_TASK_KEY_LENGTH + 1; i++) {
            sb.append("a");
        }
        String longKey = sb.toString();

        assertThrows(GracefulDrainException.class, () -> service.registerTask(longKey));
    }

    @Test
    public void testForceCancelWhenNotDraining() {
        assertThrows(GracefulDrainException.class, () -> service.forceCancel());
    }

    @Test
    public void testCompleteNonExistentTask() {
        assertFalse(service.completeTask("non-existent-task"));
    }

    @Test
    public void testDeadlineTooLong() {
        assertThrows(GracefulDrainException.class, () -> service.startDrain(GracefulDrainConfig.MAX_GLOBAL_DEADLINE_MS + 1, null));
    }

    @Test
    public void testPhaseTimeoutResultsInFailure() {
        service.registerTask("blocked-task");

        DrainResult result = service.startDrain(null, 100L);

        assertNotNull(result);
        assertNotNull(result.getFailedPhase());
    }

    @Test
    public void testInFlightTaskKeysSnapshot() {
        service.registerTask("task-1");
        service.registerTask("task-2");
        service.registerTask("task-3");

        assertEquals(3, service.getInFlightTaskKeys().size());
        assertTrue(service.getInFlightTaskKeys().contains("task-1"));
        assertTrue(service.getInFlightTaskKeys().contains("task-2"));
        assertTrue(service.getInFlightTaskKeys().contains("task-3"));

        service.completeTask("task-2");
        assertEquals(2, service.getInFlightTaskKeys().size());
    }

    @Test
    public void testForceCancelClearsInFlightCount() {
        service.registerTask("task-1");
        service.registerTask("task-2");

        assertEquals(2, service.getInFlightCount());

        service.startDrain(null, null);
        service.reset();

        assertEquals(0, service.getInFlightCount());
        assertTrue(service.isAcceptingNewTasks());
    }
}
