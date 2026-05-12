package com.devtools.hextext;

import org.springframework.stereotype.Service;

import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Set;

@Service
public class HexTextService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_INVALID_HEX_CHAR = "INVALID_HEX_CHAR";
    private static final String ERROR_CODE_ODD_LENGTH_REJECTED = "ODD_LENGTH_REJECTED";
    private static final String ERROR_CODE_UTF8_DECODE_FAILED = "UTF8_DECODE_FAILED";
    private static final String ERROR_CODE_INVALID_SEPARATOR = "INVALID_SEPARATOR";

    private static final char[] HEX_CHARS_LOWER = "0123456789abcdef".toCharArray();
    private static final char[] HEX_CHARS_UPPER = "0123456789ABCDEF".toCharArray();

    private static final String DEFAULT_UTF8_REPLACEMENT = "\uFFFD";

    /**
     * 将 UTF-8 文本编码为十六进制字符串。
     * 字节语义：文本按 UTF-8 编码为字节序列，每个字节转换为两位十六进制字符。
     * 非法字符检测顺序：先检查 null/空输入，再检查输入大小。
     * 最坏情况复杂度：O(n)，n 为输入字节数；线性扫描无嵌套循环。
     * 线程安全：无状态，可并发调用；不使用共享缓冲区。
     */
    public HexTextResult encode(HexTextEncodeRequest request) {
        if (request == null) {
            throw new HexTextException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.text() == null) {
            throw new HexTextException(ERROR_CODE_NULL_INPUT, "Text cannot be null");
        }
        String text = request.text();
        if (text.isEmpty()) {
            throw new HexTextException(ERROR_CODE_EMPTY_INPUT, "Text cannot be empty");
        }

        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        int maxBytes = request.maxInputKbOrDefault() * 1024;
        if (bytes.length > maxBytes) {
            throw new HexTextException(ERROR_CODE_INPUT_TOO_LARGE,
                    "Input size exceeds limit: " + bytes.length + " bytes > " + maxBytes + " bytes");
        }

        HexTextEncodeRequest.SeparatorStyle separatorStyle = request.separatorOrDefault();
        HexTextEncodeRequest.CaseStyle caseStyle = request.caseStyleOrDefault();
        char[] hexChars = caseStyle == HexTextEncodeRequest.CaseStyle.UPPER ? HEX_CHARS_UPPER : HEX_CHARS_LOWER;

        String separator = getSeparator(separatorStyle);
        boolean hasSeparator = !separator.isEmpty();

        int outputLength = bytes.length * 2;
        if (hasSeparator && bytes.length > 1) {
            outputLength += (bytes.length - 1) * separator.length();
        }

        StringBuilder sb = new StringBuilder(outputLength);
        for (int i = 0; i < bytes.length; i++) {
            if (hasSeparator && i > 0) {
                sb.append(separator);
            }
            int b = bytes[i] & 0xFF;
            sb.append(hexChars[b >>> 4]);
            sb.append(hexChars[b & 0x0F]);
        }

        String hexOutput = sb.toString();
        return HexTextResult.encode(hexOutput, bytes.length, hexOutput.length());
    }

    /**
     * 将十六进制字符串解码为 UTF-8 文本。
     * 字节语义：十六进制字符按字节边界解析（高位在前），结果字节序列按 UTF-8 解码。
     * 非法字符检测顺序：1) null/空 2) 输入大小 3) 分隔符过滤 4) 奇偶长度 5) 非法十六进制字符 6) UTF-8 解码。
     * 最坏情况复杂度：O(n)，n 为输入字符数；单次线性扫描检测非法字符，不重复遍历。
     * 线程安全：无状态，可并发调用；不使用共享缓冲区。
     */
    public HexTextResult decode(HexTextDecodeRequest request) {
        if (request == null) {
            throw new HexTextException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.hexString() == null) {
            throw new HexTextException(ERROR_CODE_NULL_INPUT, "Hex string cannot be null");
        }
        String hex = request.hexString();
        if (hex.isEmpty()) {
            throw new HexTextException(ERROR_CODE_EMPTY_INPUT, "Hex string cannot be empty");
        }

        int maxBytes = request.maxInputKbOrDefault() * 1024;
        if (hex.length() > maxBytes) {
            throw new HexTextException(ERROR_CODE_INPUT_TOO_LARGE,
                    "Input size exceeds limit: " + hex.length() + " chars > " + maxBytes + " chars");
        }

        Set<Separator> acceptedSeparators = parseAcceptedSeparators(request.acceptedSeparators());
        String strippedHex = stripSeparators(hex, acceptedSeparators);

        HexTextDecodeRequest.OddLengthPolicy oddPolicy = request.oddLengthPolicyOrDefault();
        int strippedLen = strippedHex.length();
        if (strippedLen % 2 != 0) {
            if (oddPolicy == HexTextDecodeRequest.OddLengthPolicy.REJECT) {
                throw new HexTextException(ERROR_CODE_ODD_LENGTH_REJECTED,
                        "Hex string has odd length (" + strippedLen + ") and oddLengthPolicy=REJECT");
            } else if (oddPolicy == HexTextDecodeRequest.OddLengthPolicy.PAD_ZERO_LEFT) {
                strippedHex = "0" + strippedHex;
            } else {
                strippedHex = strippedHex + "0";
            }
        }

        byte[] decodedBytes = parseHexToBytes(strippedHex);
        HexTextDecodeRequest.DecodingStrictness strictness = request.decodingStrictnessOrDefault();
        int originalHexBytes = strippedHex.length() / 2;

        if (strictness == HexTextDecodeRequest.DecodingStrictness.STRICT) {
            try {
                java.nio.charset.CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder();
                decoder.onMalformedInput(CodingErrorAction.REPORT);
                decoder.onUnmappableCharacter(CodingErrorAction.REPORT);
                String text = decoder.decode(java.nio.ByteBuffer.wrap(decodedBytes)).toString();
                return HexTextResult.decode(text, originalHexBytes, text.getBytes(StandardCharsets.UTF_8).length, false);
            } catch (CharacterCodingException e) {
                throw new HexTextException(ERROR_CODE_UTF8_DECODE_FAILED,
                        "Invalid UTF-8 byte sequence at position: " + findErrorPosition(decodedBytes));
            }
        } else {
            String text = new String(decodedBytes, StandardCharsets.UTF_8);
            boolean hasReplacement = text.contains(DEFAULT_UTF8_REPLACEMENT);
            return HexTextResult.decode(text, originalHexBytes, text.getBytes(StandardCharsets.UTF_8).length, hasReplacement);
        }
    }

    /**
     * 解析用户指定的允许分隔符集合。
     * 支持的分隔符枚举：NONE（无）、SPACE（空格）、COMMA（逗号）、COLON（冒号）、HYPHEN（连字符）、NEWLINE（换行）。
     * 若未指定或格式错误，默认不接受任何分隔符。
     */
    private Set<Separator> parseAcceptedSeparators(String acceptedSeparators) {
        if (acceptedSeparators == null || acceptedSeparators.isEmpty()) {
            return EnumSet.noneOf(Separator.class);
        }
        Set<Separator> separators = EnumSet.noneOf(Separator.class);
        for (String part : acceptedSeparators.split(",")) {
            String trimmed = part.trim().toUpperCase();
            try {
                separators.add(Separator.valueOf(trimmed));
            } catch (IllegalArgumentException e) {
                throw new HexTextException(ERROR_CODE_INVALID_SEPARATOR,
                        "Invalid separator: " + part);
            }
        }
        return separators;
    }

    /**
     * 移除输入中的允许分隔符。
     * 线性扫描 O(n)，单次遍历即可完成；仅移除用户明确允许的分隔符。
     */
    private String stripSeparators(String hex, Set<Separator> allowed) {
        if (allowed.isEmpty()) {
            return hex;
        }
        StringBuilder sb = new StringBuilder(hex.length());
        for (int i = 0; i < hex.length(); i++) {
            char c = hex.charAt(i);
            if (!isAllowedSeparator(c, allowed)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private boolean isAllowedSeparator(char c, Set<Separator> allowed) {
        for (Separator sep : allowed) {
            if (sep.matches(c)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 将十六进制字符串解析为字节数组。
     * 非法字符检测：在解析时同步检查，遇到非十六进制字符立即抛出，不静默跳过。
     */
    private byte[] parseHexToBytes(String hex) {
        int len = hex.length();
        byte[] result = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            int hi = hexCharToValue(hex.charAt(i), i);
            int lo = hexCharToValue(hex.charAt(i + 1), i + 1);
            result[i / 2] = (byte) ((hi << 4) | lo);
        }
        return result;
    }

    private int hexCharToValue(char c, int index) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'a' && c <= 'f') {
            return 10 + (c - 'a');
        }
        if (c >= 'A' && c <= 'F') {
            return 10 + (c - 'A');
        }
        throw new HexTextException(ERROR_CODE_INVALID_HEX_CHAR,
                "Invalid hex character '" + c + "' at position " + index);
    }

    /**
     * 定位 UTF-8 解码失败的近似位置，用于错误报告。
     * 不影响主线解码性能，仅在失败时调用。
     */
    private int findErrorPosition(byte[] bytes) {
        int pos = 0;
        while (pos < bytes.length) {
            byte b = bytes[pos];
            int expected;
            if ((b & 0x80) == 0) {
                expected = 1;
            } else if ((b & 0xE0) == 0xC0) {
                expected = 2;
            } else if ((b & 0xF0) == 0xE0) {
                expected = 3;
            } else if ((b & 0xF8) == 0xF0) {
                expected = 4;
            } else {
                return pos;
            }
            if (pos + expected > bytes.length) {
                return pos;
            }
            for (int i = 1; i < expected; i++) {
                if ((bytes[pos + i] & 0xC0) != 0x80) {
                    return pos;
                }
            }
            pos += expected;
        }
        return pos;
    }

    private String getSeparator(HexTextEncodeRequest.SeparatorStyle style) {
        return switch (style) {
            case NONE -> "";
            case SPACE -> " ";
            case COMMA -> ",";
            case COLON -> ":";
            case HYPHEN -> "-";
            case NEWLINE -> "\n";
        };
    }

    enum Separator {
        NONE {
            @Override
            boolean matches(char c) {
                return false;
            }
        },
        SPACE {
            @Override
            boolean matches(char c) {
                return c == ' ';
            }
        },
        COMMA {
            @Override
            boolean matches(char c) {
                return c == ',';
            }
        },
        COLON {
            @Override
            boolean matches(char c) {
                return c == ':';
            }
        },
        HYPHEN {
            @Override
            boolean matches(char c) {
                return c == '-';
            }
        },
        NEWLINE {
            @Override
            boolean matches(char c) {
                return c == '\n' || c == '\r';
            }
        };

        abstract boolean matches(char c);
    }

    public static int getDefaultMaxInputKb() {
        return 1024;
    }
}
