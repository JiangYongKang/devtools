package com.devtools.service.json;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONConfig;
import cn.hutool.json.JSONException;
import cn.hutool.json.JSONNull;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class JsonToolService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_INDENT = "INVALID_INDENT";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";
    private static final String ERROR_CODE_INVALID_SEARCH = "INVALID_SEARCH";

    private static final int MIN_INDENT_WIDTH = 1;
    private static final int MAX_INDENT_WIDTH = 8;

    private static final JSONConfig STRICT_CONFIG = JSONConfig.create()
            .setIgnoreNullValue(false)
            .setIgnoreCase(false);

    public String format(JsonFormatRequest request) {
        validateFormatRequest(request);

        String indent = buildIndent(request.indentType(), request.indentWidth());
        return formatValue(parseWithErrorLocation(request.jsonString()), 0, indent, request.sortKeys());
    }

    public String compress(JsonCompressRequest request) {
        validateCompressRequest(request);

        return formatValue(parseWithErrorLocation(request.jsonString()), 0, "", request.sortKeys());
    }

    public JsonSearchResult search(JsonSearchRequest request) {
        validateSearchRequest(request);

        Object parsed = parseWithErrorLocation(request.jsonString());

        List<String> paths = new ArrayList<>();
        traverseAndSearch(parsed, "$", request, paths);

        paths.sort(Comparator.naturalOrder());

        return new JsonSearchResult(
                request.query(),
                request.target(),
                paths.size(),
                paths
        );
    }

    private void validateFormatRequest(JsonFormatRequest request) {
        if (request == null) {
            throw new JsonToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.jsonString() == null) {
            throw new JsonToolException(ERROR_CODE_NULL_INPUT, "JSON string cannot be null", "");
        }
        if (request.jsonString().isBlank()) {
            throw new JsonToolException(ERROR_CODE_EMPTY_INPUT, "JSON string cannot be empty", "");
        }
        if (request.indentType() == null) {
            throw new JsonToolException(ERROR_CODE_INVALID_INDENT, "Indent type cannot be null", "");
        }
        if (request.indentWidth() < MIN_INDENT_WIDTH || request.indentWidth() > MAX_INDENT_WIDTH) {
            throw new JsonToolException(
                    ERROR_CODE_INVALID_INDENT,
                    "Indent width must be between " + MIN_INDENT_WIDTH + " and " + MAX_INDENT_WIDTH,
                    ""
            );
        }
    }

    private void validateCompressRequest(JsonCompressRequest request) {
        if (request == null) {
            throw new JsonToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.jsonString() == null) {
            throw new JsonToolException(ERROR_CODE_NULL_INPUT, "JSON string cannot be null", "");
        }
        if (request.jsonString().isBlank()) {
            throw new JsonToolException(ERROR_CODE_EMPTY_INPUT, "JSON string cannot be empty", "");
        }
    }

    private void validateSearchRequest(JsonSearchRequest request) {
        if (request == null) {
            throw new JsonToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.jsonString() == null) {
            throw new JsonToolException(ERROR_CODE_NULL_INPUT, "JSON string cannot be null", "");
        }
        if (request.jsonString().isBlank()) {
            throw new JsonToolException(ERROR_CODE_EMPTY_INPUT, "JSON string cannot be empty", "");
        }
        if (request.query() == null) {
            throw new JsonToolException(ERROR_CODE_NULL_INPUT, "Search query cannot be null", "");
        }
        if (request.target() == null) {
            throw new JsonToolException(ERROR_CODE_INVALID_SEARCH, "Search target cannot be null", "");
        }
        if (request.matchMode() == null) {
            throw new JsonToolException(ERROR_CODE_INVALID_SEARCH, "Match mode cannot be null", "");
        }
    }

    private String buildIndent(JsonFormatRequest.IndentType type, int width) {
        if (type == JsonFormatRequest.IndentType.TAB) {
            return "\t";
        }
        return " ".repeat(width);
    }

    private Object parseWithErrorLocation(String jsonString) {
        try {
            return JSONUtil.parse(jsonString, STRICT_CONFIG);
        } catch (JSONException e) {
            String nodePath = extractNodePath(e.getMessage(), jsonString);
            String errorMessage = cleanErrorMessage(e.getMessage());
            throw new JsonToolException(ERROR_CODE_PARSE_FAILED, errorMessage, nodePath, e);
        } catch (Exception e) {
            throw new JsonToolException(ERROR_CODE_PARSE_FAILED, "Failed to parse JSON: " + e.getMessage(), "", e);
        }
    }

    private String extractNodePath(String errorMessage, String jsonString) {
        if (errorMessage == null) {
            return "$";
        }

        Pattern lineColPattern = Pattern.compile("line:?\\s*(\\d+),?\\s*column:?\\s*(\\d+)|at\\s+(\\d+):(\\d+)|line\\s+(\\d+).*column\\s+(\\d+)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = lineColPattern.matcher(errorMessage);

        int line = 0;
        int column = 0;

        if (matcher.find()) {
            for (int i = 1; i <= 6; i += 2) {
                String lineStr = matcher.group(i);
                String colStr = matcher.group(i + 1);
                if (lineStr != null && colStr != null) {
                    try {
                        line = Integer.parseInt(lineStr);
                        column = Integer.parseInt(colStr);
                        break;
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        if (line > 0 || column > 0) {
            String path = resolvePathByPosition(jsonString, line, column);
            return path.isEmpty() ? "$" : path;
        }

        return "$";
    }

    private String resolvePathByPosition(String jsonString, int line, int column) {
        try {
            String[] lines = jsonString.split("\n");
            int targetLine = Math.max(0, line - 1);

            if (targetLine >= lines.length) {
                return "$";
            }

            StringBuilder context = new StringBuilder();
            for (int i = 0; i <= targetLine; i++) {
                if (i < targetLine) {
                    context.append(lines[i]).append("\n");
                } else {
                    String lineStr = lines[i];
                    int endCol = Math.min(Math.max(0, column - 1), lineStr.length());
                    context.append(lineStr, 0, endCol);
                }
            }

            String contextStr = context.toString();
            List<String> collectedKeys = new ArrayList<>();
            int bracketDepth = 0;
            int arrayDepth = 0;
            boolean inString = false;
            boolean escapeNext = false;

            for (int i = 0; i < contextStr.length(); i++) {
                char c = contextStr.charAt(i);

                if (escapeNext) {
                    escapeNext = false;
                    continue;
                }

                if (inString) {
                    if (c == '\\') {
                        escapeNext = true;
                    } else if (c == '"') {
                        inString = false;
                    }
                    continue;
                }

                switch (c) {
                    case '"':
                        inString = true;
                        int keyEnd = findStringEnd(contextStr, i);
                        if (keyEnd > i) {
                            String possibleKey = contextStr.substring(i + 1, keyEnd);
                            int afterEnd = skipWhitespace(contextStr, keyEnd + 1);
                            if (afterEnd < contextStr.length() && contextStr.charAt(afterEnd) == ':') {
                                collectedKeys.add(possibleKey);
                            }
                        }
                        break;
                    case '{':
                        bracketDepth++;
                        break;
                    case '}':
                        bracketDepth--;
                        if (!collectedKeys.isEmpty() && bracketDepth >= 0) {
                            collectedKeys.remove(collectedKeys.size() - 1);
                        }
                        break;
                    case '[':
                        arrayDepth++;
                        break;
                    case ']':
                        arrayDepth--;
                        break;
                    default:
                        break;
                }
            }

            if (collectedKeys.isEmpty()) {
                return "$";
            }

            StringBuilder path = new StringBuilder("$");
            for (String key : collectedKeys) {
                if (isValidJsonPointerKey(key)) {
                    path.append(".").append(key);
                } else {
                    path.append("['").append(escapeForBracket(key)).append("']");
                }
            }

            return path.toString();
        } catch (Exception e) {
            return "$";
        }
    }

    private int findStringEnd(String str, int startQuote) {
        boolean escapeNext = false;
        for (int i = startQuote + 1; i < str.length(); i++) {
            char c = str.charAt(i);
            if (escapeNext) {
                escapeNext = false;
                continue;
            }
            if (c == '\\') {
                escapeNext = true;
            } else if (c == '"') {
                return i;
            }
        }
        return -1;
    }

    private int skipWhitespace(String str, int start) {
        for (int i = start; i < str.length(); i++) {
            char c = str.charAt(i);
            if (c != ' ' && c != '\t' && c != '\n' && c != '\r') {
                return i;
            }
        }
        return str.length();
    }

    private boolean isValidJsonPointerKey(String key) {
        return key.matches("[a-zA-Z_][a-zA-Z0-9_]*");
    }

    private String escapeForBracket(String key) {
        return key.replace("\\", "\\\\").replace("'", "\\'");
    }

    private String cleanErrorMessage(String message) {
        if (message == null) {
            return "JSON parse error";
        }
        Pattern linePattern = Pattern.compile("\\s*at?\\s*line\\s*[\\d:,\\s]+.*$", Pattern.CASE_INSENSITIVE);
        return linePattern.matcher(message).replaceFirst("").trim();
    }

    private String formatValue(Object value, int depth, String indent, boolean sortKeys) {
        if (value instanceof JSONObject obj) {
            return formatObject(obj, depth, indent, sortKeys);
        } else if (value instanceof JSONArray arr) {
            return formatArray(arr, depth, indent, sortKeys);
        } else {
            return formatPrimitive(value);
        }
    }

    private String formatObject(JSONObject obj, int depth, String indent, boolean sortKeys) {
        if (obj.isEmpty()) {
            return "{}";
        }

        String currentIndent = indent.isEmpty() ? "" : indent.repeat(depth + 1);
        String closingIndent = indent.isEmpty() ? "" : indent.repeat(depth);
        String separator = indent.isEmpty() ? "," : ",\n" + currentIndent;

        StringBuilder sb = new StringBuilder();
        sb.append("{");
        if (!indent.isEmpty()) {
            sb.append("\n").append(currentIndent);
        }

        List<Entry<String, Object>> entries = new ArrayList<>(obj.entrySet());
        if (sortKeys) {
            entries.sort(Entry.comparingByKey());
        }

        boolean first = true;
        for (Entry<String, Object> entry : entries) {
            if (!first) {
                sb.append(separator);
            }
            first = false;

            sb.append(escapeString(entry.getKey()));
            sb.append(":");
            if (!indent.isEmpty()) {
                sb.append(" ");
            }
            sb.append(formatValue(entry.getValue(), depth + 1, indent, sortKeys));
        }

        if (!indent.isEmpty()) {
            sb.append("\n").append(closingIndent);
        }
        sb.append("}");

        return sb.toString();
    }

    private String formatArray(JSONArray arr, int depth, String indent, boolean sortKeys) {
        if (arr.isEmpty()) {
            return "[]";
        }

        String currentIndent = indent.isEmpty() ? "" : indent.repeat(depth + 1);
        String closingIndent = indent.isEmpty() ? "" : indent.repeat(depth);
        String separator = indent.isEmpty() ? "," : ",\n" + currentIndent;

        StringBuilder sb = new StringBuilder();
        sb.append("[");
        if (!indent.isEmpty()) {
            sb.append("\n").append(currentIndent);
        }

        boolean first = true;
        for (int i = 0; i < arr.size(); i++) {
            if (!first) {
                sb.append(separator);
            }
            first = false;
            sb.append(formatValue(arr.get(i), depth + 1, indent, sortKeys));
        }

        if (!indent.isEmpty()) {
            sb.append("\n").append(closingIndent);
        }
        sb.append("]");

        return sb.toString();
    }

    private String formatPrimitive(Object value) {
        if (value == null || value instanceof JSONNull) {
            return "null";
        }
        if (value instanceof String str) {
            return escapeString(str);
        }
        if (value instanceof Boolean || value instanceof Number) {
            return value.toString();
        }
        return escapeString(value.toString());
    }

    private String escapeString(String str) {
        StringBuilder sb = new StringBuilder();
        sb.append('"');
        for (char c : str.toCharArray()) {
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    private void traverseAndSearch(Object value, String currentPath, JsonSearchRequest request, List<String> paths) {
        String query = request.query();
        JsonSearchRequest.SearchTarget target = request.target();
        JsonSearchRequest.MatchMode matchMode = request.matchMode();
        boolean caseSensitive = request.caseSensitive();

        if (value instanceof JSONObject obj) {
            for (Entry<String, Object> entry : obj.entrySet()) {
                String key = entry.getKey();
                String childPath = buildChildPath(currentPath, key);

                if (target == JsonSearchRequest.SearchTarget.KEY && matches(key, query, matchMode, caseSensitive)) {
                    if (!paths.contains(childPath)) {
                        paths.add(childPath);
                    }
                }

                traverseAndSearch(entry.getValue(), childPath, request, paths);
            }
        } else if (value instanceof JSONArray arr) {
            for (int i = 0; i < arr.size(); i++) {
                String childPath = currentPath + "[" + i + "]";
                Object element = arr.get(i);

                if (target == JsonSearchRequest.SearchTarget.VALUE && element instanceof String str) {
                    if (matches(str, query, matchMode, caseSensitive)) {
                        if (!paths.contains(childPath)) {
                            paths.add(childPath);
                        }
                    }
                } else if (target == JsonSearchRequest.SearchTarget.VALUE && element != null
                        && !(element instanceof JSONObject) && !(element instanceof JSONArray)) {
                    if (matches(element.toString(), query, matchMode, caseSensitive)) {
                        if (!paths.contains(childPath)) {
                            paths.add(childPath);
                        }
                    }
                }

                traverseAndSearch(element, childPath, request, paths);
            }
        } else if (target == JsonSearchRequest.SearchTarget.VALUE && value instanceof String str) {
            if (matches(str, query, matchMode, caseSensitive)) {
                if (!paths.contains(currentPath)) {
                    paths.add(currentPath);
                }
            }
        } else if (target == JsonSearchRequest.SearchTarget.VALUE && value != null) {
            if (matches(value.toString(), query, matchMode, caseSensitive)) {
                if (!paths.contains(currentPath)) {
                    paths.add(currentPath);
                }
            }
        }
    }

    private String buildChildPath(String parentPath, String key) {
        if (isValidJsonPointerKey(key)) {
            return parentPath + "." + key;
        }
        return parentPath + "['" + escapeForBracket(key) + "']";
    }

    private boolean matches(String text, String query, JsonSearchRequest.MatchMode matchMode, boolean caseSensitive) {
        String t = caseSensitive ? text : text.toLowerCase();
        String q = caseSensitive ? query : query.toLowerCase();

        return switch (matchMode) {
            case EXACT -> t.equals(q);
            case SUBSTRING -> t.contains(q);
        };
    }
}
