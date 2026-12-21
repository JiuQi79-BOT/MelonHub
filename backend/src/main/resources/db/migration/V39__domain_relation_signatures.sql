-- 隔离域与全局角色使用独立的关联表。V40 在已有行上分批签名。
ALTER TABLE user_roles ADD COLUMN signature VARCHAR(128) NULL;
ALTER TABLE role_permissions ADD COLUMN signature VARCHAR(128) NULL;
