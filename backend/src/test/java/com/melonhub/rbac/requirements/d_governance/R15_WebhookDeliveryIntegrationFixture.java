package com.melonhub.rbac.requirements.d_governance;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.GovernanceIntegrationSupport;
import java.util.List;

/** 对应需求：R15（见 doc/requirements.md）。 */
abstract class R15_WebhookDeliveryIntegrationFixture extends GovernanceIntegrationSupport {
    protected static final String LOOPBACK = "127.0.0.1", PATH = "/hook", UNAVAILABLE = "http://127.0.0.1:1/hook";
    protected static final String SECRET = "wh-test-secret-0123456789", ROLE_EVENT = "user.roles.changed", SESSION_EVENT = "user.sessions.revoked";
    protected static final String ACCEPTED_HOOK = "测试钩子", UNAVAILABLE_HOOK = "不可用钩子", PAUSED_HOOK = "停用钩子";
    protected static final String LEASE_HOOK = "认领", SESSION_HOOK = "强制下线";
    protected static final String SIGNATURE_HEADER = "MelonHub-Signature", EVENT_HEADER = "MelonHub-Event";
    protected static final int RESPONSE_OK = 200, WAIT_SECONDS = 5, MAXIMUM_ATTEMPTS = 8;
    protected static final Requests.Webhook UNREACHABLE_HOOK = new Requests.Webhook(UNAVAILABLE_HOOK, UNAVAILABLE, null, List.of(ROLE_EVENT), true);
    protected static final Requests.Webhook ENABLED_HOOK = new Requests.Webhook(PAUSED_HOOK, UNAVAILABLE, null, List.of(ROLE_EVENT), true);
    protected static final Requests.Webhook DISABLED_HOOK = new Requests.Webhook(PAUSED_HOOK, UNAVAILABLE, null, List.of(ROLE_EVENT), false);
    protected static final Requests.Webhook STALE_HOOK = new Requests.Webhook(LEASE_HOOK, UNAVAILABLE, null, List.of(ROLE_EVENT), true);
    protected static final Requests.Webhook SIGNOUT_HOOK = new Requests.Webhook(SESSION_HOOK, UNAVAILABLE, null, List.of(SESSION_EVENT), true);

}
