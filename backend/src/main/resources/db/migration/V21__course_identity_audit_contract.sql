ALTER TABLE audit_events
    MODIFY target VARCHAR(500) NOT NULL,
    MODIFY detail TEXT NOT NULL,
    ADD COLUMN request_id CHAR(36) COLLATE utf8mb4_bin NULL,
    ADD COLUMN identity_type VARCHAR(32) NULL,
    ADD COLUMN identity_object_type VARCHAR(32) NULL,
    ADD COLUMN identity_object_id VARCHAR(100) NULL,
    ADD UNIQUE INDEX uk_audit_events_request_id (request_id),
    ADD INDEX idx_identity_audit_time (identity_type, created_at),
    ADD INDEX idx_identity_audit_actor (identity_type, actor, created_at),
    ADD INDEX idx_identity_audit_object (identity_type, identity_object_id, created_at);
