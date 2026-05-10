package com.devtools.regex;

import org.springframework.stereotype.Service;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Service
public class RegexToolService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_PATTERN = "INVALID_PATTERN";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_PATTERN_TOO_LARGE = "PATTERN_TOO_LARGE";
    private static final String ERROR_CODE_MATCH_TIMEOUT = "MATCH_TIMEOUT";
    private static final String ERROR_CODE_TOO_MANY_MATCHES = "TOO_MANY_MATCHES";
    private static final String ERROR_CODE_TOO_MANY_GROUPS = "TOO_MANY_GROUPS";
    private static final String ERROR_CODE_MATCH_INTERRUPTED = "MATCH_INTERRUPTED";

    // 护栏与并发假设：使用守护线程池执行匹配，Future.get(timeout)控制超时
    // 注意：JDK Matcher 不响应线程中断，超时后任务线程可能继续运行
    // 索引基准选择：所有偏移使用UTF-16代码单元索引（与java.lang.String一致）
    private final ExecutorService executorService = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r);
        t.setDaemon(true);
        return t;
    });

    public CompiledPatternResult compile(String pattern, int flags) {
        return compile(pattern, flags, GuardrailConfig.defaultConfig());
    }

    public CompiledPatternResult compile(String pattern, int flags, GuardrailConfig config) {
        if (pattern == null) {
            throw new RegexToolException(ERROR_CODE_NULL_INPUT, "Pattern cannot be null", null);
        }
        if (pattern.length() > config.maxPatternLength()) {
            throw new RegexToolException(
                ERROR_CODE_PATTERN_TOO_LARGE,
                "Pattern length " + pattern.length() + " exceeds maximum " + config.maxPatternLength(),
                pattern
            );
        }
        try {
            Pattern compiled = Pattern.compile(pattern, flags);
            int groupCount = compiled.matcher("").groupCount();
            if (groupCount > config.maxCaptureGroups()) {
                throw new RegexToolException(
                    ERROR_CODE_TOO_MANY_GROUPS,
                    "Capture group count " + groupCount + " exceeds maximum " + config.maxCaptureGroups(),
                    pattern
                );
            }
            return new CompiledPatternResult(compiled, pattern, flags, groupCount);
        } catch (PatternSyntaxException e) {
            throw new RegexToolException(
                ERROR_CODE_INVALID_PATTERN,
                "Invalid pattern: " + e.getMessage(),
                pattern,
                e.getIndex(),
                e
            );
        } catch (RegexToolException e) {
            throw e;
        } catch (Exception e) {
            throw new RegexToolException(
                ERROR_CODE_INVALID_PATTERN,
                "Failed to compile pattern: " + e.getMessage(),
                pattern,
                e
            );
        }
    }

    public boolean test(String input, String pattern) {
        return test(input, pattern, 0, GuardrailConfig.defaultConfig());
    }

    public boolean test(String input, String pattern, int flags) {
        return test(input, pattern, flags, GuardrailConfig.defaultConfig());
    }

    public boolean test(String input, String pattern, int flags, GuardrailConfig config) {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input(input)
                .pattern(pattern)
                .flags(flags)
                .guardrailConfig(config)
                .matchMode(MatchMode.FIND)
                .build();
        return match(request).matched();
    }

    public RegexMatchResult match(RegexMatchRequest request) {
        if (request == null) {
            throw new RegexToolException(ERROR_CODE_NULL_INPUT, "Request cannot be null", null);
        }

        String input = request.input();
        String patternStr = request.pattern();
        Pattern compiledPattern = request.compiledPattern();
        Integer flags = request.flags() != null ? request.flags() : 0;
        MatchMode matchMode = request.matchMode() != null ? request.matchMode() : MatchMode.FIND;
        GuardrailConfig config = request.guardrailConfig() != null ? request.guardrailConfig() : GuardrailConfig.defaultConfig();
        boolean includeLineCol = request.includeLineCol() != null ? request.includeLineCol() : false;
        boolean normalizeNewlines = request.normalizeNewlines() != null ? request.normalizeNewlines() : false;
        Integer maxMatches = request.maxMatches() != null ? request.maxMatches() : config.maxMatches();

        if (input == null) {
            throw new RegexToolException(ERROR_CODE_NULL_INPUT, "Input cannot be null", patternStr);
        }
        if (patternStr == null && compiledPattern == null) {
            throw new RegexToolException(ERROR_CODE_NULL_INPUT, "Pattern or compiledPattern must be provided", null);
        }

        if (input.length() > config.maxInputLength()) {
            throw new RegexToolException(
                ERROR_CODE_INPUT_TOO_LARGE,
                "Input length " + input.length() + " exceeds maximum " + config.maxInputLength(),
                patternStr
            );
        }

        if (normalizeNewlines) {
            input = input.replace("\r\n", "\n").replace('\r', '\n');
        }

        Pattern pattern;
        String actualPatternStr;
        int actualFlags;

        if (compiledPattern != null) {
            pattern = compiledPattern;
            actualPatternStr = patternStr != null ? patternStr : pattern.pattern();
            actualFlags = pattern.flags();
        } else {
            if (patternStr.length() > config.maxPatternLength()) {
                throw new RegexToolException(
                    ERROR_CODE_PATTERN_TOO_LARGE,
                    "Pattern length " + patternStr.length() + " exceeds maximum " + config.maxPatternLength(),
                    patternStr
                );
            }
            CompiledPatternResult compiled = compile(patternStr, flags, config);
            pattern = compiled.compiledPattern();
            actualPatternStr = compiled.pattern();
            actualFlags = compiled.flags();
        }

        String finalInput = input;
        Pattern finalPattern = pattern;
        String finalPatternStr = actualPatternStr;
        int finalMaxMatches = maxMatches;
        MatchMode finalMatchMode = matchMode;
        boolean finalIncludeLineCol = includeLineCol;
        GuardrailConfig finalConfig = config;

        Callable<RegexMatchResult> task = () -> {
            List<MatchResultInfo> matches = new ArrayList<>();
            List<HighlightSpan> highlightSpans = new ArrayList<>();

            if (finalMatchMode == MatchMode.PER_LINE) {
                String[] lines = finalInput.split("\n", -1);
                int lineStartOffset = 0;
                int matchIndex = 0;
                for (int lineIdx = 0; lineIdx < lines.length; lineIdx++) {
                    String line = lines[lineIdx];
                    Matcher m = finalPattern.matcher(line);
                    while (m.find()) {
                        if (matchIndex >= finalMaxMatches) {
                            break;
                        }
                        int start = lineStartOffset + m.start();
                        int end = lineStartOffset + m.end();
                        MatchResultInfo info = buildMatchInfo(
                            matchIndex, start, end, finalInput, m, finalPattern, finalIncludeLineCol
                        );
                        matches.add(info);
                        highlightSpans.add(new HighlightSpan(matchIndex, start, end));
                        matchIndex++;
                    }
                    lineStartOffset += line.length() + 1;
                }
            } else {
                Matcher m = finalPattern.matcher(finalInput);
                int matchIndex = 0;
                if (finalMatchMode == MatchMode.MATCHES) {
                    if (m.matches() && matchIndex < finalMaxMatches) {
                        MatchResultInfo info = buildMatchInfo(
                            matchIndex, m.start(), m.end(), finalInput, m, finalPattern, finalIncludeLineCol
                        );
                        matches.add(info);
                        highlightSpans.add(new HighlightSpan(matchIndex, m.start(), m.end()));
                        matchIndex++;
                    }
                } else if (finalMatchMode == MatchMode.LOOKING_AT) {
                    if (m.lookingAt() && matchIndex < finalMaxMatches) {
                        MatchResultInfo info = buildMatchInfo(
                            matchIndex, m.start(), m.end(), finalInput, m, finalPattern, finalIncludeLineCol
                        );
                        matches.add(info);
                        highlightSpans.add(new HighlightSpan(matchIndex, m.start(), m.end()));
                        matchIndex++;
                    }
                } else {
                    while (m.find()) {
                        if (matchIndex >= finalMaxMatches) {
                            throw new RegexToolException(
                                ERROR_CODE_TOO_MANY_MATCHES,
                                "Match count exceeds maximum " + finalMaxMatches,
                                finalPatternStr
                            );
                        }
                        MatchResultInfo info = buildMatchInfo(
                            matchIndex, m.start(), m.end(), finalInput, m, finalPattern, finalIncludeLineCol
                        );
                        matches.add(info);
                        highlightSpans.add(new HighlightSpan(matchIndex, m.start(), m.end()));
                        matchIndex++;
                    }
                }
            }

            return new RegexMatchResult(
                !matches.isEmpty(),
                matches.size(),
                finalPatternStr,
                actualFlags,
                Collections.unmodifiableList(matches),
                Collections.unmodifiableList(highlightSpans)
            );
        };

        Future<RegexMatchResult> future = executorService.submit(task);
        try {
            return future.get(config.timeoutMs(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new RegexToolException(
                ERROR_CODE_MATCH_TIMEOUT,
                "Match timed out after " + config.timeoutMs() + "ms",
                actualPatternStr,
                e
            );
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new RegexToolException(
                ERROR_CODE_MATCH_INTERRUPTED,
                "Match interrupted",
                actualPatternStr,
                e
            );
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RegexToolException rte) {
                throw rte;
            }
            throw new RegexToolException(
                ERROR_CODE_INVALID_PATTERN,
                "Match execution failed: " + e.getMessage(),
                actualPatternStr,
                e
            );
        }
    }

    public BatchRegexMatchResult batchMatch(BatchRegexMatchRequest batchRequest) {
        if (batchRequest == null || batchRequest.items() == null) {
            throw new RegexToolException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null", null);
        }

        List<BatchRegexMatchResult.BatchResultItem> items = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < batchRequest.items().size(); i++) {
            RegexMatchRequest req = batchRequest.items().get(i);
            try {
                RegexMatchResult result = match(req);
                items.add(new BatchRegexMatchResult.BatchResultItem(i, true, result, null, null));
                successCount++;
            } catch (RegexToolException e) {
                items.add(new BatchRegexMatchResult.BatchResultItem(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (batchRequest.failFast()) {
                    break;
                }
            }
        }

        return new BatchRegexMatchResult(
            failureCount == 0,
            batchRequest.items().size(),
            successCount,
            failureCount,
            Collections.unmodifiableList(items)
        );
    }

    private MatchResultInfo buildMatchInfo(
        int index,
        int start,
        int end,
        String input,
        Matcher matcher,
        Pattern pattern,
        boolean includeLineCol
    ) {
        List<CaptureGroupInfo> captureGroups = new ArrayList<>();
        Map<String, CaptureGroupInfo> namedGroupsMap = new LinkedHashMap<>();

        int groupCount = matcher.groupCount();
        Map<String, Integer> namedGroupIndices = extractNamedGroups(pattern);

        for (int g = 0; g <= groupCount; g++) {
            int gStart = matcher.start(g);
            int gEnd = matcher.end(g);
            String gValue = matcher.group(g);
            String gName = null;

            for (Map.Entry<String, Integer> entry : namedGroupIndices.entrySet()) {
                if (entry.getValue() == g) {
                    gName = entry.getKey();
                    break;
                }
            }

            CaptureGroupInfo info = new CaptureGroupInfo(g, gName, gStart, gEnd, gValue);
            captureGroups.add(info);
            if (gName != null) {
                namedGroupsMap.put(gName, info);
            }
        }

        LineColInfo startLineCol = null;
        LineColInfo endLineCol = null;
        if (includeLineCol) {
            startLineCol = computeLineCol(input, start);
            endLineCol = computeLineCol(input, end);
        }

        return new MatchResultInfo(
            index,
            start,
            end,
            input.substring(start, end),
            Collections.unmodifiableList(captureGroups),
            Collections.unmodifiableMap(namedGroupsMap),
            startLineCol,
            endLineCol
        );
    }

    @SuppressWarnings("unchecked")
    private Map<String, Integer> extractNamedGroups(Pattern pattern) {
        try {
            Field namedGroupsField = Pattern.class.getDeclaredField("namedGroups");
            namedGroupsField.setAccessible(true);
            Object value = namedGroupsField.get(pattern);
            if (value instanceof Map<?, ?> map) {
                Map<String, Integer> result = new HashMap<>();
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    if (entry.getKey() instanceof String key && entry.getValue() instanceof Integer val) {
                        result.put(key, val);
                    }
                }
                return result;
            }
        } catch (Exception ignored) {
        }
        return Collections.emptyMap();
    }

    private LineColInfo computeLineCol(String input, int offset) {
        int line = 1;
        int col = 1;
        for (int i = 0; i < offset && i < input.length(); i++) {
            if (input.charAt(i) == '\n') {
                line++;
                col = 1;
            } else if (input.charAt(i) == '\r') {
                if (i + 1 < offset && input.charAt(i + 1) == '\n') {
                    i++;
                }
                line++;
                col = 1;
            } else {
                col++;
            }
        }
        return new LineColInfo(line, col);
    }
}
