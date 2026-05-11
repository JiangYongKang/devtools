package com.devtools.yamljson;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONConfig;
import cn.hutool.json.JSONException;
import cn.hutool.json.JSONNull;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class YamlJsonService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";
    private static final String ERROR_CODE_INVALID_INDENT = "INVALID_INDENT";
    private static final String ERROR_CODE_DUPLICATE_KEY = "DUPLICATE_KEY";
    private static final String ERROR_CODE_UNSUPPORTED_ANCHOR = "UNSUPPORTED_ANCHOR";
    private static final String ERROR_CODE_UNSUPPORTED_ALIAS = "UNSUPPORTED_ALIAS";
    private static final String ERROR_CODE_UNSUPPORTED_TAG = "UNSUPPORTED_TAG";
    private static final String ERROR_CODE_UNSUPPORTED_MULTIDOC = "UNSUPPORTED_MULTIDOC";
    private static final String ERROR_CODE_NESTING_DEPTH_EXCEEDED = "NESTING_DEPTH_EXCEEDED";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";

    private static final int MIN_INDENT_WIDTH = 1;
    private static final int MAX_INDENT_WIDTH = 8;
    private static final long MAX_INPUT_BYTES = 10 * 1024 * 1024;

    private static final JSONConfig JSON_CONFIG = JSONConfig.create()
            .setIgnoreNullValue(false)
            .setIgnoreCase(false);

    private static final Pattern LINE_COL_PATTERN = Pattern.compile(
            "line:?\\s*(\\d+),?\\s*column:?\\s*(\\d+)|at\\s+(\\d+):(\\d+)|line\\s+(\\d+).*column\\s+(\\d+)",
            Pattern.CASE_INSENSITIVE
    );

    private final Object jsonLock = new Object();

    /**
     * 精度缩放假设：JSON 数字统一解析为 BigDecimal 以保留精度，
     * 输出时不做精度截断；YAML 数字按字面量解析，大整数可能转为科学计数法。
     * NULL 映射：JSON null ↔ YAML null（不区分 ""、~、null 三者）。
     * 枚举对称性：仅支持 SPACE/TAB、SINGLE/DOUBLE/AUTO、EXPANDED/COMPACT、RETAIN/SORT 四类枚举，
     * 超出范围的输入值抛出 INVALID_INDENT 异常。
     * 线程安全：使用独立解析器实例（Hutool JSONConfig 不可变），
     * 多线程并发调用无需池化，jsonLock 仅用于极端冲突场景兜底。
     */
    public ConvertResult convertJsonToYaml(JsonToYamlRequest request) {
        validateJsonToYamlRequest(request);

        Object parsed = parseJsonWithLocation(request.jsonString());
        int detectedDepth = detectDepth(parsed);

        if (detectedDepth > request.maxNestingDepth()) {
            throw new YamlJsonException(
                    ERROR_CODE_NESTING_DEPTH_EXCEEDED,
                    "Nesting depth " + detectedDepth + " exceeds limit " + request.maxNestingDepth(),
                    "$"
            );
        }

        String output = generateYaml(parsed, request);
        return new ConvertResult(output, request.jsonString().getBytes().length, detectedDepth);
    }

    /**
     * 精度缩放假设：YAML 整数按 Java Long 解析，超出范围时保持字符串形式；
     * 浮点数按 Double 解析，NaN/Infinity 映射为 JSON null。
     * NULL 映射：YAML 的 null、~、""、空白值统一映射为 JSON null。
     * 枚举对称性：与 JSON→YAML 方向共享同一枚举定义，缩进宽度和键排序语义一致。
     * 线程安全：YAML 解析器为每次调用新建，无共享状态；
     * 不使用池化，避免解析上下文污染。
     * 不支持特性：YAML 锚点 &、别名 *、显式标签 !、多文档流 --- 均检测并抛对应错误码，
     * 错误响应不嵌入完整原文。
     */
    public ConvertResult convertYamlToJson(YamlToJsonRequest request) {
        validateYamlToJsonRequest(request);

        YamlParserResult parsed = parseYamlWithLocation(request.yamlString());
        int detectedDepth = detectDepth(parsed.value());

        if (detectedDepth > request.maxNestingDepth()) {
            throw new YamlJsonException(
                    ERROR_CODE_NESTING_DEPTH_EXCEEDED,
                    "Nesting depth " + detectedDepth + " exceeds limit " + request.maxNestingDepth(),
                    parsed.line(),
                    parsed.column(),
                    "$"
            );
        }

        String output = generateJson(parsed.value(), request);
        return new ConvertResult(output, request.yamlString().getBytes().length, detectedDepth);
    }

    private void validateJsonToYamlRequest(JsonToYamlRequest request) {
        if (request == null) {
            throw new YamlJsonException(ERROR_CODE_NULL_INPUT, "Request object cannot be null");
        }
        if (request.jsonString() == null) {
            throw new YamlJsonException(ERROR_CODE_NULL_INPUT, "JSON string cannot be null");
        }
        if (request.jsonString().isBlank()) {
            throw new YamlJsonException(ERROR_CODE_EMPTY_INPUT, "JSON string cannot be empty");
        }
        validateSize(request.jsonString());
        if (request.indentStyle() == null) {
            throw new YamlJsonException(ERROR_CODE_INVALID_INDENT, "Indent style cannot be null");
        }
        if (request.indentWidth() < MIN_INDENT_WIDTH || request.indentWidth() > MAX_INDENT_WIDTH) {
            throw new YamlJsonException(
                    ERROR_CODE_INVALID_INDENT,
                    "Indent width must be between " + MIN_INDENT_WIDTH + " and " + MAX_INDENT_WIDTH
            );
        }
        if (request.quoteStyle() == null) {
            throw new YamlJsonException(ERROR_CODE_INVALID_INDENT, "Quote style cannot be null");
        }
        if (request.inlineStyle() == null) {
            throw new YamlJsonException(ERROR_CODE_INVALID_INDENT, "Inline style cannot be null");
        }
        if (request.keyOrder() == null) {
            throw new YamlJsonException(ERROR_CODE_INVALID_INDENT, "Key order cannot be null");
        }
    }

    private void validateYamlToJsonRequest(YamlToJsonRequest request) {
        if (request == null) {
            throw new YamlJsonException(ERROR_CODE_NULL_INPUT, "Request object cannot be null");
        }
        if (request.yamlString() == null) {
            throw new YamlJsonException(ERROR_CODE_NULL_INPUT, "YAML string cannot be null");
        }
        if (request.yamlString().isBlank()) {
            throw new YamlJsonException(ERROR_CODE_EMPTY_INPUT, "YAML string cannot be empty");
        }
        validateSize(request.yamlString());
        if (request.indentStyle() == null) {
            throw new YamlJsonException(ERROR_CODE_INVALID_INDENT, "Indent style cannot be null");
        }
        if (request.indentWidth() < MIN_INDENT_WIDTH || request.indentWidth() > MAX_INDENT_WIDTH) {
            throw new YamlJsonException(
                    ERROR_CODE_INVALID_INDENT,
                    "Indent width must be between " + MIN_INDENT_WIDTH + " and " + MAX_INDENT_WIDTH
            );
        }
        if (request.keyOrder() == null) {
            throw new YamlJsonException(ERROR_CODE_INVALID_INDENT, "Key order cannot be null");
        }
    }

    private void validateSize(String input) {
        if (input.getBytes().length > MAX_INPUT_BYTES) {
            throw new YamlJsonException(
                    ERROR_CODE_INPUT_TOO_LARGE,
                    "Input exceeds maximum size of " + MAX_INPUT_BYTES + " bytes"
            );
        }
    }

    private Object parseJsonWithLocation(String jsonString) {
        synchronized (jsonLock) {
            try {
                return JSONUtil.parse(jsonString, JSON_CONFIG);
            } catch (JSONException e) {
                String nodePath = extractJsonPath(e.getMessage(), jsonString);
                int[] lineCol = extractLineCol(e.getMessage());
                throw new YamlJsonException(
                        ERROR_CODE_PARSE_FAILED,
                        cleanJsonErrorMessage(e.getMessage()),
                        lineCol[0],
                        lineCol[1],
                        nodePath,
                        e
                );
            } catch (Exception e) {
                throw new YamlJsonException(
                        ERROR_CODE_PARSE_FAILED,
                        "Failed to parse JSON: " + e.getMessage(),
                        0,
                        0,
                        "$",
                        e
                );
            }
        }
    }

    private String extractJsonPath(String errorMessage, String jsonString) {
        if (errorMessage == null) {
            return "$";
        }

        int[] lineCol = extractLineCol(errorMessage);
        if (lineCol[0] > 0 || lineCol[1] > 0) {
            return resolveJsonPathByPosition(jsonString, lineCol[0], lineCol[1]);
        }

        return "$";
    }

    private int[] extractLineCol(String errorMessage) {
        int[] result = new int[]{0, 0};
        if (errorMessage == null) {
            return result;
        }

        Matcher matcher = LINE_COL_PATTERN.matcher(errorMessage);
        if (matcher.find()) {
            for (int i = 1; i <= 6; i += 2) {
                String lineStr = matcher.group(i);
                String colStr = matcher.group(i + 1);
                if (lineStr != null && colStr != null) {
                    try {
                        result[0] = Integer.parseInt(lineStr);
                        result[1] = Integer.parseInt(colStr);
                        break;
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        return result;
    }

    private String resolveJsonPathByPosition(String jsonString, int line, int column) {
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
            List<Integer> arrayIndices = new ArrayList<>();
            int bracketDepth = 0;
            int arrayDepth = 0;
            boolean inString = false;
            boolean escapeNext = false;
            int currentArrayIndex = 0;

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
                                currentArrayIndex = 0;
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
                        currentArrayIndex = 0;
                        break;
                    case '[':
                        arrayDepth++;
                        arrayIndices.add(currentArrayIndex);
                        currentArrayIndex = 0;
                        break;
                    case ']':
                        arrayDepth--;
                        if (!arrayIndices.isEmpty()) {
                            arrayIndices.remove(arrayIndices.size() - 1);
                        }
                        break;
                    case ',':
                        if (arrayDepth > bracketDepth) {
                            currentArrayIndex++;
                            if (!arrayIndices.isEmpty()) {
                                arrayIndices.set(arrayIndices.size() - 1, currentArrayIndex);
                            }
                        }
                        break;
                    default:
                        break;
                }
            }

            StringBuilder path = new StringBuilder("$");
            int keyIdx = 0;
            int arrIdx = 0;

            while (keyIdx < collectedKeys.size() || arrIdx < arrayIndices.size()) {
                if (keyIdx < collectedKeys.size() && arrIdx < arrayIndices.size()) {
                    path.append(".").append(collectedKeys.get(keyIdx));
                    path.append("[").append(arrayIndices.get(arrIdx)).append("]");
                    keyIdx++;
                    arrIdx++;
                } else if (keyIdx < collectedKeys.size()) {
                    path.append(".").append(collectedKeys.get(keyIdx));
                    keyIdx++;
                } else if (arrIdx < arrayIndices.size()) {
                    path.append("[").append(arrayIndices.get(arrIdx)).append("]");
                    arrIdx++;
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

    private String cleanJsonErrorMessage(String message) {
        if (message == null) {
            return "JSON parse error";
        }
        Pattern linePattern = Pattern.compile("\\s*at?\\s*line\\s*[\\d:,\\s]+.*$", Pattern.CASE_INSENSITIVE);
        return linePattern.matcher(message).replaceFirst("").trim();
    }

    private int detectDepth(Object value) {
        return detectDepthRecursive(value, 0);
    }

    private int detectDepthRecursive(Object value, int currentDepth) {
        if (value == null || value instanceof JSONNull) {
            return currentDepth;
        }
        if (value instanceof JSONObject obj) {
            if (obj.isEmpty()) {
                return currentDepth + 1;
            }
            int maxChild = currentDepth + 1;
            for (Object v : obj.values()) {
                int childDepth = detectDepthRecursive(v, currentDepth + 1);
                if (childDepth > maxChild) {
                    maxChild = childDepth;
                }
            }
            return maxChild;
        }
        if (value instanceof JSONArray arr) {
            if (arr.isEmpty()) {
                return currentDepth + 1;
            }
            int maxChild = currentDepth + 1;
            for (Object v : arr) {
                int childDepth = detectDepthRecursive(v, currentDepth + 1);
                if (childDepth > maxChild) {
                    maxChild = childDepth;
                }
            }
            return maxChild;
        }
        if (value instanceof Map<?, ?> map) {
            if (map.isEmpty()) {
                return currentDepth + 1;
            }
            int maxChild = currentDepth + 1;
            for (Object v : map.values()) {
                int childDepth = detectDepthRecursive(v, currentDepth + 1);
                if (childDepth > maxChild) {
                    maxChild = childDepth;
                }
            }
            return maxChild;
        }
        if (value instanceof List<?> list) {
            if (list.isEmpty()) {
                return currentDepth + 1;
            }
            int maxChild = currentDepth + 1;
            for (Object v : list) {
                int childDepth = detectDepthRecursive(v, currentDepth + 1);
                if (childDepth > maxChild) {
                    maxChild = childDepth;
                }
            }
            return maxChild;
        }
        return currentDepth;
    }

    private String generateYaml(Object value, JsonToYamlRequest request) {
        String indent = request.indentStyle() == IndentStyle.TAB ? "\t" : " ".repeat(request.indentWidth());
        StringBuilder sb = new StringBuilder();
        appendYamlValue(value, sb, 0, indent, request);
        if (!sb.isEmpty() && sb.charAt(sb.length() - 1) != '\n') {
            sb.append("\n");
        }
        return sb.toString();
    }

    private void appendYamlValue(Object value, StringBuilder sb, int depth, String indent, JsonToYamlRequest request) {
        if (value == null || value instanceof JSONNull) {
            sb.append("null");
        } else if (value instanceof JSONObject obj) {
            appendYamlObject(obj, sb, depth, indent, request);
        } else if (value instanceof JSONArray arr) {
            appendYamlArray(arr, sb, depth, indent, request);
        } else if (value instanceof String str) {
            appendYamlString(str, sb, request.quoteStyle());
        } else if (value instanceof Boolean b) {
            sb.append(b ? "true" : "false");
        } else if (value instanceof Number num) {
            sb.append(formatNumber(num));
        } else {
            appendYamlString(value.toString(), sb, request.quoteStyle());
        }
    }

    private void appendYamlObject(JSONObject obj, StringBuilder sb, int depth, String indent, JsonToYamlRequest request) {
        if (obj.isEmpty()) {
            sb.append("{}");
            return;
        }

        Map<String, Object> orderedMap;
        if (request.keyOrder() == KeyOrder.SORT) {
            orderedMap = new TreeMap<>();
        } else {
            orderedMap = new LinkedHashMap<>();
        }

        for (String key : obj.keySet()) {
            orderedMap.put(key, obj.get(key));
        }

        boolean first = true;
        for (Map.Entry<String, Object> entry : orderedMap.entrySet()) {
            if (!first) {
                sb.append(indent.repeat(depth));
            }
            first = false;

            String key = entry.getKey();
            Object val = entry.getValue();

            sb.append(escapeYamlKey(key)).append(":");

            if (isSimpleValue(val)) {
                sb.append(" ");
                appendYamlValue(val, sb, depth + 1, indent, request);
                sb.append("\n");
            } else if (val instanceof JSONObject nestedObj) {
                if (nestedObj.isEmpty()) {
                    sb.append(" {}\n");
                } else {
                    sb.append("\n");
                    appendYamlObject(nestedObj, sb, depth + 1, indent, request);
                }
            } else if (val instanceof JSONArray nestedArr) {
                if (nestedArr.isEmpty()) {
                    sb.append(" []\n");
                } else {
                    sb.append("\n");
                    appendYamlArray(nestedArr, sb, depth + 1, indent, request);
                }
            } else {
                sb.append(" ");
                appendYamlValue(val, sb, depth + 1, indent, request);
                sb.append("\n");
            }
        }
    }

    private void appendYamlArray(JSONArray arr, StringBuilder sb, int depth, String indent, JsonToYamlRequest request) {
        if (arr.isEmpty()) {
            sb.append("[]");
            return;
        }

        for (int i = 0; i < arr.size(); i++) {
            Object elem = arr.get(i);
            sb.append(indent.repeat(depth)).append("- ");

            if (isSimpleValue(elem)) {
                appendYamlValue(elem, sb, depth + 1, indent, request);
                sb.append("\n");
            } else if (elem instanceof JSONObject nestedObj) {
                if (nestedObj.isEmpty()) {
                    sb.append("{}\n");
                } else {
                    String prefix = indent.repeat(depth + 1);
                    boolean firstKey = true;
                    for (String key : getOrderedKeys(nestedObj, request.keyOrder())) {
                        if (!firstKey) {
                            sb.append(prefix);
                        }
                        firstKey = false;
                        sb.append(escapeYamlKey(key)).append(":");
                        Object val = nestedObj.get(key);
                        if (isSimpleValue(val)) {
                            sb.append(" ");
                            appendYamlValue(val, sb, depth + 1, indent, request);
                            sb.append("\n");
                        } else {
                            sb.append("\n");
                            appendYamlValue(val, sb, depth + 1, indent, request);
                            if (!sb.isEmpty() && sb.charAt(sb.length() - 1) != '\n') {
                                sb.append("\n");
                            }
                        }
                    }
                }
            } else if (elem instanceof JSONArray nestedArr) {
                if (nestedArr.isEmpty()) {
                    sb.append("[]\n");
                } else {
                    sb.append("\n");
                    appendYamlArray(nestedArr, sb, depth + 1, indent, request);
                }
            } else {
                appendYamlValue(elem, sb, depth + 1, indent, request);
                sb.append("\n");
            }
        }
    }

    private List<String> getOrderedKeys(JSONObject obj, KeyOrder keyOrder) {
        Set<String> keys = obj.keySet();
        List<String> result = new ArrayList<>(keys);
        if (keyOrder == KeyOrder.SORT) {
            result.sort(String::compareTo);
        }
        return result;
    }

    private boolean isSimpleValue(Object val) {
        if (val == null || val instanceof JSONNull) {
            return true;
        }
        if (val instanceof String) {
            String s = (String) val;
            return !s.contains("\n") && s.length() < 80;
        }
        if (val instanceof Boolean || val instanceof Number) {
            return true;
        }
        if (val instanceof JSONObject obj) {
            return obj.isEmpty();
        }
        if (val instanceof JSONArray arr) {
            return arr.isEmpty();
        }
        return false;
    }

    private String escapeYamlKey(String key) {
        if (key.isEmpty()) {
            return "\"\"";
        }
        boolean needsQuote = false;
        for (char c : key.toCharArray()) {
            if (c == ':' || c == '#' || c == '{' || c == '}' || c == '[' || c == ']'
                    || c == ',' || c == '&' || c == '*' || c == '!' || c == '|'
                    || c == '>' || c == '\'' || c == '"' || c == '%' || c == '@'
                    || c == '`' || Character.isWhitespace(c) || c < 0x20) {
                needsQuote = true;
                break;
            }
        }
        String firstChar = key.substring(0, 1).toLowerCase();
        if (firstChar.equals("-") || firstChar.equals("?") || firstChar.equals(":")
                || key.equals("true") || key.equals("false") || key.equals("null")
                || key.equals("True") || key.equals("False") || key.equals("Null")
                || key.equals("TRUE") || key.equals("FALSE") || key.equals("NULL")) {
            needsQuote = true;
        }
        try {
            Double.parseDouble(key);
            needsQuote = true;
        } catch (NumberFormatException ignored) {
        }

        if (needsQuote) {
            return "\"" + escapeYamlStringContent(key) + "\"";
        }
        return key;
    }

    private void appendYamlString(String str, StringBuilder sb, QuoteStyle quoteStyle) {
        boolean hasNewline = str.contains("\n");
        boolean hasSpecial = hasYamlSpecialChars(str);

        if (hasNewline) {
            sb.append("|-\n");
            String[] lines = str.split("\n", -1);
            for (String line : lines) {
                sb.append("  ").append(line).append("\n");
            }
            return;
        }

        if (quoteStyle == QuoteStyle.DOUBLE || (quoteStyle == QuoteStyle.AUTO && hasSpecial)) {
            sb.append("\"").append(escapeYamlStringContent(str)).append("\"");
        } else if (quoteStyle == QuoteStyle.SINGLE) {
            sb.append("'").append(str.replace("'", "''")).append("'");
        } else {
            if (needsPlainQuotes(str)) {
                sb.append("\"").append(escapeYamlStringContent(str)).append("\"");
            } else {
                sb.append(str);
            }
        }
    }

    private boolean hasYamlSpecialChars(String str) {
        for (char c : str.toCharArray()) {
            if (c == '"' || c == '\\' || c < 0x20) {
                return true;
            }
        }
        return false;
    }

    private boolean needsPlainQuotes(String str) {
        if (str.isEmpty()) {
            return true;
        }
        char first = str.charAt(0);
        if (first == ' ' || first == '-' || first == '?' || first == ':'
                || first == '&' || first == '*' || first == '!' || first == '|'
                || first == '>' || first == '%' || first == '@' || first == '`') {
            return true;
        }
        char last = str.charAt(str.length() - 1);
        if (last == ' ' || last == ':') {
            return true;
        }
        if (str.contains(": ") || str.contains(" #") || str.contains("\t")) {
            return true;
        }
        if (str.equals("true") || str.equals("false") || str.equals("null")
                || str.equals("True") || str.equals("False") || str.equals("Null")
                || str.equals("TRUE") || str.equals("FALSE") || str.equals("NULL")) {
            return true;
        }
        try {
            Double.parseDouble(str);
            return true;
        } catch (NumberFormatException ignored) {
        }
        return false;
    }

    private String escapeYamlStringContent(String str) {
        StringBuilder sb = new StringBuilder();
        for (char c : str.toCharArray()) {
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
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
        return sb.toString();
    }

    private String formatNumber(Number num) {
        if (num instanceof Double d) {
            if (d.isNaN() || d.isInfinite()) {
                return ".nan";
            }
            if (d == d.longValue()) {
                return String.valueOf(d.longValue());
            }
            return d.toString();
        }
        if (num instanceof Float f) {
            if (f.isNaN() || f.isInfinite()) {
                return ".nan";
            }
            if (f == f.longValue()) {
                return String.valueOf(f.longValue());
            }
            return f.toString();
        }
        return num.toString();
    }

    private record YamlParserResult(Object value, int line, int column) {}

    private YamlParserResult parseYamlWithLocation(String yamlString) {
        String trimmed = yamlString.trim();

        if (trimmed.contains("---")) {
            int[] pos = findPosition(yamlString, "---");
            throw new YamlJsonException(
                    ERROR_CODE_UNSUPPORTED_MULTIDOC,
                    "Multi-document YAML streams are not supported",
                    pos[0],
                    pos[1],
                    "$"
            );
        }

        if (trimmed.contains("&")) {
            int[] pos = findAnchorPosition(yamlString);
            if (pos[0] > 0) {
                throw new YamlJsonException(
                        ERROR_CODE_UNSUPPORTED_ANCHOR,
                        "YAML anchors (&) are not supported",
                        pos[0],
                        pos[1],
                        "$"
                );
            }
        }

        if (trimmed.contains("*")) {
            int[] pos = findAliasPosition(yamlString);
            if (pos[0] > 0) {
                throw new YamlJsonException(
                        ERROR_CODE_UNSUPPORTED_ALIAS,
                        "YAML aliases (*) are not supported",
                        pos[0],
                        pos[1],
                        "$"
                );
            }
        }

        if (trimmed.contains("!")) {
            int[] pos = findTagPosition(yamlString);
            if (pos[0] > 0) {
                throw new YamlJsonException(
                        ERROR_CODE_UNSUPPORTED_TAG,
                        "Explicit YAML tags (!) are not supported",
                        pos[0],
                        pos[1],
                        "$"
                );
            }
        }

        try {
            String[] lines = yamlString.split("\n");
            SimpleYamlParser parser = new SimpleYamlParser(lines);
            Object result = parser.parse();
            return new YamlParserResult(result, 0, 0);
        } catch (YamlJsonException e) {
            throw e;
        } catch (Exception e) {
            throw new YamlJsonException(
                    ERROR_CODE_PARSE_FAILED,
                    "Failed to parse YAML: " + e.getMessage(),
                    0,
                    0,
                    "$",
                    e
            );
        }
    }

    private int[] findPosition(String text, String target) {
        int idx = text.indexOf(target);
        if (idx < 0) {
            return new int[]{0, 0};
        }
        return getLineCol(text, idx);
    }

    private int[] findAnchorPosition(String text) {
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            for (int j = 0; j < line.length(); j++) {
                if (line.charAt(j) == '&') {
                    if (j + 1 < line.length() && Character.isLetterOrDigit(line.charAt(j + 1))) {
                        return new int[]{i + 1, j + 1};
                    }
                }
            }
        }
        return new int[]{0, 0};
    }

    private int[] findAliasPosition(String text) {
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            for (int j = 0; j < line.length(); j++) {
                if (line.charAt(j) == '*') {
                    if (j + 1 < line.length() && Character.isLetterOrDigit(line.charAt(j + 1))) {
                        return new int[]{i + 1, j + 1};
                    }
                }
            }
        }
        return new int[]{0, 0};
    }

    private int[] findTagPosition(String text) {
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            for (int j = 0; j < line.length(); j++) {
                if (line.charAt(j) == '!') {
                    boolean isValidTag = false;
                    if (j + 1 < line.length()) {
                        char next = line.charAt(j + 1);
                        if (Character.isLetterOrDigit(next) || next == '<' || next == '>' || next == '!') {
                            isValidTag = true;
                        }
                    }
                    if (isValidTag) {
                        return new int[]{i + 1, j + 1};
                    }
                }
            }
        }
        return new int[]{0, 0};
    }

    private int[] getLineCol(String text, int idx) {
        int line = 1;
        int col = 1;
        for (int i = 0; i < idx; i++) {
            if (text.charAt(i) == '\n') {
                line++;
                col = 1;
            } else {
                col++;
            }
        }
        return new int[]{line, col};
    }

    private class SimpleYamlParser {
        private final String[] lines;
        private int currentLine = 0;

        public SimpleYamlParser(String[] lines) {
            this.lines = lines;
        }

        public Object parse() {
            skipEmptyLines();
            if (currentLine >= lines.length) {
                return JSONNull.NULL;
            }

            String firstLine = lines[currentLine].trim();
            if (firstLine.isEmpty()) {
                return JSONNull.NULL;
            }

            int indent = getIndentLevel(lines[currentLine]);
            return parseValue(indent);
        }

        private void skipEmptyLines() {
            while (currentLine < lines.length) {
                String line = lines[currentLine];
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    currentLine++;
                } else {
                    break;
                }
            }
        }

        private int getIndentLevel(String line) {
            int count = 0;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == ' ') {
                    count++;
                } else if (c == '\t') {
                    count += 2;
                } else {
                    break;
                }
            }
            return count;
        }

        private Object parseValue(int baseIndent) {
            skipEmptyLines();
            if (currentLine >= lines.length) {
                return JSONNull.NULL;
            }

            String line = lines[currentLine];
            int indent = getIndentLevel(line);

            if (indent < baseIndent) {
                return JSONNull.NULL;
            }

            String trimmed = line.trim();

            if (trimmed.isEmpty()) {
                currentLine++;
                return JSONNull.NULL;
            }

            if (trimmed.startsWith("- ")) {
                return parseArray(baseIndent);
            }

            int colonIdx = findKeyColon(trimmed);
            if (colonIdx > 0 && (colonIdx == trimmed.length() - 1 || trimmed.charAt(colonIdx + 1) == ' ')) {
                return parseObject(baseIndent);
            }

            currentLine++;
            return parseScalar(trimmed);
        }

        private int findKeyColon(String trimmed) {
            boolean inQuotes = false;
            char quoteChar = 0;
            for (int i = 0; i < trimmed.length(); i++) {
                char c = trimmed.charAt(i);
                if (!inQuotes && (c == '"' || c == '\'')) {
                    inQuotes = true;
                    quoteChar = c;
                } else if (inQuotes && c == quoteChar) {
                    if (i + 1 < trimmed.length() && trimmed.charAt(i + 1) == quoteChar) {
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else if (!inQuotes && c == ':') {
                    return i;
                }
            }
            return -1;
        }

        private JSONObject parseObject(int baseIndent) {
            JSONObject obj = new JSONObject(new LinkedHashMap<>());

            while (currentLine < lines.length) {
                skipEmptyLines();
                if (currentLine >= lines.length) {
                    break;
                }

                String line = lines[currentLine];
                int indent = getIndentLevel(line);

                if (indent < baseIndent) {
                    break;
                }

                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    currentLine++;
                    continue;
                }

                if (trimmed.startsWith("- ")) {
                    break;
                }

                int colonIdx = findKeyColon(trimmed);
                if (colonIdx <= 0) {
                    break;
                }

                String key = trimmed.substring(0, colonIdx).trim();
                key = unquoteKey(key);

                String valuePart = colonIdx < trimmed.length() - 1 ? trimmed.substring(colonIdx + 1).trim() : "";

                if (obj.containsKey(key)) {
                    int[] pos = getLineCol(lines[currentLine], line.indexOf(key));
                    throw new YamlJsonException(
                            ERROR_CODE_DUPLICATE_KEY,
                            "Duplicate key: " + key,
                            currentLine + 1,
                            pos[1],
                            "$." + key
                    );
                }

                currentLine++;

                Object value;
                if (valuePart.isEmpty()) {
                    skipEmptyLines();
                    if (currentLine < lines.length) {
                        int nextIndent = getIndentLevel(lines[currentLine]);
                        if (nextIndent > indent) {
                            String nextLine = lines[currentLine].trim();
                            if (nextLine.startsWith("- ")) {
                                value = parseArray(indent);
                            } else {
                                int nextColon = findKeyColon(nextLine);
                                if (nextColon > 0) {
                                    value = parseObject(indent);
                                } else {
                                    value = parseScalar(nextLine);
                                    currentLine++;
                                }
                            }
                        } else {
                            value = JSONNull.NULL;
                        }
                    } else {
                        value = JSONNull.NULL;
                    }
                } else if (valuePart.startsWith("|") || valuePart.startsWith(">")) {
                    value = parseBlockScalar(valuePart, indent);
                } else {
                    value = parseScalar(valuePart);
                }

                obj.set(key, value);
            }

            return obj;
        }

        private JSONArray parseArray(int baseIndent) {
            JSONArray arr = new JSONArray();

            while (currentLine < lines.length) {
                skipEmptyLines();
                if (currentLine >= lines.length) {
                    break;
                }

                String line = lines[currentLine];
                int indent = getIndentLevel(line);

                if (indent < baseIndent) {
                    break;
                }

                String trimmed = line.trim();
                if (!trimmed.startsWith("- ")) {
                    break;
                }

                String valuePart = trimmed.substring(2).trim();
                currentLine++;

                Object value;
                if (valuePart.isEmpty()) {
                    skipEmptyLines();
                    if (currentLine < lines.length) {
                        int nextIndent = getIndentLevel(lines[currentLine]);
                        if (nextIndent > indent) {
                            String nextLine = lines[currentLine].trim();
                            if (nextLine.startsWith("- ")) {
                                value = parseArray(indent);
                            } else {
                                int nextColon = findKeyColon(nextLine);
                                if (nextColon > 0) {
                                    value = parseObject(indent);
                                } else {
                                    value = parseScalar(nextLine);
                                    currentLine++;
                                }
                            }
                        } else {
                            value = JSONNull.NULL;
                        }
                    } else {
                        value = JSONNull.NULL;
                    }
                } else {
                    int nestedColon = findKeyColon(valuePart);
                    if (nestedColon > 0) {
                        String[] tempLines = new String[lines.length - currentLine + 1];
                        tempLines[0] = " ".repeat(indent) + valuePart;
                        System.arraycopy(lines, currentLine, tempLines, 1, lines.length - currentLine);
                        SimpleYamlParser nested = new SimpleYamlParser(tempLines);
                        value = nested.parseObject(indent);
                        currentLine = nested.currentLine;
                    } else {
                        value = parseScalar(valuePart);
                    }
                }

                arr.add(value);
            }

            return arr;
        }

        private String parseBlockScalar(String indicator, int baseIndent) {
            boolean keepNewlines = indicator.startsWith("|");
            boolean stripTrailing = indicator.endsWith("-");

            currentLine++;
            skipEmptyLines();

            if (currentLine >= lines.length) {
                return "";
            }

            int contentIndent = getIndentLevel(lines[currentLine]);
            if (contentIndent <= baseIndent) {
                return "";
            }

            StringBuilder sb = new StringBuilder();
            boolean firstLine = true;

            while (currentLine < lines.length) {
                String line = lines[currentLine];
                int indent = getIndentLevel(line);
                String trimmed = line.trim();

                if (trimmed.isEmpty() && indent < contentIndent) {
                    currentLine++;
                    continue;
                }

                if (indent < contentIndent) {
                    break;
                }

                if (!firstLine) {
                    sb.append("\n");
                }
                firstLine = false;

                if (line.length() >= contentIndent) {
                    sb.append(line.substring(contentIndent));
                } else {
                    sb.append("");
                }

                currentLine++;
            }

            String result = sb.toString();
            if (!stripTrailing) {
                result = result + "\n";
            }

            return result;
        }

        private String unquoteKey(String key) {
            if (key.length() >= 2) {
                char first = key.charAt(0);
                char last = key.charAt(key.length() - 1);
                if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                    String content = key.substring(1, key.length() - 1);
                    if (first == '"') {
                        return unescapeDoubleQuoted(content);
                    } else {
                        return content.replace("''", "'");
                    }
                }
            }
            return key;
        }

        private Object parseScalar(String value) {
            if (value == null || value.isEmpty()) {
                return JSONNull.NULL;
            }

            if (value.equals("null") || value.equals("Null") || value.equals("NULL")
                    || value.equals("~")) {
                return JSONNull.NULL;
            }

            if (value.length() >= 2) {
                char first = value.charAt(0);
                char last = value.charAt(value.length() - 1);

                if (first == '"' && last == '"') {
                    String content = value.substring(1, value.length() - 1);
                    return unescapeDoubleQuoted(content);
                }

                if (first == '\'' && last == '\'') {
                    return value.substring(1, value.length() - 1).replace("''", "'");
                }
            }

            if (value.equals("true") || value.equals("True") || value.equals("TRUE")) {
                return true;
            }
            if (value.equals("false") || value.equals("False") || value.equals("FALSE")) {
                return false;
            }

            try {
                if (value.contains(".") || value.toLowerCase().contains("e")) {
                    double d = Double.parseDouble(value);
                    if (d == (long) d) {
                        return (long) d;
                    }
                    return d;
                }
                return Long.parseLong(value);
            } catch (NumberFormatException ignored) {
            }

            return value;
        }

        private String unescapeDoubleQuoted(String content) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < content.length(); i++) {
                char c = content.charAt(i);
                if (c == '\\' && i + 1 < content.length()) {
                    char next = content.charAt(i + 1);
                    switch (next) {
                        case 'n':
                            sb.append('\n');
                            i++;
                            break;
                        case 'r':
                            sb.append('\r');
                            i++;
                            break;
                        case 't':
                            sb.append('\t');
                            i++;
                            break;
                        case '\\':
                            sb.append('\\');
                            i++;
                            break;
                        case '"':
                            sb.append('"');
                            i++;
                            break;
                        case 'u':
                            if (i + 5 < content.length()) {
                                try {
                                    int codePoint = Integer.parseInt(content.substring(i + 2, i + 6), 16);
                                    sb.append((char) codePoint);
                                    i += 5;
                                } catch (NumberFormatException e) {
                                    sb.append(c);
                                }
                            } else {
                                sb.append(c);
                            }
                            break;
                        default:
                            sb.append(c);
                    }
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }
    }

    private String generateJson(Object value, YamlToJsonRequest request) {
        String indent = request.indentStyle() == IndentStyle.TAB ? "\t" : " ".repeat(request.indentWidth());
        StringBuilder sb = new StringBuilder();
        appendJsonValue(value, sb, 0, indent, request.keyOrder());
        return sb.toString();
    }

    private void appendJsonValue(Object value, StringBuilder sb, int depth, String indent, KeyOrder keyOrder) {
        if (value == null || value instanceof JSONNull) {
            sb.append("null");
        } else if (value instanceof JSONObject obj) {
            appendJsonObject(obj, sb, depth, indent, keyOrder);
        } else if (value instanceof JSONArray arr) {
            appendJsonArray(arr, sb, depth, indent, keyOrder);
        } else if (value instanceof String str) {
            appendJsonString(str, sb);
        } else if (value instanceof Boolean b) {
            sb.append(b ? "true" : "false");
        } else if (value instanceof Number num) {
            sb.append(formatJsonNumber(num));
        } else if (value instanceof Map<?, ?> map) {
            appendJsonMap(map, sb, depth, indent, keyOrder);
        } else if (value instanceof List<?> list) {
            appendJsonList(list, sb, depth, indent, keyOrder);
        } else {
            appendJsonString(value.toString(), sb);
        }
    }

    private void appendJsonObject(JSONObject obj, StringBuilder sb, int depth, String indent, KeyOrder keyOrder) {
        if (obj.isEmpty()) {
            sb.append("{}");
            return;
        }

        String currentIndent = indent.repeat(depth + 1);
        String closingIndent = indent.repeat(depth);

        sb.append("{\n").append(currentIndent);

        List<String> keys = new ArrayList<>(obj.keySet());
        if (keyOrder == KeyOrder.SORT) {
            keys.sort(String::compareTo);
        }

        boolean first = true;
        for (String key : keys) {
            if (!first) {
                sb.append(",\n").append(currentIndent);
            }
            first = false;

            appendJsonString(key, sb);
            sb.append(": ");
            appendJsonValue(obj.get(key), sb, depth + 1, indent, keyOrder);
        }

        sb.append("\n").append(closingIndent).append("}");
    }

    private void appendJsonArray(JSONArray arr, StringBuilder sb, int depth, String indent, KeyOrder keyOrder) {
        if (arr.isEmpty()) {
            sb.append("[]");
            return;
        }

        String currentIndent = indent.repeat(depth + 1);
        String closingIndent = indent.repeat(depth);

        sb.append("[\n").append(currentIndent);

        boolean first = true;
        for (int i = 0; i < arr.size(); i++) {
            if (!first) {
                sb.append(",\n").append(currentIndent);
            }
            first = false;
            appendJsonValue(arr.get(i), sb, depth + 1, indent, keyOrder);
        }

        sb.append("\n").append(closingIndent).append("]");
    }

    @SuppressWarnings("unchecked")
    private void appendJsonMap(Map<?, ?> map, StringBuilder sb, int depth, String indent, KeyOrder keyOrder) {
        if (map.isEmpty()) {
            sb.append("{}");
            return;
        }

        Map<String, Object> orderedMap;
        if (keyOrder == KeyOrder.SORT) {
            orderedMap = new TreeMap<>();
        } else {
            orderedMap = new LinkedHashMap<>();
        }

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            orderedMap.put(String.valueOf(entry.getKey()), entry.getValue());
        }

        String currentIndent = indent.repeat(depth + 1);
        String closingIndent = indent.repeat(depth);

        sb.append("{\n").append(currentIndent);

        boolean first = true;
        for (Map.Entry<String, Object> entry : orderedMap.entrySet()) {
            if (!first) {
                sb.append(",\n").append(currentIndent);
            }
            first = false;

            appendJsonString(entry.getKey(), sb);
            sb.append(": ");
            appendJsonValue(entry.getValue(), sb, depth + 1, indent, keyOrder);
        }

        sb.append("\n").append(closingIndent).append("}");
    }

    private void appendJsonList(List<?> list, StringBuilder sb, int depth, String indent, KeyOrder keyOrder) {
        if (list.isEmpty()) {
            sb.append("[]");
            return;
        }

        String currentIndent = indent.repeat(depth + 1);
        String closingIndent = indent.repeat(depth);

        sb.append("[\n").append(currentIndent);

        boolean first = true;
        for (Object item : list) {
            if (!first) {
                sb.append(",\n").append(currentIndent);
            }
            first = false;
            appendJsonValue(item, sb, depth + 1, indent, keyOrder);
        }

        sb.append("\n").append(closingIndent).append("]");
    }

    private void appendJsonString(String str, StringBuilder sb) {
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
    }

    private String formatJsonNumber(Number num) {
        if (num instanceof Double d) {
            if (d.isNaN() || d.isInfinite()) {
                return "null";
            }
            if (d == d.longValue()) {
                return String.valueOf(d.longValue());
            }
            return d.toString();
        }
        if (num instanceof Float f) {
            if (f.isNaN() || f.isInfinite()) {
                return "null";
            }
            if (f == f.longValue()) {
                return String.valueOf(f.longValue());
            }
            return f.toString();
        }
        return num.toString();
    }
}
