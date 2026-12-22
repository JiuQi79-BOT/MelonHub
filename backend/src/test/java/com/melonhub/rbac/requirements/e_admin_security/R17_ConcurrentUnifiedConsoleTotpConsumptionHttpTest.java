package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.security.Totp;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

class R17_ConcurrentUnifiedConsoleTotpConsumptionHttpTest extends UnifiedConsoleLockoutHttpFixture {
    @Test
    void concurrentUnifiedConsoleLoginsCanConsumeTheSameTotpCodeOnlyOnce() throws Exception {
        String secret = enrollMfa();
        long step = Totp.currentStep();
        db.update(RETAIN_PRIOR_TOTP_STEP, step - 1, targetId);
        String code = Totp.codeAt(secret, step);
        CountDownLatch ready = new CountDownLatch(RACING_REQUESTS);
        CountDownLatch release = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(RACING_REQUESTS);
        java.util.concurrent.Callable<MvcResult> signIn = () -> {
            ready.countDown();
            assertThat(release.await(RACE_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            return perform(post(CONSOLE_LOGIN), loginBody(target, PASSWORD, code));
        };
        try {
            var first = workers.submit(signIn);
            var second = workers.submit(signIn);
            assertThat(ready.await(RACE_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            release.countDown();
            var responses = List.of(first.get(RACE_TIMEOUT_SECONDS, TimeUnit.SECONDS),
                    second.get(RACE_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertThat(responses).extracting(result -> result.getResponse().getStatus())
                    .containsExactlyInAnyOrder(OK, UNAUTHORIZED);
            for (var result : responses) {
                var response = result.getResponse();
                JsonNode json = mapper.readTree(response.getContentAsByteArray());
                if (response.getStatus() == OK) assertThat(json.required("userId").asLong()).isEqualTo(targetId);
                else assertCode(json, MFA_INVALID);
            }
            assertThat(db.queryForObject(ACTIVE_CONSOLE_SESSIONS, Long.class, targetId,
                    ConsoleIdentityUseCase.APPLICATION_CODE)).isOne();
        } finally {
            release.countDown();
            workers.shutdownNow();
        }
    }
}
