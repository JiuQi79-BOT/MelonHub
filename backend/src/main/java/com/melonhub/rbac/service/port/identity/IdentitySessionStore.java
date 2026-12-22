package com.melonhub.rbac.service.port.identity;

import java.time.Instant;
import java.util.Optional;

/** 统一身份的凭据、动态口令状态和服务端会话索引。 */
public interface IdentitySessionStore {
    record CredentialRow(long userId, String username, String passwordHash, String mfaSecret,
                         String mfaPendingSecret, long mfaLastStep) {
        public CredentialRow(long userId, String username, String passwordHash) {
            this(userId, username, passwordHash, null, null, 0);
        }
    }
    record UserRow(long id, String externalId, String name) {}

    record ConsoleAttempt(CredentialRow credential, int failures, Instant lockedUntil) {}

    Optional<CredentialRow> credential(String username);
    Optional<ConsoleAttempt> lockConsoleAttempt(String username);
    void saveConsoleAttempt(long userId, int failures, Instant lockedUntil);
    Optional<UserRow> userByExternalId(String externalId);
    Optional<UserRow> userById(long id);
    void upsertCredential(long userId, String username, String passwordHash);
    void renameCredential(long userId, String username);
    int revokeUserSessions(long userId);
    boolean createSession(String tokenHash, CredentialRow verified, String audience, Instant expiresAt);
    Optional<UserRow> sessionUser(String tokenHash, String audience, Instant now);
    boolean activeSession(String tokenHash, Instant now);
    void revokeSession(String tokenHash, Instant revokedAt);
    boolean replaceCredentialPassword(long userId, String expectedHash, String newHash, Instant revokedAt);
    boolean setIdentityMfaPending(long userId, String secret);
    boolean confirmIdentityMfa(long userId, String pendingSecret, long step, Instant revokedAt);
    boolean consumeIdentityMfaStep(long userId, String expectedHash, String secret, long step);
    boolean disableIdentityMfa(long userId, String expectedHash, String secret, long step, Instant revokedAt);

}
