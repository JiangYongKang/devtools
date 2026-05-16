package com.devtools.treetransform.api;

import com.devtools.treetransform.TreeTransformConfig;
import com.devtools.treetransform.TreeTransformException;
import com.devtools.treetransform.TreeTransformService;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/treetransform")
public class TreeTransformController {

    private final TreeTransformService service;

    @Autowired
    public TreeTransformController(TreeTransformService service) {
        this.service = service;
    }

    /**
     * 扁平化树形结构。
     * 遍历序稳定性：按键自然顺序遍历对象，按下标顺序遍历数组。
     */
    @PostMapping("/flatten")
    public ResponseEntity<?> flatten(
            @RequestBody FlattenApiRequest request
    ) {
        try {
            if (request == null || request.tree() == null) {
                return ResponseEntity.badRequest()
                        .body(TreeTransformApiResponse.error("NULL_INPUT", "输入树不能为空"));
            }

            TreeTransformService.FlattenRequest serviceRequest =
                    new TreeTransformService.FlattenRequest(
                            request.tree(),
                            request.includeMetadata()
                    );

            TreeTransformService.FlatTreeResult result = service.flatten(serviceRequest);

            return ResponseEntity.ok(TreeTransformApiResponse.success(FlatTreeResultView.fromResult(result)));

        } catch (TreeTransformException e) {
            return buildErrorResponse(e);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(TreeTransformApiResponse.error("INTERNAL_ERROR", e.getMessage()));
        }
    }

    /**
     * 从扁平映射还原树形结构。
     * 遍历序稳定性：按输入映射迭代顺序还原。
     */
    @PostMapping("/restore")
    public ResponseEntity<?> restore(
            @RequestBody RestoreApiRequest request
    ) {
        try {
            if (request == null || request.flatMap() == null) {
                return ResponseEntity.badRequest()
                        .body(TreeTransformApiResponse.error("NULL_INPUT", "输入扁平映射不能为空"));
            }

            TreeTransformService.RestoreRequest serviceRequest =
                    new TreeTransformService.RestoreRequest(
                            request.flatMap(),
                            request.ignoreUnknownMetadata()
                    );

            TreeTransformService.RestoreResult result = service.restore(serviceRequest);

            return ResponseEntity.ok(TreeTransformApiResponse.success(RestoreResultView.fromResult(result)));

        } catch (TreeTransformException e) {
            return buildErrorResponse(e);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(TreeTransformApiResponse.error("INTERNAL_ERROR", e.getMessage()));
        }
    }

    /**
     * 校验扁平化结果。
     */
    @PostMapping("/validate")
    public ResponseEntity<?> validate(
            @RequestBody ValidationApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(TreeTransformApiResponse.error("NULL_INPUT", "校验请求不能为空"));
            }

            TreeTransformService.ValidationRequest serviceRequest =
                    new TreeTransformService.ValidationRequest(
                            request.flatMap(),
                            request.expectedNodeCount(),
                            request.expectedDepth()
                    );

            TreeTransformService.ValidationResult result = service.validate(serviceRequest);

            return ResponseEntity.ok(TreeTransformApiResponse.success(ValidationResultView.fromResult(result)));

        } catch (TreeTransformException e) {
            return buildErrorResponse(e);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(TreeTransformApiResponse.error("INTERNAL_ERROR", e.getMessage()));
        }
    }

    /**
     * 获取当前配置。
     */
    @GetMapping("/config")
    public ResponseEntity<?> getConfig() {
        return ResponseEntity.ok(TreeTransformApiResponse.success(
                new ConfigView(
                        TreeTransformConfig.getMaxDepth(),
                        TreeTransformConfig.getMaxNodes(),
                        TreeTransformConfig.getPathSeparator(),
                        TreeTransformConfig.getEscapeTableVersion(),
                        TreeTransformConfig.getMaxMetadataSize()
                )
        ));
    }

    private ResponseEntity<TreeTransformApiResponse<?>> buildErrorResponse(
            TreeTransformException e
    ) {
        TreeTransformApiResponse.ErrorDetails errorDetails = null;
        if (e.getCycleWitness() != null) {
            errorDetails = new TreeTransformApiResponse.ErrorDetails(
                    e.getCycleWitness().path(),
                    null,
                    e.getCycleWitness().message()
            );
        } else if (e.getConflicts() != null) {
            errorDetails = new TreeTransformApiResponse.ErrorDetails(
                    null,
                    e.getConflicts().stream()
                            .map(c -> new TreeTransformApiResponse.ConflictView(
                                    c.path(),
                                    c.existingValue(),
                                    c.newValue(),
                                    c.reason()
                            ))
                            .collect(Collectors.toList()),
                    e.getMessage()
            );
        }

        return ResponseEntity.badRequest()
                .body(TreeTransformApiResponse.error(e.getErrorCode(), e.getMessage(), errorDetails));
    }

    public record FlattenApiRequest(
            JsonNode tree,
            Boolean includeMetadata
    ) {
    }

    public record RestoreApiRequest(
            Map<String, String> flatMap,
            Boolean ignoreUnknownMetadata
    ) {
    }

    public record ValidationApiRequest(
            Map<String, String> flatMap,
            Integer expectedNodeCount,
            Integer expectedDepth
    ) {
    }

    public record FlatTreeResultView(
            Map<String, String> flatMap,
            Map<String, NodeMetadataView> metadata,
            int escapeVersion,
            int totalNodes,
            int keyValuePairs
    ) {
        public static FlatTreeResultView fromResult(TreeTransformService.FlatTreeResult result) {
            Map<String, NodeMetadataView> metadataView = null;
            if (result.metadata() != null) {
                metadataView = result.metadata().entrySet().stream()
                        .collect(Collectors.toMap(
                                Map.Entry::getKey,
                                e -> NodeMetadataView.fromMetadata(e.getValue())
                        ));
            }
            return new FlatTreeResultView(
                    result.flatMap(),
                    metadataView,
                    result.escapeVersion(),
                    result.totalNodes(),
                    result.keyValuePairs()
            );
        }
    }

    public record RestoreResultView(
            JsonNode tree,
            int pathCount,
            int restoredNodes
    ) {
        public static RestoreResultView fromResult(TreeTransformService.RestoreResult result) {
            return new RestoreResultView(
                    result.tree(),
                    result.pathCount(),
                    result.restoredNodes()
            );
        }
    }

    public record ValidationResultView(
            boolean valid,
            List<String> errors,
            List<String> warnings
    ) {
        public static ValidationResultView fromResult(TreeTransformService.ValidationResult result) {
            return new ValidationResultView(
                    result.valid(),
                    result.errors(),
                    result.warnings()
            );
        }
    }

    public record NodeMetadataView(
            String nodeType,
            long timestamp,
            int valueSize
    ) {
        public static NodeMetadataView fromMetadata(TreeTransformService.NodeMetadata metadata) {
            return new NodeMetadataView(
                    metadata.nodeType(),
                    metadata.timestamp(),
                    metadata.valueSize()
            );
        }
    }

    public record ConfigView(
            int maxDepth,
            int maxNodes,
            String pathSeparator,
            int escapeTableVersion,
            int maxMetadataSize
    ) {
    }
}
