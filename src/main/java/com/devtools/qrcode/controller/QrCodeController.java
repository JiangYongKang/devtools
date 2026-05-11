package com.devtools.qrcode.controller;

import com.devtools.qrcode.QrCodeErrorLevel;
import com.devtools.qrcode.QrCodeException;
import com.devtools.qrcode.QrCodeRequest;
import com.devtools.qrcode.QrCodeResult;
import com.devtools.qrcode.QrCodeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/qrcode")
public class QrCodeController {

    private final QrCodeService service;

    @Autowired
    public QrCodeController(QrCodeService service) {
        this.service = service;
    }

    @PostMapping("/generate")
    public ResponseEntity<?> generate(@RequestBody QrCodeApiRequest request) {
        try {
            if (request == null || request.content() == null) {
                return ResponseEntity.badRequest()
                        .body(QrCodeApiErrorResponse.of("NULL_INPUT", "content is required"));
            }

            QrCodeErrorLevel errorLevel = parseErrorLevel(request.errorLevel());

            QrCodeRequest serviceRequest = new QrCodeRequest(
                    request.content(),
                    errorLevel,
                    request.margin(),
                    request.moduleSize(),
                    request.nominalSizeMm(),
                    request.outputFormat()
            );

            QrCodeResult result = service.generate(serviceRequest);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType(result.mimeType()));
            headers.setContentLength(result.outputBytes());
            headers.set("X-QR-Content-Digest", result.contentDigest());
            headers.set("X-QR-Error-Level", result.errorLevel().name());
            headers.set("X-QR-Margin", String.valueOf(result.margin()));
            headers.set("X-QR-Module-Size", String.valueOf(result.moduleSize()));
            headers.set("X-QR-Pixel-Width", String.valueOf(result.pixelWidth()));
            headers.set("X-QR-Pixel-Height", String.valueOf(result.pixelHeight()));

            return new ResponseEntity<>(result.imageBytes(), headers, HttpStatus.OK);
        } catch (QrCodeException e) {
            return ResponseEntity.badRequest()
                    .body(QrCodeApiErrorResponse.of(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(QrCodeApiErrorResponse.of("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/generate/metadata")
    public ResponseEntity<?> generateWithMetadata(@RequestBody QrCodeApiRequest request) {
        try {
            if (request == null || request.content() == null) {
                return ResponseEntity.badRequest()
                        .body(QrCodeApiErrorResponse.of("NULL_INPUT", "content is required"));
            }

            QrCodeErrorLevel errorLevel = parseErrorLevel(request.errorLevel());

            QrCodeRequest serviceRequest = new QrCodeRequest(
                    request.content(),
                    errorLevel,
                    request.margin(),
                    request.moduleSize(),
                    request.nominalSizeMm(),
                    request.outputFormat()
            );

            QrCodeResult result = service.generate(serviceRequest);

            QrCodeApiMetadataResponse metadata = new QrCodeApiMetadataResponse(
                    true,
                    result.mimeType(),
                    result.pixelWidth(),
                    result.pixelHeight(),
                    result.errorLevel().name(),
                    result.margin(),
                    result.moduleSize(),
                    result.contentDigest(),
                    result.outputBytes()
            );

            return ResponseEntity.ok(metadata);
        } catch (QrCodeException e) {
            return ResponseEntity.badRequest()
                    .body(QrCodeApiErrorResponse.of(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(QrCodeApiErrorResponse.of("INVALID_PARAMETER", e.getMessage()));
        }
    }

    private QrCodeErrorLevel parseErrorLevel(String level) {
        if (level == null || level.isBlank()) {
            return null;
        }
        return QrCodeErrorLevel.fromName(level);
    }
}
