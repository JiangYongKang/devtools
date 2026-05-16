package com.devtools.gracefuldrain.test;

import com.devtools.gracefuldrain.GracefulDrainController;
import com.devtools.gracefuldrain.GracefulDrainService;
import com.devtools.gracefuldrain.api.DrainApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;

public class GracefulDrainControllerTest {

    private GracefulDrainController controller;
    private GracefulDrainService service;

    @BeforeEach
    public void setUp() {
        service = new GracefulDrainService();
        controller = new GracefulDrainController(service);
    }

    @Test
    public void testGetStatus() {
        ResponseEntity<DrainApiResponse<DrainApiResponse.DrainStatusData>> response = controller.getStatus();
        assertNotNull(response);
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertEquals("IDLE", response.getBody().getData().getState());
    }

    @Test
    public void testRegisterTask() {
        com.devtools.gracefuldrain.api.RegisterTaskRequest request = new com.devtools.gracefuldrain.api.RegisterTaskRequest();
        request.setTaskKey("test-task");

        ResponseEntity<DrainApiResponse<DrainApiResponse.TaskRegistrationData>> response = controller.registerTask(request);
        assertNotNull(response);
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertTrue(response.getBody().getData().isRegistered());
        assertEquals("test-task", response.getBody().getData().getTaskKey());
    }

    @Test
    public void testRegisterTaskWithNullKey() {
        com.devtools.gracefuldrain.api.RegisterTaskRequest request = new com.devtools.gracefuldrain.api.RegisterTaskRequest();
        request.setTaskKey(null);

        ResponseEntity<DrainApiResponse<DrainApiResponse.TaskRegistrationData>> response = controller.registerTask(request);
        assertNotNull(response);
        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("NULL_INPUT", response.getBody().getErrorCode());
    }

    @Test
    public void testCompleteTask() {
        service.registerTask("test-task");

        com.devtools.gracefuldrain.api.RegisterTaskRequest request = new com.devtools.gracefuldrain.api.RegisterTaskRequest();
        request.setTaskKey("test-task");

        ResponseEntity<DrainApiResponse<DrainApiResponse.TaskRegistrationData>> response = controller.completeTask(request);
        assertNotNull(response);
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertTrue(response.getBody().getData().isRegistered());
    }

    @Test
    public void testStartDrain() {
        com.devtools.gracefuldrain.api.StartDrainRequest request = new com.devtools.gracefuldrain.api.StartDrainRequest();

        ResponseEntity<DrainApiResponse<DrainApiResponse.DrainResultData>> response = controller.startDrain(request);
        assertNotNull(response);
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertEquals("COMPLETED", response.getBody().getData().getFinalState());
    }

    @Test
    public void testReset() {
        service.registerTask("task-1");
        service.startDrain(null, null);

        ResponseEntity<DrainApiResponse<Void>> response = controller.reset();
        assertNotNull(response);
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());

        ResponseEntity<DrainApiResponse<DrainApiResponse.DrainStatusData>> statusResponse = controller.getStatus();
        assertNotNull(statusResponse);
        assertNotNull(statusResponse.getBody());
        assertNotNull(statusResponse.getBody().getData());
        assertEquals("IDLE", statusResponse.getBody().getData().getState());
    }

    @Test
    public void testStartDrainWithPhaseResults() {
        com.devtools.gracefuldrain.api.StartDrainRequest request = new com.devtools.gracefuldrain.api.StartDrainRequest();

        ResponseEntity<DrainApiResponse<DrainApiResponse.DrainResultData>> response = controller.startDrain(request);
        assertNotNull(response);
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData().getPhaseResults());
        assertTrue(response.getBody().getData().getPhaseResults().size() > 0);
    }

    @Test
    public void testDrainResultContainsHistogram() {
        com.devtools.gracefuldrain.api.StartDrainRequest request = new com.devtools.gracefuldrain.api.StartDrainRequest();

        ResponseEntity<DrainApiResponse<DrainApiResponse.DrainResultData>> response = controller.startDrain(request);
        assertNotNull(response);
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData().getPhaseDurationHistogram());
        assertTrue(response.getBody().getData().getPhaseDurationHistogram().size() > 0);
    }
}
