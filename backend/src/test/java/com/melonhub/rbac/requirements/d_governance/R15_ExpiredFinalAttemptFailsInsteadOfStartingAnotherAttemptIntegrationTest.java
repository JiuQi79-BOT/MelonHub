package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class R15_ExpiredFinalAttemptFailsInsteadOfStartingAnotherAttemptIntegrationTest extends R15_WebhookLeaseDaoIntegrationFixture {
    @ParameterizedTest
    @DisplayName("R15 末次重试租约过期直接标记 FAILED 不再追加尝试")
    @ValueSource(ints = {SUCCESS_ATTEMPT, SENDING_ATTEMPT, MAX_ATTEMPTS})
    void expiredFinalAttemptFailsInsteadOfStartingAnotherAttempt(int maxAttempts) {
        long id = insert(SENDING, maxAttempts, RECENT, EXPIRED);
        dao.requeueStale(maxAttempts);

        assertThat(status(id)).isEqualTo(FAILED);
        assertThat(dao.claim(id, maxAttempts)).isZero();
        assertThat(dao.delivered(id, maxAttempts, ACCEPTED)).isZero();
        assertThat(db.queryForObject("SELECT attempts FROM webhook_deliveries WHERE id=?", Integer.class, id)).isEqualTo(maxAttempts);
        assertThat(db.queryForObject("SELECT last_error FROM webhook_deliveries WHERE id=?", String.class, id)).contains("lease expired");
    }
}
