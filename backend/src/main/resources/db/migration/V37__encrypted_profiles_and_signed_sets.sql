-- V35 / V36 have already shipped. Expand before writing authenticated ciphertext.
ALTER TABLE users MODIFY name VARCHAR(768) NOT NULL, MODIFY telephone VARCHAR(256) NULL,
    ADD name_index CHAR(64) NULL, ADD INDEX ix_users_exact_name (name_index);
ALTER TABLE rbac_constraints ADD COLUMN signature VARCHAR(128) NULL;
CREATE TABLE role_permission_seals (
    role_id BIGINT PRIMARY KEY,
    signature VARCHAR(128) NOT NULL,
    CONSTRAINT fk_seal_role FOREIGN KEY (role_id) REFERENCES global_roles(id) ON DELETE CASCADE
);
