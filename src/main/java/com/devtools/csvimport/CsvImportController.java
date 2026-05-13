package com.devtools.csvimport;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * CSV 导入校验 HTTP 控制器。
 *
 * <p>反压与背压回调契约：控制器为薄门面层，所有核心逻辑委托给 Service。
 * <p>引用字符转义假设：请求体 JSON 按标准 JSON 转义规则处理。
 * <p>最坏情况单行长上界：请求体大小由 maxInputBytes 限制。
 */
@RestController
@RequestMapping("/api/csvimport")
public class CsvImportController {

    private final CsvImportService csvImportService;

    @Autowired
    public CsvImportController(CsvImportService csvImportService) {
        this.csvImportService = csvImportService;
    }

    /**
     * 执行 CSV 导入校验。
     *
     * @param request 校验请求
     * @return 校验结果响应
     */
    @PostMapping("/validate")
    public ResponseEntity<CsvImportApiResponse<CsvImportValidationResult>> validate(
            @RequestBody CsvImportRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(CsvImportApiResponse.error("NULL_INPUT", "Request body is required"));
            }

            CsvImportValidationResult result = csvImportService.validate(request);
            return ResponseEntity.ok(CsvImportApiResponse.success(result));
        } catch (CsvImportException e) {
            return ResponseEntity.badRequest()
                    .body(CsvImportApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(CsvImportApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 加载规则快照。
     *
     * @param snapshot 规则快照
     * @return 加载结果响应
     */
    @PostMapping("/snapshot")
    public ResponseEntity<CsvImportApiResponse<Void>> loadSnapshot(
            @RequestBody ValidationRuleSnapshot snapshot
    ) {
        try {
            if (snapshot == null) {
                return ResponseEntity.badRequest()
                        .body(CsvImportApiResponse.error("NULL_INPUT", "Snapshot is required"));
            }

            csvImportService.loadSnapshot(snapshot);
            return ResponseEntity.ok(CsvImportApiResponse.success(null));
        } catch (CsvImportException e) {
            return ResponseEntity.badRequest()
                    .body(CsvImportApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(CsvImportApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
