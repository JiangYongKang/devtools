package com.devtools.monetarycalc.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class MonetaryCalcControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testAddSuccess() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"operandAmount\": \"50.50\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value("150.50"))
                .andExpect(jsonPath("$.data.currencyCode").value("USD"))
                .andExpect(jsonPath("$.data.formattedAmount").value("150.50"));
    }

    @Test
    void testSubtractSuccess() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"operandAmount\": \"30.25\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/subtract")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value("69.75"));
    }

    @Test
    void testMultiplySuccess() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"multiplier\": \"2.5\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/multiply")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value("250.00"));
    }

    @Test
    void testDivideSuccess() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"divisor\": \"3\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/divide")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value("33.33"));
    }

    @Test
    void testConvertSuccess() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"rateFromCurrency\": \"USD\"," +
                "\"rateToCurrency\": \"EUR\"," +
                "\"rateValue\": \"0.85\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value("85.00"))
                .andExpect(jsonPath("$.data.currencyCode").value("EUR"));
    }

    @Test
    void testApplyTaxSuccess() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"taxRateValue\": \"20\"," +
                "\"taxRateType\": \"PERCENTAGE\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/applyTax")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value("120.00"));
    }

    @Test
    void testChainSuccess() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"chainOperations\": [" +
                "  {\"type\": \"ADD\", \"amount\": \"50.00\", \"currency\": \"USD\"}," +
                "  {\"type\": \"MULTIPLY\", \"multiplier\": \"2\"}," +
                "  {\"type\": \"APPLY_TAX_RATE\", \"taxRateValue\": \"20\", \"taxRateType\": \"PERCENTAGE\"}" +
                "]," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2," +
                "\"includeStepDetails\": true" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/chain")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value("360.00"))
                .andExpect(jsonPath("$.data.totalSteps").value(3))
                .andExpect(jsonPath("$.data.stepDetails", hasSize(3)));
    }

    @Test
    void testBankersRoundingBoundary() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"1.005\"," +
                "\"currencyCode\": \"USD\"," +
                "\"multiplier\": \"1\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/multiply")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value("1.00"));

        String requestBody2 = "{" +
                "\"amount\": \"1.015\"," +
                "\"currencyCode\": \"USD\"," +
                "\"multiplier\": \"1\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/multiply")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amount").value("1.02"));
    }

    @Test
    void testDivisionByZeroError() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"divisor\": \"0\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/divide")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("DIVISION_BY_ZERO"));
    }

    @Test
    void testInvalidCurrencyError() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"INVALID\"," +
                "\"operandAmount\": \"50.00\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CURRENCY"));
    }

    @Test
    void testCurrencyMismatchError() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"operandAmount\": \"50.00\"," +
                "\"operandCurrency\": \"EUR\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CURRENCY_MISMATCH"));
    }

    @Test
    void testEmptyChainError() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"chainOperations\": []," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/chain")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_OPERANDS"));
    }

    @Test
    void testScaleExceededError() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"operandAmount\": \"50.00\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 12" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("SCALE_EXCEEDED"));
    }

    @Test
    void testPrecisionRejectedError() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"operandAmount\": \"50.00\"," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"intermediateScale\": 4," +
                "\"resultScale\": 2" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("PRECISION_REJECTED"));
    }

    @Test
    void testGetConfig() throws Exception {
        mockMvc.perform(get("/api/monetarycalc/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tableVersion").value("2024.01"))
                .andExpect(jsonPath("$.data.defaultScale").value(2))
                .andExpect(jsonPath("$.data.minIntermediateScale").value(8))
                .andExpect(jsonPath("$.data.maxResultScale").value(8))
                .andExpect(jsonPath("$.data.supportedCurrencies.USD").value(2))
                .andExpect(jsonPath("$.data.supportedCurrencies.JPY").value(0));
    }

    @Test
    void testChainWithStepRoundingShowsErrorAccumulation() throws Exception {
        String requestBody = "{" +
                "\"amount\": \"100.00\"," +
                "\"currencyCode\": \"USD\"," +
                "\"chainOperations\": [" +
                "  {\"type\": \"DIVIDE\", \"multiplier\": \"3\", \"roundAtStep\": true}," +
                "  {\"type\": \"MULTIPLY\", \"multiplier\": \"3\", \"roundAtStep\": true}" +
                "]," +
                "\"roundingMode\": \"HALF_EVEN\"," +
                "\"resultScale\": 2," +
                "\"includeStepDetails\": true" +
                "}";

        mockMvc.perform(post("/api/monetarycalc/chain")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value("99.99"))
                .andExpect(jsonPath("$.data.actualCumulativeError").isNotEmpty());
    }
}
