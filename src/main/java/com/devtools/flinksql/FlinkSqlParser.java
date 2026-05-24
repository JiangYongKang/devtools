package com.devtools.flinksql;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Flink SQL 窗口语义解析器。
 * 仅识别 GROUP WINDOW 与 OVER WINDOW 的占位语法，不连接 JobManager 执行真实语义解析。
 * 解析职责仅为文本→窗口骨架/时间属性占位，不包含注释生成/诊断聚合，避免与 Service 职责耦合。
 *
 * 识别策略：
 * - GROUP WINDOW：通过 TUMBLE/HOP/SESSION/CUMULATE 函数名匹配，括号内参数占位提取。
 * - OVER WINDOW：通过 OVER 关键字 + (PARTITION BY/ORDER BY/RANGE/ROWS) 组合识别。
 * - 时间属性：通过 WATERMARK FOR / PROCTIME() / ROWTIME() 关键字占位识别。
 * - 未声明时间属性的窗口在 Service 层产生警告，禁止静默生成看似完整的语义注释。
 *
 * 与任务 018 SQL 排版、189 Spark SQL 的差异：
 * - 018 仅做词法缩进，无窗口语义识别。
 * - 189 仅做 Spark CTE 缩进，不处理 Flink 窗口函数。
 * - 三包禁止跨包复写解析逻辑。
 */
public final class FlinkSqlParser {

    private static final Pattern GROUP_WINDOW_PATTERN = Pattern.compile(
            "\\b(TUMBLE|HOP|SESSION|CUMULATE)\\s*\\(",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern POTENTIAL_WINDOW_PATTERN = Pattern.compile(
            "\\b([A-Z][A-Z0-9_]+)\\s*\\([^)]*INTERVAL\\s+'\\d+'\\s+(SECOND|MINUTE|HOUR|DAY)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern OVER_WINDOW_PATTERN = Pattern.compile(
            "\\bOVER\\s*\\(",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern WATERMARK_PATTERN = Pattern.compile(
            "WATERMARK\\s+FOR\\s+(\\w+)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern PROCTIME_PATTERN = Pattern.compile(
            "\\b(\\w+)\\s+AS\\s+PROCTIME\\(\\)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern WINDOW_PARAMS_PATTERN = Pattern.compile(
            "\\b(TUMBLE|HOP|SESSION|CUMULATE)\\s*\\(([^)]+)\\)",
            Pattern.CASE_INSENSITIVE);

    private FlinkSqlParser() {
    }

    /**
     * 中文说明：解析 SQL 文本为 ParsedResult 对象。
     * 解析阶段仅检查体量上界；窗口注释骨架与时间属性推断由 Service 层完成。
     * GROUP WINDOW 与 OVER WINDOW 识别边界：
     * - GROUP WINDOW：仅识别函数名开头的窗口定义，不支持 TABLE TUMBLE 等变体。
     * - OVER WINDOW：仅识别 OVER ( ... ) 形式，不支持命名窗口引用。
     * 最坏情况字节上界：MAX_SQL_BYTES，超过后拒绝，避免正则回溯导致 OOM。
     *
     * @param sqlId   调用方注入的 SQL 标识
     * @param sqlText Flink SQL 片段文本
     * @return 解析结果，永不为 null
     */
    public static ParsedResult parse(String sqlId, String sqlText) {
        if (sqlText == null || sqlText.isBlank()) {
            throw new FlinkSqlException(
                    FlinkSqlException.ErrorCode.INVALID_FORMAT,
                    "empty sql text",
                    "sqlText must not be empty");
        }
        if (sqlText.getBytes().length > FlinkSqlLimits.MAX_SQL_BYTES) {
            throw new FlinkSqlException(
                    FlinkSqlException.ErrorCode.SIZE_REJECTED,
                    "sql too large",
                    "max=" + FlinkSqlLimits.MAX_SQL_BYTES + ", actual=" + sqlText.getBytes().length);
        }

        List<WindowCandidate> groupWindows = new ArrayList<>();
        List<WindowCandidate> overWindows = new ArrayList<>();
        List<TimeAttributeCandidate> timeAttributes = new ArrayList<>();
        List<WatermarkCandidate> watermarks = new ArrayList<>();

        String[] lines = sqlText.split("\n");

        Matcher groupMatcher = GROUP_WINDOW_PATTERN.matcher(sqlText);
        Set<String> seenPositions = new LinkedHashSet<>();
        while (groupMatcher.find()) {
            String func = groupMatcher.group(1).toUpperCase();
            int start = groupMatcher.start();
            int[] pos = findLineColumn(sqlText, start);
            int end = findMatchingParen(sqlText, groupMatcher.end() - 1);
            int[] endPos = findLineColumn(sqlText, end);
            seenPositions.add(func + ":" + pos[0] + ":" + pos[1]);
            groupWindows.add(new WindowCandidate(
                    func,
                    extractWindowParams(sqlText, groupMatcher.start(), end),
                    pos[0], pos[1],
                    endPos[0], endPos[1]));
        }

        Matcher potentialMatcher = POTENTIAL_WINDOW_PATTERN.matcher(sqlText);
        while (potentialMatcher.find()) {
            String func = potentialMatcher.group(1).toUpperCase();
            int start = potentialMatcher.start();
            int[] pos = findLineColumn(sqlText, start);
            String key = func + ":" + pos[0] + ":" + pos[1];
            if (seenPositions.contains(key)) {
                continue;
            }
            if (FlinkSqlLimits.SUPPORTED_GROUP_WINDOWS.contains(func)) {
                continue;
            }
            int end = findMatchingParen(sqlText, potentialMatcher.end() - 1);
            int[] endPos = findLineColumn(sqlText, end);
            groupWindows.add(new WindowCandidate(
                    func,
                    extractWindowParams(sqlText, potentialMatcher.start(), end),
                    pos[0], pos[1],
                    endPos[0], endPos[1]));
        }

        Matcher overMatcher = OVER_WINDOW_PATTERN.matcher(sqlText);
        while (overMatcher.find()) {
            int start = overMatcher.start();
            int[] pos = findLineColumn(sqlText, start);
            int end = findMatchingParen(sqlText, overMatcher.end() - 1);
            int[] endPos = findLineColumn(sqlText, end);
            overWindows.add(new WindowCandidate(
                    "OVER",
                    null,
                    pos[0], pos[1],
                    endPos[0], endPos[1]));
        }

        Matcher watermarkMatcher = WATERMARK_PATTERN.matcher(sqlText);
        while (watermarkMatcher.find()) {
            String attr = watermarkMatcher.group(1);
            int[] pos = findLineColumn(sqlText, watermarkMatcher.start());
            watermarks.add(new WatermarkCandidate(attr, pos[0], pos[1]));
        }

        Matcher procMatcher = PROCTIME_PATTERN.matcher(sqlText);
        while (procMatcher.find()) {
            String attr = procMatcher.group(1);
            int[] pos = findLineColumn(sqlText, procMatcher.start());
            timeAttributes.add(new TimeAttributeCandidate(attr, "PROC_TIME", pos[0], pos[1]));
        }

        for (WatermarkCandidate wc : watermarks) {
            boolean found = false;
            for (TimeAttributeCandidate tac : timeAttributes) {
                if (tac.attributeName().equals(wc.attributeName())) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                timeAttributes.add(new TimeAttributeCandidate(
                        wc.attributeName(), "EVENT_TIME", wc.line(), wc.column()));
            }
        }

        return new ParsedResult(
                sqlId,
                Collections.unmodifiableList(groupWindows),
                Collections.unmodifiableList(overWindows),
                Collections.unmodifiableList(timeAttributes),
                Collections.unmodifiableList(watermarks),
                sqlText,
                lines.length);
    }

    /**
     * 中文说明：查找匹配的右括号位置。
     * 用于确定窗口函数调用的结束边界，避免正则贪婪匹配跨多个表达式。
     */
    private static int findMatchingParen(String text, int openPos) {
        int depth = 1;
        int i = openPos + 1;
        while (i < text.length() && depth > 0) {
            char c = text.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
            }
            i++;
        }
        return i - 1;
    }

    /**
     * 中文说明：将字节偏移转换为 (line, column) 坐标。
     * line 从 1 开始计数，便于与 SQL 编辑器行号对齐。
     */
    private static int[] findLineColumn(String text, int offset) {
        int line = 1;
        int col = 1;
        for (int i = 0; i < Math.min(offset, text.length()); i++) {
            if (text.charAt(i) == '\n') {
                line++;
                col = 1;
            } else {
                col++;
            }
        }
        return new int[]{line, col};
    }

    /**
     * 中文说明：提取窗口函数参数的原始文本片段。
     * 不做深入语义解析，仅为 Service 层生成注释骨架提供占位数据。
     */
    private static String extractWindowParams(String text, int start, int end) {
        int openParen = text.indexOf('(', start);
        if (openParen >= 0 && openParen < end) {
            return text.substring(openParen + 1, end).trim();
        }
        return "";
    }

    /**
     * 中文说明：解析结果记录。
     * 仅包含原始候选信息，注释与诊断由 Service 层生成。
     */
    public record ParsedResult(
            String sqlId,
            List<WindowCandidate> groupWindows,
            List<WindowCandidate> overWindows,
            List<TimeAttributeCandidate> timeAttributes,
            List<WatermarkCandidate> watermarks,
            String originalText,
            int lineCount) {
    }

    public record WindowCandidate(
            String functionName,
            String paramsText,
            int startLine,
            int startColumn,
            int endLine,
            int endColumn) {
    }

    public record TimeAttributeCandidate(
            String attributeName,
            String attributeType,
            int line,
            int column) {
    }

    public record WatermarkCandidate(
            String attributeName,
            int line,
            int column) {
    }
}
