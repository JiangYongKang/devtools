package com.devtools.gracefuldrain;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import com.devtools.gracefuldrain.api.DrainApiResponse;
import com.devtools.gracefuldrain.api.RegisterTaskRequest;
import com.devtools.gracefuldrain.api.StartDrainRequest;

@RestController
@RequestMapping("/api/gracefuldrain")
public class GracefulDrainController {

    private final GracefulDrainService service;

    @Autowired
    public GracefulDrainController(GracefulDrainService service) {
        this.service = service;
    }

    @GetMapping("/status")
    public ResponseEntity<DrainApiResponse<DrainApiResponse.DrainStatusData>> getStatus() {
        DrainApiResponse.DrainStatusData data = new DrainApiResponse.DrainStatusData(
                service.getCurrentState().name(),
                service.getCurrentPhase() != null ? service.getCurrentPhase().name() : null,
                service.getInFlightCount(),
                service.isAcceptingNewTasks(),
                service.getInFlightTaskKeys()
        );
        return ResponseEntity.ok(DrainApiResponse.success(data));
    }

    @PostMapping("/register")
    public ResponseEntity<DrainApiResponse<DrainApiResponse.TaskRegistrationData>> registerTask(
            @RequestBody RegisterTaskRequest request
    ) {
        try {
            if (request == null || request.getTaskKey() == null || request.getTaskKey().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(DrainApiResponse.error("NULL_INPUT", "taskKey 不能为空"));
            }

            boolean registered = service.registerTask(request.getTaskKey());

            DrainApiResponse.TaskRegistrationData data = new DrainApiResponse.TaskRegistrationData(
                    registered,
                    request.getTaskKey()
            );

            if (registered) {
                return ResponseEntity.ok(DrainApiResponse.success(data));
            } else {
                return ResponseEntity.ok(DrainApiResponse.error("NOT_ACCEPTING",
                        "当前不接受新任务注册", null, false));
            }
        } catch (GracefulDrainException e) {
            return ResponseEntity.badRequest()
                    .body(DrainApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/complete")
    public ResponseEntity<DrainApiResponse<DrainApiResponse.TaskRegistrationData>> completeTask(
            @RequestBody RegisterTaskRequest request
    ) {
        try {
            if (request == null || request.getTaskKey() == null || request.getTaskKey().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(DrainApiResponse.error("NULL_INPUT", "taskKey 不能为空"));
            }

            boolean completed = service.completeTask(request.getTaskKey());

            DrainApiResponse.TaskRegistrationData data = new DrainApiResponse.TaskRegistrationData(
                    completed,
                    request.getTaskKey()
            );

            return ResponseEntity.ok(DrainApiResponse.success(data));
        } catch (GracefulDrainException e) {
            return ResponseEntity.badRequest()
                    .body(DrainApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/start")
    public ResponseEntity<DrainApiResponse<DrainApiResponse.DrainResultData>> startDrain(
            @RequestBody StartDrainRequest request
    ) {
        try {
            DrainResult result = service.startDrain(
                    request != null ? request.getGlobalDeadlineMs() : null,
                    request != null ? request.getWaitInFlightTimeoutMs() : null
            );

            List<DrainApiResponse.PhaseResultData> phaseResults = new ArrayList<>();
            if (result.getPhaseResults() != null) {
                phaseResults = result.getPhaseResults().stream()
                        .map(pr -> new DrainApiResponse.PhaseResultData(
                                pr.getPhase().name(),
                                pr.isSuccess(),
                                pr.getDurationMs(),
                                pr.getErrorCode(),
                                pr.getErrorMessage()
                        ))
                        .collect(Collectors.toList());
            }

            DrainApiResponse.DrainResultData data = new DrainApiResponse.DrainResultData(
                    result.getFinalState().name(),
                    result.isSuccess(),
                    result.getInitialInFlightCount(),
                    result.getCompletedDuringDrain(),
                    result.getForceCanceledCount(),
                    result.getRemainingInFlightCount(),
                    result.getTotalDurationMs(),
                    result.getPhaseDurationHistogram(),
                    phaseResults
            );

            if (result.isSuccess()) {
                return ResponseEntity.ok(DrainApiResponse.success(data));
            } else {
                return ResponseEntity.ok(DrainApiResponse.error(
                        result.getErrorCode(),
                        result.getErrorMessage(),
                        result.getFailedPhase(),
                        result.getRetryable()
                ));
            }
        } catch (GracefulDrainException e) {
            return ResponseEntity.badRequest()
                    .body(DrainApiResponse.error(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getFailedPhase(),
                            e.getRetryable()
                    ));
        }
    }

    @PostMapping("/forceCancel")
    public ResponseEntity<DrainApiResponse<DrainApiResponse.DrainResultData>> forceCancel() {
        try {
            DrainResult result = service.forceCancel();

            List<DrainApiResponse.PhaseResultData> phaseResults = new ArrayList<>();
            if (result.getPhaseResults() != null) {
                phaseResults = result.getPhaseResults().stream()
                        .map(pr -> new DrainApiResponse.PhaseResultData(
                                pr.getPhase().name(),
                                pr.isSuccess(),
                                pr.getDurationMs(),
                                pr.getErrorCode(),
                                pr.getErrorMessage()
                        ))
                        .collect(Collectors.toList());
            }

            DrainApiResponse.DrainResultData data = new DrainApiResponse.DrainResultData(
                    result.getFinalState().name(),
                    result.isSuccess(),
                    result.getInitialInFlightCount(),
                    result.getCompletedDuringDrain(),
                    result.getForceCanceledCount(),
                    result.getRemainingInFlightCount(),
                    result.getTotalDurationMs(),
                    result.getPhaseDurationHistogram(),
                    phaseResults
            );

            return ResponseEntity.ok(DrainApiResponse.success(data));
        } catch (GracefulDrainException e) {
            return ResponseEntity.badRequest()
                    .body(DrainApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/reset")
    public ResponseEntity<DrainApiResponse<Void>> reset() {
        service.reset();
        return ResponseEntity.ok(DrainApiResponse.success(null));
    }
}
