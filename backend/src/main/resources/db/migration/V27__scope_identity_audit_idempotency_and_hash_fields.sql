ALTER TABLE audit_events
    DROP INDEX uk_audit_events_request_id,
    ADD UNIQUE INDEX uk_audit_events_application_request (application_id, request_id);

ALTER TABLE audit_seal
    ADD COLUMN identity_audit_from_seq BIGINT NOT NULL DEFAULT 1;

UPDATE audit_seal
SET identity_audit_from_seq = last_seq + 1
WHERE id = 1;
