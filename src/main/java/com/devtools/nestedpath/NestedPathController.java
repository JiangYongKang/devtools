package com.devtools.nestedpath;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.devtools.nestedpath.NestedPathApiRequests.BatchOperationItem;
import com.devtools.nestedpath.NestedPathApiRequests.BatchRequest;
import com.devtools.nestedpath.NestedPathApiRequests.CasWriteRequest;
import com.devtools.nestedpath.NestedPathApiRequests.DeleteRequest;
import com.devtools.nestedpath.NestedPathApiRequests.ReadRequest;
import com.devtools.nestedpath.NestedPathApiRequests.WriteRequest;
import com.devtools.nestedpath.NestedPathApiResponses.BatchResponse;
import com.devtools.nestedpath.NestedPathApiResponses.BatchResultItem;
import com.devtools.nestedpath.NestedPathApiResponses.ErrorResponse;
import com.devtools.nestedpath.NestedPathApiResponses.SuccessResponse;
import com.devtools.nestedpath.NestedPathService.BatchOperation;
import com.devtools.nestedpath.NestedPathService.OperationType;

@RestController
@RequestMapping("/api/nestedpath")
public class NestedPathController {

    private final NestedPathService service;

    /**
     * 字段覆盖顺序：构造注入 Service。
     * 拷贝深度：O(1)。
     * 共享引用风险：无。
     * 最坏情况路径解析时间上界：O(1)。
     */
    public NestedPathController() {
        this.service = new NestedPathService();
    }

    /**
     * 字段覆盖顺序：先校验请求体，再委托 Service 执行读取，最后转换为统一响应格式。
     * 拷贝深度：Controller 层 O(1) 参数校验，Service 层决定拷贝策略。
     * 共享引用风险：请求体 JSON 反序列化后为独立对象，不受外部修改影响。
     * 最坏情况路径解析时间上界：O(n) 路径解析 + O(d) 遍历，n<=8192, d<=32。
     * 路径语法版本：与 PathParser.VERSION=1.0.0 对齐。
     */
    @PostMapping("/read")
    public ResponseEntity<?> read(@RequestBody ReadRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "Request body is required"));
            }
            if (request.root() == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "root is required"));
            }
            if (request.path() == null || request.path().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "path is required"));
            }

            AccessMode mode = AccessMode.MUTABLE_COPY;
            if (request.accessMode() != null) {
                try {
                    mode = AccessMode.valueOf(request.accessMode());
                } catch (IllegalArgumentException e) {
                    return ResponseEntity.badRequest()
                            .body(ErrorResponse.create("INVALID_PARAMETER", "Invalid accessMode: " + request.accessMode()));
                }
            }

            Object result = service.read(
                    request.root(),
                    request.path(),
                    mode,
                    request.defaultValue()
            );

            return ResponseEntity.ok(SuccessResponse.create(result));
        } catch (NestedPathException e) {
            return ResponseEntity.badRequest().body(ErrorResponse.create(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 字段覆盖顺序：同 read 接口，校验 -> Service -> 响应。
     * 拷贝深度：写入路径上的每个 Map/List 会被复制。
     * 共享引用风险：未修改的子树与原始 root 共享引用。
     * 最坏情况路径解析时间上界：O(n) + O(d) + O(d)。
     */
    @PostMapping("/write")
    public ResponseEntity<?> write(@RequestBody WriteRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "Request body is required"));
            }
            if (request.root() == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "root is required"));
            }
            if (request.path() == null || request.path().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "path is required"));
            }

            Object result = service.write(
                    request.root(),
                    request.path(),
                    request.newValue()
            );

            return ResponseEntity.ok(SuccessResponse.create(result));
        } catch (NestedPathException e) {
            return ResponseEntity.badRequest().body(ErrorResponse.create(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 字段覆盖顺序：同 write 接口。
     * compare-and-set 可见性与重试责任：本接口只执行单次 compare-and-set，不保证原子性；
     * 并发竞争下的重试逻辑由调用方在 Controller 外层实现。
     */
    @PostMapping("/casWrite")
    public ResponseEntity<?> casWrite(@RequestBody CasWriteRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "Request body is required"));
            }
            if (request.root() == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "root is required"));
            }
            if (request.path() == null || request.path().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "path is required"));
            }

            Object result = service.casWrite(
                    request.root(),
                    request.path(),
                    request.expectedValue(),
                    request.newValue()
            );

            return ResponseEntity.ok(SuccessResponse.create(result));
        } catch (NestedPathException e) {
            return ResponseEntity.badRequest().body(ErrorResponse.create(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 字段覆盖顺序：同 read 接口。
     * 拷贝深度：删除路径上的每个 Map/List 会被复制。
     */
    @PostMapping("/delete")
    public ResponseEntity<?> delete(@RequestBody DeleteRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "Request body is required"));
            }
            if (request.root() == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "root is required"));
            }
            if (request.path() == null || request.path().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "path is required"));
            }

            Object result = service.delete(
                    request.root(),
                    request.path()
            );

            return ResponseEntity.ok(SuccessResponse.create(result));
        } catch (NestedPathException e) {
            return ResponseEntity.badRequest().body(ErrorResponse.create(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 字段覆盖顺序：按列表顺序执行，failFast 为 true 时遇错即停。
     * 批量操作条数上界：MAX_BATCH_SIZE=100。
     * 最坏情况路径解析时间上界：O(b * (n + d))，b<=100。
     */
    @PostMapping("/batch")
    public ResponseEntity<?> batch(@RequestBody BatchRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "Request body is required"));
            }
            if (request.root() == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "root is required"));
            }
            if (request.operations() == null) {
                return ResponseEntity.badRequest()
                        .body(ErrorResponse.create("NULL_INPUT", "operations is required"));
            }

            List<BatchOperation> operations = new ArrayList<>();
            for (BatchOperationItem item : request.operations()) {
                if (item == null) {
                    return ResponseEntity.badRequest()
                            .body(ErrorResponse.create("INVALID_PARAMETER", "Operation item cannot be null"));
                }
                if (item.type() == null || item.type().isBlank()) {
                    return ResponseEntity.badRequest()
                            .body(ErrorResponse.create("INVALID_PARAMETER", "Operation type is required"));
                }
                OperationType opType;
                try {
                    opType = OperationType.valueOf(item.type().toUpperCase());
                } catch (IllegalArgumentException e) {
                    return ResponseEntity.badRequest()
                            .body(ErrorResponse.create("INVALID_PARAMETER", "Unknown operation type: " + item.type()));
                }
                operations.add(new BatchOperation(
                        opType,
                        item.path(),
                        item.expectedValue(),
                        item.newValue(),
                        item.defaultValue()
                ));
            }

            boolean failFast = request.failFast() != null ? request.failFast() : false;

            List<NestedPathService.BatchOperationResult> results = service.batchExecute(
                    request.root(),
                    operations,
                    failFast
            );

            List<BatchResultItem> items = results.stream()
                    .map(BatchResultItem::fromServiceResult)
                    .toList();

            return ResponseEntity.ok(BatchResponse.create(items));
        } catch (NestedPathException e) {
            return ResponseEntity.badRequest().body(ErrorResponse.create(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
