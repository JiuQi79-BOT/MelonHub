CREATE TABLE authorization_configuration (
 id INT PRIMARY KEY
) ENGINE=InnoDB;
INSERT INTO authorization_configuration (id) VALUES (1);

CREATE TABLE application_permissions (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 application_id BIGINT NOT NULL,
 parent_id BIGINT NULL,
 code VARCHAR(100) COLLATE utf8mb4_bin NOT NULL,
 name VARCHAR(100) NOT NULL,
 kind VARCHAR(16) NOT NULL,
 route VARCHAR(500) NULL,
 sort_order INT NOT NULL,
 enabled BOOLEAN NOT NULL,
 UNIQUE (application_id, code),
 UNIQUE (id, application_id),
 CONSTRAINT fk_application_permission_application FOREIGN KEY (application_id) REFERENCES applications(id),
 CONSTRAINT fk_application_permission_parent FOREIGN KEY (parent_id, application_id)
   REFERENCES application_permissions(id, application_id),
 CONSTRAINT ck_application_permission_kind CHECK (kind IN ('LOGIN', 'MENU', 'PAGE', 'BUTTON')),
 CONSTRAINT ck_application_permission_parent CHECK ((kind = 'LOGIN' AND parent_id IS NULL) OR
   (kind <> 'LOGIN' AND parent_id IS NOT NULL)),
 CONSTRAINT ck_application_permission_sort CHECK (sort_order >= 0)
) ENGINE=InnoDB;

CREATE TABLE global_roles (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 code VARCHAR(100) COLLATE utf8mb4_bin NOT NULL UNIQUE,
 name VARCHAR(100) NOT NULL,
 description VARCHAR(500) NOT NULL,
 enabled BOOLEAN NOT NULL
) ENGINE=InnoDB;

CREATE TABLE global_role_permissions (
 role_id BIGINT NOT NULL,
 permission_id BIGINT NOT NULL,
 PRIMARY KEY (role_id, permission_id),
 CONSTRAINT fk_global_role_permission_role FOREIGN KEY (role_id) REFERENCES global_roles(id) ON DELETE CASCADE,
 CONSTRAINT fk_global_role_permission_permission FOREIGN KEY (permission_id) REFERENCES application_permissions(id)
) ENGINE=InnoDB;

CREATE TABLE global_role_inheritances (
 role_id BIGINT NOT NULL,
 parent_id BIGINT NOT NULL,
 PRIMARY KEY (role_id, parent_id),
 CONSTRAINT fk_global_role_inheritance_child FOREIGN KEY (role_id) REFERENCES global_roles(id) ON DELETE CASCADE,
 CONSTRAINT fk_global_role_inheritance_parent FOREIGN KEY (parent_id) REFERENCES global_roles(id),
 CONSTRAINT ck_global_role_inheritance_distinct CHECK (role_id <> parent_id)
) ENGINE=InnoDB;

CREATE TABLE global_role_grants (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 user_id BIGINT NOT NULL,
 role_id BIGINT NOT NULL,
 grant_id VARCHAR(36) COLLATE utf8mb4_bin NOT NULL UNIQUE,
 granted_by VARCHAR(100) NOT NULL,
 expires_at TIMESTAMP(6) NULL,
 UNIQUE (user_id, role_id),
 INDEX (expires_at),
 CONSTRAINT fk_global_role_grant_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
 CONSTRAINT fk_global_role_grant_role FOREIGN KEY (role_id) REFERENCES global_roles(id)
) ENGINE=InnoDB;
