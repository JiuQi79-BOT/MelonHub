ALTER TABLE identity_credentials
    ADD COLUMN mfa_secret VARCHAR(64) NULL,
    ADD COLUMN mfa_pending_secret VARCHAR(64) NULL,
    ADD COLUMN mfa_last_step BIGINT NOT NULL DEFAULT 0;
