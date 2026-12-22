package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R15_InvalidEventsAndForeignApplicationHooksAreRejectedHttpTest extends R15_WebhookLifecycleHttpFixture {
    @DisplayName("R15 未知订阅事件拒绝创建和编辑，应用管理员的权限只覆盖指定应用")
    @Test void invalidEventsAndForeignApplicationHooksAreRejected() throws Exception {
        call(post(subscriptions(a1)), INVALID, BAD);
        assertThat(view(subscriptions(a1))).isEmpty();
        long own = create(subscriptions(a1), DEFAULT, OK);
        long other = create(subscriptions(a2), DEFAULT, OK);
        call(put(HOOK + "/" + own), INVALID, BAD);
        assertThat(item(subscriptions(a1), own).path("events")).isEqualTo(mapper.valueToTree(List.of(REVOKED)));

        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        String path = HOOK + "/" + other;
        assertThat(exchange(get(subscriptions(a1)).header("Authorization", scoped), null, OK)).hasSize(1);
        exchange(post(HOOK + "/" + own + TEST).header("Authorization", scoped), null, OK);
        exchange(get(subscriptions(a2)).header("Authorization", scoped), null, FORBIDDEN);
        exchange(post(subscriptions(a2)).header("Authorization", scoped), DEFAULT, FORBIDDEN);
        exchange(put(path).header("Authorization", scoped), RESUMED, FORBIDDEN);
        exchange(delete(path).header("Authorization", scoped), null, FORBIDDEN);
        exchange(post(path + TEST).header("Authorization", scoped), null, FORBIDDEN);
        exchange(get(path + DELIVERIES).header("Authorization", scoped), null, FORBIDDEN);
        assertThat(view(path + DELIVERIES).path("items")).isEmpty();
    }
}
