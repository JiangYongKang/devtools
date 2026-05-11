package com.devtools.unicodequery;

import java.lang.Character.UnicodeBlock;
import java.lang.Character.UnicodeScript;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unicode 数据注册中心。
 * 
 * 契约：
 * - 基于 JDK Character 类的内置 Unicode 数据，版本与 JDK 版本一致
 * - 名称索引仅对可查询到名称的码点建立索引
 * - 缓存为只读结构，线程安全
 * 
 * 线程安全与只读缓存假设：
 * - 所有缓存数据在类加载或首次访问时初始化
 * - 运行期间缓存内容不可变，多线程并发读取安全
 */
public class UnicodeDataRegistry {

    private static final int MAX_CODEPOINT = 0x10FFFF;
    private static final int SURROGATE_START = 0xD800;
    private static final int SURROGATE_END = 0xDFFF;
    private static final int HIGH_SURROGATE_START = 0xD800;
    private static final int HIGH_SURROGATE_END = 0xDBFF;
    private static final int LOW_SURROGATE_START = 0xDC00;
    private static final int LOW_SURROGATE_END = 0xDFFF;

    private static final Map<Integer, String> codepointNameCache = new ConcurrentHashMap<>();
    private static final Map<String, List<Integer>> nameToCodepointsIndex = new ConcurrentHashMap<>();
    private static final List<NameEntry> nameIndex = new ArrayList<>();
    private static volatile boolean indexInitialized = false;
    private static final Object indexLock = new Object();

    /**
     * 通用类别码到名称的映射。
     * 最坏情况复杂度：O(1) 查找
     */
    private static final Map<Integer, String> CATEGORY_NAMES;
    static {
        Map<Integer, String> cat = new HashMap<>();
        cat.put((int) Character.UPPERCASE_LETTER, "UPPERCASE_LETTER");
        cat.put((int) Character.LOWERCASE_LETTER, "LOWERCASE_LETTER");
        cat.put((int) Character.TITLECASE_LETTER, "TITLECASE_LETTER");
        cat.put((int) Character.MODIFIER_LETTER, "MODIFIER_LETTER");
        cat.put((int) Character.OTHER_LETTER, "OTHER_LETTER");
        cat.put((int) Character.NON_SPACING_MARK, "NON_SPACING_MARK");
        cat.put((int) Character.COMBINING_SPACING_MARK, "COMBINING_SPACING_MARK");
        cat.put((int) Character.ENCLOSING_MARK, "ENCLOSING_MARK");
        cat.put((int) Character.DECIMAL_DIGIT_NUMBER, "DECIMAL_DIGIT_NUMBER");
        cat.put((int) Character.LETTER_NUMBER, "LETTER_NUMBER");
        cat.put((int) Character.OTHER_NUMBER, "OTHER_NUMBER");
        cat.put((int) Character.SPACE_SEPARATOR, "SPACE_SEPARATOR");
        cat.put((int) Character.LINE_SEPARATOR, "LINE_SEPARATOR");
        cat.put((int) Character.PARAGRAPH_SEPARATOR, "PARAGRAPH_SEPARATOR");
        cat.put((int) Character.CONTROL, "CONTROL");
        cat.put((int) Character.FORMAT, "FORMAT");
        cat.put((int) Character.PRIVATE_USE, "PRIVATE_USE");
        cat.put((int) Character.SURROGATE, "SURROGATE");
        cat.put((int) Character.DASH_PUNCTUATION, "DASH_PUNCTUATION");
        cat.put((int) Character.START_PUNCTUATION, "START_PUNCTUATION");
        cat.put((int) Character.END_PUNCTUATION, "END_PUNCTUATION");
        cat.put((int) Character.CONNECTOR_PUNCTUATION, "CONNECTOR_PUNCTUATION");
        cat.put((int) Character.OTHER_PUNCTUATION, "OTHER_PUNCTUATION");
        cat.put((int) Character.MATH_SYMBOL, "MATH_SYMBOL");
        cat.put((int) Character.CURRENCY_SYMBOL, "CURRENCY_SYMBOL");
        cat.put((int) Character.MODIFIER_SYMBOL, "MODIFIER_SYMBOL");
        cat.put((int) Character.OTHER_SYMBOL, "OTHER_SYMBOL");
        cat.put((int) Character.INITIAL_QUOTE_PUNCTUATION, "INITIAL_QUOTE_PUNCTUATION");
        cat.put((int) Character.FINAL_QUOTE_PUNCTUATION, "FINAL_QUOTE_PUNCTUATION");
        CATEGORY_NAMES = Collections.unmodifiableMap(cat);
    }

    /**
     * 检查码点是否有效。
     * 非法输入短路策略：码点 < 0 或 > 0x10FFFF 直接返回 false
     * 最坏情况复杂度：O(1)
     */
    public static boolean isValidCodepoint(int codepoint) {
        return codepoint >= 0 && codepoint <= MAX_CODEPOINT;
    }

    /**
     * 检查码点是否为代理码点。
     * 最坏情况复杂度：O(1)
     */
    public static boolean isSurrogate(int codepoint) {
        return codepoint >= SURROGATE_START && codepoint <= SURROGATE_END;
    }

    /**
     * 检查是否为高代理项。
     * 最坏情况复杂度：O(1)
     */
    public static boolean isHighSurrogate(int codepoint) {
        return codepoint >= HIGH_SURROGATE_START && codepoint <= HIGH_SURROGATE_END;
    }

    /**
     * 检查是否为低代理项。
     * 最坏情况复杂度：O(1)
     */
    public static boolean isLowSurrogate(int codepoint) {
        return codepoint >= LOW_SURROGATE_START && codepoint <= LOW_SURROGATE_END;
    }

    /**
     * 合并 UTF-16 代理对为码点。
     * 代理对合并顺序：高代理在前，低代理在后
     * 非法输入短路策略：任一代理无效直接抛出异常
     * 最坏情况复杂度：O(1)
     * 
     * 契约：必须提供有效的高、低代理对
     */
    public static int combineSurrogatePair(int highSurrogate, int lowSurrogate) {
        if (!isHighSurrogate(highSurrogate)) {
            throw new UnicodeQueryException(
                    "INVALID_HIGH_SURROGATE",
                    "Invalid high surrogate: U+" + Integer.toHexString(highSurrogate).toUpperCase(Locale.ROOT),
                    "High surrogate must be in range U+D800-U+DBFF"
            );
        }
        if (!isLowSurrogate(lowSurrogate)) {
            throw new UnicodeQueryException(
                    "INVALID_LOW_SURROGATE",
                    "Invalid low surrogate: U+" + Integer.toHexString(lowSurrogate).toUpperCase(Locale.ROOT),
                    "Low surrogate must be in range U+DC00-U+DFFF"
            );
        }
        return Character.toCodePoint((char) highSurrogate, (char) lowSurrogate);
    }

    /**
     * 获取码点的 UTF-16 表示。
     * 非法输入短路策略：码点无效直接返回 null
     * 最坏情况复杂度：O(1)
     */
    public static String getUtf16Representation(int codepoint) {
        if (!isValidCodepoint(codepoint)) {
            return null;
        }
        if (codepoint <= 0xFFFF) {
            return String.format("U+%04X", codepoint);
        }
        char[] surrogates = Character.toChars(codepoint);
        return String.format("U+%04X U+%04X", (int) surrogates[0], (int) surrogates[1]);
    }

    /**
     * 获取码点的 Unicode 名称。
     * 使用缓存避免重复查询，线程安全
     * 最坏情况复杂度：首次查询 O(1) JDK 调用，缓存后 O(1)
     */
    public static String getName(int codepoint) {
        if (!isValidCodepoint(codepoint)) {
            return null;
        }
        return codepointNameCache.computeIfAbsent(codepoint, cp -> {
            try {
                return Character.getName(cp);
            } catch (IllegalArgumentException e) {
                return null;
            }
        });
    }

    /**
     * 获取类别名称。
     * 最坏情况复杂度：O(1)
     */
    public static String getCategoryName(int categoryCode) {
        return CATEGORY_NAMES.getOrDefault(categoryCode, "UNKNOWN");
    }

    /**
     * 获取 Unicode Block 名称。
     * 最坏情况复杂度：O(1)
     */
    public static String getBlockName(int codepoint) {
        if (!isValidCodepoint(codepoint)) {
            return null;
        }
        UnicodeBlock block = UnicodeBlock.of(codepoint);
        return block != null ? block.toString() : null;
    }

    /**
     * 获取 Unicode Script 名称。
     * 最坏情况复杂度：O(1)
     */
    public static String getScriptName(int codepoint) {
        if (!isValidCodepoint(codepoint)) {
            return null;
        }
        try {
            UnicodeScript script = UnicodeScript.of(codepoint);
            return script != null ? script.toString() : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * 按名称片段搜索码点。
     * 大小写规范化规则：默认不区分大小写，空白规范化为单空格
     * 非法输入短路策略：片段为 null 或空白直接返回空列表
     * 最坏情况复杂度：O(N) 遍历索引，N 为已索引名称数量
     * 
     * 索引命中率说明：仅对可查询到名称的码点建立索引
     */
    public static List<UnicodeQueryResult> searchByName(String nameFragment, boolean caseSensitive, int maxResults) {
        ensureIndexInitialized();

        if (nameFragment == null || nameFragment.isBlank()) {
            return Collections.emptyList();
        }

        String normalizedFragment = normalizeWhitespace(nameFragment);
        String searchFragment = caseSensitive ? normalizedFragment : normalizedFragment.toLowerCase(Locale.ROOT);

        List<UnicodeQueryResult> results = new ArrayList<>();
        int count = 0;

        for (NameEntry entry : nameIndex) {
            String searchName = caseSensitive ? entry.normalizedName() : entry.lowerCaseName();
            if (searchName.contains(searchFragment)) {
                results.add(UnicodeQueryResult.fromSearchMatch(
                        entry.codepoint(),
                        String.format("U+%04X", entry.codepoint()),
                        new String(Character.toChars(entry.codepoint())),
                        entry.originalName()
                ));
                count++;
                if (count >= maxResults) {
                    break;
                }
            }
        }

        return results;
    }

    /**
     * 空白规范化：连续空白合并为单个空格，首尾去除
     * 最坏情况复杂度：O(N)，N 为字符串长度
     */
    private static String normalizeWhitespace(String s) {
        if (s == null) {
            return "";
        }
        return s.trim().replaceAll("\\s+", " ");
    }

    /**
     * 确保名称索引已初始化。
     * 双重检查锁定模式，线程安全
     */
    private static void ensureIndexInitialized() {
        if (!indexInitialized) {
            synchronized (indexLock) {
                if (!indexInitialized) {
                    initializeNameIndex();
                    indexInitialized = true;
                }
            }
        }
    }

    /**
     * 初始化名称索引。
     * 遍历 BMP 常用区域和补充平面部分区域建立索引
     * 最坏情况复杂度：O(M)，M 为建立索引的码点数量
     */
    private static void initializeNameIndex() {
        int[] ranges = {
            0x0000, 0x007F,
            0x0080, 0x00FF,
            0x0100, 0x017F,
            0x0180, 0x024F,
            0x0250, 0x02AF,
            0x02B0, 0x02FF,
            0x0300, 0x036F,
            0x0370, 0x03FF,
            0x0400, 0x04FF,
            0x0500, 0x052F,
            0x0530, 0x058F,
            0x0590, 0x05FF,
            0x0600, 0x06FF,
            0x0700, 0x074F,
            0x0750, 0x077F,
            0x0780, 0x07BF,
            0x07C0, 0x07FF,
            0x0800, 0x083F,
            0x0840, 0x085F,
            0x08A0, 0x08FF,
            0x0900, 0x097F,
            0x0980, 0x09FF,
            0x0A00, 0x0A7F,
            0x0A80, 0x0AFF,
            0x0B00, 0x0B7F,
            0x0B80, 0x0BFF,
            0x0C00, 0x0C7F,
            0x0C80, 0x0CFF,
            0x0D00, 0x0D7F,
            0x0D80, 0x0DFF,
            0x0E00, 0x0E7F,
            0x0E80, 0x0EFF,
            0x0F00, 0x0FFF,
            0x1000, 0x109F,
            0x10A0, 0x10FF,
            0x1100, 0x11FF,
            0x1200, 0x137F,
            0x1380, 0x139F,
            0x13A0, 0x13FF,
            0x1400, 0x167F,
            0x1680, 0x169F,
            0x16A0, 0x16FF,
            0x1700, 0x171F,
            0x1720, 0x173F,
            0x1740, 0x175F,
            0x1760, 0x177F,
            0x1780, 0x17FF,
            0x1800, 0x18AF,
            0x18B0, 0x18FF,
            0x1900, 0x194F,
            0x1950, 0x197F,
            0x1980, 0x19DF,
            0x19E0, 0x19FF,
            0x1A00, 0x1A1F,
            0x1A20, 0x1AAF,
            0x1B00, 0x1B7F,
            0x1B80, 0x1BBF,
            0x1BC0, 0x1BFF,
            0x1C00, 0x1C4F,
            0x1C50, 0x1C7F,
            0x1CD0, 0x1CFF,
            0x1D00, 0x1D7F,
            0x1D80, 0x1DBF,
            0x1DC0, 0x1DFF,
            0x1E00, 0x1EFF,
            0x1F00, 0x1FFF,
            0x2000, 0x206F,
            0x2070, 0x209F,
            0x20A0, 0x20CF,
            0x20D0, 0x20FF,
            0x2100, 0x214F,
            0x2150, 0x218F,
            0x2190, 0x21FF,
            0x2200, 0x22FF,
            0x2300, 0x23FF,
            0x2400, 0x243F,
            0x2440, 0x245F,
            0x2460, 0x24FF,
            0x2500, 0x257F,
            0x2580, 0x259F,
            0x25A0, 0x25FF,
            0x2600, 0x26FF,
            0x2700, 0x27BF,
            0x27C0, 0x27EF,
            0x27F0, 0x27FF,
            0x2800, 0x28FF,
            0x2900, 0x297F,
            0x2980, 0x29FF,
            0x2A00, 0x2AFF,
            0x2B00, 0x2BFF,
            0x2C00, 0x2C5F,
            0x2C60, 0x2C7F,
            0x2C80, 0x2CFF,
            0x2D00, 0x2D2F,
            0x2D30, 0x2D7F,
            0x2D80, 0x2DDF,
            0x2DE0, 0x2DFF,
            0x2E00, 0x2E7F,
            0x2E80, 0x2EFF,
            0x2F00, 0x2FDF,
            0x2FF0, 0x2FFF,
            0x3000, 0x303F,
            0x3040, 0x309F,
            0x30A0, 0x30FF,
            0x3100, 0x312F,
            0x3130, 0x318F,
            0x3190, 0x319F,
            0x31A0, 0x31BF,
            0x31C0, 0x31EF,
            0x31F0, 0x31FF,
            0x3200, 0x32FF,
            0x3300, 0x33FF,
            0x3400, 0x4DBF,
            0x4DC0, 0x4DFF,
            0x4E00, 0x9FFF,
            0xA000, 0xA48F,
            0xA490, 0xA4CF,
            0xA500, 0xA63F,
            0xA640, 0xA69F,
            0xA6A0, 0xA6FF,
            0xA700, 0xA71F,
            0xA720, 0xA7FF,
            0xA800, 0xA82F,
            0xA830, 0xA83F,
            0xA840, 0xA87F,
            0xA880, 0xA8DF,
            0xA8E0, 0xA8FF,
            0xA900, 0xA92F,
            0xA930, 0xA95F,
            0xA960, 0xA97F,
            0xA980, 0xA9DF,
            0xAA00, 0xAA5F,
            0xAA60, 0xAA7F,
            0xAA80, 0xAADF,
            0xAAE0, 0xAAFF,
            0xAB00, 0xAB2F,
            0xAB30, 0xAB6F,
            0xAB70, 0xABBF,
            0xABC0, 0xABFF,
            0xAC00, 0xD7AF,
            0xF900, 0xFAFF,
            0xFB00, 0xFB4F,
            0xFB50, 0xFDFF,
            0xFE00, 0xFE0F,
            0xFE10, 0xFE1F,
            0xFE20, 0xFE2F,
            0xFE30, 0xFE4F,
            0xFE50, 0xFE6F,
            0xFE70, 0xFEFF,
            0xFF00, 0xFFEF,
            0xFFF0, 0xFFFF,
            0x10000, 0x1007F,
            0x10080, 0x100FF,
            0x10100, 0x1013F,
            0x10140, 0x1018F,
            0x10190, 0x101CF,
            0x101D0, 0x101FF,
            0x10280, 0x1029F,
            0x102A0, 0x102DF,
            0x10300, 0x1032F,
            0x10330, 0x1034F,
            0x10350, 0x1037F,
            0x10380, 0x1039F,
            0x103A0, 0x103DF,
            0x10400, 0x1044F,
            0x10450, 0x1047F,
            0x10480, 0x104AF,
            0x104B0, 0x104FF,
            0x10500, 0x1052F,
            0x10530, 0x1056F,
            0x10570, 0x105BF,
            0x10600, 0x1077F,
            0x10800, 0x1083F,
            0x10840, 0x1085F,
            0x10860, 0x1087F,
            0x10880, 0x108AF,
            0x10900, 0x1091F,
            0x10920, 0x1093F,
            0x10980, 0x1099F,
            0x109A0, 0x109FF,
            0x10A00, 0x10A5F,
            0x10A60, 0x10A7F,
            0x10A80, 0x10A9F,
            0x10AC0, 0x10AEF,
            0x10B00, 0x10B3F,
            0x10B40, 0x10B5F,
            0x10B60, 0x10B7F,
            0x10C00, 0x10C4F,
            0x10C80, 0x10CFF,
            0x10D00, 0x10D3F,
            0x10E60, 0x10E7F,
            0x11000, 0x1107F,
            0x11080, 0x110CF,
            0x110D0, 0x110FF,
            0x11100, 0x1114F,
            0x11150, 0x1117F,
            0x11180, 0x111DF,
            0x111E0, 0x111FF,
            0x11200, 0x1124F,
            0x11280, 0x112AF,
            0x112B0, 0x112FF,
            0x11300, 0x1137F,
            0x11400, 0x1147F,
            0x11480, 0x114CF,
            0x11580, 0x115FF,
            0x11600, 0x1165F,
            0x11660, 0x1167F,
            0x11680, 0x116CF,
            0x11700, 0x1173F,
            0x11800, 0x1184F,
            0x118A0, 0x118FF,
            0x119A0, 0x119FF,
            0x11A00, 0x11A4F,
            0x11A50, 0x11AAF,
            0x11C00, 0x11C6F,
            0x11C70, 0x11CBF,
            0x11D00, 0x11D5F,
            0x11EE0, 0x11EFF,
            0x11FB0, 0x11FBF,
            0x11FC0, 0x11FFF,
            0x12000, 0x123FF,
            0x12400, 0x1247F,
            0x12480, 0x1254F,
            0x12F90, 0x12FFF,
            0x13000, 0x1342F,
            0x14400, 0x1467F,
            0x16800, 0x16A3F,
            0x16A40, 0x16A5F,
            0x16AD0, 0x16AFF,
            0x16B00, 0x16B8F,
            0x16E40, 0x16E9F,
            0x16F00, 0x16F9F,
            0x16FE0, 0x16FFF,
            0x17000, 0x187FF,
            0x18800, 0x18AFF,
            0x1B000, 0x1B0FF,
            0x1B100, 0x1B12F,
            0x1B170, 0x1B2FF,
            0x1BC00, 0x1BC9F,
            0x1D000, 0x1D0FF,
            0x1D100, 0x1D1FF,
            0x1D200, 0x1D24F,
            0x1D300, 0x1D35F,
            0x1D360, 0x1D37F,
            0x1D400, 0x1D7FF,
            0x1E000, 0x1E02F,
            0x1E800, 0x1E8DF,
            0x1E900, 0x1E95F,
            0x1EE00, 0x1EEFF,
            0x1F000, 0x1F02F,
            0x1F030, 0x1F09F,
            0x1F0A0, 0x1F0FF,
            0x1F100, 0x1F1FF,
            0x1F200, 0x1F2FF,
            0x1F300, 0x1F5FF,
            0x1F600, 0x1F64F,
            0x1F650, 0x1F67F,
            0x1F680, 0x1F6FF,
            0x1F700, 0x1F77F,
            0x1F780, 0x1F7FF,
            0x1F800, 0x1F8FF,
            0x1F900, 0x1F9FF,
            0x1FA00, 0x1FA6F,
            0x1FA70, 0x1FAFF,
            0x1FB00, 0x1FBFF,
            0x20000, 0x2A6DF,
            0x2A700, 0x2B73F,
            0x2B740, 0x2B81F,
            0x2B820, 0x2CEAF,
            0x2F800, 0x2FA1F,
            0xE0000, 0xE007F,
            0xE0100, 0xE01EF,
            0xF0000, 0xFFFFD,
            0x100000, 0x10FFFD
        };

        for (int i = 0; i < ranges.length; i += 2) {
            int start = ranges[i];
            int end = ranges[i + 1];
            for (int cp = start; cp <= end; cp++) {
                if (isSurrogate(cp)) {
                    continue;
                }
                String name = getName(cp);
                if (name != null && !name.isEmpty()) {
                    String normalized = normalizeWhitespace(name);
                    nameIndex.add(new NameEntry(cp, name, normalized, normalized.toLowerCase(Locale.ROOT)));
                }
            }
        }
    }

    private record NameEntry(
            int codepoint,
            String originalName,
            String normalizedName,
            String lowerCaseName
    ) {
    }

    public static int getMaxCodepoint() {
        return MAX_CODEPOINT;
    }

    public static int getSurrogateStart() {
        return SURROGATE_START;
    }

    public static int getSurrogateEnd() {
        return SURROGATE_END;
    }
}
