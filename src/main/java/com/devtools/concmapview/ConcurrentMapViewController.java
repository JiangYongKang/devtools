package com.devtools.concmapview;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/concmapview")
public class ConcurrentMapViewController {
    private final ConcurrentMapViewService service;

    @Autowired
    public ConcurrentMapViewController(ConcurrentMapViewService service) {
        this.service = service;
    }

    @PostMapping("/export")
    public ResponseEntity<MapViewResponse> exportView(@RequestBody MapViewRequest request) {
        try {
            MapViewResponse.ViewData data = service.exportView(request);
            return ResponseEntity.ok(MapViewResponse.success(data));
        } catch (ConcurrentMapViewException e) {
            return ResponseEntity.badRequest()
                    .body(MapViewResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(MapViewResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/shared/{key}")
    public ResponseEntity<MapViewResponse> updateSharedMap(
            @PathVariable String key,
            @RequestBody String value) {
        service.updateSharedMap(key, value);
        MapViewResponse.ViewData data = new MapViewResponse.ViewData();
        data.setEmpty(true);
        return ResponseEntity.ok(MapViewResponse.success(data));
    }

    @DeleteMapping("/shared")
    public ResponseEntity<MapViewResponse> clearSharedMap() {
        service.clearSharedMap();
        MapViewResponse.ViewData data = new MapViewResponse.ViewData();
        data.setEmpty(true);
        return ResponseEntity.ok(MapViewResponse.success(data));
    }

    @GetMapping("/config")
    public ResponseEntity<MapViewResponse> getConfig() {
        MapViewResponse.ViewData data = new MapViewResponse.ViewData();
        data.setStrategy("CONFIG");
        data.setFingerprintAlgorithm(ConcurrentMapViewService.getFingerprintAlgorithm());
        data.setTotalEntries(ConcurrentMapViewService.getDefaultMaxEntries());
        data.setTruncatedEntries(ConcurrentMapViewService.getDefaultMaxValueBytes());
        return ResponseEntity.ok(MapViewResponse.success(data));
    }
}
