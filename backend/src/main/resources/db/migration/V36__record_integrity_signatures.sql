-- HMAC signatures are stored with the records that affect authorization decisions.
ALTER TABLE users ADD COLUMN signature VARCHAR(128) NULL;
ALTER TABLE global_role_grants ADD COLUMN signature VARCHAR(128) NULL;
ALTER TABLE global_role_permissions ADD COLUMN signature VARCHAR(128) NULL;

CREATE INDEX idx_users_signature ON users(signature);
CREATE INDEX idx_global_role_grants_signature ON global_role_grants(signature);
CREATE INDEX idx_global_role_permissions_signature ON global_role_permissions(signature);
