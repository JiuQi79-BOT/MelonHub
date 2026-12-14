package com.melonhub.rbac.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The row that serializes edits to the shared authorization graph. */
@Entity
@Table(name = "authorization_configuration")
public class AuthorizationConfiguration {
    @Id private Integer id;

    protected AuthorizationConfiguration() {}
}
