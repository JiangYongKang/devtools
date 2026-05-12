package com.devtools.jsoncheck;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/**
 * JSON 语法校验核心服务类。
 *
 * <p>提供严格 JSON 语法校验与错误定位能力，面向编辑器粘贴场景。
 *
 * <p>核心设计原则：
 * <ul>
 *   <li>严格模式：拒绝注释与尾逗号，仅接受 RFC 8259 核心子集</li>
 *   <li>确定性：相同输入产生相同定位，便于 IDE 插件与 CI 对齐</li>
 *   <li>有限范围：仅语法层校验，不涉及 schema 或业务语义</li>
 * </ul>
 *
 * <p>JSON 标准切片（RFC 8259）：
 * <ul>
 *   <li>顶层可为对象、数组或值（string/number/true/false/null）</li>
 *   <li>字符串使用双引号，反斜杠转义序列 \b \f \n \r \t \\ \" \/ 及 \u005CuXXXX</li>
 *   <li>拒绝单行/多行注释</li>
 *   <li>拒绝尾逗号</li>
 *   <li>拒绝前导零（除 0 本身或 0.xxx）</li>
 *   <li>编码假设：输入为 UTF-8 解码后的 Java String，BOM 须由调用方处理</li>
 * </ul>
 *
 * <p>线程安全：服务对象无状态，Spring 单例管理下线程安全。
 * <p>解析器复用：无状态迭代式解析器，每次调用独立执行，不跨调用共享状态。
 *
 * @since 1.0
 */
@Service
public class JsonCheckService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INPUT_TOO_LONG = "INPUT_TOO_LONG";
    private static final String ERROR_CODE_DEPTH_EXCEEDED = "DEPTH_EXCEEDED";
    private static final String ERROR_CODE_SYNTAX_ERROR = "SYNTAX_ERROR";
    private static final String ERROR_CODE_UNTERMINATED_STRING = "UNTERMINATED_STRING";
    private static final String ERROR_CODE_INVALID_ESCAPE = "INVALID_ESCAPE";
    private static final String ERROR_CODE_INVALID_NUMBER = "INVALID_NUMBER";
    private static final String ERROR_CODE_TRAILING_COMMA = "TRAILING_COMMA";
    private static final String ERROR_CODE_EXTRA_CONTENT = "EXTRA_CONTENT";

    private static final int DEFAULT_MAX_LENGTH = 512000;
    private static final int DEFAULT_MAX_DEPTH = 100;
    private static final int DEFAULT_SNIPPET_RADIUS = 40;

    private static final String STRUCTURE_OBJECT = "OBJECT";
    private static final String STRUCTURE_ARRAY = "ARRAY";
    private static final String STRUCTURE_PRIMITIVE = "PRIMITIVE";

    /**
     * 校验 JSON 语法。
     *
     * <p>执行顺序：
     * <ol>
     *   <li>校验长度守卫（字符数与深度上界）</li>
     *   <li>单遍迭代式解析</li>
     *   <li>确保整文档完整解析，半截文档返回失败</li>
     *   <li>成功时统计字符数、UTF-8 字节数、嵌套深度、顶层结构类型</li>
     * </ol>
     *
     * <p>错误恢复点：在首个语法错误处立即终止，不尝试继续扫描。
     * <p>流式扫描：单遍从左到右迭代式解析，无回溯。
     * <p>最坏情况时间阶数：O(n)，其中 n 为输入字符数。
     *
     * @param request 校验请求
     * @return 校验成功结果
     * @throws JsonCheckException 校验失败时抛出，含定位信息
     */
    public JsonCheckResult check(JsonCheckRequest request) {
        if (request == null) {
            throw new JsonCheckException(ERROR_CODE_NULL_INPUT, "Request cannot be null", null, null, null, null);
        }

        String jsonText = request.jsonText();
        if (jsonText == null) {
            throw new JsonCheckException(ERROR_CODE_NULL_INPUT, "jsonText cannot be null", null, null, null, null);
        }
        if (jsonText.isEmpty()) {
            throw new JsonCheckException(ERROR_CODE_EMPTY_INPUT, "jsonText cannot be empty", 1, 1, 0L, "");
        }

        int maxLength = request.maxLength() != null ? request.maxLength() : DEFAULT_MAX_LENGTH;
        if (jsonText.length() > maxLength) {
            throw new JsonCheckException(
                    ERROR_CODE_INPUT_TOO_LONG,
                    "Input length (" + jsonText.length() + ") exceeds limit (" + maxLength + ")",
                    null, null, (long) maxLength,
                    buildSnippet(jsonText, maxLength, DEFAULT_SNIPPET_RADIUS)
            );
        }

        int maxDepth = request.maxDepth() != null ? request.maxDepth() : DEFAULT_MAX_DEPTH;
        int snippetRadius = request.snippetRadius() != null ? request.snippetRadius() : DEFAULT_SNIPPET_RADIUS;

        ParseState state = new ParseState(jsonText, maxDepth, snippetRadius);
        return parseDocument(state);
    }

    /**
     * 解析整文档。
     *
     * <p>跳过前导空白，解析顶层值，确保无剩余非空白内容。
     *
     * <p>错误恢复点：前导空白后无有效值即终止。
     * <p>流式扫描：从位置 0 开始，跳过空白，解析值，跳过尾部空白，确认到达结尾。
     * <p>最坏情况时间阶数：O(n)
     */
    private JsonCheckResult parseDocument(ParseState state) {
        skipWhitespace(state);

        if (state.pos >= state.input.length()) {
            throw buildException(state, ERROR_CODE_EMPTY_INPUT, "No JSON value found after whitespace");
        }

        String structureType = parseValue(state);
        int maxDepthReached = state.maxDepthReached;

        skipWhitespace(state);

        if (state.pos < state.input.length()) {
            throw buildException(state, ERROR_CODE_EXTRA_CONTENT, "Unexpected content after JSON value");
        }

        return new JsonCheckResult(
                true,
                state.input.length(),
                state.input.getBytes(StandardCharsets.UTF_8).length,
                maxDepthReached,
                structureType
        );
    }

    /**
     * 解析 JSON 值。
     *
     * <p>根据首字符分发到对应解析器：
     * <ul>
     *   <li>{ → 对象</li>
     *   <li>[ → 数组</li>
     *   <li>" → 字符串</li>
     *   <li>t/f/n → 字面量</li>
     *   <li>-/0-9 → 数字</li>
     * </ul>
     *
     * <p>错误恢复点：首字符不匹配任何值类型即终止。
     * <p>流式扫描：读取首字符后进入对应分支。
     * <p>最坏情况时间阶数：O(k)，k 为该值的字符数。
     *
     * @return 顶层结构类型
     */
    private String parseValue(ParseState state) {
        if (state.pos >= state.input.length()) {
            throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Unexpected end of input");
        }

        char c = state.input.charAt(state.pos);

        if (c == '{') {
            parseObject(state);
            return STRUCTURE_OBJECT;
        } else if (c == '[') {
            parseArray(state);
            return STRUCTURE_ARRAY;
        } else if (c == '"') {
            parseString(state);
            return STRUCTURE_PRIMITIVE;
        } else if (c == 't' || c == 'f' || c == 'n') {
            parseLiteral(state);
            return STRUCTURE_PRIMITIVE;
        } else if (c == '-' || (c >= '0' && c <= '9')) {
            parseNumber(state);
            return STRUCTURE_PRIMITIVE;
        } else {
            throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Unexpected character: '" + c + "'");
        }
    }

    /**
     * 解析 JSON 对象。
     *
     * <p>语法：{ [ string : value ( , string : value )* }
     *
     * <p>错误恢复点：遇到不匹配的语法结构即终止。
     * <p>流式扫描：逐个键值对迭代解析，递归进入值时深度 +1。
     * <p>最坏情况时间阶数：O(k)，k 为对象及其子树字符数。
     */
    private void parseObject(ParseState state) {
        state.depth++;
        if (state.depth > state.maxDepth) {
            throw buildException(state, ERROR_CODE_DEPTH_EXCEEDED, "Nesting depth (" + state.depth + ") exceeds limit (" + state.maxDepth + ")");
        }
        if (state.depth > state.maxDepthReached) {
            state.maxDepthReached = state.depth;
        }

        state.pos++;

        skipWhitespace(state);

        if (state.pos < state.input.length() && state.input.charAt(state.pos) == '}') {
            state.pos++;
            state.depth--;
            return;
        }

        while (state.pos < state.input.length()) {
            skipWhitespace(state);

            if (state.pos >= state.input.length() || state.input.charAt(state.pos) != '"') {
                throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Expected string key in object");
            }

            parseString(state);

            skipWhitespace(state);

            if (state.pos >= state.input.length() || state.input.charAt(state.pos) != ':') {
                throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Expected colon after key");
            }
            state.pos++;

            skipWhitespace(state);

            parseValue(state);

            skipWhitespace(state);

            if (state.pos >= state.input.length()) {
                throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Unexpected end of object");
            }

            char c = state.input.charAt(state.pos);

            if (c == '}') {
                state.pos++;
                state.depth--;
                return;
            } else if (c == ',') {
                state.pos++;

                skipWhitespace(state);

                if (state.pos < state.input.length() && state.input.charAt(state.pos) == '}') {
                    throw buildException(state, ERROR_CODE_TRAILING_COMMA, "Trailing comma in object");
                }
            } else {
                throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Expected comma or closing brace");
            }
        }

        throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Unterminated object");
    }

    /**
     * 解析 JSON 数组。
     *
     * <p>语法：[ [ value ( , value )* ]
     *
     * <p>错误恢复点：遇到不匹配的语法结构即终止。
     * <p>流式扫描：逐个元素迭代解析，递归进入值时深度 +1。
     * <p>最坏情况时间阶数：O(k)，k 为数组及其子树字符数。
     */
    private void parseArray(ParseState state) {
        state.depth++;
        if (state.depth > state.maxDepth) {
            throw buildException(state, ERROR_CODE_DEPTH_EXCEEDED, "Nesting depth (" + state.depth + ") exceeds limit (" + state.maxDepth + ")");
        }
        if (state.depth > state.maxDepthReached) {
            state.maxDepthReached = state.depth;
        }

        state.pos++;

        skipWhitespace(state);

        if (state.pos < state.input.length() && state.input.charAt(state.pos) == ']') {
            state.pos++;
            state.depth--;
            return;
        }

        while (state.pos < state.input.length()) {
            skipWhitespace(state);

            parseValue(state);

            skipWhitespace(state);

            if (state.pos >= state.input.length()) {
                throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Unexpected end of array");
            }

            char c = state.input.charAt(state.pos);

            if (c == ']') {
                state.pos++;
                state.depth--;
                return;
            } else if (c == ',') {
                state.pos++;

                skipWhitespace(state);

                if (state.pos < state.input.length() && state.input.charAt(state.pos) == ']') {
                    throw buildException(state, ERROR_CODE_TRAILING_COMMA, "Trailing comma in array");
                }
            } else {
                throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Expected comma or closing bracket");
            }
        }

        throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Unterminated array");
    }

    /**
     * 解析 JSON 字符串。
     *
     * <p>处理转义序列：\b \f \n \r \t \\ \" \/ \u005CuXXXX
     *
     * <p>错误恢复点：遇到无效转义或未闭合字符串即终止。
     * <p>流式扫描：逐个字符扫描字符串内容。
     * <p>最坏情况时间阶数：O(k)，k 为字符串字符数。
     */
    private void parseString(ParseState state) {
        state.pos++;

        while (state.pos < state.input.length()) {
            char c = state.input.charAt(state.pos);

            if (c == '\\') {
                state.pos++;
                if (state.pos >= state.input.length()) {
                    throw buildException(state, ERROR_CODE_UNTERMINATED_STRING, "Unterminated string");
                }

                char esc = state.input.charAt(state.pos);
                if (esc == 'b' || esc == 'f' || esc == 'n' || esc == 'r' || esc == 't' || esc == '\\' || esc == '"' || esc == '/') {
                    state.pos++;
                } else if (esc == 'u') {
                    state.pos++;
                    for (int i = 0; i < 4; i++) {
                        if (state.pos >= state.input.length()) {
                            throw buildException(state, ERROR_CODE_INVALID_ESCAPE, "Incomplete unicode escape");
                        }
                        char h = state.input.charAt(state.pos);
                        if (!((h >= '0' && h <= '9') || (h >= 'a' && h <= 'f') || (h >= 'A' && h <= 'F'))) {
                            throw buildException(state, ERROR_CODE_INVALID_ESCAPE, "Invalid unicode escape character: '" + h + "'");
                        }
                        state.pos++;
                    }
                } else {
                    throw buildException(state, ERROR_CODE_INVALID_ESCAPE, "Invalid escape sequence: '\\" + esc + "'");
                }
            } else if (c == '"') {
                state.pos++;
                return;
            } else if (c < 0x20) {
                throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Control character in string");
            } else {
                state.pos++;
            }
        }

        throw buildException(state, ERROR_CODE_UNTERMINATED_STRING, "Unterminated string");
    }

    /**
     * 解析 JSON 字面量。
     *
     * <p>支持：true / false / null
     *
     * <p>错误恢复点：字面量拼写不匹配即终止。
     * <p>流式扫描：逐字符匹配关键字。
     * <p>最坏情况时间阶数：O(k)，k 为字面量字符数（最多 5）。
     */
    private void parseLiteral(ParseState state) {
        if (state.pos + 3 < state.input.length()
                && state.input.charAt(state.pos) == 't'
                && state.input.charAt(state.pos + 1) == 'r'
                && state.input.charAt(state.pos + 2) == 'u'
                && state.input.charAt(state.pos + 3) == 'e') {
            state.pos += 4;
        } else if (state.pos + 4 < state.input.length()
                && state.input.charAt(state.pos) == 'f'
                && state.input.charAt(state.pos + 1) == 'a'
                && state.input.charAt(state.pos + 2) == 'l'
                && state.input.charAt(state.pos + 3) == 's'
                && state.input.charAt(state.pos + 4) == 'e') {
            state.pos += 5;
        } else if (state.pos + 3 < state.input.length()
                && state.input.charAt(state.pos) == 'n'
                && state.input.charAt(state.pos + 1) == 'u'
                && state.input.charAt(state.pos + 2) == 'l'
                && state.input.charAt(state.pos + 3) == 'l') {
            state.pos += 4;
        } else {
            throw buildException(state, ERROR_CODE_SYNTAX_ERROR, "Invalid literal");
        }
    }

    /**
     * 解析 JSON 数字。
     *
     * <p>语法：
     * <pre>
     *   number = [ - ] int [ frac ] [ exp ]
     *   int    = 0 / (1-9) (0-9)*
     *   frac   = . (0-9)+
     *   exp    = (e/E) [ + / - ] (0-9)+
     * </pre>
     *
     * <p>错误恢复点：数字格式不匹配即终止。
     * <p>流式扫描：按语法规则逐字符扫描。
     * <p>最坏情况时间阶数：O(k)，k 为数字字符数。
     */
    private void parseNumber(ParseState state) {
        int start = state.pos;

        if (state.pos < state.input.length() && state.input.charAt(state.pos) == '-') {
            state.pos++;
        }

        if (state.pos >= state.input.length()) {
            throw buildException(state, ERROR_CODE_INVALID_NUMBER, "Incomplete number");
        }

        char first = state.input.charAt(state.pos);

        if (first == '0') {
            state.pos++;
            if (state.pos < state.input.length()) {
                char next = state.input.charAt(state.pos);
                if (next >= '0' && next <= '9') {
                    throw buildException(state, ERROR_CODE_INVALID_NUMBER, "Leading zero in number");
                }
            }
        } else if (first >= '1' && first <= '9') {
            do {
                state.pos++;
            } while (state.pos < state.input.length() && state.input.charAt(state.pos) >= '0' && state.input.charAt(state.pos) <= '9');
        } else {
            throw buildException(state, ERROR_CODE_INVALID_NUMBER, "Invalid number");
        }

        if (state.pos < state.input.length() && state.input.charAt(state.pos) == '.') {
            state.pos++;
            if (state.pos >= state.input.length()
                    || state.input.charAt(state.pos) < '0'
                    || state.input.charAt(state.pos) > '9') {
                throw buildException(state, ERROR_CODE_INVALID_NUMBER, "Missing digits after decimal point");
            }
            do {
                state.pos++;
            } while (state.pos < state.input.length() && state.input.charAt(state.pos) >= '0' && state.input.charAt(state.pos) <= '9');
        }

        if (state.pos < state.input.length()
                && (state.input.charAt(state.pos) == 'e' || state.input.charAt(state.pos) == 'E')) {
            state.pos++;

            if (state.pos < state.input.length()
                    && (state.input.charAt(state.pos) == '+' || state.input.charAt(state.pos) == '-')) {
                state.pos++;
            }

            if (state.pos >= state.input.length()
                    || state.input.charAt(state.pos) < '0'
                    || state.input.charAt(state.pos) > '9') {
                throw buildException(state, ERROR_CODE_INVALID_NUMBER, "Missing digits in exponent");
            }

            do {
                state.pos++;
            } while (state.pos < state.input.length() && state.input.charAt(state.pos) >= '0' && state.input.charAt(state.pos) <= '9');
        }

        if (state.pos == start) {
            throw buildException(state, ERROR_CODE_INVALID_NUMBER, "Invalid number");
        }
    }

    /**
     * 跳过空白字符。
     *
     * <p>空白字符：空格、制表符、换行、回车。
     *
     * <p>错误恢复点：不适用。
     * <p>流式扫描：逐个字符跳过。
     * <p>最坏情况时间阶数：O(k)，k 为连续空白字符数。
     */
    private void skipWhitespace(ParseState state) {
        while (state.pos < state.input.length()) {
            char c = state.input.charAt(state.pos);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                state.pos++;
            } else {
                break;
            }
        }
    }

    /**
     * 构造异常，计算行号、列号并构建异常对象。
     *
     * <p>行号、列号 1-based，偏移 0-based。
     * 行分隔符：\n 被视为行结束，\r\n 序列中 \r 被视为当前行。
     * 这与多数 IDE 显示通常一致。
     *
     * <p>错误恢复点：构造异常后由上层决定如何处理。
     * <p>流式扫描：从开头重新计算行号列号。
     * <p>最坏情况时间阶数：O(p)，p 为当前位置之前的字符数。
     */
    private JsonCheckException buildException(ParseState state, String code, String message) {
        int line = 1;
        int col = 1;
        for (int i = 0; i < state.pos; i++) {
            char c = state.input.charAt(i);
            if (c == '\n') {
                line++;
                col = 1;
            } else if (c == '\r') {
                if (!(i + 1 < state.input.length() && state.input.charAt(i + 1) == '\n')) {
                    line++;
                    col = 1;
                }
            } else {
                col++;
            }
        }

        String snippet = buildSnippet(state.input, state.pos, state.snippetRadius);

        return new JsonCheckException(code, message, line, col, (long) state.pos, snippet);
    }

    /**
     * 构建错误上下文片段。
     *
     * <p>以指定位置为中心，向前后各取 radius 字符（不超过字符串边界）。
     *
     * <p>错误恢复点：不适用。
     * <p>流式扫描：不适用。
     * <p>最坏情况时间阶数：O(r)，r 为 radius。
     */
    private String buildSnippet(String input, int pos, int radius) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        int start = Math.max(0, pos - radius);
        int end = Math.min(input.length(), pos + radius);
        return input.substring(start, end);
    }

    public static int getDefaultMaxLength() {
        return DEFAULT_MAX_LENGTH;
    }

    public static int getDefaultMaxDepth() {
        return DEFAULT_MAX_DEPTH;
    }

    public static int getDefaultSnippetRadius() {
        return DEFAULT_SNIPPET_RADIUS;
    }

    /**
     * 解析器内部状态。
     *
     * <p>字段：
     * <ul>
     *   <li>input：输入字符串</li>
     *   <li>pos：当前解析位置（0-based）</li>
     *   <li>depth：当前嵌套深度</li>
     *   <li>maxDepth：最大允许深度</li>
     *   <li>maxDepthReached：实际到达的最大深度</li>
     *   <li>snippetRadius：错误片段截取半径</li>
     * </ul>
     */
    private static class ParseState {
        final String input;
        final int maxDepth;
        final int snippetRadius;
        int pos;
        int depth;
        int maxDepthReached;

        ParseState(String input, int maxDepth, int snippetRadius) {
            this.input = input;
            this.maxDepth = maxDepth;
            this.snippetRadius = snippetRadius;
            this.pos = 0;
            this.depth = 0;
            this.maxDepthReached = 0;
        }
    }
}
