package com.devtools.unitconv;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Map;

@Service
public class UnitConverterService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_UNIT = "INVALID_UNIT";
    private static final String ERROR_CODE_OVERFLOW = "OVERFLOW";
    private static final String ERROR_CODE_INVALID_ROUNDING = "INVALID_ROUNDING";

    private static final int INTERMEDIATE_PRECISION = 50;
    private static final int MAX_DECIMAL_PLACES = 20;
    private static final int MAX_STRING_LENGTH = 100;

    private static final BigDecimal BASE_1024 = new BigDecimal("1024");
    private static final BigDecimal BASE_1000 = new BigDecimal("1000");

    private static final Map<String, UnitDefinition> UNIT_DEFINITIONS = Map.ofEntries(
            Map.entry("b", new UnitDefinition("b", "bit", UnitFamily.SI_DECIMAL, 0)),
            Map.entry("bit", new UnitDefinition("bit", "bit", UnitFamily.SI_DECIMAL, 0)),
            Map.entry("kb", new UnitDefinition("Kb", "kilobit", UnitFamily.SI_DECIMAL, 1)),
            Map.entry("kilobit", new UnitDefinition("Kb", "kilobit", UnitFamily.SI_DECIMAL, 1)),
            Map.entry("mb", new UnitDefinition("Mb", "megabit", UnitFamily.SI_DECIMAL, 2)),
            Map.entry("megabit", new UnitDefinition("Mb", "megabit", UnitFamily.SI_DECIMAL, 2)),
            Map.entry("gb", new UnitDefinition("Gb", "gigabit", UnitFamily.SI_DECIMAL, 3)),
            Map.entry("gigabit", new UnitDefinition("Gb", "gigabit", UnitFamily.SI_DECIMAL, 3)),
            Map.entry("tb", new UnitDefinition("Tb", "terabit", UnitFamily.SI_DECIMAL, 4)),
            Map.entry("terabit", new UnitDefinition("Tb", "terabit", UnitFamily.SI_DECIMAL, 4)),
            Map.entry("pb", new UnitDefinition("Pb", "petabit", UnitFamily.SI_DECIMAL, 5)),
            Map.entry("petabit", new UnitDefinition("Pb", "petabit", UnitFamily.SI_DECIMAL, 5)),
            Map.entry("B", new UnitDefinition("B", "byte", UnitFamily.SI_DECIMAL, 0)),
            Map.entry("byte", new UnitDefinition("B", "byte", UnitFamily.SI_DECIMAL, 0)),
            Map.entry("KB", new UnitDefinition("KB", "kilobyte", UnitFamily.SI_DECIMAL, 1)),
            Map.entry("kilobyte", new UnitDefinition("KB", "kilobyte", UnitFamily.SI_DECIMAL, 1)),
            Map.entry("MB", new UnitDefinition("MB", "megabyte", UnitFamily.SI_DECIMAL, 2)),
            Map.entry("megabyte", new UnitDefinition("MB", "megabyte", UnitFamily.SI_DECIMAL, 2)),
            Map.entry("GB", new UnitDefinition("GB", "gigabyte", UnitFamily.SI_DECIMAL, 3)),
            Map.entry("gigabyte", new UnitDefinition("GB", "gigabyte", UnitFamily.SI_DECIMAL, 3)),
            Map.entry("TB", new UnitDefinition("TB", "terabyte", UnitFamily.SI_DECIMAL, 4)),
            Map.entry("terabyte", new UnitDefinition("TB", "terabyte", UnitFamily.SI_DECIMAL, 4)),
            Map.entry("PB", new UnitDefinition("PB", "petabyte", UnitFamily.SI_DECIMAL, 5)),
            Map.entry("petabyte", new UnitDefinition("PB", "petabyte", UnitFamily.SI_DECIMAL, 5)),
            Map.entry("KiB", new UnitDefinition("KiB", "kibibyte", UnitFamily.IEC_BINARY, 1)),
            Map.entry("kibibyte", new UnitDefinition("KiB", "kibibyte", UnitFamily.IEC_BINARY, 1)),
            Map.entry("MiB", new UnitDefinition("MiB", "mebibyte", UnitFamily.IEC_BINARY, 2)),
            Map.entry("mebibyte", new UnitDefinition("MiB", "mebibyte", UnitFamily.IEC_BINARY, 2)),
            Map.entry("GiB", new UnitDefinition("GiB", "gibibyte", UnitFamily.IEC_BINARY, 3)),
            Map.entry("gibibyte", new UnitDefinition("GiB", "gibibyte", UnitFamily.IEC_BINARY, 3)),
            Map.entry("TiB", new UnitDefinition("TiB", "tebibyte", UnitFamily.IEC_BINARY, 4)),
            Map.entry("tebibyte", new UnitDefinition("TiB", "tebibyte", UnitFamily.IEC_BINARY, 4)),
            Map.entry("PiB", new UnitDefinition("PiB", "pebibyte", UnitFamily.IEC_BINARY, 5)),
            Map.entry("pebibyte", new UnitDefinition("PiB", "pebibyte", UnitFamily.IEC_BINARY, 5))
    );

    private enum UnitFamily {
        SI_DECIMAL,
        IEC_BINARY
    }

    private record UnitDefinition(
            String canonicalName,
            String fullName,
            UnitFamily family,
            int exponent
    ) {}

    public UnitConverterService() {
    }

    /**
     * 执行单位换算。
     * 舍入方向：由 roundingMode 参数控制，默认 HALF_UP（四舍五入）。
     * 中间精度保护：使用 INTERMEDIATE_PRECISION=50 位精度进行所有中间计算。
     * 最坏情况大数运算阶数：单次换算链最多 2 步（源单位->基本单位->目标单位），
     * 每步运算阶数为 O(log exponent) 的幂运算加上一次乘除。
     * 线程安全：无状态服务，所有方法线程安全；单位解析表为不可变静态映射，可跨线程复用。
     */
    public UnitConvertResult convert(UnitConvertRequest request) {
        if (request == null) {
            throw new UnitConvException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.value() == null) {
            throw new UnitConvException(ERROR_CODE_NULL_INPUT, "Value cannot be null");
        }
        if (request.sourceUnit() == null || request.sourceUnit().isBlank()) {
            throw new UnitConvException(ERROR_CODE_NULL_INPUT, "Source unit cannot be null or empty");
        }
        if (request.targetUnit() == null || request.targetUnit().isBlank()) {
            throw new UnitConvException(ERROR_CODE_NULL_INPUT, "Target unit cannot be null or empty");
        }

        int decimalPlaces = request.getDecimalPlacesOrDefault();
        if (decimalPlaces < 0 || decimalPlaces > MAX_DECIMAL_PLACES) {
            throw new UnitConvException(ERROR_CODE_INVALID_ROUNDING,
                    "Decimal places must be between 0 and " + MAX_DECIMAL_PLACES);
        }

        UnitDefinition sourceDef = parseUnit(request.sourceUnit());
        if (sourceDef == null) {
            throw new UnitConvException(ERROR_CODE_INVALID_UNIT,
                    "Unknown source unit: " + request.sourceUnit());
        }

        UnitDefinition targetDef = parseUnit(request.targetUnit());
        if (targetDef == null) {
            throw new UnitConvException(ERROR_CODE_INVALID_UNIT,
                    "Unknown target unit: " + request.targetUnit());
        }

        boolean sourceIsBit = sourceDef.fullName().contains("bit");
        boolean targetIsBit = targetDef.fullName().contains("bit");
        if (sourceIsBit != targetIsBit) {
            throw new UnitConvException(ERROR_CODE_INVALID_UNIT,
                    "Cannot convert between bits and bytes directly");
        }

        BigDecimal sourceValue = request.value();

        BigDecimal sourceBaseUnits = convertToBaseUnits(sourceValue, sourceDef);

        BigDecimal targetValue = convertFromBaseUnits(sourceBaseUnits, targetDef);

        RoundingMode javaRoundingMode = mapRoundingMode(request.getRoundingModeOrDefault());
        BigDecimal roundedValue = targetValue.setScale(decimalPlaces, javaRoundingMode);

        String formattedValue = formatValue(roundedValue);
        if (formattedValue.length() > MAX_STRING_LENGTH) {
            throw new UnitConvException(ERROR_CODE_OVERFLOW,
                    "Formatted result exceeds maximum length of " + MAX_STRING_LENGTH + " characters");
        }

        return new UnitConvertResult(
                sourceValue,
                request.sourceUnit(),
                roundedValue,
                request.targetUnit(),
                formattedValue,
                sourceDef.canonicalName(),
                targetDef.canonicalName()
        );
    }

    /**
     * 解析单位别名到标准定义。
     * 支持大小写不敏感匹配（对不区分大小写的别名）；单位别名表契约见 DOC_050.md。
     * 线程安全：解析过程仅读取不可变映射，可复用。
     */
    private UnitDefinition parseUnit(String unit) {
        String trimmed = unit.trim();
        UnitDefinition def = UNIT_DEFINITIONS.get(trimmed);
        if (def != null) {
            return def;
        }
        return UNIT_DEFINITIONS.get(trimmed.toLowerCase());
    }

    /**
     * 将值从给定单位转换为基本单位（bit 或 byte）。
     * 舍入方向：使用无舍入的高精度 MathContext。
     * 中间精度保护：使用 INTERMEDIATE_PRECISION=50 位精度。
     * 最坏情况运算阶数：一次幂运算（O(log exponent)）加一次乘法。
     */
    private BigDecimal convertToBaseUnits(BigDecimal value, UnitDefinition def) {
        BigDecimal base = (def.family() == UnitFamily.IEC_BINARY) ? BASE_1024 : BASE_1000;
        if (def.exponent() == 0) {
            return value;
        }
        BigDecimal multiplier = base.pow(def.exponent(), new MathContext(INTERMEDIATE_PRECISION));
        BigDecimal result = value.multiply(multiplier, new MathContext(INTERMEDIATE_PRECISION));
        checkOverflow(result);
        return result;
    }

    /**
     * 将值从基本单位转换为目标单位。
     * 舍入方向：使用无舍入的高精度 MathContext。
     * 中间精度保护：使用 INTERMEDIATE_PRECISION=50 位精度。
     * 最坏情况运算阶数：一次幂运算（O(log exponent)）加一次除法。
     */
    private BigDecimal convertFromBaseUnits(BigDecimal baseUnits, UnitDefinition def) {
        BigDecimal base = (def.family() == UnitFamily.IEC_BINARY) ? BASE_1024 : BASE_1000;
        if (def.exponent() == 0) {
            return baseUnits;
        }
        BigDecimal divisor = base.pow(def.exponent(), new MathContext(INTERMEDIATE_PRECISION));
        BigDecimal result = baseUnits.divide(divisor, new MathContext(INTERMEDIATE_PRECISION));
        checkOverflow(result);
        return result;
    }

    /**
     * 检查中间计算结果是否溢出或不可表示。
     * 整数部分超过 308 位或小数部分超过 1000 位时抛出 OVERFLOW。
     */
    private void checkOverflow(BigDecimal value) {
        if (value == null) {
            return;
        }
        int scale = value.scale();
        int precision = value.precision();
        if (precision - scale > 308) {
            throw new UnitConvException(ERROR_CODE_OVERFLOW,
                    "Value exceeds representable range during intermediate calculation");
        }
        if (scale > 1000) {
            throw new UnitConvException(ERROR_CODE_OVERFLOW,
                    "Value has too many decimal places during intermediate calculation");
        }
    }

    /**
     * 将自定义舍入模式映射到 Java RoundingMode。
     */
    private RoundingMode mapRoundingMode(com.devtools.unitconv.RoundingMode mode) {
        return switch (mode) {
            case HALF_UP -> RoundingMode.HALF_UP;
            case FLOOR -> RoundingMode.FLOOR;
            case CEILING -> RoundingMode.CEILING;
            case TRUNCATE -> RoundingMode.DOWN;
        };
    }

    /**
     * 格式化 BigDecimal 值为字符串，去除末尾无意义的零。
     * 不使用科学计数法，始终输出普通十进制字符串。
     */
    private String formatValue(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    /**
     * 检查单位是否受支持。
     * 线程安全：只读操作，可复用。
     */
    public static boolean isUnitSupported(String unit) {
        if (unit == null) {
            return false;
        }
        String trimmed = unit.trim();
        return UNIT_DEFINITIONS.containsKey(trimmed) || UNIT_DEFINITIONS.containsKey(trimmed.toLowerCase());
    }
}
