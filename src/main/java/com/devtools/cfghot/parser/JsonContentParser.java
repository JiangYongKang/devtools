package com.devtools.cfghot.parser;

import com.devtools.cfghot.CfgHotContentParser;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;

public class JsonContentParser implements CfgHotContentParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> TYPE_REF =
            new TypeReference<>() {};

    @Override
    public ParseResult parse(byte[] content) {
        if (content == null || content.length == 0) {
            return ParseResult.success(Map.of());
        }
        try {
            String contentStr = new String(content, java.nio.charset.StandardCharsets.UTF_8);
            if (contentStr.trim().isEmpty()) {
                return ParseResult.success(Map.of());
            }
            Map<String, Object> parsed = MAPPER.readValue(contentStr, TYPE_REF);
            return ParseResult.success(parsed);
        } catch (Exception e) {
            return ParseResult.fail("JSON_PARSE_ERROR", e.getMessage());
        }
    }
}
