package com.devtools.cfghot;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public interface CfgHotContentParser {

    ParseResult parse(byte[] content);

    class ParseResult {
        private final boolean success;
        private final Map<String, Object> parsed;
        private final String errorCode;
        private final String errorMessage;

        private ParseResult(boolean success, Map<String, Object> parsed,
                           String errorCode, String errorMessage) {
            this.success = success;
            this.parsed = parsed;
            this.errorCode = errorCode;
            this.errorMessage = errorMessage;
        }

        public static ParseResult success(Map<String, Object> parsed) {
            return new ParseResult(true, parsed, null, null);
        }

        public static ParseResult fail(String errorCode, String errorMessage) {
            return new ParseResult(false, Collections.emptyMap(), errorCode, errorMessage);
        }

        public boolean success() { return success; }
        public Map<String, Object> parsed() { return parsed; }
        public String errorCode() { return errorCode; }
        public String errorMessage() { return errorMessage; }
    }
}
