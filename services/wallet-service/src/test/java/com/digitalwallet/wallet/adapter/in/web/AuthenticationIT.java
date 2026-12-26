package com.digitalwallet.wallet.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalwallet.wallet.TestIdentity;
import com.digitalwallet.wallet.WalletIntegrationTest;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Which tokens are accepted at all. What each endpoint allows is tested with that endpoint. */
@WalletIntegrationTest
class AuthenticationIT {

    private static final String ANY_USER_PATH = "/v1/anything";

    @Autowired private MockMvcTester mvc;

    @Test
    void validUserTokenPassesSecurity() {
        assertThat(get(TestIdentity.userToken(UUID.randomUUID()))).hasStatus(404);
    }

    @Test
    void missingTokenIsUnauthenticated() {
        MvcTestResult result = mvc.get().uri(ANY_USER_PATH).exchange();

        assertUnauthenticated(result);
        assertThat(result.getResponse().getHeader(HttpHeaders.WWW_AUTHENTICATE))
                .startsWith("Bearer");
    }

    @Test
    void rejectsTokenThatIsExpiredOrFromElsewhere() {
        Date anHourAgo = Date.from(Instant.now().minusSeconds(3600));

        assertUnauthenticated(get(TestIdentity.token(claims -> claims.expirationTime(anHourAgo))));
        assertUnauthenticated(get(TestIdentity.token(claims -> claims.issuer("http://evil.test"))));
        assertUnauthenticated(get(TestIdentity.token(claims -> claims.audience("other-api"))));
        assertUnauthenticated(get(TestIdentity.tokenSignedByStranger(UUID.randomUUID())));
    }

    @Test
    void rejectsUnsignedToken() {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().subject("someone").build();

        assertUnauthenticated(get(new PlainJWT(claims).serialize()));
    }

    /** All kinds are signed with the same key, so only {@code token_use} tells them apart. */
    @ParameterizedTest
    @ValueSource(strings = {"step_up", "service", "unknown"})
    void otherTokenKindsCannotActAsAccessToken(String tokenUse) {
        String token =
                TestIdentity.token(claims ->
                        claims.claim("token_use", tokenUse)
                                .claim("scope", "wallet.topups.write")
                                .claim("roles", List.of("USER")));

        assertForbidden(get(token));
    }

    @Test
    void tokenWithoutKindOrRolesGrantsNothing() {
        assertForbidden(get(TestIdentity.token(claims -> claims.claim("roles", List.of("USER")))));
        assertForbidden(get(TestIdentity.token(claims -> claims.claim("token_use", "access"))));
        assertForbidden(get(TestIdentity.token(claims -> claims.claim("token_use", "service"))));
    }

    @Test
    void pathsNobodyDeclaredAreClosed() {
        String token = TestIdentity.userToken(UUID.randomUUID());

        assertForbidden(
                mvc.get()
                        .uri("/undeclared")
                        .headers(headers -> headers.setBearerAuth(token))
                        .exchange());
    }

    private MvcTestResult get(String token) {
        return mvc.get()
                .uri(ANY_USER_PATH)
                .headers(headers -> headers.setBearerAuth(token))
                .exchange();
    }

    private static void assertUnauthenticated(MvcTestResult result) {
        assertProblem(result, 401, "UNAUTHENTICATED");
    }

    private static void assertForbidden(MvcTestResult result) {
        assertProblem(result, 403, "FORBIDDEN");
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result)
                .hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }
}
