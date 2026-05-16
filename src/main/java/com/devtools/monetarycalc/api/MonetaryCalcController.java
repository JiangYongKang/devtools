package com.devtools.monetarycalc.api;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.devtools.monetarycalc.CurrencyCodeRegistry;
import com.devtools.monetarycalc.ExchangeRate;
import com.devtools.monetarycalc.MonetaryAmount;
import com.devtools.monetarycalc.MonetaryCalcException;
import com.devtools.monetarycalc.MonetaryCalcService;
import com.devtools.monetarycalc.MonetaryChainResult;
import com.devtools.monetarycalc.MonetaryOperation;
import com.devtools.monetarycalc.MonetaryRoundingMode;
import com.devtools.monetarycalc.PrecisionContext;
import com.devtools.monetarycalc.StepResult;
import com.devtools.monetarycalc.TaxRate;

@RestController
@RequestMapping("/api/monetarycalc")
public class MonetaryCalcController {

    private final MonetaryCalcService service;

    @Autowired
    public MonetaryCalcController(MonetaryCalcService service) {
        this.service = service;
    }

    @PostMapping("/add")
    public ResponseEntity<ApiResponse<MonetaryApiResponse>> add(@RequestBody MonetaryApiRequest request) {
        try {
            PrecisionContext ctx = buildContext(request);
            MonetaryAmount a = parseAmount(request.amount(), request.currencyCode());
            MonetaryAmount b = parseAmount(request.operandAmount(), request.operandCurrency() != null ? request.operandCurrency() : request.currencyCode());
            MonetaryAmount result = service.add(a, b, ctx);
            return ResponseEntity.ok(ApiResponse.success(buildResponse(result, ctx, null, null)));
        } catch (MonetaryCalcException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getErrorCode().name(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/subtract")
    public ResponseEntity<ApiResponse<MonetaryApiResponse>> subtract(@RequestBody MonetaryApiRequest request) {
        try {
            PrecisionContext ctx = buildContext(request);
            MonetaryAmount a = parseAmount(request.amount(), request.currencyCode());
            MonetaryAmount b = parseAmount(request.operandAmount(), request.operandCurrency() != null ? request.operandCurrency() : request.currencyCode());
            MonetaryAmount result = service.subtract(a, b, ctx);
            return ResponseEntity.ok(ApiResponse.success(buildResponse(result, ctx, null, null)));
        } catch (MonetaryCalcException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getErrorCode().name(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/multiply")
    public ResponseEntity<ApiResponse<MonetaryApiResponse>> multiply(@RequestBody MonetaryApiRequest request) {
        try {
            PrecisionContext ctx = buildContext(request);
            MonetaryAmount a = parseAmount(request.amount(), request.currencyCode());
            BigDecimal multiplier = new BigDecimal(request.multiplier());
            MonetaryAmount result = service.multiply(a, multiplier, ctx);
            return ResponseEntity.ok(ApiResponse.success(buildResponse(result, ctx, null, null)));
        } catch (MonetaryCalcException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getErrorCode().name(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/divide")
    public ResponseEntity<ApiResponse<MonetaryApiResponse>> divide(@RequestBody MonetaryApiRequest request) {
        try {
            PrecisionContext ctx = buildContext(request);
            MonetaryAmount a = parseAmount(request.amount(), request.currencyCode());
            BigDecimal divisor = new BigDecimal(request.divisor());
            MonetaryAmount result = service.divide(a, divisor, ctx);
            return ResponseEntity.ok(ApiResponse.success(buildResponse(result, ctx, null, null)));
        } catch (MonetaryCalcException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getErrorCode().name(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/convert")
    public ResponseEntity<ApiResponse<MonetaryApiResponse>> convert(@RequestBody MonetaryApiRequest request) {
        try {
            PrecisionContext ctx = buildContext(request);
            MonetaryAmount amount = parseAmount(request.amount(), request.rateFromCurrency());
            ExchangeRate rate = ExchangeRate.of(request.rateValue(), request.rateFromCurrency(), request.rateToCurrency());
            MonetaryAmount result = service.convert(amount, rate, ctx);
            return ResponseEntity.ok(ApiResponse.success(buildResponse(result, ctx, null, null)));
        } catch (MonetaryCalcException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getErrorCode().name(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/applyTax")
    public ResponseEntity<ApiResponse<MonetaryApiResponse>> applyTax(@RequestBody MonetaryApiRequest request) {
        try {
            PrecisionContext ctx = buildContext(request);
            MonetaryAmount amount = parseAmount(request.amount(), request.currencyCode());
            TaxRate taxRate = parseTaxRate(request);
            MonetaryAmount result = service.applyTax(amount, taxRate, ctx);
            return ResponseEntity.ok(ApiResponse.success(buildResponse(result, ctx, null, null)));
        } catch (MonetaryCalcException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getErrorCode().name(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/chain")
    public ResponseEntity<ApiResponse<MonetaryApiResponse>> chain(@RequestBody MonetaryApiRequest request) {
        try {
            PrecisionContext ctx = buildContext(request);
            MonetaryAmount initial = parseAmount(request.amount(), request.currencyCode());
            List<MonetaryOperation> operations = parseChainOperations(request.chainOperations(), request.currencyCode());
            boolean includeDetails = Boolean.TRUE.equals(request.includeStepDetails());
            MonetaryChainResult result = service.executeChain(initial, operations, ctx, includeDetails);
            return ResponseEntity.ok(ApiResponse.success(buildChainResponse(result, ctx)));
        } catch (MonetaryCalcException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getErrorCode().name(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @GetMapping("/config")
    public ResponseEntity<ApiResponse<ConfigResponse>> config() {
        return ResponseEntity.ok(ApiResponse.success(new ConfigResponse(
                CurrencyCodeRegistry.TABLE_VERSION,
                CurrencyCodeRegistry.DEFAULT_SCALE,
                CurrencyCodeRegistry.MIN_INTERMEDIATE_SCALE,
                CurrencyCodeRegistry.MAX_RESULT_SCALE,
                CurrencyCodeRegistry.MAX_COEFFICIENT_BYTES,
                CurrencyCodeRegistry.MAX_OPERATION_STEPS,
                CurrencyCodeRegistry.getAllSupportedCurrencies()
        )));
    }

    private PrecisionContext buildContext(MonetaryApiRequest request) {
        MonetaryRoundingMode mode = MonetaryRoundingMode.HALF_EVEN;
        if (request.roundingMode() != null) {
            mode = MonetaryRoundingMode.valueOf(request.roundingMode().toUpperCase());
        }
        int resultScale = request.resultScale() != null ? request.resultScale() : CurrencyCodeRegistry.DEFAULT_SCALE;
        int intermediateScale = request.intermediateScale() != null ? request.intermediateScale() : CurrencyCodeRegistry.MIN_INTERMEDIATE_SCALE;
        return PrecisionContext.of(intermediateScale, resultScale, mode);
    }

    private MonetaryAmount parseAmount(String amountStr, String currency) {
        Objects.requireNonNull(amountStr, "amount cannot be null");
        Objects.requireNonNull(currency, "currencyCode cannot be null");
        return MonetaryAmount.of(new BigDecimal(amountStr), currency);
    }

    private TaxRate parseTaxRate(MonetaryApiRequest request) {
        String typeStr = request.taxRateType();
        TaxRate.TaxRateType type = typeStr != null && typeStr.equalsIgnoreCase("MULTIPLIER")
                ? TaxRate.TaxRateType.MULTIPLIER
                : TaxRate.TaxRateType.PERCENTAGE;
        if (type == TaxRate.TaxRateType.MULTIPLIER) {
            return TaxRate.ofMultiplier(request.taxRateValue());
        }
        return TaxRate.ofPercentage(request.taxRateValue());
    }

    private List<MonetaryOperation> parseChainOperations(List<MonetaryApiRequest.ChainOperation> ops, String defaultCurrency) {
        List<MonetaryOperation> result = new ArrayList<>();
        for (MonetaryApiRequest.ChainOperation op : ops) {
            MonetaryOperation.OperationType type = MonetaryOperation.OperationType.valueOf(op.type().toUpperCase());
            boolean roundAtStep = Boolean.TRUE.equals(op.roundAtStep());
            switch (type) {
                case ADD -> {
                    MonetaryAmount amt = MonetaryAmount.of(new BigDecimal(op.amount()), op.currency() != null ? op.currency() : defaultCurrency);
                    result.add(MonetaryOperation.add(amt, roundAtStep));
                }
                case SUBTRACT -> {
                    MonetaryAmount amt = MonetaryAmount.of(new BigDecimal(op.amount()), op.currency() != null ? op.currency() : defaultCurrency);
                    result.add(MonetaryOperation.subtract(amt, roundAtStep));
                }
                case MULTIPLY -> {
                    result.add(MonetaryOperation.multiply(new BigDecimal(op.multiplier()), roundAtStep));
                }
                case DIVIDE -> {
                    result.add(MonetaryOperation.divide(new BigDecimal(op.multiplier()), roundAtStep));
                }
                case APPLY_EXCHANGE_RATE -> {
                    ExchangeRate rate = ExchangeRate.of(op.rateValue(), op.rateFrom(), op.rateTo());
                    result.add(MonetaryOperation.exchange(rate, roundAtStep));
                }
                case APPLY_TAX_RATE -> {
                    TaxRate.TaxRateType trType = op.taxRateType() != null && op.taxRateType().equalsIgnoreCase("MULTIPLIER")
                            ? TaxRate.TaxRateType.MULTIPLIER
                            : TaxRate.TaxRateType.PERCENTAGE;
                    TaxRate tr = trType == TaxRate.TaxRateType.MULTIPLIER
                            ? TaxRate.ofMultiplier(op.taxRateValue())
                            : TaxRate.ofPercentage(op.taxRateValue());
                    result.add(MonetaryOperation.applyTax(tr, roundAtStep));
                }
                case ROUND -> {
                    result.add(MonetaryOperation.round());
                }
            }
        }
        return result;
    }

    private MonetaryApiResponse buildResponse(MonetaryAmount amount, PrecisionContext ctx, MonetaryChainResult chainResult, List<StepResult> steps) {
        String formatted = service.format(amount, ctx);
        return new MonetaryApiResponse(
                amount.getAmount().toPlainString(),
                amount.getCurrencyCode(),
                formatted,
                ctx.getResultScale(),
                ctx.getRoundingMode().name(),
                chainResult != null ? chainResult.cumulativeErrorBound() : null,
                chainResult != null ? chainResult.actualCumulativeError() : null,
                chainResult != null ? chainResult.totalSteps() : null,
                steps != null ? buildStepDetails(steps) : null,
                CurrencyCodeRegistry.TABLE_VERSION
        );
    }

    private MonetaryApiResponse buildChainResponse(MonetaryChainResult result, PrecisionContext ctx) {
        String formatted = service.format(result.finalAmount(), ctx);
        return new MonetaryApiResponse(
                result.finalAmount().getAmount().toPlainString(),
                result.finalAmount().getCurrencyCode(),
                formatted,
                ctx.getResultScale(),
                ctx.getRoundingMode().name(),
                result.cumulativeErrorBound(),
                result.actualCumulativeError(),
                result.totalSteps(),
                result.stepResults() != null ? buildStepDetails(result.stepResults()) : null,
                CurrencyCodeRegistry.TABLE_VERSION
        );
    }

    private List<MonetaryApiResponse.StepDetail> buildStepDetails(List<StepResult> steps) {
        List<MonetaryApiResponse.StepDetail> details = new ArrayList<>();
        for (StepResult step : steps) {
            details.add(new MonetaryApiResponse.StepDetail(
                    step.stepIndex(),
                    step.operationType().name(),
                    step.intermediateValue() != null ? step.intermediateValue().toPlainString() : null,
                    step.roundedValue() != null ? step.roundedValue().toPlainString() : null,
                    step.roundingError() != null ? step.roundingError().toPlainString() : null,
                    step.currencyCode()
            ));
        }
        return details;
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            String errorDetail
    ) {
        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null);
        }

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, null);
        }

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage, String detail) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, detail);
        }
    }

    public record ConfigResponse(
            String tableVersion,
            Integer defaultScale,
            Integer minIntermediateScale,
            Integer maxResultScale,
            Integer maxCoefficientBytes,
            Integer maxOperationSteps,
            java.util.Map<String, Integer> supportedCurrencies
    ) {
    }
}
