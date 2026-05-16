package com.devtools.monetarycalc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class MonetaryOperation {

    public enum OperationType {
        ADD,
        SUBTRACT,
        MULTIPLY,
        DIVIDE,
        APPLY_EXCHANGE_RATE,
        APPLY_TAX_RATE,
        ROUND
    }

    private final OperationType type;
    private final MonetaryAmount operand;
    private final ExchangeRate exchangeRate;
    private final TaxRate taxRate;
    private final BigDecimal multiplier;
    private final Boolean roundAtStep;

    private MonetaryOperation(OperationType type, MonetaryAmount operand, ExchangeRate exchangeRate,
                              TaxRate taxRate, BigDecimal multiplier, Boolean roundAtStep) {
        this.type = type;
        this.operand = operand;
        this.exchangeRate = exchangeRate;
        this.taxRate = taxRate;
        this.multiplier = multiplier;
        this.roundAtStep = roundAtStep;
    }

    public static MonetaryOperation add(MonetaryAmount amount) {
        return new MonetaryOperation(OperationType.ADD, amount, null, null, null, null);
    }

    public static MonetaryOperation subtract(MonetaryAmount amount) {
        return new MonetaryOperation(OperationType.SUBTRACT, amount, null, null, null, null);
    }

    public static MonetaryOperation multiply(BigDecimal multiplier) {
        return new MonetaryOperation(OperationType.MULTIPLY, null, null, null, multiplier, null);
    }

    public static MonetaryOperation divide(BigDecimal divisor) {
        if (divisor.compareTo(BigDecimal.ZERO) == 0) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.DIVISION_BY_ZERO,
                    "Division by zero",
                    "Cannot divide by zero"
            );
        }
        return new MonetaryOperation(OperationType.DIVIDE, null, null, null, divisor, null);
    }

    public static MonetaryOperation exchange(ExchangeRate rate) {
        return new MonetaryOperation(OperationType.APPLY_EXCHANGE_RATE, null, rate, null, null, null);
    }

    public static MonetaryOperation applyTax(TaxRate rate) {
        return new MonetaryOperation(OperationType.APPLY_TAX_RATE, null, null, rate, null, null);
    }

    public static MonetaryOperation round() {
        return new MonetaryOperation(OperationType.ROUND, null, null, null, null, true);
    }

    public static MonetaryOperation add(MonetaryAmount amount, boolean roundAtStep) {
        return new MonetaryOperation(OperationType.ADD, amount, null, null, null, roundAtStep);
    }

    public static MonetaryOperation subtract(MonetaryAmount amount, boolean roundAtStep) {
        return new MonetaryOperation(OperationType.SUBTRACT, amount, null, null, null, roundAtStep);
    }

    public static MonetaryOperation multiply(BigDecimal multiplier, boolean roundAtStep) {
        return new MonetaryOperation(OperationType.MULTIPLY, null, null, null, multiplier, roundAtStep);
    }

    public static MonetaryOperation divide(BigDecimal divisor, boolean roundAtStep) {
        if (divisor.compareTo(BigDecimal.ZERO) == 0) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.DIVISION_BY_ZERO,
                    "Division by zero",
                    "Cannot divide by zero"
            );
        }
        return new MonetaryOperation(OperationType.DIVIDE, null, null, null, divisor, roundAtStep);
    }

    public static MonetaryOperation exchange(ExchangeRate rate, boolean roundAtStep) {
        return new MonetaryOperation(OperationType.APPLY_EXCHANGE_RATE, null, rate, null, null, roundAtStep);
    }

    public static MonetaryOperation applyTax(TaxRate rate, boolean roundAtStep) {
        return new MonetaryOperation(OperationType.APPLY_TAX_RATE, null, null, rate, null, roundAtStep);
    }

    public OperationType getType() {
        return type;
    }

    public MonetaryAmount getOperand() {
        return operand;
    }

    public ExchangeRate getExchangeRate() {
        return exchangeRate;
    }

    public TaxRate getTaxRate() {
        return taxRate;
    }

    public BigDecimal getMultiplier() {
        return multiplier;
    }

    public Boolean isRoundAtStep() {
        return roundAtStep;
    }
}
