package com.devtools.unicodequery;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;

/**
 * Unicode 查询核心服务。
 * 
 * 契约：
 * - 基于 JDK Character 类的内置 Unicode 数据
 * - 名称索引与查询逻辑单源，HTTP 门面不重复维护
 * 
 * 线程安全与只读缓存假设：
 * - 服务无状态，所有操作只读
 * - 底层数据注册中心缓存为只读结构
 * - 多线程并发调用安全
 */
@Service
public class UnicodeQueryService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_CODEPOINT = "INVALID_CODEPOINT";
    private static final String ERROR_CODE_INVALID_SURROGATE_PAIR = "INVALID_SURROGATE_PAIR";
    private static final String ERROR_CODE_SURROGATE_CODEPOINT = "SURROGATE_CODEPOINT";
    private static final String ERROR_CODE_UNASSIGNED_CODEPOINT = "UNASSIGNED_CODEPOINT";
    private static final String ERROR_CODE_EMPTY_STRING = "EMPTY_STRING";
    private static final String ERROR_CODE_NAME_FRAGMENT_TOO_LONG = "NAME_FRAGMENT_TOO_LONG";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_BATCH_PRODUCT_EXCEEDED = "BATCH_PRODUCT_EXCEEDED";
    private static final String ERROR_CODE_MAX_RESULTS_INVALID = "MAX_RESULTS_INVALID";
    private static final String ERROR_CODE_INVALID_QUERY_TYPE = "INVALID_QUERY_TYPE";
    private static final String ERROR_CODE_HIGH_SURROGATE_EXPECTED = "HIGH_SURROGATE_EXPECTED";
    private static final String ERROR_CODE_LOW_SURROGATE_EXPECTED = "LOW_SURROGATE_EXPECTED";

    private static final int MAX_BATCH_SIZE = 100;
    private static final int MAX_NAME_FRAGMENT_LENGTH = 200;
    private static final int MAX_STRING_LENGTH = 1000;
    private static final int MAX_BATCH_CHAR_PRODUCT = 5000;
    private static final int MAX_RESULTS_LIMIT = 500;
    private static final int DEFAULT_MAX_RESULTS = 50;
    private static final int MIN_MAX_RESULTS = 1;

    /**
     * 按码点查询 Unicode 信息。
     * 非法输入短路策略：码点无效或为代理区直接抛出异常
     * 最坏情况复杂度：O(1)
     * 
     * 契约：
     * - 非法码点返回 INVALID_CODEPOINT
     * - 代理区码点返回 SURROGATE_CODEPOINT
     * - 未分配码点返回 UNASSIGNED_CODEPOINT
     */
    public UnicodeQueryResult queryByCodepoint(int codepoint) {
        if (!UnicodeDataRegistry.isValidCodepoint(codepoint)) {
            throw new UnicodeQueryException(
                    ERROR_CODE_INVALID_CODEPOINT,
                    "Invalid codepoint: " + codepoint,
                    "Codepoint must be in range 0-0x10FFFF"
            );
        }

        if (UnicodeDataRegistry.isSurrogate(codepoint)) {
            throw new UnicodeQueryException(
                    ERROR_CODE_SURROGATE_CODEPOINT,
                    "Surrogate codepoint cannot be queried directly: U+" + Integer.toHexString(codepoint).toUpperCase(Locale.ROOT),
                    "Use surrogate pair query for supplementary characters"
            );
        }

        String name = UnicodeDataRegistry.getName(codepoint);
        if (name == null) {
            throw new UnicodeQueryException(
                    ERROR_CODE_UNASSIGNED_CODEPOINT,
                    "Unassigned codepoint: U+" + Integer.toHexString(codepoint).toUpperCase(Locale.ROOT),
                    "This codepoint is not assigned in current Unicode version"
            );
        }

        return buildCodepointResult(codepoint, name);
    }

    /**
     * 按 UTF-16 代理对查询。
     * 代理对合并顺序：高代理在前，低代理在后
     * 非法输入短路策略：任一代理无效直接抛出异常
     * 最坏情况复杂度：O(1)
     */
    public UnicodeQueryResult queryBySurrogatePair(int highSurrogate, int lowSurrogate) {
        if (!UnicodeDataRegistry.isHighSurrogate(highSurrogate)) {
            throw new UnicodeQueryException(
                    ERROR_CODE_HIGH_SURROGATE_EXPECTED,
                    "Expected high surrogate, got: U+" + Integer.toHexString(highSurrogate).toUpperCase(Locale.ROOT),
                    "High surrogate must be in range U+D800-U+DBFF"
            );
        }
        if (!UnicodeDataRegistry.isLowSurrogate(lowSurrogate)) {
            throw new UnicodeQueryException(
                    ERROR_CODE_LOW_SURROGATE_EXPECTED,
                    "Expected low surrogate, got: U+" + Integer.toHexString(lowSurrogate).toUpperCase(Locale.ROOT),
                    "Low surrogate must be in range U+DC00-U+DFFF"
            );
        }

        int codepoint = UnicodeDataRegistry.combineSurrogatePair(highSurrogate, lowSurrogate);
        String name = UnicodeDataRegistry.getName(codepoint);
        if (name == null) {
            throw new UnicodeQueryException(
                    ERROR_CODE_UNASSIGNED_CODEPOINT,
                    "Unassigned codepoint from surrogate pair: U+" + Integer.toHexString(codepoint).toUpperCase(Locale.ROOT),
                    "This codepoint is not assigned in current Unicode version"
            );
        }

        UnicodeQueryResult baseResult = buildCodepointResult(codepoint, name);
        return new UnicodeQueryResult(
                baseResult.codepoint(),
                baseResult.hexCodepoint(),
                baseResult.character(),
                baseResult.utf16Representation(),
                baseResult.name(),
                baseResult.category(),
                baseResult.categoryCode(),
                baseResult.numericValue(),
                baseResult.block(),
                baseResult.script(),
                true,
                true,
                true,
                highSurrogate,
                lowSurrogate,
                baseResult.decomposition(),
                baseResult.decomposedCharacters()
        );
    }

    /**
     * 按单个字符查询。
     * 非法输入短路策略：字符为空或长度不为 1 直接抛出异常
     * 最坏情况复杂度：O(1)
     */
    public UnicodeQueryResult queryByCharacter(String character) {
        if (character == null) {
            throw new UnicodeQueryException(ERROR_CODE_NULL_INPUT, "Character cannot be null", "");
        }
        if (character.isEmpty()) {
            throw new UnicodeQueryException(ERROR_CODE_EMPTY_STRING, "Character string cannot be empty", "");
        }

        int codepoint;
        if (Character.isSurrogate(character.charAt(0))) {
            if (character.length() < 2) {
                throw new UnicodeQueryException(
                        ERROR_CODE_INVALID_SURROGATE_PAIR,
                        "Incomplete surrogate pair in input",
                        "Supplementary characters require 2 char positions"
                );
            }
            char high = character.charAt(0);
            char low = character.charAt(1);
            if (!Character.isHighSurrogate(high) || !Character.isLowSurrogate(low)) {
                throw new UnicodeQueryException(
                        ERROR_CODE_INVALID_SURROGATE_PAIR,
                        "Invalid surrogate pair in input",
                        "High surrogate must be followed by low surrogate"
                );
            }
            codepoint = Character.toCodePoint(high, low);
        } else {
            if (character.length() > 1) {
                throw new UnicodeQueryException(
                        ERROR_CODE_EMPTY_STRING,
                        "Input contains multiple code units",
                        "Use string decompose for multi-character strings"
                );
            }
            codepoint = character.charAt(0);
        }

        return queryByCodepoint(codepoint);
    }

    /**
     * 字符串分解为码点序列。
     * 非法输入短路策略：字符串为 null 或空直接抛出异常
     * 最坏情况复杂度：O(N)，N 为字符串码点数量
     */
    public List<UnicodeQueryResult> decomposeString(String input) {
        if (input == null) {
            throw new UnicodeQueryException(ERROR_CODE_NULL_INPUT, "Input string cannot be null", "");
        }
        if (input.isEmpty()) {
            throw new UnicodeQueryException(ERROR_CODE_EMPTY_STRING, "Input string cannot be empty", "");
        }
        if (input.length() > MAX_STRING_LENGTH) {
            throw new UnicodeQueryException(
                    "STRING_TOO_LONG",
                    "Input string too long: " + input.length() + " chars",
                    "Maximum string length is " + MAX_STRING_LENGTH
            );
        }

        List<UnicodeQueryResult> results = new ArrayList<>();
        int i = 0;
        while (i < input.length()) {
            char c = input.charAt(i);
            int codepoint;
            if (Character.isHighSurrogate(c) && i + 1 < input.length() && Character.isLowSurrogate(input.charAt(i + 1))) {
                codepoint = Character.toCodePoint(c, input.charAt(i + 1));
                i += 2;
            } else {
                codepoint = c;
                i += 1;
            }

            try {
                String name = UnicodeDataRegistry.getName(codepoint);
                if (name != null) {
                    results.add(buildCodepointResult(codepoint, name));
                } else {
                    results.add(buildUnassignedResult(codepoint));
                }
            } catch (UnicodeQueryException e) {
                results.add(buildUnassignedResult(codepoint));
            }
        }
        return results;
    }

    /**
     * 按名称片段搜索码点。
     * 大小写规范化规则：默认不区分大小写，空白规范化为单空格
     * 非法输入短路策略：片段为 null/空白或过长直接抛出异常
     * 最坏情况复杂度：O(N)，N 为索引条目数量
     */
    public List<UnicodeQueryResult> searchByName(String nameFragment, boolean caseSensitive, int maxResults) {
        if (nameFragment == null || nameFragment.isBlank()) {
            throw new UnicodeQueryException(ERROR_CODE_NULL_INPUT, "Name fragment cannot be null or blank", "");
        }
        if (nameFragment.length() > MAX_NAME_FRAGMENT_LENGTH) {
            throw new UnicodeQueryException(
                    ERROR_CODE_NAME_FRAGMENT_TOO_LONG,
                    "Name fragment too long: " + nameFragment.length() + " chars",
                    "Maximum fragment length is " + MAX_NAME_FRAGMENT_LENGTH
            );
        }
        if (maxResults < MIN_MAX_RESULTS) {
            throw new UnicodeQueryException(
                    ERROR_CODE_MAX_RESULTS_INVALID,
                    "maxResults must be >= " + MIN_MAX_RESULTS,
                    ""
            );
        }
        if (maxResults > MAX_RESULTS_LIMIT) {
            throw new UnicodeQueryException(
                    ERROR_CODE_MAX_RESULTS_INVALID,
                    "maxResults must be <= " + MAX_RESULTS_LIMIT,
                    ""
            );
        }

        return UnicodeDataRegistry.searchByName(nameFragment, caseSensitive, maxResults);
    }

    /**
     * 执行单个查询请求。
     * 非法输入短路策略：请求类型无效直接抛出异常
     * 最坏情况复杂度：取决于查询类型，O(1) 到 O(N)
     */
    public Object executeQuery(UnicodeQueryRequest request) {
        if (request == null) {
            throw new UnicodeQueryException(ERROR_CODE_NULL_INPUT, "Query request cannot be null", "");
        }
        if (request.queryType() == null) {
            throw new UnicodeQueryException(ERROR_CODE_INVALID_QUERY_TYPE, "Query type cannot be null", "");
        }

        switch (request.queryType()) {
            case CODEPOINT:
                if (request.codepoint() == null) {
                    throw new UnicodeQueryException(ERROR_CODE_NULL_INPUT, "codepoint is required for CODEPOINT query", "");
                }
                return queryByCodepoint(request.codepoint());

            case SURROGATE_PAIR:
                if (request.highSurrogate() == null || request.lowSurrogate() == null) {
                    throw new UnicodeQueryException(ERROR_CODE_NULL_INPUT, "highSurrogate and lowSurrogate are required", "");
                }
                return queryBySurrogatePair(request.highSurrogate(), request.lowSurrogate());

            case CHARACTER:
                if (request.input() == null) {
                    throw new UnicodeQueryException(ERROR_CODE_NULL_INPUT, "input character is required for CHARACTER query", "");
                }
                return queryByCharacter(request.input());

            case STRING_DECOMPOSE:
                if (request.input() == null) {
                    throw new UnicodeQueryException(ERROR_CODE_NULL_INPUT, "input string is required for STRING_DECOMPOSE query", "");
                }
                return decomposeString(request.input());

            case NAME_SEARCH:
                if (request.nameFragment() == null) {
                    throw new UnicodeQueryException(ERROR_CODE_NULL_INPUT, "nameFragment is required for NAME_SEARCH query", "");
                }
                return searchByName(
                        request.nameFragment(),
                        request.caseSensitiveOrDefault(),
                        request.maxResultsOrDefault()
                );

            default:
                throw new UnicodeQueryException(ERROR_CODE_INVALID_QUERY_TYPE, "Unsupported query type", "");
        }
    }

    /**
     * 批量执行查询。
     * 乘积守卫：总字符数超过限制直接拒绝
     * 非法输入短路策略：failFast=true 时首个失败即停止
     * 最坏情况复杂度：O(K * N)，K 为批量条数，N 为单条查询复杂度
     */
    public UnicodeBatchQueryResult executeBatchQuery(UnicodeBatchQueryRequest request) {
        if (request == null || request.items() == null) {
            throw new UnicodeQueryException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null", "");
        }

        List<UnicodeQueryRequest> items = request.items();
        int batchSize = items.size();

        if (batchSize > MAX_BATCH_SIZE) {
            throw new UnicodeQueryException(
                    ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + MAX_BATCH_SIZE + ")",
                    ""
            );
        }

        int charProduct = 0;
        for (UnicodeQueryRequest item : items) {
            if (item != null) {
                if (item.input() != null) {
                    charProduct += item.input().length();
                }
                if (item.nameFragment() != null) {
                    charProduct += item.nameFragment().length();
                }
            }
        }

        if (charProduct > MAX_BATCH_CHAR_PRODUCT) {
            throw new UnicodeQueryException(
                    ERROR_CODE_BATCH_PRODUCT_EXCEEDED,
                    "Total character product (" + charProduct + ") exceeds limit (" + MAX_BATCH_CHAR_PRODUCT + ")",
                    "Reduce batch size or input length"
            );
        }

        boolean failFast = request.failFastOrDefault();
        List<UnicodeBatchQueryResult.BatchResultItem> results = new ArrayList<>(batchSize);
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < batchSize; i++) {
            UnicodeQueryRequest item = items.get(i);
            try {
                Object result = executeQuery(item);
                results.add(new UnicodeBatchQueryResult.BatchResultItem(i, true, result, null, null));
                successCount++;
            } catch (UnicodeQueryException e) {
                results.add(new UnicodeBatchQueryResult.BatchResultItem(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (failFast) {
                    break;
                }
            } catch (Exception e) {
                results.add(new UnicodeBatchQueryResult.BatchResultItem(i, false, null, "UNEXPECTED_ERROR", e.getMessage()));
                failureCount++;
                if (failFast) {
                    break;
                }
            }
        }

        return new UnicodeBatchQueryResult(
                failureCount == 0 && results.size() == batchSize,
                batchSize,
                successCount,
                failureCount,
                results
        );
    }

    /**
     * 构建码点查询结果。
     * 最坏情况复杂度：O(1)
     */
    private UnicodeQueryResult buildCodepointResult(int codepoint, String name) {
        int categoryCode = Character.getType(codepoint);
        String category = UnicodeDataRegistry.getCategoryName(categoryCode);
        String block = UnicodeDataRegistry.getBlockName(codepoint);
        String script = UnicodeDataRegistry.getScriptName(codepoint);
        Integer numericValue = Character.isDigit(codepoint) ? Character.getNumericValue(codepoint) : null;
        String hexCodepoint = String.format("U+%04X", codepoint);
        String character = new String(Character.toChars(codepoint));
        String utf16Rep = UnicodeDataRegistry.getUtf16Representation(codepoint);

        return UnicodeQueryResult.fromCodepointInfo(
                codepoint, hexCodepoint, character, utf16Rep,
                name, category, String.valueOf(categoryCode), numericValue,
                block, script,
                false, false, false, null, null
        );
    }

    /**
     * 构建未分配码点的结果。
     * 最坏情况复杂度：O(1)
     */
    private UnicodeQueryResult buildUnassignedResult(int codepoint) {
        String hexCodepoint = String.format("U+%04X", codepoint);
        String character;
        try {
            character = new String(Character.toChars(codepoint));
        } catch (IllegalArgumentException e) {
            character = null;
        }
        String utf16Rep = UnicodeDataRegistry.getUtf16Representation(codepoint);

        return UnicodeQueryResult.fromCodepointInfo(
                codepoint, hexCodepoint, character, utf16Rep,
                null, null, null, null,
                null, null,
                false, false, false, null, null
        );
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static int getMaxNameFragmentLength() {
        return MAX_NAME_FRAGMENT_LENGTH;
    }

    public static int getMaxStringLength() {
        return MAX_STRING_LENGTH;
    }

    public static int getMaxBatchCharProduct() {
        return MAX_BATCH_CHAR_PRODUCT;
    }

    public static int getMaxResultsLimit() {
        return MAX_RESULTS_LIMIT;
    }

    public static int getDefaultMaxResults() {
        return DEFAULT_MAX_RESULTS;
    }
}
