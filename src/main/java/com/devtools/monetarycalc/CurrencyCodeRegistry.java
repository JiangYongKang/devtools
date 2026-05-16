package com.devtools.monetarycalc;

import java.util.Map;

public final class CurrencyCodeRegistry {

    public static final String TABLE_VERSION = "2024.01";
    public static final int DEFAULT_SCALE = 2;
    public static final int MIN_INTERMEDIATE_SCALE = 8;
    public static final int MAX_RESULT_SCALE = 8;
    public static final int MAX_COEFFICIENT_BYTES = 32;
    public static final int MAX_OPERATION_STEPS = 20;

    private static final Map<String, Integer> CURRENCY_SCALE_MAP = Map.ofEntries(
            Map.entry("USD", 2),
            Map.entry("EUR", 2),
            Map.entry("CNY", 2),
            Map.entry("GBP", 2),
            Map.entry("JPY", 0),
            Map.entry("KRW", 0),
            Map.entry("SGD", 2),
            Map.entry("HKD", 2),
            Map.entry("AUD", 2),
            Map.entry("CAD", 2),
            Map.entry("CHF", 2)
    );

    private CurrencyCodeRegistry() {
    }

    public static boolean isValidCurrency(String currencyCode) {
        if (currencyCode == null) {
            return false;
        }
        return CURRENCY_SCALE_MAP.containsKey(currencyCode.toUpperCase());
    }

    public static int getScale(String currencyCode) {
        String upper = currencyCode.toUpperCase();
        return CURRENCY_SCALE_MAP.getOrDefault(upper, DEFAULT_SCALE);
    }

    public static Map<String, Integer> getAllSupportedCurrencies() {
        return CURRENCY_SCALE_MAP;
    }
}
