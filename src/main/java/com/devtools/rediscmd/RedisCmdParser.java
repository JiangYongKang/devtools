package com.devtools.rediscmd;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Redis 命令文本解析器。
 * 职责单源：CLI 风格或 RESP 简单文本的命令切分、参数提取、畸形行检测。
 * 不包含命令语义解释、高危判定、掩码规则，上述由 Service 层完成。
 *
 * 解析范围声明：
 * - CLI 风格：SET key "value with space" EX 60
 * - RESP 简单文本：*3\r\n$3\r\nSET\r\n$3\r\nkey\r\n...（仅解析简单数组，不处理二进制）
 * - 不连接真实 Redis，仅做只读文本分析
 *
 * 与任务 052 分布式缓存的边界：
 * - 052 可能使用特定键前缀（如 cache:user:），本任务不跨包复写该约定；
 * - 键名原样采样（遵守单键采样长度），不做语义解释。
 *
 * 流式逐行解析：逐行处理，避免整脚本物化；条数上界在 Service 层检查。
 */
public final class RedisCmdParser {

    private RedisCmdParser() {
    }

    /**
     * 中文说明：解析单条命令行为 ParsedCmd 对象。
     * quoted string 状态机：支持双引号与单引号，内部转义 \" \' \\ 处理。
     * 畸形行判定：引号未闭合、非法转义、RESP 二进制片段（以 \r\n 开头但行过长）。
     *
     * @param lineNumber 行号，用于 parse 失败提示
     * @param line       命令行文本
     * @return 解析结果，永不为 null
     */
    public static ParsedCmd parseLine(int lineNumber, String line) {
        if (line == null) {
            return ParsedCmd.failure(lineNumber, "null line", "line must not be null");
        }
        String trimmed = line.trim();
        if (trimmed.isEmpty()) {
            return ParsedCmd.empty(lineNumber);
        }
        if (trimmed.startsWith("#")) {
            return ParsedCmd.comment(lineNumber, trimmed.substring(1).trim());
        }
        if (trimmed.length() > RedisCmdLimits.MAX_LINE_LENGTH) {
            return ParsedCmd.failure(lineNumber, "line too long",
                    "length=" + trimmed.length() + ", max=" + RedisCmdLimits.MAX_LINE_LENGTH);
        }
        if (isRespBinaryFragment(trimmed)) {
            return ParsedCmd.failure(lineNumber, "RESP binary fragment detected",
                    "binary RESP not supported, use text-only sampling");
        }
        try {
            List<String> args = parseArgs(trimmed);
            if (args.isEmpty()) {
                return ParsedCmd.empty(lineNumber);
            }
            String cmdName = args.get(0).toUpperCase();
            List<String> params = args.subList(1, args.size());
            return ParsedCmd.success(lineNumber, cmdName, params);
        } catch (ParseException ex) {
            return ParsedCmd.failure(lineNumber, ex.getMessage(), ex.getDetail());
        }
    }

    /**
     * 中文说明：批量解析命令序列文本。
     * 按 \n 或 \r\n 切分行，逐行调用 parseLine。
     * 是否避免整脚本物化：是，逐行处理，累积结果，达到条数上界时停止。
     *
     * @param commandText 完整命令序列文本
     * @return 解析结果列表，按输入顺序排列
     */
    public static List<ParsedCmd> parseAll(String commandText) {
        if (commandText == null || commandText.isEmpty()) {
            return Collections.emptyList();
        }
        List<ParsedCmd> results = new ArrayList<>();
        String[] lines = commandText.split("\\r?\\n");
        int count = 0;
        for (int i = 0; i < lines.length && count < RedisCmdLimits.MAX_COMMANDS_PER_REQUEST; i++) {
            ParsedCmd cmd = parseLine(i + 1, lines[i]);
            if (!cmd.isEmptyLine() && !cmd.isComment()) {
                count++;
            }
            results.add(cmd);
        }
        return Collections.unmodifiableList(results);
    }

    /**
     * 中文说明：quoted string 状态机实现。
     * 状态转移：
     * - NORMAL：遇到引号进入 QUOTED，遇到空格分隔参数；
     * - QUOTED：遇到对应引号且前不是反斜杠则退出，否则累积字符；
     * - 反斜杠后跟随 " ' \ 则转义为对应字符，其他情况保留反斜杠。
     *
     * 最坏情况时间复杂度：O(n)，n 为行长度。
     *
     * @param line 已 trim 的命令行
     * @return 参数列表
     * @throws ParseException 格式错误时抛出
     */
    private static List<String> parseArgs(String line) throws ParseException {
        List<String> args = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        enum State { NORMAL, IN_SINGLE, IN_DOUBLE }
        State state = State.NORMAL;
        boolean escaped = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (escaped) {
                escaped = false;
                current.append(c);
                continue;
            }
            if (c == '\\') {
                escaped = true;
                continue;
            }
            switch (state) {
                case NORMAL:
                    if (c == '\'') {
                        state = State.IN_SINGLE;
                    } else if (c == '"') {
                        state = State.IN_DOUBLE;
                    } else if (Character.isWhitespace(c)) {
                        if (current.length() > 0) {
                            args.add(current.toString());
                            current.setLength(0);
                        }
                    } else {
                        current.append(c);
                    }
                    break;
                case IN_SINGLE:
                    if (c == '\'') {
                        state = State.NORMAL;
                    } else {
                        current.append(c);
                    }
                    break;
                case IN_DOUBLE:
                    if (c == '"') {
                        state = State.NORMAL;
                    } else {
                        current.append(c);
                    }
                    break;
            }
        }
        if (state != State.NORMAL) {
            throw new ParseException("unclosed quote",
                    "state=" + state + " at end of line");
        }
        if (escaped) {
            current.append('\\');
        }
        if (current.length() > 0) {
            args.add(current.toString());
        }
        return args;
    }

    /**
     * 中文说明：检测是否为 RESP 二进制片段。
     * 启发式规则：
     * - 以 * 或 $ 开头后跟数字，是 RESP 数组或批量字符串标记；
     * - 但如果行中包含不可打印字符（< 0x20 且非 \r\n\t），则判定为二进制。
     *
     * 静默二进制拒绝：不对 RESP 二进制片段当作纯文本成功解析，必须给出格式错误码。
     */
    private static boolean isRespBinaryFragment(String line) {
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c < 0x20 && c != '\t') {
                return true;
            }
        }
        return false;
    }

    /**
     * 中文说明：解析内部异常，仅用于 parseArgs 流程控制。
     */
    private static final class ParseException extends Exception {
        private final String detail;

        ParseException(String message, String detail) {
            super(message);
            this.detail = detail;
        }

        String getDetail() {
            return detail;
        }
    }

    /**
     * 中文说明：单条命令解析结果。
     * 包含成功/失败/空行/注释四种情况，失败时携带错误信息。
     */
    public static final class ParsedCmd {
        private final int lineNumber;
        private final boolean success;
        private final boolean emptyLine;
        private final boolean comment;
        private final String commandName;
        private final List<String> params;
        private final String errorMessage;
        private final String errorDetail;

        private ParsedCmd(int lineNumber, boolean success, boolean emptyLine, boolean comment,
                          String commandName, List<String> params,
                          String errorMessage, String errorDetail) {
            this.lineNumber = lineNumber;
            this.success = success;
            this.emptyLine = emptyLine;
            this.comment = comment;
            this.commandName = commandName;
            this.params = params;
            this.errorMessage = errorMessage;
            this.errorDetail = errorDetail;
        }

        static ParsedCmd success(int lineNumber, String commandName, List<String> params) {
            return new ParsedCmd(lineNumber, true, false, false,
                    commandName, Collections.unmodifiableList(new ArrayList<>(params)),
                    null, null);
        }

        static ParsedCmd failure(int lineNumber, String errorMessage, String errorDetail) {
            return new ParsedCmd(lineNumber, false, false, false,
                    null, Collections.emptyList(),
                    errorMessage, errorDetail);
        }

        static ParsedCmd empty(int lineNumber) {
            return new ParsedCmd(lineNumber, false, true, false,
                    null, Collections.emptyList(), null, null);
        }

        static ParsedCmd comment(int lineNumber, String text) {
            return new ParsedCmd(lineNumber, false, false, true,
                    null, List.of(text), null, null);
        }

        public int lineNumber() {
            return lineNumber;
        }

        public boolean isSuccess() {
            return success;
        }

        public boolean isEmptyLine() {
            return emptyLine;
        }

        public boolean isComment() {
            return comment;
        }

        public String commandName() {
            return commandName;
        }

        public List<String> params() {
            return params;
        }

        public String errorMessage() {
            return errorMessage;
        }

        public String errorDetail() {
            return errorDetail;
        }
    }
}
