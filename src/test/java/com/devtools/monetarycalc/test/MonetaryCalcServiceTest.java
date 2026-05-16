package com.devtools.monetarycalc.test;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.monetarycalc.CurrencyCodeRegistry;
import com.devtools.monetarycalc.ExchangeRate;
import com.devtools.monetarycalc.MonetaryAmount;
import com.devtools.monetarycalc.MonetaryCalcException;
import com.devtools.monetarycalc.MonetaryCalcService;
import com.devtools.monetarycalc.MonetaryChainResult;
import com.devtools.monetarycalc.MonetaryOperation;
import com.devtools.monetarycalc.MonetaryRoundingMode;
import com.devtools.monetarycalc.PrecisionContext;
import com.devtools.monetarycalc.TaxRate;

class MonetaryCalcServiceTest {

    private final MonetaryCalcService service = new MonetaryCalcService();

    @Test
    void testAddBasic() {
        MonetaryAmount a = MonetaryAmount.of("100.00", "USD");
        MonetaryAmount b = MonetaryAmount.of("50.50", "USD");
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryAmount result = service.add(a, b, ctx);
        assertEquals(new BigDecimal("150.50"), result.getAmount());
        assertEquals("USD", result.getCurrencyCode());
    }

    @Test
    void testSubtractBasic() {
        MonetaryAmount a = MonetaryAmount.of("100.00", "USD");
        MonetaryAmount b = MonetaryAmount.of("30.25", "USD");
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryAmount result = service.subtract(a, b, ctx);
        assertEquals(new BigDecimal("69.75"), result.getAmount());
    }

    @Test
    void testMultiplyBasic() {
        MonetaryAmount a = MonetaryAmount.of("100.00", "USD");
        BigDecimal multiplier = new BigDecimal("2.5");
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryAmount result = service.multiply(a, multiplier, ctx);
        assertEquals(new BigDecimal("250.00"), result.getAmount());
    }

    @Test
    void testDivideBasic() {
        MonetaryAmount a = MonetaryAmount.of("100.00", "USD");
        BigDecimal divisor = new BigDecimal("3");
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryAmount result = service.divide(a, divisor, ctx);
        assertEquals(new BigDecimal("33.33"), result.getAmount());
    }

    @Test
    void testBankersRoundingBoundary() {
        MonetaryAmount a = MonetaryAmount.of("1.005", "USD");
        BigDecimal multiplier = BigDecimal.ONE;
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryAmount result = service.multiply(a, multiplier, ctx);
        assertEquals(new BigDecimal("1.00"), result.getAmount());

        MonetaryAmount b = MonetaryAmount.of("1.015", "USD");
        MonetaryAmount result2 = service.multiply(b, multiplier, ctx);
        assertEquals(new BigDecimal("1.02"), result2.getAmount());
    }

    @Test
    void testPrecisionPropagation() {
        MonetaryAmount a = MonetaryAmount.of("100.00000000", "USD");
        BigDecimal multiplier = new BigDecimal("1.23456789");
        PrecisionContext ctx = PrecisionContext.of(8, 4, MonetaryRoundingMode.HALF_EVEN);
        MonetaryAmount result = service.multiply(a, multiplier, ctx);
        assertEquals(new BigDecimal("123.4568"), result.getAmount());
    }

    @Test
    void testDivisionByZero() {
        MonetaryAmount a = MonetaryAmount.of("100.00", "USD");
        BigDecimal divisor = BigDecimal.ZERO;
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryCalcException ex = assertThrows(MonetaryCalcException.class, () -> service.divide(a, divisor, ctx));
        assertEquals(MonetaryCalcException.ErrorCode.DIVISION_BY_ZERO, ex.getErrorCode());
    }

    @Test
    void testInvalidCurrency() {
        MonetaryAmount a = MonetaryAmount.of("100.00", "INVALID");
        MonetaryAmount b = MonetaryAmount.of("50.00", "USD");
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryCalcException ex = assertThrows(MonetaryCalcException.class, () -> service.add(a, b, ctx));
        assertEquals(MonetaryCalcException.ErrorCode.INVALID_CURRENCY, ex.getErrorCode());
    }

    @Test
    void testCurrencyMismatch() {
        MonetaryAmount a = MonetaryAmount.of("100.00", "USD");
        MonetaryAmount b = MonetaryAmount.of("50.00", "EUR");
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryCalcException ex = assertThrows(MonetaryCalcException.class, () -> service.add(a, b, ctx));
        assertEquals(MonetaryCalcException.ErrorCode.CURRENCY_MISMATCH, ex.getErrorCode());
    }

    @Test
    void testExchangeRateConversion() {
        MonetaryAmount amount = MonetaryAmount.of("100.00", "USD");
        ExchangeRate rate = ExchangeRate.of("0.85", "USD", "EUR");
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryAmount result = service.convert(amount, rate, ctx);
        assertEquals(new BigDecimal("85.00"), result.getAmount());
        assertEquals("EUR", result.getCurrencyCode());
    }

    @Test
    void testTaxRateApplication() {
        MonetaryAmount amount = MonetaryAmount.of("100.00", "USD");
        TaxRate tax = TaxRate.ofPercentage("20");
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryAmount result = service.applyTax(amount, tax, ctx);
        assertEquals(new BigDecimal("120.00"), result.getAmount());
    }

    @Test
    void testNegativeTaxRateRejected() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> TaxRate.ofPercentage("-5"));
        assertTrue(ex.getMessage().contains("negative"));
    }

    @Test
    void testEmptyChainOperationsRejected() {
        MonetaryAmount initial = MonetaryAmount.of("100.00", "USD");
        List<MonetaryOperation> ops = List.of();
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryCalcException ex = assertThrows(MonetaryCalcException.class, () -> service.executeChain(initial, ops, ctx, true));
        assertEquals(MonetaryCalcException.ErrorCode.EMPTY_OPERANDS, ex.getErrorCode());
    }

    @Test
    void testChainAddMultiplyTax() {
        MonetaryAmount initial = MonetaryAmount.of("100.00", "USD");
        TaxRate tax = TaxRate.ofPercentage("20");
        List<MonetaryOperation> ops = List.of(
                MonetaryOperation.add(MonetaryAmount.of("50.00", "USD")),
                MonetaryOperation.multiply(new BigDecimal("2")),
                MonetaryOperation.applyTax(tax)
        );
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryChainResult result = service.executeChain(initial, ops, ctx, true);
        assertEquals(new BigDecimal("360.00"), result.finalAmount().getAmount());
        assertEquals(3, result.totalSteps());
    }

    @Test
    void testChainWithRoundingAtSteps() {
        MonetaryAmount initial = MonetaryAmount.of("100.00", "USD");
        List<MonetaryOperation> ops = List.of(
                MonetaryOperation.divide(new BigDecimal("3"), true),
                MonetaryOperation.multiply(new BigDecimal("3"), true)
        );
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryChainResult result = service.executeChain(initial, ops, ctx, true);
        assertEquals(new BigDecimal("99.99"), result.finalAmount().getAmount());
        assertTrue(result.actualCumulativeError().compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    void testOverflowDetection() {
        String veryLarge = "99999999999999999999999999999999999999999999999999999999999999999999999999";
        MonetaryAmount a = MonetaryAmount.of(veryLarge, "USD");
        MonetaryAmount b = MonetaryAmount.of("1", "USD");
        PrecisionContext ctx = PrecisionContext.of(8, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryCalcException ex = assertThrows(MonetaryCalcException.class, () -> service.add(a, b, ctx));
        assertEquals(MonetaryCalcException.ErrorCode.OVERFLOW, ex.getErrorCode());
    }

    @Test
    void testScaleExceedsMaximum() {
        MonetaryAmount a = MonetaryAmount.of("100.00", "USD");
        MonetaryAmount b = MonetaryAmount.of("50.00", "USD");
        PrecisionContext ctx = PrecisionContext.of(8, 12, MonetaryRoundingMode.HALF_EVEN);
        MonetaryCalcException ex = assertThrows(MonetaryCalcException.class, () -> service.add(a, b, ctx));
        assertEquals(MonetaryCalcException.ErrorCode.SCALE_EXCEEDED, ex.getErrorCode());
    }

    @Test
    void testIntermediateScaleBelowMinimum() {
        MonetaryAmount a = MonetaryAmount.of("100.00", "USD");
        MonetaryAmount b = MonetaryAmount.of("50.00", "USD");
        PrecisionContext ctx = PrecisionContext.of(4, 2, MonetaryRoundingMode.HALF_EVEN);
        MonetaryCalcException ex = assertThrows(MonetaryCalcException.class, () -> service.add(a, b, ctx));
        assertEquals(MonetaryCalcException.ErrorCode.PRECISION_REJECTED, ex.getErrorCode());
    }

    @Test
    void testCurrencyRegistryStaticValues() {
        assertEquals("2024.01", CurrencyCodeRegistry.TABLE_VERSION);
        assertEquals(2, CurrencyCodeRegistry.DEFAULT_SCALE);
        assertEquals(8, CurrencyCodeRegistry.MIN_INTERMEDIATE_SCALE);
        assertEquals(8, CurrencyCodeRegistry.MAX_RESULT_SCALE);
        assertTrue(CurrencyCodeRegistry.isValidCurrency("USD"));
        assertTrue(CurrencyCodeRegistry.isValidCurrency("EUR"));
        assertTrue(CurrencyCodeRegistry.isValidCurrency("CNY"));
        assertTrue(CurrencyCodeRegistry.isValidCurrency("JPY"));
        assertFalse(CurrencyCodeRegistry.isValidCurrency("INVALID"));
        assertEquals(2, CurrencyCodeRegistry.getScale("USD"));
        assertEquals(0, CurrencyCodeRegistry.getScale("JPY"));
    }

    @Test
    void testAmountEqualityIgnoresScale() {
        MonetaryAmount a1 = MonetaryAmount.of("100.00", "USD");
        MonetaryAmount a2 = MonetaryAmount.of("100.0000", "USD");
        assertEquals(a1, a2);
        assertEquals(a1.hashCode(), a2.hashCode());
    }

    @Test
    void testAmountEqualityCaseInsensitiveCurrency() {
        MonetaryAmount a1 = MonetaryAmount.of("100.00", "USD");
        MonetaryAmount a2 = MonetaryAmount.of("100.00", "usd");
        assertEquals(a1, a2);
    }
}
