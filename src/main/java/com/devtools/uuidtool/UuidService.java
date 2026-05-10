package com.devtools.uuidtool;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class UuidService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_FORMAT = "INVALID_FORMAT";
    private static final String ERROR_CODE_INVALID_VERSION = "INVALID_VERSION";
    private static final String ERROR_CODE_INVALID_LENGTH = "INVALID_LENGTH";
    private static final String ERROR_CODE_INVALID_CHARS = "INVALID_CHARS";
    private static final String ERROR_CODE_INVALID_BYTES = "INVALID_BYTES";

    private static final int UUID_BYTE_LENGTH = 16;

    private final SecureRandom random;

    public UuidService() {
        this(new SecureRandom());
    }

    public UuidService(SecureRandom random) {
        if (random == null) {
            throw new UuidException(ERROR_CODE_NULL_INPUT, "Random cannot be null");
        }
        this.random = random;
    }

    public UUID generateVersion4() {
        byte[] bytes = new byte[UUID_BYTE_LENGTH];
        random.nextBytes(bytes);
        // 版本位设置：字节6高4位设为0100（版本4），字节8高2位设为10（RFC 4122变体）
        // 风险：修改原始随机字节的特定位，确保符合 UUID 规范
        return bytesToUuid(bytes, true);
    }

    public String generateVersion4String() {
        return generateVersion4().toString();
    }

    public UUID generateNil() {
        return new UUID(0L, 0L);
    }

    public String generateNilString() {
        return "00000000-0000-0000-0000-000000000000";
    }

    public List<UUID> batchGenerateVersion4(int count) {
        if (count < 0) {
            throw new UuidException(ERROR_CODE_INVALID_LENGTH, "Count cannot be negative");
        }
        List<UUID> results = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            results.add(generateVersion4());
        }
        return results;
    }

    public List<String> batchGenerateVersion4Strings(int count) {
        if (count < 0) {
            throw new UuidException(ERROR_CODE_INVALID_LENGTH, "Count cannot be negative");
        }
        List<String> results = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            results.add(generateVersion4String());
        }
        return results;
    }

    public UUID parse(String input) {
        return parse(input, UuidParseOptions.DEFAULT);
    }

    public UUID parse(String input, UuidParseOptions options) {
        if (input == null) {
            throw new UuidException(ERROR_CODE_NULL_INPUT, "Input cannot be null");
        }

        String processed = input;

        // 放宽解析选项：lenient 为 true 时启用所有宽松模式
        // 风险：宽松模式可能接受格式不规范的输入，需要调用方自行评估兼容性需求
        boolean effectiveLenient = options != null && options.lenient();
        boolean effectiveIgnoreCase = effectiveLenient || (options != null && options.ignoreCase());
        boolean effectiveAllowNoDashes = effectiveLenient || (options != null && options.allowNoDashes());
        boolean effectiveAllowWhitespace = effectiveLenient || (options != null && options.allowSurroundingWhitespace());
        boolean effectiveValidateVersion = options != null && options.validateVersion();

        if (effectiveAllowWhitespace) {
            processed = processed.trim();
        }

        String canonical = normalizeToCanonical(processed, effectiveAllowNoDashes, effectiveIgnoreCase);
        validateCanonicalFormat(canonical);

        UUID uuid;
        try {
            uuid = UUID.fromString(canonical);
        } catch (IllegalArgumentException e) {
            throw new UuidException(ERROR_CODE_INVALID_FORMAT, "Invalid UUID format: " + canonical, e);
        }

        if (effectiveValidateVersion) {
            int version = uuid.version();
            UuidVersion knownVersion = UuidVersion.fromVersion(version);
            if (knownVersion == null) {
                throw new UuidException(ERROR_CODE_INVALID_VERSION, "Unknown UUID version: " + version);
            }
        }

        return uuid;
    }

    public boolean isValid(String input) {
        return isValid(input, UuidParseOptions.DEFAULT);
    }

    public boolean isValid(String input, UuidParseOptions options) {
        if (input == null) {
            return false;
        }
        try {
            parse(input, options);
            return true;
        } catch (UuidException e) {
            return false;
        }
    }

    public String toCanonical(String input) {
        return parse(input).toString();
    }

    public String toCanonical(String input, UuidParseOptions options) {
        return parse(input, options).toString();
    }

    public String toUpperCase(String input) {
        return parse(input, UuidParseOptions.DEFAULT.withIgnoreCase(true)).toString().toUpperCase();
    }

    public String toUpperCase(String input, UuidParseOptions options) {
        UuidParseOptions effectiveOptions = (options != null ? options : UuidParseOptions.DEFAULT).withIgnoreCase(true);
        return parse(input, effectiveOptions).toString().toUpperCase();
    }

    public String toLowerCase(String input) {
        return parse(input, UuidParseOptions.DEFAULT.withIgnoreCase(true)).toString().toLowerCase();
    }

    public String toLowerCase(String input, UuidParseOptions options) {
        UuidParseOptions effectiveOptions = (options != null ? options : UuidParseOptions.DEFAULT).withIgnoreCase(true);
        return parse(input, effectiveOptions).toString().toLowerCase();
    }

    public String toNoDashes(String input) {
        return toNoDashes(parse(input, UuidParseOptions.DEFAULT.withIgnoreCase(true)));
    }

    public String toNoDashes(String input, UuidParseOptions options) {
        UuidParseOptions effectiveOptions = (options != null ? options : UuidParseOptions.DEFAULT).withIgnoreCase(true);
        return toNoDashes(parse(input, effectiveOptions));
    }

    public String toNoDashes(UUID uuid) {
        if (uuid == null) {
            throw new UuidException(ERROR_CODE_NULL_INPUT, "UUID cannot be null");
        }
        return uuid.toString().replace("-", "");
    }

    public UuidSegmentedView getSegmentedView(String input) {
        return getSegmentedView(parse(input));
    }

    public UuidSegmentedView getSegmentedView(String input, UuidParseOptions options) {
        return getSegmentedView(parse(input, options));
    }

    public UuidSegmentedView getSegmentedView(UUID uuid) {
        return UuidSegmentedView.fromUuid(uuid);
    }

    public UuidVersion getVersion(String input) {
        return getVersion(parse(input));
    }

    public UuidVersion getVersion(String input, UuidParseOptions options) {
        return getVersion(parse(input, options));
    }

    public UuidVersion getVersion(UUID uuid) {
        if (uuid == null) {
            throw new UuidException(ERROR_CODE_NULL_INPUT, "UUID cannot be null");
        }
        return UuidVersion.fromVersion(uuid.version());
    }

    public boolean isNil(String input) {
        return isNil(parse(input));
    }

    public boolean isNil(String input, UuidParseOptions options) {
        return isNil(parse(input, options));
    }

    public boolean isNil(UUID uuid) {
        if (uuid == null) {
            throw new UuidException(ERROR_CODE_NULL_INPUT, "UUID cannot be null");
        }
        return uuid.getMostSignificantBits() == 0L && uuid.getLeastSignificantBits() == 0L;
    }

    public byte[] toBytes(UUID uuid) {
        if (uuid == null) {
            throw new UuidException(ERROR_CODE_NULL_INPUT, "UUID cannot be null");
        }
        byte[] bytes = new byte[UUID_BYTE_LENGTH];
        long msb = uuid.getMostSignificantBits();
        long lsb = uuid.getLeastSignificantBits();
        // 字节序：大端序（网络字节序），与 RFC 4122 规范一致
        // 风险：与某些系统使用的小端序不兼容，需要确保调用方理解字节序约定
        for (int i = 7; i >= 0; i--) {
            bytes[i] = (byte) (msb & 0xff);
            msb >>>= 8;
        }
        for (int i = 15; i >= 8; i--) {
            bytes[i] = (byte) (lsb & 0xff);
            lsb >>>= 8;
        }
        return bytes;
    }

    public byte[] toBytes(String input) {
        return toBytes(parse(input));
    }

    public byte[] toBytes(String input, UuidParseOptions options) {
        return toBytes(parse(input, options));
    }

    public UUID fromBytes(byte[] bytes) {
        if (bytes == null) {
            throw new UuidException(ERROR_CODE_NULL_INPUT, "Bytes cannot be null");
        }
        if (bytes.length != UUID_BYTE_LENGTH) {
            throw new UuidException(ERROR_CODE_INVALID_LENGTH,
                    "UUID requires exactly " + UUID_BYTE_LENGTH + " bytes, got " + bytes.length);
        }
        long msb = 0;
        long lsb = 0;
        // 字节序：大端序（网络字节序），与 RFC 4122 规范一致
        // 风险：与某些系统使用的小端序不兼容，需要确保调用方理解字节序约定
        for (int i = 0; i < 8; i++) {
            msb = (msb << 8) | (bytes[i] & 0xff);
        }
        for (int i = 8; i < 16; i++) {
            lsb = (lsb << 8) | (bytes[i] & 0xff);
        }
        return new UUID(msb, lsb);
    }

    public UUID fromBytesVersion4(byte[] bytes) {
        if (bytes == null) {
            throw new UuidException(ERROR_CODE_NULL_INPUT, "Bytes cannot be null");
        }
        if (bytes.length != UUID_BYTE_LENGTH) {
            throw new UuidException(ERROR_CODE_INVALID_LENGTH,
                    "UUID requires exactly " + UUID_BYTE_LENGTH + " bytes, got " + bytes.length);
        }
        byte[] copy = bytes.clone();
        // 版本位设置：字节6高4位设为0100（版本4），字节8高2位设为10（RFC 4122变体）
        // 风险：会覆盖原始字节中的特定位，不可逆地改变数据
        copy[6] = (byte) ((copy[6] & 0x0f) | 0x40);
        copy[8] = (byte) ((copy[8] & 0x3f) | 0x80);
        return fromBytes(copy);
    }

    public UuidBatchResult batchParse(UuidBatchRequest request) {
        return batchParse(request, UuidParseOptions.DEFAULT);
    }

    public UuidBatchResult batchParse(UuidBatchRequest request, UuidParseOptions options) {
        if (request == null || request.items() == null) {
            throw new UuidException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        List<UuidBatchResult.BatchResultItem> items = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;
        boolean failFast = request.failFast();

        // 批处理顺序：保持输入顺序，按索引顺序依次处理
        // 失败策略：failFast=true 时第一个错误即停止；false 时继续处理所有项
        for (int i = 0; i < request.items().size(); i++) {
            String item = request.items().get(i);
            try {
                UUID uuid = parse(item, options);
                items.add(new UuidBatchResult.BatchResultItem(i, true, uuid, uuid.toString(), null, null));
                successCount++;
            } catch (UuidException e) {
                items.add(new UuidBatchResult.BatchResultItem(i, false, null, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (failFast) {
                    break;
                }
            }
        }

        return new UuidBatchResult(
                failureCount == 0,
                request.items().size(),
                successCount,
                failureCount,
                items
        );
    }

    private UUID bytesToUuid(byte[] bytes, boolean setVersion4) {
        byte[] copy = bytes.clone();
        if (setVersion4) {
            // 版本位设置：字节6高4位设为0100（版本4），字节8高2位设为10（RFC 4122变体）
            copy[6] = (byte) ((copy[6] & 0x0f) | 0x40);
            copy[8] = (byte) ((copy[8] & 0x3f) | 0x80);
        }
        return fromBytes(copy);
    }

    private String normalizeToCanonical(String input, boolean allowNoDashes, boolean ignoreCase) {
        String lower = ignoreCase ? input.toLowerCase() : input;

        if (lower.contains("-")) {
            return lower;
        }

        // 放宽解析选项：允许无连字符格式
        // 风险：无连字符格式在某些系统中可能不被识别
        if (allowNoDashes) {
            if (lower.length() != 32) {
                throw new UuidException(ERROR_CODE_INVALID_LENGTH,
                        "UUID without dashes requires exactly 32 characters, got " + lower.length());
            }
            return lower.substring(0, 8) + "-" +
                    lower.substring(8, 12) + "-" +
                    lower.substring(12, 16) + "-" +
                    lower.substring(16, 20) + "-" +
                    lower.substring(20);
        }

        throw new UuidException(ERROR_CODE_INVALID_FORMAT, "UUID missing dashes and allowNoDashes is false");
    }

    private void validateCanonicalFormat(String canonical) {
        if (canonical.length() != 36) {
            throw new UuidException(ERROR_CODE_INVALID_LENGTH,
                    "UUID requires exactly 36 characters, got " + canonical.length());
        }

        int[] dashPositions = {8, 13, 18, 23};
        for (int pos : dashPositions) {
            if (canonical.charAt(pos) != '-') {
                throw new UuidException(ERROR_CODE_INVALID_FORMAT,
                        "Expected '-' at position " + pos + " but got '" + canonical.charAt(pos) + "'");
            }
        }

        for (int i = 0; i < canonical.length(); i++) {
            char c = canonical.charAt(i);
            boolean isDash = i == 8 || i == 13 || i == 18 || i == 23;
            if (isDash) {
                continue;
            }
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                throw new UuidException(ERROR_CODE_INVALID_CHARS,
                        "Invalid character '" + c + "' at position " + i);
            }
        }
    }
}
