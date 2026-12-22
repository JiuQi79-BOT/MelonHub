-- 仅控制 MelonHub 管理台入口。业务应用的身份登录及会话不读取此状态。
ALTER TABLE identity_credentials
    ADD COLUMN console_failed_attempts INT NOT NULL DEFAULT 0,
    ADD COLUMN console_locked_until DATETIME(6) NULL;
