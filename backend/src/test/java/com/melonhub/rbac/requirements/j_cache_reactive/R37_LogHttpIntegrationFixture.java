package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

abstract class R37_LogHttpIntegrationFixture extends SecurityIntegrationSupport {
    protected static final String PATH = "/api/admin/audit/runtime";

    protected static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    protected static final Instant END = START.plus(Duration.ofDays(93));
    protected static final int ACCEPT = 200, REJECT = 400;
    protected record Input(String requestId, String actor, String page, String size, int status) {}
    protected record Window(String from, String to, int status) {}
    protected static final List<Input> FILTERS = List.of(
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
    protected static final List<Window> WINDOWS = List.of(
            new Window(null, END.toString(), ACCEPT),
            new Window(START.toString(), START.plusSeconds(1).toString(), ACCEPT),
            new Window(START.toString(), END.minusSeconds(1).toString(), ACCEPT),
            new Window(START.toString(), END.toString(), ACCEPT),
            new Window(START.toString(), END.plusSeconds(1).toString(), REJECT),
            new Window(START.toString(), START.toString(), REJECT),
            new Window(END.toString(), START.toString(), REJECT),
            new Window("not-an-instant", END.toString(), REJECT),
            new Window(START.toString(), "2026-02-30", REJECT));

}
