package com.devtools.pwdpolicy.api;

import com.devtools.pwdpolicy.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/pwdpolicy")
public class PwdPolicyController {

    private final PwdPolicyService pwdPolicyService;

    @Autowired
    public PwdPolicyController(PwdPolicyService pwdPolicyService) {
        this.pwdPolicyService = pwdPolicyService;
    }

    @PostMapping("/validate")
    public ResponseEntity<PwdPolicyApiResponse> validate(
            @RequestBody PwdPolicyApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(errorResponse("NULL_REQUEST", "Request body cannot be null"));
            }

            String policyVersion = request.policyVersion() != null ? request.policyVersion() : PwdPolicyService.getDefaultPolicyVersion();

            String candidate = request.candidatePassword();
            if (candidate == null) {
                return ResponseEntity.badRequest()
                        .body(errorResponse("NULL_PASSWORD", "Candidate password cannot be null"));
            }

            byte[] bytes = candidate.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if (bytes.length > PasswordPolicy.DEFAULT_MAX_BYTES) {
                return ResponseEntity.badRequest()
                        .body(errorResponse("BODY_TOO_LARGE",
                                "Candidate password exceeds max bytes: " + bytes.length + " > " + PasswordPolicy.DEFAULT_MAX_BYTES));
            }

            if (!pwdPolicyService.hasPolicy(policyVersion)) {
                return ResponseEntity.badRequest()
                        .body(errorResponse("POLICY_UNKNOWN", "Unknown policy version: " + policyVersion));
            }

            List<HistoryHashEntry> history = convertHistory(request.historyHashes());
            PasswordValidateRequest coreReq = new PasswordValidateRequest(
                    policyVersion,
                    candidate,
                    history,
                    request.languageTags()
            );

            PasswordValidateResult coreResult = pwdPolicyService.validate(coreReq);

            List<PwdPolicyApiResponse.ViolationDto> violations = coreResult.violations().stream()
                    .map(v -> new PwdPolicyApiResponse.ViolationDto(
                            v.type().getCode(),
                            v.type().getSeverity().name().toLowerCase(),
                            v.messageKey(),
                            v.context(),
                            v.order()
                    ))
                    .collect(Collectors.toList());

            PwdPolicyApiResponse response = new PwdPolicyApiResponse(
                    coreResult.passed(),
                    coreResult.policyVersion(),
                    coreResult.entropyBits(),
                    coreResult.charLength(),
                    coreResult.byteLength(),
                    violations
            );

            return ResponseEntity.ok(response);

        } catch (PwdPolicyException e) {
            return ResponseEntity.badRequest()
                    .body(errorResponse(e.getErrorCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(errorResponse("INTERNAL_ERROR", e.getMessage()));
        }
    }

    private List<HistoryHashEntry> convertHistory(List<PwdPolicyApiRequest.HistoryHashDto> dtos) {
        if (dtos == null || dtos.isEmpty()) return List.of();
        List<HistoryHashEntry> list = new ArrayList<>();
        for (PwdPolicyApiRequest.HistoryHashDto dto : dtos) {
            if (dto != null) {
                list.add(new HistoryHashEntry(dto.hashAlgorithm(), dto.hashValue(), dto.salt()));
            }
        }
        return list;
    }

    private PwdPolicyApiResponse errorResponse(String errorCode, String message) {
        return new PwdPolicyApiResponse(
                false,
                null,
                null,
                null,
                null,
                List.of()
        );
    }
}
