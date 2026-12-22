package com.melonhub.rbac.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Generated;

/**
 * 统一身份登录凭据，密码只保存为 BCrypt 摘要。
 */
@Entity
@Table(name = "identity_credentials")
public class IdentityCredential {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private User user;

    @Column(nullable = false, unique = true, length = 128)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "mfa_secret", length = 64)
    private String mfaSecret;

    @Column(name = "mfa_pending_secret", length = 64)
    private String mfaPendingSecret;

    @Column(name = "mfa_last_step", nullable = false)
    private long mfaLastStep;

    @Column(name = "console_failed_attempts", nullable = false)
    private int consoleFailedAttempts;

    @Column(name = "console_locked_until")
    private Instant consoleLockedUntil;

    public int getConsoleFailedAttempts() { return consoleFailedAttempts; }
    public Instant getConsoleLockedUntil() { return consoleLockedUntil; }

    public void consoleLoginState(int failures, Instant lockedUntil) {
        consoleFailedAttempts = failures;
        consoleLockedUntil = lockedUntil;
    }

    @Generated
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    public IdentityCredential() {
    }

    /**
     * 创建统一身份凭据。
     *
     * @param userId 用户主键
     * @param username 登录名
     * @param passwordHash BCrypt 密码摘要
     * @param enabled 是否启用
     */
    public IdentityCredential(Long userId, String username, String passwordHash, boolean enabled) {
        this.userId = userId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.enabled = enabled;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public IdentityCredential setUsername(String username) {
        this.username = username;
        return this;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public IdentityCredential setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
        consoleLoginState(0, null);
        return this;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public IdentityCredential setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public String getMfaSecret() {
        return mfaSecret;
    }

    public IdentityCredential setMfaSecret(String mfaSecret) {
        this.mfaSecret = mfaSecret;
        return this;
    }

    public String getMfaPendingSecret() {
        return mfaPendingSecret;
    }

    public IdentityCredential setMfaPendingSecret(String mfaPendingSecret) {
        this.mfaPendingSecret = mfaPendingSecret;
        return this;
    }

    public long getMfaLastStep() {
        return mfaLastStep;
    }

    public IdentityCredential setMfaLastStep(long mfaLastStep) {
        this.mfaLastStep = mfaLastStep;
        return this;
    }
}
