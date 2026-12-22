package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.Requests;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R02_MissingMembershipTargetsAndDuplicateExternalIdsAreRejectedHttpTest extends R02_UserLifecycleHttpFixture {
    @DisplayName("R2 缺失部门或用户目标拒绝写入，重复外部标识保持唯一")
    @Test void missingMembershipTargetsAndDuplicateExternalIdsAreRejected() throws Exception {
        var invalid = new Requests.UserCreate(FULL_NAME, external + SECOND_PERSON, MAIL, List.of(UNKNOWN), null);
        call(post(USERS), invalid, MISSING);
        call(put(userPath()), invalid.profile(), MISSING);
        assertThat(profile(external).path("departmentIds")).isEmpty();
        call(put(USERS + "/" + UNKNOWN), new Requests.User(FULL_NAME, external, MAIL, List.of(d1)), MISSING);
        call(put(USERS + "/" + UNKNOWN + CREDENTIAL), new Requests.IdentityPassword(SHORTEST_PASSWORD), MISSING);
        call(patch(USERS + "/" + UNKNOWN + STATUS), DISABLED, MISSING);
        call(delete(USERS + "/" + UNKNOWN + SESSIONS), null, MISSING);
        call(delete(USERS + "/" + UNKNOWN), null, MISSING);
        call(post(USERS), new Requests.UserCreate(FULL_NAME, external, MAIL, List.of(), null), CONFLICT);
    }
}
