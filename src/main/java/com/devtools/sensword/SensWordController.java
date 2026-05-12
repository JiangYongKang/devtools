package com.devtools.sensword;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sensword")
public class SensWordController {

    private final SensWordService sensWordService;

    @Autowired
    public SensWordController(SensWordService sensWordService) {
        this.sensWordService = sensWordService;
    }

    @PostMapping("/detect")
    public ResponseEntity<SensWordApiResponse<SensWordDetectResult>> detect(
            @RequestBody SensWordApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(SensWordApiResponse.error("NULL_INPUT", "请求体不能为空"));
            }
            if (request.text() == null || request.text().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(SensWordApiResponse.error("EMPTY_TEXT", "文本不能为空"));
            }
            SensWordDetectResult result = sensWordService.detect(request.toDetectRequest());
            return ResponseEntity.ok(SensWordApiResponse.success(result));
        } catch (SensWordException e) {
            return ResponseEntity.badRequest()
                    .body(SensWordApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(SensWordApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/replace")
    public ResponseEntity<SensWordApiResponse<SensWordReplaceResult>> replace(
            @RequestBody SensWordApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(SensWordApiResponse.error("NULL_INPUT", "请求体不能为空"));
            }
            if (request.text() == null || request.text().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(SensWordApiResponse.error("EMPTY_TEXT", "文本不能为空"));
            }
            SensWordReplaceResult result = sensWordService.replace(request.toReplaceRequest());
            return ResponseEntity.ok(SensWordApiResponse.success(result));
        } catch (SensWordException e) {
            return ResponseEntity.badRequest()
                    .body(SensWordApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(SensWordApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
