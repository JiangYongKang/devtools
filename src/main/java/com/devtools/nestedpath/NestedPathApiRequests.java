package com.devtools.nestedpath;

import java.util.List;
import java.util.Map;

public class NestedPathApiRequests {

    public record ReadRequest(
            Map<String, Object> root,
            String path,
            String accessMode,
            Object defaultValue
    ) {
    }

    public record WriteRequest(
            Map<String, Object> root,
            String path,
            Object newValue
    ) {
    }

    public record CasWriteRequest(
            Map<String, Object> root,
            String path,
            Object expectedValue,
            Object newValue
    ) {
    }

    public record DeleteRequest(
            Map<String, Object> root,
            String path
    ) {
    }

    public record BatchRequest(
            Map<String, Object> root,
            List<BatchOperationItem> operations,
            Boolean failFast
    ) {
    }

    public record BatchOperationItem(
            String type,
            String path,
            Object expectedValue,
            Object newValue,
            Object defaultValue
    ) {
    }
}
