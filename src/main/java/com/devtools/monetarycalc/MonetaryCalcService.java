package com.devtools.monetarycalc;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;

@Service
public class MonetaryCalcService {

    public MonetaryCalcService() {
    }

    /**
     * 两个金额相加。
     * 刻度处理：先以中间刻度进行运算，最后按结果刻度舍入。
     * 舍入模式：使用上下文中的舍入模式。
     * 溢出检测：运算后检查系数是否超出最大字节限制。
     * 线程安全：本方法无状态，仅依赖传入参数，只读汇率表假设为静态快照。
     */
    public MonetaryAmount add(MonetaryAmount a, MonetaryAmount b, PrecisionContext ctx) {
        validateInputs(a, b, ctx);
        ensureSameCurrency(a, b);

        BigDecimal result = computeWithScale(
                a.getAmount().add(b.getAmount()),
                ctx
        );

        return roundAndCheckOverflow(result, a.getCurrencyCode(), ctx);
    }

    /**
     * 两个金额相减。
     * 刻度处理：先以中间刻度进行运算，最后按结果刻度舍入。
     * 舍入模式：使用上下文中的舍入模式。
     * 溢出检测：运算后检查系数是否超出最大字节限制。
     * 线程安全：本方法无状态，仅依赖传入参数，只读汇率表假设为静态快照。
     */
    public MonetaryAmount subtract(MonetaryAmount a, MonetaryAmount b, PrecisionContext ctx) {
        validateInputs(a, b, ctx);
        ensureSameCurrency(a, b);

        BigDecimal result = computeWithScale(
                a.getAmount().subtract(b.getAmount()),
                ctx
        );

        return roundAndCheckOverflow(result, a.getCurrencyCode(), ctx);
    }

    /**
     * 金额与标量相乘。
     * 刻度处理：先以中间刻度进行运算，最后按结果刻度舍入。
     * 舍入模式：使用上下文中的舍入模式。
     * 溢出检测：运算后检查系数是否超出最大字节限制。
     * 线程安全：本方法无状态，仅依赖传入参数，只读汇率表假设为静态快照。
     */
    public MonetaryAmount multiply(MonetaryAmount a, BigDecimal multiplier, PrecisionContext ctx) {
        validateInput(a);
        validateContext(ctx);
        Objects.requireNonNull(multiplier, "multiplier cannot be null");

        BigDecimal result = computeWithScale(
                a.getAmount().multiply(multiplier),
                ctx
        );

        return roundAndCheckOverflow(result, a.getCurrencyCode(), ctx);
    }

    /**
     * 金额与标量相除。
     * 刻度处理：除法时必须显式指定舍入模式，以中间刻度计算后再按结果刻度舍入。
     * 舍入模式：使用上下文中的舍入模式。
     * 溢出检测：运算后检查系数是否超出最大字节限制。
     * 除零检测：除数为零时抛出结构化异常。
     * 线程安全：本方法无状态，仅依赖传入参数，只读汇率表假设为静态快照。
     */
    public MonetaryAmount divide(MonetaryAmount a, BigDecimal divisor, PrecisionContext ctx) {
        validateInput(a);
        validateContext(ctx);
        Objects.requireNonNull(divisor, "divisor cannot be null");

        if (divisor.compareTo(BigDecimal.ZERO) == 0) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.DIVISION_BY_ZERO,
                    "Division by zero",
                    "Cannot divide monetary amount by zero"
            );
        }

        BigDecimal result = a.getAmount().divide(
                divisor,
                Math.max(ctx.getIntermediateScale(), ctx.getResultScale() + 10),
                ctx.getRoundingMode().toMathRoundingMode()
        );

        return roundAndCheckOverflow(result, a.getCurrencyCode(), ctx);
    }

    /**
     * 应用汇率进行货币转换。
     * 刻度处理：汇率转换时至少使用中间刻度，以减少转换误差。
     * 舍入模式：使用上下文中的舍入模式。
     * 溢出检测：转换后检查系数是否超出最大字节限制。
     * 线程安全：本方法无状态，仅依赖传入参数，只读汇率表假设为静态快照。
     */
    public MonetaryAmount convert(MonetaryAmount amount, ExchangeRate rate, PrecisionContext ctx) {
        validateInput(amount);
        validateContext(ctx);
        Objects.requireNonNull(rate, "rate cannot be null");

        if (!amount.getCurrencyCode().equalsIgnoreCase(rate.getFromCurrency())) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.CURRENCY_MISMATCH,
                    "Currency mismatch for exchange rate",
                    "Amount currency: " + amount.getCurrencyCode() + ", Rate from: " + rate.getFromCurrency()
            );
        }

        BigDecimal converted = amount.getAmount().multiply(rate.getRate());
        BigDecimal scaled = computeWithScale(converted, ctx);

        return roundAndCheckOverflow(scaled, rate.getToCurrency(), ctx);
    }

    /**
     * 应用税率计算含税金额。
     * 刻度处理：税率应用时至少使用中间刻度，税率按 [0, 100] 区间处理，左闭右闭。
     * 舍入模式：使用上下文中的舍入模式。
     * 溢出检测：计算后检查系数是否超出最大字节限制。
     * 线程安全：本方法无状态，仅依赖传入参数，只读汇率表假设为静态快照。
     */
    public MonetaryAmount applyTax(MonetaryAmount amount, TaxRate taxRate, PrecisionContext ctx) {
        validateInput(amount);
        validateContext(ctx);
        Objects.requireNonNull(taxRate, "taxRate cannot be null");

        BigDecimal taxMultiplier = taxRate.toMultiplier();
        BigDecimal result = amount.getAmount().multiply(taxMultiplier);
        BigDecimal scaled = computeWithScale(result, ctx);

        return roundAndCheckOverflow(scaled, amount.getCurrencyCode(), ctx);
    }

    /**
     * 计算税额部分（不含税基）。
     * 刻度处理：税率应用时至少使用中间刻度，税率按 [0, 100] 区间处理，左闭右闭。
     * 舍入模式：使用上下文中的舍入模式。
     * 溢出检测：计算后检查系数是否超出最大字节限制。
     * 线程安全：本方法无状态，仅依赖传入参数，只读汇率表假设为静态快照。
     */
    public MonetaryAmount calculateTaxAmount(MonetaryAmount amount, TaxRate taxRate, PrecisionContext ctx) {
        validateInput(amount);
        validateContext(ctx);
        Objects.requireNonNull(taxRate, "taxRate cannot be null");

        BigDecimal taxPortion = taxRate.getTaxPortionMultiplier();
        BigDecimal result = amount.getAmount().multiply(taxPortion);
        BigDecimal scaled = computeWithScale(result, ctx);

        return roundAndCheckOverflow(scaled, amount.getCurrencyCode(), ctx);
    }

    /**
     * 链式运算执行器。
     * 刻度处理：每步可选择是否在该步进行舍入，累积误差可报告。
     * 舍入模式：使用上下文中的舍入模式。
     * 溢出检测：每步运算后检查系数是否超出最大字节限制。
     * 空操作数处理：空操作数列表禁止静默返回非零金额，必须显式失败。
     * 线程安全：本方法无状态，仅依赖传入参数，只读汇率表假设为静态快照。
     */
    public MonetaryChainResult executeChain(
            MonetaryAmount initialAmount,
            List<MonetaryOperation> operations,
            PrecisionContext ctx,
            boolean includeStepDetails
    ) {
        validateInput(initialAmount);
        validateContext(ctx);
        Objects.requireNonNull(operations, "operations cannot be null");

        if (operations.isEmpty()) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.EMPTY_OPERANDS,
                    "Empty operation list",
                    "Chain operation requires at least one operation; empty list not allowed"
            );
        }

        if (operations.size() > ctx.getMaxOperationSteps()) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.STEPS_EXCEEDED,
                    "Operation steps exceeded",
                    "Maximum steps: " + ctx.getMaxOperationSteps() + ", Requested: " + operations.size()
            );
        }

        List<StepResult> stepResults = new ArrayList<>();
        BigDecimal current = initialAmount.getAmount();
        String currentCurrency = initialAmount.getCurrencyCode();
        BigDecimal totalError = BigDecimal.ZERO;
        int stepsWithRounding = 0;

        for (int i = 0; i < operations.size(); i++) {
            MonetaryOperation op = operations.get(i);
            BigDecimal beforeOp = current;

            OperationStepResult stepResult = executeOperation(current, currentCurrency, op, ctx);
            current = stepResult.value();
            currentCurrency = stepResult.currency();

            boolean shouldRound = shouldRoundAtStep(op);
            BigDecimal intermediate = current;
            BigDecimal rounded = current;
            BigDecimal roundingError = BigDecimal.ZERO;

            if (shouldRound) {
                rounded = current.setScale(ctx.getResultScale(), ctx.getRoundingMode().toMathRoundingMode());
                roundingError = rounded.subtract(current).abs();
                current = rounded;
                totalError = totalError.add(roundingError);
                stepsWithRounding++;
            }

            checkCoefficientOverflow(current, ctx);

            if (includeStepDetails) {
                stepResults.add(new StepResult(
                        i,
                        op.getType(),
                        intermediate,
                        rounded,
                        roundingError,
                        currentCurrency,
                        buildStepDetail(op, beforeOp, current)
                ));
            }
        }

        BigDecimal finalRounded = current.setScale(
                ctx.getResultScale(),
                ctx.getRoundingMode().toMathRoundingMode()
        );

        MonetaryAmount finalAmount = MonetaryAmount.of(finalRounded, currentCurrency);
        BigDecimal errorBound = ctx.getCumulativeErrorBound(stepsWithRounding + 1);

        return new MonetaryChainResult(
                finalAmount,
                stepResults,
                errorBound,
                totalError,
                operations.size()
        );
    }

    /**
     * 金额格式化。
     * 格式化不影响比较相等性：两个相等的金额对象，无论格式化参数如何，equals 和 hashCode 保持一致。
     * 刻度处理：使用结果刻度格式化。
     * 线程安全：本方法无状态，仅依赖传入参数。
     */
    public String format(MonetaryAmount amount, PrecisionContext ctx) {
        validateInput(amount);
        validateContext(ctx);

        BigDecimal rounded = amount.getAmount().setScale(
                ctx.getResultScale(),
                ctx.getRoundingMode().toMathRoundingMode()
        );

        return rounded.toPlainString();
    }

    /**
     * 金额格式化（带本地化前缀）。
     * 格式化不影响比较相等性：两个相等的金额对象，无论格式化参数如何，equals 和 hashCode 保持一致。
     * 线程安全：本方法无状态，仅依赖传入参数。
     */
    public String format(MonetaryAmount amount, PrecisionContext ctx, String currencyPrefix, String decimalSeparator) {
        validateInput(amount);
        validateContext(ctx);

        BigDecimal rounded = amount.getAmount().setScale(
                ctx.getResultScale(),
                ctx.getRoundingMode().toMathRoundingMode()
        );

        String plain = rounded.toPlainString();
        if (decimalSeparator != null && !decimalSeparator.equals(".")) {
            plain = plain.replace('.', decimalSeparator.charAt(0));
        }

        if (currencyPrefix != null && !currencyPrefix.isEmpty()) {
            return currencyPrefix + plain;
        }
        return plain;
    }

    private void validateInputs(MonetaryAmount a, MonetaryAmount b, PrecisionContext ctx) {
        validateInput(a);
        validateInput(b);
        validateContext(ctx);
    }

    private void validateInput(MonetaryAmount a) {
        Objects.requireNonNull(a, "amount cannot be null");
        if (!CurrencyCodeRegistry.isValidCurrency(a.getCurrencyCode())) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.INVALID_CURRENCY,
                    "Invalid currency code",
                    "Currency: " + a.getCurrencyCode() + ", Supported: " + CurrencyCodeRegistry.getAllSupportedCurrencies().keySet()
            );
        }
    }

    private void validateContext(PrecisionContext ctx) {
        Objects.requireNonNull(ctx, "context cannot be null");
        if (ctx.getResultScale() > CurrencyCodeRegistry.MAX_RESULT_SCALE) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.SCALE_EXCEEDED,
                    "Result scale exceeds maximum",
                    "Max: " + CurrencyCodeRegistry.MAX_RESULT_SCALE + ", Requested: " + ctx.getResultScale()
            );
        }
        if (ctx.getIntermediateScale() < CurrencyCodeRegistry.MIN_INTERMEDIATE_SCALE) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.PRECISION_REJECTED,
                    "Intermediate scale below minimum",
                    "Min: " + CurrencyCodeRegistry.MIN_INTERMEDIATE_SCALE + ", Requested: " + ctx.getIntermediateScale()
            );
        }
    }

    private void ensureSameCurrency(MonetaryAmount a, MonetaryAmount b) {
        if (!a.hasSameCurrency(b)) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.CURRENCY_MISMATCH,
                    "Currency mismatch",
                    "a: " + a.getCurrencyCode() + ", b: " + b.getCurrencyCode()
            );
        }
    }

    private BigDecimal computeWithScale(BigDecimal value, PrecisionContext ctx) {
        int targetScale = Math.max(ctx.getIntermediateScale(), ctx.getResultScale() + 10);
        if (value.scale() < targetScale) {
            return value.setScale(targetScale, RoundingMode.UNNECESSARY);
        }
        return value;
    }

    private MonetaryAmount roundAndCheckOverflow(BigDecimal value, String currency, PrecisionContext ctx) {
        checkCoefficientOverflow(value, ctx);
        BigDecimal rounded = value.setScale(ctx.getResultScale(), ctx.getRoundingMode().toMathRoundingMode());
        return MonetaryAmount.of(rounded, currency);
    }

    private void checkCoefficientOverflow(BigDecimal value, PrecisionContext ctx) {
        BigInteger unscaled = value.unscaledValue();
        byte[] bytes = unscaled.abs().toByteArray();
        if (bytes.length > ctx.getMaxCoefficientBytes()) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.OVERFLOW,
                    "Coefficient overflow",
                    "Max bytes: " + ctx.getMaxCoefficientBytes() + ", Actual: " + bytes.length
            );
        }
    }

    private boolean shouldRoundAtStep(MonetaryOperation op) {
        if (op.isRoundAtStep() != null) {
            return op.isRoundAtStep();
        }
        return false;
    }

    private String buildStepDetail(MonetaryOperation op, BigDecimal before, BigDecimal after) {
        return "Operation: " + op.getType() + ", Before: " + before + ", After: " + after;
    }

    private OperationStepResult executeOperation(
            BigDecimal current,
            String currentCurrency,
            MonetaryOperation op,
            PrecisionContext ctx
    ) {
        return switch (op.getType()) {
            case ADD -> {
                if (op.getOperand() == null) {
                    throw new MonetaryCalcException(
                            MonetaryCalcException.ErrorCode.NULL_INPUT,
                            "Missing operand for ADD operation",
                            "ADD requires a monetary operand"
                    );
                }
                ensureSameCurrency(currentCurrency, op.getOperand().getCurrencyCode());
                BigDecimal result = current.add(op.getOperand().getAmount());
                yield new OperationStepResult(result, currentCurrency);
            }
            case SUBTRACT -> {
                if (op.getOperand() == null) {
                    throw new MonetaryCalcException(
                            MonetaryCalcException.ErrorCode.NULL_INPUT,
                            "Missing operand for SUBTRACT operation",
                            "SUBTRACT requires a monetary operand"
                    );
                }
                ensureSameCurrency(currentCurrency, op.getOperand().getCurrencyCode());
                BigDecimal result = current.subtract(op.getOperand().getAmount());
                yield new OperationStepResult(result, currentCurrency);
            }
            case MULTIPLY -> {
                if (op.getMultiplier() == null) {
                    throw new MonetaryCalcException(
                            MonetaryCalcException.ErrorCode.NULL_INPUT,
                            "Missing multiplier for MULTIPLY operation",
                            "MULTIPLY requires a BigDecimal multiplier"
                    );
                }
                BigDecimal result = current.multiply(op.getMultiplier());
                yield new OperationStepResult(result, currentCurrency);
            }
            case DIVIDE -> {
                if (op.getMultiplier() == null) {
                    throw new MonetaryCalcException(
                            MonetaryCalcException.ErrorCode.NULL_INPUT,
                            "Missing divisor for DIVIDE operation",
                            "DIVIDE requires a BigDecimal divisor"
                    );
                }
                if (op.getMultiplier().compareTo(BigDecimal.ZERO) == 0) {
                    throw new MonetaryCalcException(
                            MonetaryCalcException.ErrorCode.DIVISION_BY_ZERO,
                            "Division by zero in chain operation",
                            "Cannot divide by zero"
                    );
                }
                BigDecimal result = current.divide(
                        op.getMultiplier(),
                        Math.max(ctx.getIntermediateScale(), ctx.getResultScale() + 10),
                        ctx.getRoundingMode().toMathRoundingMode()
                );
                yield new OperationStepResult(result, currentCurrency);
            }
            case APPLY_EXCHANGE_RATE -> {
                if (op.getExchangeRate() == null) {
                    throw new MonetaryCalcException(
                            MonetaryCalcException.ErrorCode.NULL_INPUT,
                            "Missing exchange rate",
                            "APPLY_EXCHANGE_RATE requires an ExchangeRate"
                    );
                }
                ExchangeRate rate = op.getExchangeRate();
                if (!currentCurrency.equalsIgnoreCase(rate.getFromCurrency())) {
                    throw new MonetaryCalcException(
                            MonetaryCalcException.ErrorCode.CURRENCY_MISMATCH,
                            "Currency mismatch for exchange rate",
                            "Current: " + currentCurrency + ", Expected: " + rate.getFromCurrency()
                    );
                }
                BigDecimal result = current.multiply(rate.getRate());
                yield new OperationStepResult(result, rate.getToCurrency());
            }
            case APPLY_TAX_RATE -> {
                if (op.getTaxRate() == null) {
                    throw new MonetaryCalcException(
                            MonetaryCalcException.ErrorCode.NULL_INPUT,
                            "Missing tax rate",
                            "APPLY_TAX_RATE requires a TaxRate"
                    );
                }
                BigDecimal multiplier = op.getTaxRate().toMultiplier();
                BigDecimal result = current.multiply(multiplier);
                yield new OperationStepResult(result, currentCurrency);
            }
            case ROUND -> new OperationStepResult(current, currentCurrency);
        };
    }

    private void ensureSameCurrency(String current, String operand) {
        if (!current.equalsIgnoreCase(operand)) {
            throw new MonetaryCalcException(
                    MonetaryCalcException.ErrorCode.CURRENCY_MISMATCH,
                    "Currency mismatch in chain operation",
                    "Current: " + current + ", Operand: " + operand
            );
        }
    }

    private record OperationStepResult(BigDecimal value, String currency) {}
}
