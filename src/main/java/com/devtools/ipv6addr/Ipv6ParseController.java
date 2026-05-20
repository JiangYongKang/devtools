package com.devtools.ipv6addr;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ipv6")
public class Ipv6ParseController {

    private final Ipv6ParseService service;

    public Ipv6ParseController(Ipv6ParseService service) {
        this.service = service;
    }

    @PostMapping("/parse")
    public ResponseEntity<Ipv6ApiResponse<Ipv6ParseResult>> parse(@RequestBody Ipv6ParseRequest request) {
        try {
            Ipv6ParseResult result = service.parse(
                    request.address(),
                    request.enumerateRange() != null && request.enumerateRange(),
                    false,
                    true,
                    true,
                    true
            );
            return ResponseEntity.ok(Ipv6ApiResponse.success(result));
        } catch (Ipv6ParseException e) {
            return ResponseEntity.badRequest().body(Ipv6ApiResponse.error(
                    e.getErrorCode().name(),
                    e.getMessage(),
                    e.getErrorComponent()
            ));
        }
    }

    @PostMapping("/batch/parse")
    public ResponseEntity<Ipv6ApiResponse<Ipv6BatchParseResult>> batchParse(@RequestBody Ipv6BatchParseRequest request) {
        try {
            Ipv6BatchParseResult result = service.batchParse(request);
            return ResponseEntity.ok(Ipv6ApiResponse.success(result));
        } catch (Ipv6ParseException e) {
            return ResponseEntity.badRequest().body(Ipv6ApiResponse.error(
                    e.getErrorCode().name(),
                    e.getMessage(),
                    e.getErrorComponent()
            ));
        }
    }

    @PostMapping("/contains")
    public ResponseEntity<Ipv6ApiResponse<Boolean>> contains(
            @RequestParam String network,
            @RequestParam String address) {
        try {
            boolean result = service.contains(network, address);
            return ResponseEntity.ok(Ipv6ApiResponse.success(result));
        } catch (Ipv6ParseException e) {
            return ResponseEntity.badRequest().body(Ipv6ApiResponse.error(
                    e.getErrorCode().name(),
                    e.getMessage(),
                    e.getErrorComponent()
            ));
        }
    }

    @ExceptionHandler(Ipv6ParseException.class)
    public ResponseEntity<Ipv6ApiResponse<Void>> handleParseException(Ipv6ParseException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case NULL_INPUT, EMPTY_ADDRESS, INVALID_FORMAT, TOO_MANY_GROUPS, TOO_FEW_GROUPS,
                 INVALID_GROUP_VALUE, LEADING_ZEROS_NOT_ALLOWED, AMBIGUOUS_DOUBLE_COLON,
                 MULTIPLE_DOUBLE_COLONS, INVALID_PREFIX, HOST_BITS_NON_ZERO -> HttpStatus.BAD_REQUEST;
            case BATCH_TOO_LARGE, ENUMERATE_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
            case TOTAL_OVERFLOW -> HttpStatus.INTERNAL_SERVER_ERROR;
            case ZONE_ID_NOT_ALLOWED, IPV4_MAPPED_NOT_ALLOWED, LINK_LOCAL_NOT_ALLOWED,
                 UNIQUE_LOCAL_NOT_ALLOWED -> HttpStatus.FORBIDDEN;
        };
        return ResponseEntity.status(status).body(Ipv6ApiResponse.error(
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getErrorComponent()
        ));
    }
}
