CREATE TABLE application_apis (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 application_id BIGINT NOT NULL,
 code VARCHAR(100) COLLATE utf8mb4_bin NOT NULL,
 name VARCHAR(100) NOT NULL,
 method VARCHAR(10) NOT NULL,
 route VARCHAR(500) COLLATE utf8mb4_bin NOT NULL,
 route_key VARCHAR(500) COLLATE utf8mb4_bin NOT NULL,
 enabled BOOLEAN NOT NULL,
 version BIGINT NOT NULL DEFAULT 0,
 UNIQUE (application_id, code),
 UNIQUE (application_id, method, route_key),
 CONSTRAINT fk_application_api_application FOREIGN KEY (application_id) REFERENCES applications(id)
) ENGINE=InnoDB;

CREATE TABLE application_api_permissions (
 api_id BIGINT NOT NULL,
 permission_id BIGINT NOT NULL,
 PRIMARY KEY (api_id, permission_id),
 CONSTRAINT fk_application_api_permission_api FOREIGN KEY (api_id) REFERENCES application_apis(id),
 CONSTRAINT fk_application_api_permission_permission FOREIGN KEY (permission_id) REFERENCES application_permissions(id)
) ENGINE=InnoDB;
