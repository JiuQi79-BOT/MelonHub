package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class R37_LogHttpIntegrationTest extends SecurityIntegrationSupport {
    private static final String PATH = "/api/admin/audit/runtime";

    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant END = START.plus(Duration.ofDays(93));
    private static final int ACCEPT = 200, REJECT = 400;
    private record Input(String requestId, String actor, String page, String size, int status) {}
    private record Window(String from, String to, int status) {}
    private static final List<Input> FILTERS = List.of(
            new Input(null, null, null, null, ACCEPT),
            new Input("r", "1", "1", "1", ACCEPT),
            new Input("AZaz09._:-", "2", "2", "2", ACCEPT),
            new Input("r".repeat(127), Long.toString(Long.MAX_VALUE), "20", "499", ACCEPT),
            new Input("r".repeat(128), "1", "20", "500", ACCEPT),
            new Input("", null, null, null, REJECT),
            new Input("r".repeat(129), null, null, null, REJECT),
            new Input("a b", null, null, null, REJECT),
            new Input("a/b", null, null, null, REJECT),
            new Input(null, "-1", null, null, REJECT),
            new Input(null, "0", null, null, REJECT),
            new Input(null, "9223372036854775808", null, null, REJECT),
            new Input(null, "1.5", null, null, REJECT),
            new Input(null, null, "-1", "1", REJECT),
            new Input(null, null, "0", "1", REJECT),
            new Input(null, null, "1", "-1", REJECT),
            new Input(null, null, "1", "0", REJECT),
            new Input(null, null, "1", "501", REJECT),
            new Input(null, null, "9999", "1", ACCEPT),
            new Input(null, null, "10000", "1", ACCEPT),
            new Input(null, null, "10001", "1", REJECT),
            new Input(null, null, "21", "500", REJECT),
            new Input(null, null, "2147483647", "500", REJECT),
            new Input(null, null, "2147483648", "1", REJECT));
    private static final List<Window> WINDOWS = List.of(
            new Window(null, END.toString(), ACCEPT),
            new Window(START.toString(), START.plusSeconds(1).toString(), ACCEPT),
            new Window(START.toString(), END.minusSeconds(1).toString(), ACCEPT),
            new Window(START.toString(), END.toString(), ACCEPT),
            new Window(START.toString(), END.plusSeconds(1).toString(), REJECT),
            new Window(START.toString(), START.toString(), REJECT),
            new Window(END.toString(), START.toString(), REJECT),
            new Window("not-an-instant", END.toString(), REJECT),
            new Window(START.toString(), "2026-02-30", REJECT));

    @Test void requestIdActorAndPaginationRespectBothBounds() throws Exception {
        String token = login(account(AdminPrincipal.SUPER_ADMIN, null));
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        for (Input row : FILTERS) {
            var request = get(PATH).header("Authorization", token);
            if (row.requestId() != null) request.param("requestId", row.requestId());
            if (row.actor() != null) request.param("actorId", row.actor());
            if (row.page() != null) request.param("page", row.page());
            if (row.size() != null) request.param("size", row.size());
            var response = mvc.perform(request).andReturn().getResponse();
            assertThat(response.getStatus()).as(row.toString()).isEqualTo(row.status());
            if (row.status() == ACCEPT) {
                assertThat(mapper.readTree(response.getContentAsByteArray()).path("items").isArray()).isTrue();
            }
        }
    }

    @Test void runtimeWindowAllowsExactlyNinetyThreeDays() throws Exception {
        String token = login(account(AdminPrincipal.SUPER_ADMIN, null));
        for (Window row : WINDOWS) {
            var request = get(PATH).header("Authorization", token).param("to", row.to());
            if (row.from() != null) request.param("from", row.from());
            assertThat(mvc.perform(request).andReturn().getResponse().getStatus())
                    .as(row.toString()).isEqualTo(row.status());
        }
    }
}
