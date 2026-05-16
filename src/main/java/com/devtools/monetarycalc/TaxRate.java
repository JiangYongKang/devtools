package com.devtools.monetarycalc;

import java.math.BigDecimal;
import java.util.Objects;

public final class TaxRate {

    public enum TaxRateType {
        PERCENTAGE,
        MULTIPLIER
    }

    private final BigDecimal rate;
    private final TaxRateType type;
    private final String name;

    private TaxRate(BigDecimal rate, TaxRateType type, String name) {
        this.rate = Objects.requireNonNull(rate, "rate cannot be null");
        this.type = Objects.requireNonNull(type, "type cannot be null");
        this.name = name;
    }

    public static TaxRate ofPercentage(String percentage) {
        return ofPercentage(new BigDecimal(percentage));
    }

    public static TaxRate ofPercentage(BigDecimal percentage) {
        if (percentage.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Tax rate percentage cannot be negative");
        }
        return new TaxRate(percentage, TaxRateType.PERCENTAGE, null);
    }

    public static TaxRate ofMultiplier(String multiplier) {
        return ofMultiplier(new BigDecimal(multiplier));
    }

    public static TaxRate ofMultiplier(BigDecimal multiplier) {
        if (multiplier.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Tax rate multiplier cannot be negative");
        }
        return new TaxRate(multiplier, TaxRateType.MULTIPLIER, null);
    }

    public BigDecimal getRate() {
        return rate;
    }

    public TaxRateType getType() {
        return type;
    }

    public String getName() {
        return name;
    }

    public BigDecimal toMultiplier() {
        if (type == TaxRateType.MULTIPLIER) {
            return rate;
        }
        return rate.divide(new BigDecimal("100"), CurrencyCodeRegistry.MIN_INTERMEDIATE_SCALE, java.math.RoundingMode.HALF_EVEN)
                .add(BigDecimal.ONE);
    }

    public BigDecimal getTaxPortionMultiplier() {
        if (type == TaxRateType.MULTIPLIER) {
            if (rate.compareTo(BigDecimal.ZERO) == 0) {
                return BigDecimal.ZERO;
            }
            return rate.subtract(BigDecimal.ONE);
        }
        return rate.divide(new BigDecimal("100"), CurrencyCodeRegistry.MIN_INTERMEDIATE_SCALE, java.math.RoundingMode.HALF_EVEN);
    }
}
