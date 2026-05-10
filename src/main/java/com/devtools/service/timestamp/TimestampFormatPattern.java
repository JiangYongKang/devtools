package com.devtools.service.timestamp;

import java.util.Arrays;
import java.util.Optional;

public enum TimestampFormatPattern {
    ISO_STANDARD("yyyy-MM-dd HH:mm:ss", "YYYY-mm-dd HH:mm:ss"),
    SLASH_SEPARATOR("yyyy/MM/dd HH:mm:ss", "YYYY/mm/dd HH:mm:ss"),
    DD_MM_YYYY_HYPHEN("dd-MM-yyyy HH:mm:ss", "dd-mm-YYYY HH:mm:ss"),
    DD_MM_YYYY_SLASH("dd/MM/yyyy HH:mm:ss", "dd/mm/YYYY HH:mm:ss"),
    MM_DD_YYYY_HYPHEN("MM-dd-yyyy HH:mm:ss", "mm-dd-YYYY HH:mm:ss"),
    MM_DD_YYYY_SLASH("MM/dd/yyyy HH:mm:ss", "mm/dd/YYYY HH:mm:ss"),
    YYYY_MM_DD_DOT("yyyy.MM.dd HH:mm:ss", "YYYY.mm.dd HH:mm:ss"),
    ISO_DATE_ONLY("yyyy-MM-dd", "YYYY-mm-dd"),
    ISO_TIME_ONLY("HH:mm:ss", "HH:mm:ss"),
    ISO_DATETIME_ISO8601("yyyy-MM-dd'T'HH:mm:ss", "YYYY-mm-ddTHH:mm:ss"),
    US_STANDARD("MM/dd/yyyy hh:mm:ss a", "mm/dd/YYYY hh:mm:ss AM/PM"),
    EU_STANDARD("dd.MM.yyyy HH:mm:ss", "dd.mm.YYYY HH:mm:ss"),
    CN_STANDARD("yyyy年MM月dd日 HH:mm:ss", "YYYY年mm月dd日 HH:mm:ss"),
    JP_STANDARD("yyyy年MM月dd日 HH時mm分ss秒", "YYYY年mm月dd日 HH時mm分ss秒");

    private final String javaDateTimePattern;
    private final String displayPattern;

    TimestampFormatPattern(String javaDateTimePattern, String displayPattern) {
        this.javaDateTimePattern = javaDateTimePattern;
        this.displayPattern = displayPattern;
    }

    public String getJavaDateTimePattern() {
        return javaDateTimePattern;
    }

    public String getDisplayPattern() {
        return displayPattern;
    }

    public static Optional<TimestampFormatPattern> fromDisplayPattern(String displayPattern) {
        return Arrays.stream(values())
                .filter(p -> p.displayPattern.equalsIgnoreCase(displayPattern))
                .findFirst();
    }

    public static Optional<TimestampFormatPattern> fromName(String name) {
        return Arrays.stream(values())
                .filter(p -> p.name().equalsIgnoreCase(name))
                .findFirst();
    }
}
