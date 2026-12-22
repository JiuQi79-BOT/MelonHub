package com.melonhub.client;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

/** 对应需求：R27（见 doc/requirements.md）。 */
class MelonHubAuthorizerTest {
    private static final String APPLICATION = "orders";
    private static final String TOKEN = "fixture-token";
    private static final String OPERATION = "read";
    private static final String PATH = "/auth/api-permissions/" + OPERATION;
    private static final List<String> MISSING_APPLICATIONS = Arrays.asList(null, "", " \t");
    private static final List<String> MISSING_TOKENS = Arrays.asList(null, "", " \t");

    @Test
    void audienceIsFixedAndRevocationIsVisibleOnNextCall() throws Exception {
        try (var stub = new StubServer()) {
            var count = new AtomicInteger();
            stub.on("GET", PATH, (exchange, body) -> {
                assertThat(exchange.getRequestHeaders().getFirst("X-MelonHub-Application")).isEqualTo(APPLICATION);
                assertThat(exchange.getRequestHeaders().getFirst("Authorization")).isEqualTo("Bearer " + TOKEN);
                assertThat(exchange.getRequestHeaders().getFirst("X-API-Key")).isNull();
                return StubServer.Response.json(200,
                        "{\"operationId\":\"" + OPERATION + "\",\"allowed\":" + (count.incrementAndGet() == 1) + "}");
            });
            var authorizer = new MelonHubAuthorizer(new MelonHubClient(stub.baseUrl(), null), APPLICATION);
            assertThat(authorizer.hasPermission(TOKEN, OPERATION)).isTrue();
            assertThat(authorizer.hasPermission(TOKEN, OPERATION)).isFalse();
            for (String token : MISSING_TOKENS) assertThat(authorizer.hasPermission(token, OPERATION)).isFalse();
            assertThat(stub.totalHits()).isEqualTo(2);
        }
    }

    @Test
    void authorizerRequiresAnApplicationAndClient() throws Exception {
        try (var stub = new StubServer()) {
            var client = new MelonHubClient(stub.baseUrl(), null);
            for (String application : MISSING_APPLICATIONS) {
                assertThatIllegalArgumentException().isThrownBy(() -> new MelonHubAuthorizer(client, application));
            }
            assertThatNullPointerException().isThrownBy(() -> new MelonHubAuthorizer(null, APPLICATION));
            assertThat(stub.totalHits()).isZero();
        }
    }
}
