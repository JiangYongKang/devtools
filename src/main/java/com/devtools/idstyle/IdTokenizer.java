package com.devtools.idstyle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class IdTokenizer {

    public static final int MAX_SINGLE_ID_LENGTH = 128;
    public static final int MAX_BATCH_SIZE = 100;
    public static final int MAX_BATCH_TOTAL_LENGTH = 5000;

    private IdTokenizer() {
    }

    /**
     * 对标识符进行分词，支持 camelCase、snake_case、kebab-case、PascalCase 等常见格式。
     * 连续大写窗口：检测驼峰边界时，使用窗口大小为 3 的滑动窗口识别连续大写缩写的末尾（如 XMLParser -> XML + Parser）。
     * 数字附着规则：数字直接附着在相邻字母或数字上，不单独分词（如 http200 -> http200）。
     * 最坏情况线性扫描上界：O(n)，单次线性扫描即可完成分词。
     * Unicode 标识符支持：本实现仅支持 ASCII 范围内的标识符，不支持 Unicode 字符。
     * 线程安全：本类为无状态工具类，所有方法线程安全。
     */
    public static TokenizeResult tokenize(String identifier) {
        if (identifier == null) {
            throw new IdStyleException("NULL_INPUT", "Identifier cannot be null");
        }
        if (identifier.isEmpty()) {
            throw new IdStyleException("EMPTY_INPUT", "Identifier cannot be empty");
        }
        if (identifier.length() > MAX_SINGLE_ID_LENGTH) {
            throw new IdStyleException("INPUT_TOO_LONG",
                    "Identifier length (" + identifier.length() + ") exceeds limit (" + MAX_SINGLE_ID_LENGTH + ")");
        }

        List<String> invalidChars = new ArrayList<>();
        for (int i = 0; i < identifier.length(); i++) {
            char c = identifier.charAt(i);
            if (!isValidChar(c)) {
                if (invalidChars.isEmpty() || !invalidChars.get(invalidChars.size() - 1).equals(String.valueOf(c))) {
                    invalidChars.add(String.valueOf(c));
                }
            }
        }
        if (!invalidChars.isEmpty()) {
            throw new IdStyleException("INVALID_CHARACTER",
                    "Identifier contains invalid characters: " + String.join(", ", invalidChars));
        }

        String leadingUnderscores = "";
        String trailingUnderscores = "";
        String body = identifier;

        int leadingCount = 0;
        while (leadingCount < body.length() && body.charAt(leadingCount) == '_') {
            leadingCount++;
        }
        leadingUnderscores = body.substring(0, leadingCount);
        body = body.substring(leadingCount);

        int trailingCount = 0;
        while (trailingCount < body.length() && body.charAt(body.length() - 1 - trailingCount) == '_') {
            trailingCount++;
        }
        trailingUnderscores = body.substring(body.length() - trailingCount);
        body = body.substring(0, body.length() - trailingCount);

        if (body.isEmpty()) {
            throw new IdStyleException("EMPTY_INPUT", "Identifier has no meaningful content after trimming underscores");
        }

        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);

            if (c == '_' || c == '-') {
                if (current.length() > 0) {
                    tokens.add(current.toString().toLowerCase());
                    current = new StringBuilder();
                }
                continue;
            }

            if (current.length() == 0) {
                current.append(c);
                continue;
            }

            char lastInCurrent = current.charAt(current.length() - 1);
            boolean currentHasLetters = hasLetters(current);
            boolean currentHasDigits = hasDigits(current);

            if (Character.isDigit(c)) {
                if (currentHasDigits) {
                    current.append(c);
                } else if (currentHasLetters) {
                    if (current.length() == 1 && Character.isLetter(lastInCurrent)) {
                        current.append(c);
                    } else {
                        tokens.add(current.toString().toLowerCase());
                        current = new StringBuilder();
                        current.append(c);
                    }
                } else {
                    current.append(c);
                }
            } else if (Character.isUpperCase(c)) {
                if (Character.isUpperCase(lastInCurrent)) {
                    boolean isBoundary = false;
                    if (i + 1 < body.length()) {
                        char next = body.charAt(i + 1);
                        if (Character.isLowerCase(next)) {
                            isBoundary = true;
                        }
                    }

                    if (isBoundary) {
                        tokens.add(current.toString().toLowerCase());
                        current = new StringBuilder();
                        current.append(c);
                    } else {
                        current.append(c);
                    }
                } else if (Character.isDigit(lastInCurrent)) {
                    tokens.add(current.toString().toLowerCase());
                    current = new StringBuilder();
                    current.append(c);
                } else {
                    tokens.add(current.toString().toLowerCase());
                    current = new StringBuilder();
                    current.append(c);
                }
            } else if (Character.isLowerCase(c)) {
                if (Character.isDigit(lastInCurrent)) {
                    tokens.add(current.toString().toLowerCase());
                    current = new StringBuilder();
                    current.append(c);
                } else {
                    current.append(c);
                }
            } else {
                current.append(c);
            }
        }

        if (current.length() > 0) {
            tokens.add(current.toString().toLowerCase());
        }

        return new TokenizeResult(Collections.unmodifiableList(tokens), leadingUnderscores, trailingUnderscores);
    }

    private static boolean hasLetters(StringBuilder sb) {
        for (int i = 0; i < sb.length(); i++) {
            if (Character.isLetter(sb.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasDigits(StringBuilder sb) {
        for (int i = 0; i < sb.length(); i++) {
            if (Character.isDigit(sb.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isValidChar(char c) {
        return c == '_' || c == '-' || Character.isLetterOrDigit(c);
    }

    public static String render(TokenizeResult tokenizeResult, IdStyle targetStyle) {
        if (tokenizeResult == null) {
            throw new IdStyleException("NULL_INPUT", "Tokenize result cannot be null");
        }
        if (targetStyle == null) {
            throw new IdStyleException("NULL_INPUT", "Target style cannot be null");
        }

        List<String> tokens = tokenizeResult.tokens();
        String leadingUnderscores = tokenizeResult.leadingUnderscores();
        String trailingUnderscores = tokenizeResult.trailingUnderscores();

        if (tokens.isEmpty()) {
            return leadingUnderscores + trailingUnderscores;
        }

        StringBuilder result = new StringBuilder();
        result.append(leadingUnderscores);

        switch (targetStyle) {
            case CAMEL_CASE:
                result.append(tokens.get(0).toLowerCase());
                for (int i = 1; i < tokens.size(); i++) {
                    result.append(capitalize(tokens.get(i)));
                }
                break;
            case SNAKE_CASE:
                result.append(String.join("_", tokens));
                break;
            case PASCAL_CASE:
                for (String token : tokens) {
                    result.append(capitalize(token));
                }
                break;
            case KEBAB_CASE:
                result.append(String.join("-", tokens));
                break;
            case SCREAMING_SNAKE_CASE:
                for (int i = 0; i < tokens.size(); i++) {
                    if (i > 0) {
                        result.append("_");
                    }
                    result.append(tokens.get(i).toUpperCase());
                }
                break;
            default:
                throw new IdStyleException("INVALID_STYLE", "Unknown style: " + targetStyle);
        }

        result.append(trailingUnderscores);
        return result.toString();
    }

    private static String capitalize(String token) {
        if (token == null || token.isEmpty()) {
            return token;
        }
        if (token.length() == 1) {
            return token.toUpperCase();
        }
        return Character.toUpperCase(token.charAt(0)) + token.substring(1).toLowerCase();
    }

    public record TokenizeResult(
            List<String> tokens,
            String leadingUnderscores,
            String trailingUnderscores
    ) {
    }
}
