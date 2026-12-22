package com.melonhub.rbac.dto;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class Requests {
    private Requests() {}
    private static final String CODE = "[a-zA-Z0-9_.-]{1,64}";
    private static final String DOMAIN_CODE = "[a-zA-Z0-9_.:-]{1,100}";
    public static final String USERNAME = "[a-zA-Z0-9_@-][a-zA-Z0-9_.@-]{2,99}";
    public static final String EMPLOYEE_NUMBER = "SG[0-9]{1,98}";
    public static final String ADMIN_ROLE_CODE = "[A-Z][A-Z0-9_]{1,31}";

    public record Login(@NotBlank @Size(max=100) String username, @NotBlank @Size(max=100) String password, @Size(max=12) String mfaCode) {
        public Login(String username, String password) { this(username, password, null); }
    }
    public record PasswordChange(@NotBlank @Size(max=100) String currentPassword, @NotBlank @Size(min=12,max=100) String newPassword) {}
    public record PasswordReset(@NotBlank @Size(min=12,max=100) String password) {}
    public static final String ADMIN_KIND = "MANAGER|DEPARTMENT";
    /**
     * allApplications false limits the account to applicationIds; when it is omitted, giving applicationIds limits the
     * account to them and leaving them out allows every application. Departments work the same way. parentId
     * defaults to the creating operator; kind defaults to MANAGER.
     */
    public record Account(@NotBlank @Pattern(regexp=USERNAME) String username, @Size(max=100) String displayName,
                          @NotBlank @Pattern(regexp=ADMIN_ROLE_CODE) String role,
                          @NotBlank @Size(min=12,max=100) String password, Boolean enabled,
                          @Size(max=200) List<@NotNull @Positive Long> applicationIds, Boolean allApplications,
                          @Positive Long parentId, @Pattern(regexp=USERNAME) String parentUsername, @Pattern(regexp=ADMIN_KIND) String kind,
                          Boolean allDepartments, @Size(max=200) List<@NotNull @Positive Long> departmentIds) {
        public Account(String username, String displayName, String role, String password, Boolean enabled, List<Long> applicationIds) {
            this(username, displayName, role, password, enabled, applicationIds, null, null, null, null, null, null);
        }
    }
    /** Omitted scopes, kind and parent keep their current values. */
    public record AccountUpdate(@Size(max=100) String displayName, @NotBlank @Pattern(regexp=ADMIN_ROLE_CODE) String role,
                                @NotNull Boolean enabled, @Size(max=200) List<@NotNull @Positive Long> applicationIds, Boolean allApplications,
                                @Positive Long parentId, @Pattern(regexp=USERNAME) String parentUsername, @Pattern(regexp=ADMIN_KIND) String kind,
                                Boolean allDepartments, @Size(max=200) List<@NotNull @Positive Long> departmentIds) {
        public AccountUpdate(String displayName, String role, Boolean enabled, List<Long> applicationIds) {
            this(displayName, role, enabled, applicationIds, null, null, null, null, null, null);
        }
    }
    public record AdminRoleCreate(@NotBlank @Pattern(regexp=ADMIN_ROLE_CODE) String code, @NotBlank @Size(max=100) String name,
                                  @Size(max=500) String description, @NotNull @Size(max=50) List<@NotBlank @Size(max=64) String> functions) {}
    public record AdminRoleUpdate(@NotBlank @Size(max=100) String name, @Size(max=500) String description,
                                  @NotNull @Size(max=50) List<@NotBlank @Size(max=64) String> functions) {}

    public record Department(@NotBlank @Size(max=100) String name, @NotBlank @Pattern(regexp=CODE) String code) {}
    public record Application(@NotBlank @Size(max=100) String name, @NotBlank @Pattern(regexp=CODE) String code,
                              @Size(max=500) String description, @Size(max=100) String owner) {
        public Application(String name, String code, String description) { this(name, code, description, null); }
    }
    public record ApiKey(@NotBlank @Size(max=100) String name, @Min(1) @Max(3650) Integer expiresInDays) {}
    public record User(@NotBlank @Size(max=100) String name, @NotBlank @Size(max=100) String externalId, @Size(max=150) String email,
                       @NotNull @Size(max=100) List<@NotNull @Positive Long> departmentIds) {}
    public record UserCreate(@NotBlank @Size(max=100) String name, @NotBlank @Size(max=100) String externalId, @Size(max=150) String email,
                             @NotNull @Size(max=100) List<@NotNull @Positive Long> departmentIds,
                             @Size(min=8,max=72) String identityPassword) {
        public User profile() { return new User(name, externalId, email, departmentIds); }
    }
    public record IdentityPassword(@NotBlank @Size(min=8,max=72) String password) {}
    public record IdentityPasswordBatch(@NotNull @Size(min=1,max=500) List<@NotNull @Positive Long> userIds,
                                        @NotBlank @Size(min=8,max=72) String password) {}
    public record Enabled(@NotNull Boolean enabled) {}

    public record MfaCode(@NotBlank @Pattern(regexp="\\d{6}") String code) {}
    public record MfaDisable(@NotBlank @Size(max=100) String password, @NotBlank @Pattern(regexp="\\d{6}") String code) {}
    public record RateLimitUpdate(@Min(0) @Max(100000) Integer perSecond) {}

    // ---- webhooks ----
    public record Webhook(@NotBlank @Size(max=100) String name,
                          @NotBlank @Size(max=500) @Pattern(regexp="https?://\\S+") String url,
                          @Size(min=16,max=100) @Pattern(regexp="[!-~][ -~]{14,98}[!-~]") String secret,
                          @NotNull @Size(min=1,max=50) List<@NotBlank @Size(max=64) @Pattern(regexp="\\*|[a-z0-9_.-]{1,64}") String> events,
                          Boolean enabled) {}

    // ---- bulk user import ----
    /** Rows are validated one by one during import, so one bad row is reported instead of rejecting the file. */
    public record UserImportRow(@NotBlank @Size(max=100) String name, @NotBlank @Size(max=100) String externalId,
                                @Size(max=150) String email, @NotNull @Size(max=100) List<@NotBlank @Size(max=64) String> departmentCodes,
                                @Size(max=100) String position, @Size(max=32) String telephone) {
        public UserImportRow(String name, String externalId, String email, List<String> departmentCodes) {
            this(name, externalId, email, departmentCodes, null, null);
        }
    }
    public record UserImport(@NotNull @Size(min=1,max=500) List<UserImportRow> users) {}

    /**
     * 统一身份用户导入行，密码只用于生成 BCrypt 摘要，不会写入明文。
     */
    public record IdentityUserRow(@NotBlank @Size(max=100) String name,
                                  @NotBlank @Size(max=128) String username,
                                  @NotBlank @Size(max=256) String password,
                                  @Size(max=150) String email,
                                  @NotNull @Size(max=100) List<@NotNull @Positive Long> departmentIds) {}

    /**
     * 统一身份用户批量导入请求。
     */
    public record IdentityUserImport(@NotNull @Size(min=1,max=500) List<@NotNull @Valid IdentityUserRow> users) {}

    /**
     * 统一身份登录请求。
     */
    public record IdentityLogin(@NotBlank @Size(max=128) String username,
                                @NotBlank @Size(max=256) String password,
                                @NotNull @Size(min=1,max=20) List<@NotBlank @Size(max=128) String> systems) {}

    public record IdentityAuditWrite(@NotBlank @Pattern(regexp="[0-9a-fA-F-]{36}") String requestId,
                                     @NotBlank @Pattern(regexp="[a-zA-Z][a-zA-Z0-9_.-]{0,63}") String type,
                                     @NotBlank @Pattern(regexp="[a-zA-Z][a-zA-Z0-9_.-]{0,63}") String objectType,
                                     @NotBlank @Pattern(regexp="[a-zA-Z0-9_.:-]{1,200}") String objectId,
                                     @NotBlank @Size(max=500) String target,
                                     @Positive Long departmentId,
                                     java.util.Map<String, Object> before, java.util.Map<String, Object> after) {}

    public record DepartmentImportRow(@NotBlank @Size(max=100) String name,
                                      @NotBlank @Pattern(regexp=CODE) String code,
                                      @Size(max=100) String managerName,
                                      @Size(max=64) String parentCode) {}
    public record DepartmentImport(@NotNull @Size(min=1,max=500) List<@NotNull @Valid DepartmentImportRow> departments) {}

}
