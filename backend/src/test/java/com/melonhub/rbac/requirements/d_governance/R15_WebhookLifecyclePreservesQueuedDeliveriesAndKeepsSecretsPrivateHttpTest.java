package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R15_WebhookLifecyclePreservesQueuedDeliveriesAndKeepsSecretsPrivateHttpTest extends R15_WebhookLifecycleHttpFixture {
    @DisplayName("R15 创建、编辑、停用、恢复、测试投递及删除订阅，签名密钥仅创建时返回")
    @Test void webhookLifecyclePreservesQueuedDeliveriesAndKeepsSecretsPrivate() throws Exception {
        String subscriptions = subscriptions(a1);
        assertThat(view(subscriptions)).isEmpty();
        JsonNode created = call(post(subscriptions), DEFAULT, OK);
        long id = created.required("id").longValue();
        String path = HOOK + "/" + id;
        String originalSecret = created.required("secret").asText();
        assertThat(originalSecret).isNotBlank();
        JsonNode hook = item(subscriptions, id);
        assertThat(hook.path("enabled").asBoolean()).isTrue();
        assertThat(hook.has("secret")).isFalse();
        assertThat(hook.path("events")).isEqualTo(mapper.valueToTree(List.of(REVOKED)));

        call(post(path + TEST), null, OK);
        assertThat(item(subscriptions, id).path("pending").asInt()).isEqualTo(1);
        assertDelivery(path, 1, TEST_EVENT);

        JsonNode update = call(put(path), PAUSED, OK);
        assertThat(update.has("secret")).isFalse();
        hook = item(subscriptions, id);
        assertThat(hook.path("name").asText()).isEqualTo(UPDATED);
        assertThat(hook.path("url").asText()).isEqualTo(NEXT_URL);
        assertThat(hook.path("enabled").asBoolean()).isFalse();
        assertThat(secretUnchanged(id, originalSecret)).isTrue();
        call(post(path + TEST), null, CONFLICT);
        call(patch(APPS + "/" + a1 + "/status"), new Requests.Enabled(false), OK);
        assertDelivery(path, 1, TEST_EVENT);

        call(put(path), RESUMED, OK);
        assertThat(secretUnchanged(id, MAX_SECRET)).isTrue();
        assertThat(item(subscriptions, id).path("events")).isEqualTo(mapper.valueToTree(List.of(DISABLED)));
        call(post(path + TEST), null, OK);
        assertDelivery(path, 2, TEST_EVENT);

        JsonNode first = call(get(path + DELIVERIES).param("page", String.valueOf(BELOW_FIRST_PAGE))
                .param("size", "0"), null, OK);
        assertThat(first.path("page").asInt()).isEqualTo(FIRST_PAGE);
        assertThat(first.path("size").asInt()).isEqualTo(1);
        assertThat(first.path("items")).hasSize(1);
        JsonNode next = call(get(path + DELIVERIES).param("page", String.valueOf(NEXT_PAGE)).param("size", "1"), null, OK);
        assertThat(next.path("items")).hasSize(1);
        assertThat(next.path("items").path(0).path("id")).isNotEqualTo(first.path("items").path(0).path("id"));
        assertThat(call(get(path + DELIVERIES).param("size", String.valueOf(ABOVE_MAX_SIZE)), null, OK).path("size").asInt())
                .isEqualTo(MAX_SIZE);

        call(delete(path), null, OK);
        assertThat(view(subscriptions)).isEmpty();
        assertThat(db.queryForObject(COUNT_DELIVERIES, Long.class, id)).isZero();
        call(get(path + DELIVERIES), null, MISSING);
        call(post(path + TEST), null, MISSING);
        call(delete(path), null, MISSING);
        call(put(path), RESUMED, MISSING);
    }
}
