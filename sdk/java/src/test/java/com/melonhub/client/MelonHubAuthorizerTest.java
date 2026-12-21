package com.melonhub.client;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class MelonHubAuthorizerTest {
    @Test void audienceIsFixedAndRevocationIsVisibleOnNextCall() throws Exception {
        try (var stub = new StubServer()) {
            var count = new java.util.concurrent.atomic.AtomicInteger();
            stub.on("GET", "/auth/api-permissions/read", (exchange, body) -> {
                assertThat(exchange.getRequestHeaders().getFirst("X-MelonHub-Application")).isEqualTo("orders");
                assertThat(exchange.getRequestHeaders().getFirst("Authorization")).isEqualTo("Bearer token");
                assertThat(exchange.getRequestHeaders().getFirst("X-API-Key")).isNull();
                return StubServer.Response.json(200, "{\"operationId\":\"read\",\"allowed\":" + (count.incrementAndGet() == 1) + "}");
            });
            var authorizer = new MelonHubAuthorizer(new MelonHubClient(stub.baseUrl(), null), "orders");
            assertThat(authorizer.hasPermission("token", "read")).isTrue();
            assertThat(authorizer.hasPermission("token", "read")).isFalse();
            assertThat(authorizer.hasPermission("token", "../me")).isFalse();
            assertThat(count.get()).isEqualTo(2);
        }
    }
}
