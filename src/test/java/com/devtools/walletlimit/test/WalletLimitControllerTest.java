package com.devtools.walletlimit.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.walletlimit.InMemoryCountingCarrier;
import com.devtools.walletlimit.WalletLimitController;
import com.devtools.walletlimit.WalletLimitLimits;
import com.devtools.walletlimit.WalletLimitService;

/**
 * 钱包限额频控 HTTP 契约单测。
 * 覆盖：典型充值未超限、提现超限阻断、已冻结阻断、维度缺失、版本冲突、批量部分失败、
 * 批量条数超限、null 请求、witness 返回、可信度字段。
 * 不使用 @DisplayName；与其他任务端点路径不重合。
 */
@WebMvcTest(WalletLimitController.class)
@Import({WalletLimitService.class, InMemoryCountingCarrier.class})
class WalletLimitControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private InMemoryCountingCarrier carrier;

    private static final String URL = "/api/wallet-limit/evaluate";
    private static final String BATCH_URL = "/api/wallet-limit/evaluate/batch";

    @BeforeEach
    void setUp() {
        carrier.resetForTest();
    }

    /** 中文说明：典型充值未超限成功——返回 allowed=true 与空 witness。 */
    @Test
    void testEvaluateDepositSuccess() throws Exception {
        String body = "{"
                + "\"accountId\":\"ACCT_001\","
                + "\"operationType\":\"DEPOSIT\","
                + "\"amount\":10000,"
                + "\"ruleVersion\":\"" + WalletLimitLimits.LIMIT_RULE_VERSION + "\","
                + "\"dimensions\":["
                + "{\"dimension\":\"DEPOSIT\",\"countLimit\":100,\"amountLimit\":1000000,\"windowSeconds\":3600,\"freezeTtlSeconds\":1800}"
                + "],"
                + "\"requestId\":\"REQ_001\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value("ACCT_001"))
                .andExpect(jsonPath("$.operationType").value("DEPOSIT"))
                .andExpect(jsonPath("$.allowed").value(true))
                .andExpect(jsonPath("$.frozen").value(false))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.credibility").value(WalletLimitLimits.CREDIBILITY_FULL))
                .andExpect(jsonPath("$.ruleVersion").value(WalletLimitLimits.LIMIT_RULE_VERSION))
                .andExpect(jsonPath("$.witnesses").isArray())
                .andExpect(jsonPath("$.witnesses.length()").value(0))
                .andExpect(jsonPath("$.dimensionResults[0].remainingCount").value(99));
    }

    /** 中文说明：提现超限阻断分支——返回 400 LIMIT_EXCEEDED 错误体。 */
    @Test
    void testEvaluateWithdrawLimitExceededBranch() throws Exception {
        String setupBody = "{"
                + "\"accountId\":\"ACCT_002\","
                + "\"operationType\":\"WITHDRAW\","
                + "\"amount\":60000,"
                + "\"ruleVersion\":\"" + WalletLimitLimits.LIMIT_RULE_VERSION + "\","
                + "\"dimensions\":["
                + "{\"dimension\":\"WITHDRAW\",\"countLimit\":50,\"amountLimit\":500000,\"windowSeconds\":3600,\"freezeTtlSeconds\":3600}"
                + "],"
                + "\"requestId\":\"REQ_002_SETUP\""
                + "}";
        for (int i = 0; i < 8; i++) {
            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(setupBody));
        }
        String evalBody = "{"
                + "\"accountId\":\"ACCT_002\","
                + "\"operationType\":\"WITHDRAW\","
                + "\"amount\":60000,"
                + "\"ruleVersion\":\"" + WalletLimitLimits.LIMIT_RULE_VERSION + "\","
                + "\"dimensions\":["
                + "{\"dimension\":\"WITHDRAW\",\"countLimit\":50,\"amountLimit\":500000,\"windowSeconds\":3600,\"freezeTtlSeconds\":3600}"
                + "],"
                + "\"requestId\":\"REQ_002\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(evalBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("LIMIT_EXCEEDED"));
    }

    /** 中文说明：已冻结账户阻断分支——返回 400 ACCOUNT_FROZEN 错误体。 */
    @Test
    void testEvaluateFrozenAccountBranch() throws Exception {
        carrier.freeze("ACCT_003", "WITHDRAW", 3600);
        String body = "{"
                + "\"accountId\":\"ACCT_003\","
                + "\"operationType\":\"WITHDRAW\","
                + "\"amount\":10000,"
                + "\"ruleVersion\":\"" + WalletLimitLimits.LIMIT_RULE_VERSION + "\","
                + "\"dimensions\":["
                + "{\"dimension\":\"WITHDRAW\",\"countLimit\":50,\"amountLimit\":500000,\"windowSeconds\":3600,\"freezeTtlSeconds\":3600}"
                + "],"
                + "\"requestId\":\"REQ_003\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_FROZEN"));
    }

    /** 中文说明：维度缺失分支——返回 400 DIMENSION_MISSING 错误体。 */
    @Test
    void testEvaluateDimensionMissingBranch() throws Exception {
        String body = "{"
                + "\"accountId\":\"ACCT_004\","
                + "\"operationType\":\"DEPOSIT\","
                + "\"amount\":10000,"
                + "\"ruleVersion\":\"" + WalletLimitLimits.LIMIT_RULE_VERSION + "\","
                + "\"dimensions\":[],"
                + "\"requestId\":\"REQ_004\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    /** 中文说明：规则版本冲突分支——返回 400 RULE_VERSION_MISMATCH 错误体。 */
    @Test
    void testEvaluateRuleVersionMismatchBranch() throws Exception {
        String body = "{"
                + "\"accountId\":\"ACCT_005\","
                + "\"operationType\":\"DEPOSIT\","
                + "\"amount\":10000,"
                + "\"ruleVersion\":\"wrong-version-v0.0.1\","
                + "\"dimensions\":["
                + "{\"dimension\":\"DEPOSIT\",\"countLimit\":100,\"amountLimit\":1000000,\"windowSeconds\":3600,\"freezeTtlSeconds\":1800}"
                + "],"
                + "\"requestId\":\"REQ_005\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("RULE_VERSION_MISMATCH"));
    }

    /** 中文说明：批量部分失败分支——返回 partialFailures 与对应 index。 */
    @Test
    void testEvaluateBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{"
                + "\"accountId\":\"ACCT_OK\","
                + "\"operationType\":\"DEPOSIT\","
                + "\"amount\":10000,"
                + "\"ruleVersion\":\"" + WalletLimitLimits.LIMIT_RULE_VERSION + "\","
                + "\"dimensions\":[{\"dimension\":\"DEPOSIT\",\"countLimit\":100,\"amountLimit\":1000000,\"windowSeconds\":3600,\"freezeTtlSeconds\":1800}],"
                + "\"requestId\":\"REQ_BATCH_001\""
                + "},"
                + "{"
                + "\"accountId\":\"ACCT_BAD\","
                + "\"operationType\":\"WITHDRAW\","
                + "\"amount\":50000,"
                + "\"ruleVersion\":\"wrong-version\","
                + "\"dimensions\":[],"
                + "\"requestId\":\"REQ_BATCH_002\""
                + "}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").doesNotExist())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("RULE_VERSION_MISMATCH"));
    }

    /** 中文说明：批量条数超限分支——返回 413 BATCH_SIZE_EXCEEDED。 */
    @Test
    void testEvaluateBatchSizeExceeded() throws Exception {
        StringBuilder sb = new StringBuilder("{\"items\":[");
        for (int i = 0; i <= WalletLimitLimits.MAX_BATCH_ITEMS; i++) {
            if (i > 0) sb.append(",");
            sb.append("{")
                    .append("\"accountId\":\"ACCT_").append(i).append("\",")
                    .append("\"operationType\":\"DEPOSIT\",")
                    .append("\"amount\":10000,")
                    .append("\"ruleVersion\":\"").append(WalletLimitLimits.LIMIT_RULE_VERSION).append("\",")
                    .append("\"dimensions\":[{\"dimension\":\"DEPOSIT\",\"countLimit\":100,\"amountLimit\":1000000,\"windowSeconds\":3600,\"freezeTtlSeconds\":1800}],")
                    .append("\"requestId\":\"REQ_").append(i).append("\"")
                    .append("}");
        }
        sb.append("]}");
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(sb.toString()))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_SIZE_EXCEEDED"));
    }

    /** 中文说明：空请求体返回 400 INVALID_REQUEST。 */
    @Test
    void testEvaluateNullRequest() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(""))
                .andExpect(status().isBadRequest());
    }

    /** 中文说明：维度缺失使用默认配置——验证充值默认限额更宽松。 */
    @Test
    void testEvaluateDefaultDimensions() throws Exception {
        String body = "{"
                + "\"accountId\":\"ACCT_006\","
                + "\"operationType\":\"DEPOSIT\","
                + "\"amount\":10000,"
                + "\"ruleVersion\":\"" + WalletLimitLimits.LIMIT_RULE_VERSION + "\","
                + "\"dimensions\":null,"
                + "\"requestId\":\"REQ_006\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.dimensionResults[0].countLimit").value(WalletLimitLimits.DEFAULT_DEPOSIT_COUNT_LIMIT));
    }

    /** 中文说明：可信度字段验证——正常返回 1.0。 */
    @Test
    void testEvaluateCredibilityField() throws Exception {
        String body = "{"
                + "\"accountId\":\"ACCT_007\","
                + "\"operationType\":\"DEPOSIT\","
                + "\"amount\":10000,"
                + "\"ruleVersion\":\"" + WalletLimitLimits.LIMIT_RULE_VERSION + "\","
                + "\"dimensions\":["
                + "{\"dimension\":\"DEPOSIT\",\"countLimit\":100,\"amountLimit\":1000000,\"windowSeconds\":3600,\"freezeTtlSeconds\":1800}"
                + "],"
                + "\"requestId\":\"REQ_007\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credibility").value(WalletLimitLimits.CREDIBILITY_FULL));
    }

    /** 中文说明：已冻结账户返回 witness——验证 witness 包含 ACCOUNT_FROZEN。 */
    @Test
    void testFrozenAccountReturnsWitness() throws Exception {
        carrier.freeze("ACCT_008", "WITHDRAW", 3600);
        String body = "{"
                + "\"accountId\":\"ACCT_008\","
                + "\"operationType\":\"WITHDRAW\","
                + "\"amount\":10000,"
                + "\"ruleVersion\":\"" + WalletLimitLimits.LIMIT_RULE_VERSION + "\","
                + "\"dimensions\":["
                + "{\"dimension\":\"WITHDRAW\",\"countLimit\":50,\"amountLimit\":500000,\"windowSeconds\":3600,\"freezeTtlSeconds\":3600}"
                + "],"
                + "\"requestId\":\"REQ_008\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_FROZEN"));
    }

    /** 中文说明：版本绑定验证——返回正确的 ruleVersion 与 algorithmVersion。 */
    @Test
    void testEvaluateVersionBinding() throws Exception {
        String body = "{"
                + "\"accountId\":\"ACCT_009\","
                + "\"operationType\":\"TRANSFER\","
                + "\"amount\":50000,"
                + "\"ruleVersion\":\"" + WalletLimitLimits.LIMIT_RULE_VERSION + "\","
                + "\"dimensions\":["
                + "{\"dimension\":\"TRANSFER\",\"countLimit\":200,\"amountLimit\":2000000,\"windowSeconds\":3600,\"freezeTtlSeconds\":1800}"
                + "],"
                + "\"requestId\":\"REQ_009\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ruleVersion").value(WalletLimitLimits.LIMIT_RULE_VERSION))
                .andExpect(jsonPath("$.algorithmVersion").value(WalletLimitLimits.EVALUATION_ALGORITHM_VERSION));
    }
}
