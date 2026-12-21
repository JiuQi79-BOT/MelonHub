package com.melonhub.rbac.service.port.common;

import com.melonhub.rbac.dto.AuthorizationContracts.EffectivePermissions;
import java.time.Instant;

/** 读缓存只存脱敏的凭据状态和授权视图。 */
public final class ReadModels {
    private ReadModels() {}
    public record Key(long applicationId, long keyId, boolean valid, Instant expiresAt) {}
    public record Snapshot(EffectivePermissions permissions, Instant expiresAt) {}
}
