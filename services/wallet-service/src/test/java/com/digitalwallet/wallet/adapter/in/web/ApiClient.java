package com.digitalwallet.wallet.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Calls the API the way a client does: a bearer token and JSON. */
@TestComponent
public class ApiClient {

    private final MockMvcTester mvc;

    ApiClient(MockMvcTester mvc) {
        this.mvc = mvc;
    }

    MvcTestResult getWithoutToken(String path) {
        return mvc.get().uri(path).exchange();
    }

    MvcTestResult get(String path, String token) {
        return mvc.get().uri(path).headers(headers -> headers.setBearerAuth(token)).exchange();
    }

    MvcTestResult post(String path, String token, String body) {
        return post(path, token, Map.of(), body);
    }

    MvcTestResult post(String path, String token, Map<String, String> extraHeaders, String body) {
        return mvc.post()
                .uri(path)
                .headers(headers -> {
                    headers.setBearerAuth(token);
                    extraHeaders.forEach(headers::set);
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result)
                .hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }
}
