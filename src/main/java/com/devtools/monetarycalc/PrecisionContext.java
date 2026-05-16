package com.devtools.monetarycalc;

import java.math.BigDecimal;

public final class PrecisionContext {

    private final int intermediateScale;
    private final int resultScale;
    private final MonetaryRoundingMode roundingMode;
    private final int maxCoefficientBytes;
    private final int maxOperationSteps;

    private PrecisionContext(int intermediateScale, int resultScale, MonetaryRoundingMode roundingMode,
                            int maxCoefficientBytes, int maxOperationSteps) {
        this.intermediateScale = intermediateScale;
        this.resultScale = resultScale;
        this.roundingMode = roundingMode;
        this.maxCoefficientBytes = maxCoefficientBytes;
        this.maxOperationSteps = maxOperationSteps;
    }

    public static PrecisionContext defaultContext() {
        return new PrecisionContext(
                CurrencyCodeRegistry.MIN_INTERMEDIATE_SCALE,
                CurrencyCodeRegistry.DEFAULT_SCALE,
                MonetaryRoundingMode.HALF_EVEN,
                CurrencyCodeRegistry.MAX_COEFFICIENT_BYTES,
                CurrencyCodeRegistry.MAX_OPERATION_STEPS
        );
    }

    public static PrecisionContext of(int intermediateScale, int resultScale, MonetaryRoundingMode roundingMode) {
        return new PrecisionContext(
                intermediateScale,
                resultScale,
                roundingMode,
                CurrencyCodeRegistry.MAX_COEFFICIENT_BYTES,
                CurrencyCodeRegistry.MAX_OPERATION_STEPS
        );
    }

    public int getIntermediateScale() {
        return intermediateScale;
    }

    public int getResultScale() {
        return resultScale;
    }

    public MonetaryRoundingMode getRoundingMode() {
        return roundingMode;
    }

    public int getMaxCoefficientBytes() {
        return maxCoefficientBytes;
    }

    public int getMaxOperationSteps() {
        return maxOperationSteps;
    }

    public BigDecimal getSingleStepRoundingErrorBound() {
        BigDecimal half = new BigDecimal("0.5");
        BigDecimal base = BigDecimal.ONE.movePointLeft(resultScale);
        return half.multiply(base);
    }

    public BigDecimal getCumulativeErrorBound(int steps) {
        return getSingleStepRoundingErrorBound().multiply(BigDecimal.valueOf(steps));
    }
}
