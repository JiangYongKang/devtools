package com.devtools.textdiff;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class TextDiffService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_TOO_MANY_SEGMENTS = "TOO_MANY_SEGMENTS";
    private static final String ERROR_CODE_DIFF_TIMEOUT = "DIFF_TIMEOUT";
    private static final String ERROR_CODE_DIFF_INTERRUPTED = "DIFF_INTERRUPTED";

    private static final int DEFAULT_MAX_TOTAL_LENGTH = 100 * 1024;
    private static final int DEFAULT_MAX_SEGMENTS = 10000;
    private static final long DEFAULT_TIMEOUT_MS = 5000;

    private final ExecutorService executorService = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r);
        t.setDaemon(true);
        return t;
    });

    public DiffResult diff(DiffRequest request) {
        if (request == null) {
            throw new TextDiffException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.leftText() == null) {
            throw new TextDiffException(ERROR_CODE_NULL_INPUT, "leftText cannot be null");
        }
        if (request.rightText() == null) {
            throw new TextDiffException(ERROR_CODE_NULL_INPUT, "rightText cannot be null");
        }

        DiffOptions options = request.options() != null ? request.options() : DiffOptions.defaultOptions();

        int totalLength = request.leftText().length() + request.rightText().length();
        if (totalLength > DEFAULT_MAX_TOTAL_LENGTH) {
            throw new TextDiffException(
                ERROR_CODE_INPUT_TOO_LARGE,
                "Total input length " + totalLength + " exceeds maximum " + DEFAULT_MAX_TOTAL_LENGTH
            );
        }

        String leftText = normalizeText(request.leftText(), options);
        String rightText = normalizeText(request.rightText(), options);

        java.util.concurrent.Callable<DiffResult> task = () -> computeDiff(leftText, rightText, options);

        java.util.concurrent.Future<DiffResult> future = executorService.submit(task);
        try {
            return future.get(DEFAULT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new TextDiffException(
                ERROR_CODE_DIFF_TIMEOUT,
                "Diff timed out after " + DEFAULT_TIMEOUT_MS + "ms",
                e
            );
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new TextDiffException(
                ERROR_CODE_DIFF_INTERRUPTED,
                "Diff interrupted",
                e
            );
        } catch (Exception e) {
            if (e.getCause() instanceof TextDiffException rte) {
                throw rte;
            }
            throw new TextDiffException(
                "DIFF_ERROR",
                "Diff execution failed: " + e.getMessage(),
                e
            );
        }
    }

    private String normalizeText(String text, DiffOptions options) {
        String result = text;
        if (options.normalizeNewlines()) {
            result = result.replace("\r\n", "\n").replace('\r', '\n');
        }
        return result;
    }

    private DiffResult computeDiff(String leftText, String rightText, DiffOptions options) {
        List<Token> leftTokens = tokenize(leftText, options);
        List<Token> rightTokens = tokenize(rightText, options);

        if (leftTokens.isEmpty() && rightTokens.isEmpty()) {
            return new DiffResult(false, 0, 0, 0, Collections.emptyList());
        }

        List<DiffSegment> segments = computeLCSDiff(leftTokens, rightTokens, options);

        if (segments.size() > DEFAULT_MAX_SEGMENTS) {
            throw new TextDiffException(
                ERROR_CODE_TOO_MANY_SEGMENTS,
                "Segment count " + segments.size() + " exceeds maximum " + DEFAULT_MAX_SEGMENTS
            );
        }

        int deleteCount = 0;
        int insertCount = 0;
        for (DiffSegment seg : segments) {
            if (seg.operation() == DiffOperation.DELETE) {
                deleteCount++;
            } else if (seg.operation() == DiffOperation.INSERT) {
                insertCount++;
            }
        }

        return new DiffResult(
            deleteCount > 0 || insertCount > 0,
            segments.size(),
            deleteCount,
            insertCount,
            Collections.unmodifiableList(segments)
        );
    }

    private List<Token> tokenize(String text, DiffOptions options) {
        List<Token> tokens = new ArrayList<>();
        if (text.isEmpty()) {
            return tokens;
        }

        if (options.granularity() == DiffGranularity.LINE) {
            int start = 0;
            for (int i = 0; i < text.length(); i++) {
                if (text.charAt(i) == '\n') {
                    tokens.add(new Token(text.substring(start, i + 1), start, i + 1));
                    start = i + 1;
                }
            }
            if (start < text.length()) {
                tokens.add(new Token(text.substring(start), start, text.length()));
            }
        } else {
            Pattern wordPattern = Pattern.compile("[\\p{L}\\p{N}]+|[\\s]+|[^\\p{L}\\p{N}\\s]+");
            Matcher matcher = wordPattern.matcher(text);
            while (matcher.find()) {
                tokens.add(new Token(matcher.group(), matcher.start(), matcher.end()));
            }
        }

        return tokens;
    }

    private List<DiffSegment> computeLCSDiff(
        List<Token> leftTokens,
        List<Token> rightTokens,
        DiffOptions options
    ) {
        int m = leftTokens.size();
        int n = rightTokens.size();

        int[][] dp = new int[m + 1][n + 1];
        for (int i = 1; i <= m; i++) {
            for (int j = 1; j <= n; j++) {
                if (tokensEqual(leftTokens.get(i - 1), rightTokens.get(j - 1), options)) {
                    dp[i][j] = dp[i - 1][j - 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i - 1][j], dp[i][j - 1]);
                }
            }
        }

        List<DiffOp> ops = new ArrayList<>();
        int i = m, j = n;
        while (i > 0 || j > 0) {
            if (i > 0 && j > 0 && tokensEqual(leftTokens.get(i - 1), rightTokens.get(j - 1), options)) {
                ops.add(new DiffOp(DiffOperation.EQUAL, i - 1, j - 1));
                i--;
                j--;
            } else if (j > 0 && (i == 0 || dp[i][j - 1] >= dp[i - 1][j])) {
                ops.add(new DiffOp(DiffOperation.INSERT, -1, j - 1));
                j--;
            } else {
                ops.add(new DiffOp(DiffOperation.DELETE, i - 1, -1));
                i--;
            }
        }
        Collections.reverse(ops);

        List<DiffSegment> rawSegments = new ArrayList<>();
        for (DiffOp op : ops) {
            if (op.operation == DiffOperation.EQUAL) {
                Token leftToken = leftTokens.get(op.leftIndex);
                Token rightToken = rightTokens.get(op.rightIndex);
                rawSegments.add(new DiffSegment(
                    DiffOperation.EQUAL,
                    rightToken.value,
                    leftToken.start,
                    leftToken.end,
                    rightToken.start,
                    rightToken.end
                ));
            } else if (op.operation == DiffOperation.DELETE) {
                Token token = leftTokens.get(op.leftIndex);
                rawSegments.add(new DiffSegment(
                    DiffOperation.DELETE,
                    token.value,
                    token.start,
                    token.end,
                    0,
                    0
                ));
            } else {
                Token token = rightTokens.get(op.rightIndex);
                rawSegments.add(new DiffSegment(
                    DiffOperation.INSERT,
                    token.value,
                    0,
                    0,
                    token.start,
                    token.end
                ));
            }
        }

        List<DiffSegment> merged = mergeConsecutiveOps(rawSegments);

        int leftCursor = 0;
        int rightCursor = 0;
        List<DiffSegment> result = new ArrayList<>();
        for (DiffSegment seg : merged) {
            DiffSegment adjusted;
            if (seg.operation() == DiffOperation.EQUAL) {
                adjusted = seg;
                leftCursor = seg.leftEndIndex();
                rightCursor = seg.rightEndIndex();
            } else if (seg.operation() == DiffOperation.DELETE) {
                adjusted = new DiffSegment(
                    DiffOperation.DELETE,
                    seg.content(),
                    leftCursor,
                    seg.leftEndIndex(),
                    rightCursor,
                    rightCursor
                );
                leftCursor = seg.leftEndIndex();
            } else {
                adjusted = new DiffSegment(
                    DiffOperation.INSERT,
                    seg.content(),
                    leftCursor,
                    leftCursor,
                    rightCursor,
                    seg.rightEndIndex()
                );
                rightCursor = seg.rightEndIndex();
            }
            result.add(adjusted);
        }

        return result;
    }

    private List<DiffSegment> mergeConsecutiveOps(List<DiffSegment> rawSegments) {
        List<DiffSegment> result = new ArrayList<>();
        if (rawSegments.isEmpty()) {
            return result;
        }

        DiffSegment current = rawSegments.get(0);
        for (int k = 1; k < rawSegments.size(); k++) {
            DiffSegment next = rawSegments.get(k);
            boolean canMerge = (current.operation() == DiffOperation.DELETE
                    || current.operation() == DiffOperation.INSERT)
                    && next.operation() == current.operation();
            if (canMerge) {
                current = new DiffSegment(
                    current.operation(),
                    current.content() + next.content(),
                    current.leftStartIndex(),
                    next.leftEndIndex(),
                    current.rightStartIndex(),
                    next.rightEndIndex()
                );
            } else {
                result.add(current);
                current = next;
            }
        }
        result.add(current);
        return result;
    }

    private boolean tokensEqual(Token a, Token b, DiffOptions options) {
        if (options.ignoreWhitespace()) {
            return a.value.trim().equals(b.value.trim());
        }
        return a.value.equals(b.value);
    }

    private static class Token {
        final String value;
        final int start;
        final int end;

        Token(String value, int start, int end) {
            this.value = value;
            this.start = start;
            this.end = end;
        }
    }

    private static class DiffOp {
        final DiffOperation operation;
        final int leftIndex;
        final int rightIndex;

        DiffOp(DiffOperation operation, int leftIndex, int rightIndex) {
            this.operation = operation;
            this.leftIndex = leftIndex;
            this.rightIndex = rightIndex;
        }
    }
}
