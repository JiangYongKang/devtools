package com.devtools.monetarycalc;

import java.math.BigDecimal;
import java.util.Objects;

public final class MonetaryAmount {

    private final BigDecimal amount;
    private final String currencyCode;

    private MonetaryAmount(BigDecimal amount, String currencyCode) {
        this.amount = Objects.requireNonNull(amount, "amount cannot be null");
        this.currencyCode = Objects.requireNonNull(currencyCode, "currencyCode cannot be null");
    }

    public static MonetaryAmount of(BigDecimal amount, String currencyCode) {
        return new MonetaryAmount(amount, currencyCode);
    }

    public static MonetaryAmount of(String amount, String currencyCode) {
        return new MonetaryAmount(new BigDecimal(amount), currencyCode);
    }

    public static MonetaryAmount of(long amountMinorUnits, String currencyCode) {
        int scale = CurrencyCodeRegistry.getScale(currencyCode);
        BigDecimal amount = BigDecimal.valueOf(amountMinorUnits).movePointLeft(scale);
        return new MonetaryAmount(amount, currencyCode);
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public int getScale() {
        return CurrencyCodeRegistry.getScale(currencyCode);
    }

    public boolean hasSameCurrency(MonetaryAmount other) {
        return this.currencyCode.equalsIgnoreCase(other.currencyCode);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        MonetaryAmount that = (MonetaryAmount) o;
        return amount.compareTo(that.amount) == 0 &&
                currencyCode.equalsIgnoreCase(that.currencyCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(amount.stripTrailingZeros(), currencyCode.toUpperCase());
    }

    @Override
    public String toString() {
        return amount.toPlainString() + " " + currencyCode;
    }
}
