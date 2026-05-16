package com.devtools.monetarycalc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

public final class ExchangeRate {

    private final BigDecimal rate;
    private final String fromCurrency;
    private final String toCurrency;

    private ExchangeRate(BigDecimal rate, String fromCurrency, String toCurrency) {
        this.rate = Objects.requireNonNull(rate, "rate cannot be null");
        this.fromCurrency = Objects.requireNonNull(fromCurrency, "fromCurrency cannot be null");
        this.toCurrency = Objects.requireNonNull(toCurrency, "toCurrency cannot be null");
    }

    public static ExchangeRate of(BigDecimal rate, String fromCurrency, String toCurrency) {
        if (rate.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Exchange rate must be positive");
        }
        return new ExchangeRate(rate, fromCurrency, toCurrency);
    }

    public static ExchangeRate of(String rate, String fromCurrency, String toCurrency) {
        return of(new BigDecimal(rate), fromCurrency, toCurrency);
    }

    public BigDecimal getRate() {
        return rate;
    }

    public String getFromCurrency() {
        return fromCurrency;
    }

    public String getToCurrency() {
        return toCurrency;
    }

    public ExchangeRate inverse() {
        BigDecimal one = BigDecimal.ONE;
        int scale = Math.max(CurrencyCodeRegistry.MIN_INTERMEDIATE_SCALE, rate.scale() + 10);
        BigDecimal inverseRate = one.divide(rate, scale, RoundingMode.HALF_EVEN);
        return new ExchangeRate(inverseRate, toCurrency, fromCurrency);
    }
}
