package com.devtools.cliretrytpl.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.devtools.cliretrytpl.BackoffStrategy;
import com.devtools.cliretrytpl.ErrorClassification;
import com.devtools.cliretrytpl.IdempotencyStrategy;
import com.devtools.cliretrytpl.RetryTemplateConfig;
import com.devtools.cliretrytpl.RetryTemplateController;
import com.devtools.cliretrytpl.RetryTemplateException;
import com.devtools.cliretrytpl.RetryTemplateRequest;
import com.devtools.cliretrytpl.RetryTemplateResult;
import com.devtools.cliretrytpl.RetryTemplateService;
import com.devtools.cliretrytpl.TerminationCode;

class RetryTemplateControllerContractTest {

    @Mock
    private RetryTemplateService retryTemplateService;

    private RetryTemplateController controller;

    private AutoCloseable mocks;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        controller = new RetryTemplateController(retryTemplateService);
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() throws Exception {
        if (mocks != null) {
            mocks.close();
        }
    }

    @Test
    void testExecuteSuccess() {
        RetryTemplateRequest request = new RetryTemplateRequest(
                "api-template",
                10000L,
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                1000L,
                0.2,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null,
                null
        );

        RetryTemplateResult mockResult = mock(RetryTemplateResult.class);
        when(mockResult.terminationCode()).thenReturn(TerminationCode.SUCCESS);
        when(retryTemplateService.classifyAndExecute(any(RetryTemplateRequest.class)))
                .thenReturn(mockResult);

        ResponseEntity<RetryTemplateController.ApiResponse<RetryTemplateResult>> response =
                controller.execute(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data());
        assertNull(response.getBody().errorCode());
        assertNull(response.getBody().errorMessage());
    }

    @Test
    void testExecuteWithRetryableError() {
        RetryTemplateRequest request = new RetryTemplateRequest(
                "api-template",
                10000L,
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                1000L,
                0.2,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                "TRANSIENT_ERROR",
                null
        );

        RetryTemplateResult mockResult = mock(RetryTemplateResult.class);
        when(mockResult.terminationCode()).thenReturn(TerminationCode.MAX_ATTEMPTS_EXHAUSTED);
        when(retryTemplateService.classifyAndExecute(any(RetryTemplateRequest.class)))
                .thenReturn(mockResult);

        ResponseEntity<RetryTemplateController.ApiResponse<RetryTemplateResult>> response =
                controller.execute(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertEquals(TerminationCode.MAX_ATTEMPTS_EXHAUSTED, response.getBody().data().terminationCode());
    }

    @Test
    void testExecuteWithNonRetryableError() {
        RetryTemplateRequest request = new RetryTemplateRequest(
                "api-template",
                10000L,
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                1000L,
                0.2,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                "PERMANENT_ERROR",
                null
        );

        RetryTemplateResult mockResult = mock(RetryTemplateResult.class);
        when(mockResult.terminationCode()).thenReturn(TerminationCode.NON_RETRYABLE_ERROR);
        when(retryTemplateService.classifyAndExecute(any(RetryTemplateRequest.class)))
                .thenReturn(mockResult);

        ResponseEntity<RetryTemplateController.ApiResponse<RetryTemplateResult>> response =
                controller.execute(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertEquals(TerminationCode.NON_RETRYABLE_ERROR, response.getBody().data().terminationCode());
    }

    @Test
    void testExecuteWithInvalidParameter() {
        RetryTemplateRequest request = new RetryTemplateRequest(
                "api-template",
                10000L,
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                1000L,
                0.2,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null,
                null
        );

        when(retryTemplateService.classifyAndExecute(any(RetryTemplateRequest.class)))
                .thenThrow(new RetryTemplateException("INVALID_MAX_ATTEMPTS", "Invalid max attempts"));

        ResponseEntity<RetryTemplateController.ApiResponse<RetryTemplateResult>> response =
                controller.execute(request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals("INVALID_MAX_ATTEMPTS", response.getBody().errorCode());
        assertNotNull(response.getBody().errorMessage());
    }

    @Test
    void testClassifyErrorRetryable() {
        String errorCode = "TIMEOUT_ERROR";
        when(retryTemplateService.classifyError(errorCode)).thenReturn(ErrorClassification.RETRYABLE);

        ResponseEntity<RetryTemplateController.ApiResponse<ErrorClassification>> response =
                controller.classifyError(errorCode);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertEquals(ErrorClassification.RETRYABLE, response.getBody().data());
    }

    @Test
    void testClassifyErrorNonRetryable() {
        String errorCode = "PERMANENT_ERROR";
        when(retryTemplateService.classifyError(errorCode)).thenReturn(ErrorClassification.NON_RETRYABLE);

        ResponseEntity<RetryTemplateController.ApiResponse<ErrorClassification>> response =
                controller.classifyError(errorCode);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertEquals(ErrorClassification.NON_RETRYABLE, response.getBody().data());
    }

    @Test
    void testValidateConfigSuccess() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                0.2,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        doNothing().when(retryTemplateService).validateConfig(any(RetryTemplateConfig.class));

        ResponseEntity<RetryTemplateController.ApiResponse<Void>> response =
                controller.validateConfig(config);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
    }

    @Test
    void testValidateConfigFailure() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                0,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                0.2,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        doThrow(new RetryTemplateException("INVALID_MAX_ATTEMPTS", "Max attempts must be at least 1"))
                .when(retryTemplateService).validateConfig(any(RetryTemplateConfig.class));

        ResponseEntity<RetryTemplateController.ApiResponse<Void>> response =
                controller.validateConfig(config);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals("INVALID_MAX_ATTEMPTS", response.getBody().errorCode());
        assertNotNull(response.getBody().errorMessage());
    }

    @Test
    void testApiResponseSuccessFactory() {
        RetryTemplateController.ApiResponse<String> response =
                RetryTemplateController.ApiResponse.success("test-data");

        assertTrue(response.success());
        assertEquals("test-data", response.data());
        assertNull(response.errorCode());
        assertNull(response.errorMessage());
    }

    @Test
    void testApiResponseErrorFactory() {
        RetryTemplateController.ApiResponse<Void> response =
                RetryTemplateController.ApiResponse.error("ERROR_CODE", "Error message");

        assertFalse(response.success());
        assertNull(response.data());
        assertEquals("ERROR_CODE", response.errorCode());
        assertEquals("Error message", response.errorMessage());
    }

    @Test
    void testExecuteWithForcedClassification() {
        RetryTemplateRequest request = new RetryTemplateRequest(
                "api-template",
                10000L,
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                1000L,
                0.2,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                "ANY_ERROR",
                ErrorClassification.NON_RETRYABLE
        );

        RetryTemplateResult mockResult = mock(RetryTemplateResult.class);
        when(mockResult.terminationCode()).thenReturn(TerminationCode.NON_RETRYABLE_ERROR);
        when(retryTemplateService.classifyAndExecute(any(RetryTemplateRequest.class)))
                .thenReturn(mockResult);

        ResponseEntity<RetryTemplateController.ApiResponse<RetryTemplateResult>> response =
                controller.execute(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertEquals(TerminationCode.NON_RETRYABLE_ERROR, response.getBody().data().terminationCode());
    }
}
