package com.devtools.jwtpayload;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/jwt")
public class JwtPayloadController {

    private final JwtPayloadService service;

    @Autowired
    public JwtPayloadController(JwtPayloadService service) {
        this.service = service;
    }

    @PostMapping("/decode")
    public ResponseEntity<JwtApiResponse<JwtPayloadResult>> decode(
            @RequestBody JwtApiRequest request
    ) {
        try {
            if (request == null || request.token() == null) {
                return ResponseEntity.badRequest()
                        .body(JwtApiResponse.error("NULL_INPUT", "token 不能为空"));
            }

            JwtPayloadRequest serviceRequest = new JwtPayloadRequest(
                    request.token()
            );

            JwtPayloadResult result = service.decode(serviceRequest);
            return ResponseEntity.ok(JwtApiResponse.success(result));
        } catch (JwtPayloadException e) {
            return ResponseEntity.badRequest()
                    .body(JwtApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(JwtApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
