package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import java.sql.Timestamp;
import java.util.List;
import org.junit.jupiter.api.Test;

class R16_ConsoleLockoutThresholdAndRecoveryHttpTest extends UnifiedConsoleLockoutHttpFixture {
    @Test
    void consoleLockoutCommitsAtThresholdAndRecoversWithoutLockingCourseOrOtherUser() throws Exception {
        repeatWrongPasswordUntilBeforeThreshold();
        assertThat(lockExpiry()).isNull();
        assertThat(failures()).isEqualTo(MAX_FAILURES - 1);
        signIn(target, PASSWORD, null, OK);
        assertThat(failures()).isZero();

        repeatWrongPasswordUntilBeforeThreshold();
        assertCode(signIn(target, WRONG, null, FORBIDDEN), LOCKED_CODE);
        Timestamp lockedUntil = lockExpiry();
        assertThat(lockedUntil).isNotNull();
        assertThat(db.queryForObject(LOCK_REMAINING, Integer.class, targetId))
                .isBetween(LOCK_SECONDS - TIMING_TOLERANCE_SECONDS, LOCK_SECONDS);
        assertCode(signIn(target, PASSWORD, null, FORBIDDEN), LOCKED_CODE);
        assertCode(signIn(target, WRONG, null, FORBIDDEN), LOCKED_CODE);
        assertThat(lockExpiry()).isEqualTo(lockedUntil);

        assertThat(signIn(other, PASSWORD, null, OK).required("userId").asLong()).isEqualTo(otherId);
        JsonNode courseSession = call(post(COURSE_LOGIN), new Requests.IdentityLogin(target, PASSWORD, List.of(COURSE)), OK);
        assertThat(courseSession.required("accessToken").asText()).isNotBlank();
        assertThat(lockExpiry()).isEqualTo(lockedUntil);
        assertCode(signIn(target, PASSWORD, null, FORBIDDEN), LOCKED_CODE);

        assertThat(db.update(EXPIRE_LOCK, targetId)).isOne();
        assertCode(signIn(target, WRONG, null, UNAUTHORIZED), UNAUTHORIZED_CODE);
        assertThat(failures()).isOne();
        assertThat(lockExpiry()).isNull();
        assertThat(signIn(target, PASSWORD, null, OK).required("userId").asLong()).isEqualTo(targetId);
        assertThat(failures()).isZero();
    }
}
