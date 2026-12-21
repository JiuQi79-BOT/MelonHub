package com.melonhub.rbac.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Generated;

/** A person known to the business applications by external id; departments are memberships. */
@Entity
@jakarta.persistence.EntityListeners(com.melonhub.rbac.security.integrity.SignedRows.class)
@Table(name = "users")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @jakarta.persistence.Convert(converter = com.melonhub.rbac.security.integrity.EncryptedText.class)
    @Column(length = 768) private String name;
    @lombok.Getter @lombok.Setter @Column(length = 64, columnDefinition = "char(64)") private String nameIndex;
    private String externalId;
    private String email;
    @Column(length = 100) private String position;
    @jakarta.persistence.Convert(converter = com.melonhub.rbac.security.integrity.EncryptedText.class)
    @Column(length = 256) private String telephone;
    private boolean enabled;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "active_department_id") private Department activeDepartment;
    private long contextVersion;
    @Column(length = 128)
    private String signature;
    @Generated @Column(insertable = false, updatable = false) private Instant createdAt;

    public User() {}
    public Long getId() { return id; }
    public String getName() { return name; }
    public User setName(String name) { this.name = name; return this; }
    public String getExternalId() { return externalId; }
    public User setExternalId(String externalId) { this.externalId = externalId; return this; }
    public String getEmail() { return email; }
    public User setEmail(String email) { this.email = email; return this; }
    public String getPosition() { return position; }
    public User setPosition(String position) { this.position = position; return this; }
    public String getTelephone() { return telephone; }
    public User setTelephone(String telephone) { this.telephone = telephone; return this; }
    public boolean isEnabled() { return enabled; }
    public User setEnabled(boolean enabled) { this.enabled = enabled; return this; }
    public Department getActiveDepartment() { return activeDepartment; }
    public User setActiveDepartment(Department activeDepartment) { this.activeDepartment = activeDepartment; return this; }
    public long getContextVersion() { return contextVersion; }
    public User setContextVersion(long contextVersion) { this.contextVersion = contextVersion; return this; }
    public String getSignature() { return signature; }
    public User setSignature(String signature) { this.signature = signature; return this; }
    public Instant getCreatedAt() { return createdAt; }
}
