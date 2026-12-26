package com.digitalwallet.wallet.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalwallet.wallet.TestIdentity;
import com.digitalwallet.wallet.WalletFixture;
import com.digitalwallet.wallet.WalletIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WalletIntegrationTest
class InternalApiIT {

    private static final String WALLETS = "/internal/v1/wallets";
    private static final String TOPUPS = "/internal/v1/topups";
    private static final String WALLETS_SCOPE = "wallet.wallets.write";
    private static final String TOPUPS_SCOPE = "wallet.topups.write";

    @Autowired private MockMvcTester mvc;
    @Autowired private WalletFixture wallets;

    @Test
    void createsWalletAndReturnsTheSameOneAgain() {
        String body = walletBody(UUID.randomUUID());

        MvcTestResult first = post(WALLETS, WALLETS_SCOPE, body);
        MvcTestResult second = post(WALLETS, WALLETS_SCOPE, body);

        assertThat(first)
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo(
                        """
                        {"status":"ACTIVE","currency":"VND","availableBalance":0,"heldBalance":0}
                        """);
        assertThat(second).hasStatusOk().bodyText().isEqualTo(bodyOf(first));
    }

    @Test
    void creditsTopUp() {
        UUID userId = wallets.userWithBalance(0);

        assertThat(post(TOPUPS, TOPUPS_SCOPE, topUpBody(userId, "100000"))).hasStatus(204);

        assertThat(wallets.balanceOf(userId)).isEqualTo(100_000);
    }

    @Test
    void reportsUnknownUserAndReusedPayment() {
        UUID paymentId = UUID.randomUUID();
        UUID userId = wallets.userWithBalance(0);
        post(TOPUPS, TOPUPS_SCOPE, topUpBody(paymentId, userId, "100000"));

        assertProblem(
                post(TOPUPS, TOPUPS_SCOPE, topUpBody(UUID.randomUUID(), "100000")),
                404,
                "RESOURCE_NOT_FOUND");
        assertProblem(
                post(TOPUPS, TOPUPS_SCOPE, topUpBody(paymentId, userId, "100001")),
                422,
                "IDEMPOTENCY_KEY_REUSED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1000.9", "1e3", "\"1000\"", "null", "9007199254740992"})
    void rejectsInvalidAmount(String amount) {
        UUID userId = wallets.userWithBalance(0);

        assertProblem(
                post(TOPUPS, TOPUPS_SCOPE, topUpBody(userId, amount)), 400, "VALIDATION_ERROR");

        assertThat(wallets.balanceOf(userId)).isZero();
    }

    @Test
    void rejectsUnsupportedCurrency() {
        String body = walletBody(UUID.randomUUID()).replace("VND", "USD");

        assertProblem(post(WALLETS, WALLETS_SCOPE, body), 400, "VALIDATION_ERROR");
    }

    @ParameterizedTest
    @CsvSource({WALLETS + "," + TOPUPS_SCOPE, TOPUPS + "," + WALLETS_SCOPE})
    void rejectsServiceWithAnotherScope(String path, String scope) {
        assertProblem(post(path, scope, "{}"), 403, "FORBIDDEN");
    }

    @ParameterizedTest
    @ValueSource(strings = {WALLETS, TOPUPS})
    void rejectsUserToken(String path) {
        String token = TestIdentity.userToken(UUID.randomUUID());

        assertProblem(postWithToken(path, token, "{}"), 403, "FORBIDDEN");
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result)
                .hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }

    private MvcTestResult post(String path, String scope, String body) {
        return postWithToken(path, TestIdentity.serviceToken(scope), body);
    }

    private MvcTestResult postWithToken(String path, String token, String body) {
        return mvc.post()
                .uri(path)
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private static String bodyOf(MvcTestResult result) {
        return new String(result.getResponse().getContentAsByteArray());
    }

    private static String walletBody(UUID userId) {
        return """
        {"userId":"%s","currency":"VND"}
        """
                .formatted(userId);
    }

    private static String topUpBody(UUID userId, String amount) {
        return topUpBody(UUID.randomUUID(), userId, amount);
    }

    private static String topUpBody(UUID paymentId, UUID userId, String amount) {
        return """
        {"paymentId":"%s","userId":"%s","amount":%s,"currency":"VND"}
        """
                .formatted(paymentId, userId, amount);
    }
}
