package com.melonhub.rbac.requirements.a_org_app;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.Requests;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_MissingTargetsRejectMutationsBeforeSideEffectsIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R1/R3/R4 路径边界和不存在的资源不会创建记录")
    @Test void missingTargetsRejectMutationsBeforeSideEffects() throws Exception {
        for (long id : List.of(INVALID_ID, UNKNOWN)) {
            call(put(DEPTS + "/" + id), new Requests.Department(UPDATED, EDITED + suffix), MISSING);
            call(delete(DEPTS + "/" + id), null, MISSING);
            String app = appPath(id);
            call(put(app), new Requests.Application(UPDATED, EDITED + suffix, DETAIL, OWNER), MISSING);
            call(patch(app + STATUS), DISABLED, MISSING);
            call(put(app + RATE), new Requests.RateLimitUpdate(LIMITS.get(0)), MISSING);
            call(delete(app), null, MISSING);
            call(get(app + KEYS), null, MISSING);
            call(post(app + KEYS), PERMANENT, MISSING);
            call(delete(app + KEYS + "/" + id), null, MISSING);
            call(post(app + ROTATE), null, MISSING);
        }
    }
}
