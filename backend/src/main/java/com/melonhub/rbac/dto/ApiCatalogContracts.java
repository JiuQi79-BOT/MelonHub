package com.melonhub.rbac.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;

public final class ApiCatalogContracts {
    private ApiCatalogContracts() {}

    public enum Method { GET, HEAD, POST, PUT, PATCH, DELETE, OPTIONS }
    public enum Change { CREATE, UPDATE, UNCHANGED, CONFLICT }
    public record OperationInput(@NotBlank @Pattern(regexp = "[a-zA-Z0-9][a-zA-Z0-9_.:-]{0,99}") String code,
                                 @NotBlank @Size(max = 100) String name, @NotNull Method method,
                                 @NotBlank @Size(max = 500) String route, @NotNull Boolean enabled,
                                 @Pattern(regexp = "[a-zA-Z0-9][a-zA-Z0-9_.:-]{0,99}") String authorityCode) {
        public OperationInput(String code, String name, Method method, String route, Boolean enabled) {
            this(code, name, method, route, enabled, null);
        }
    }
    public record Operation(long id, long applicationId, String code, String name, Method method, String route,
                            boolean enabled, long version, Set<Long> permissionIds, String authorityCode,
                            boolean allRequired) {
        public Operation(long id, long applicationId, String code, String name, Method method, String route,
                         boolean enabled, long version, Set<Long> permissionIds, String authorityCode) {
            this(id, applicationId, code, name, method, route, enabled, version, permissionIds, authorityCode, false);
        }
    }
    public record ImportInput(@NotNull @Min(1) @Max(1) Integer version,
                              @NotNull @Size(min = 1, max = 500) List<@NotNull @Valid OperationInput> operations) {}
    public record ImportRow(String code, Change change, String issue) {}
    public record PermissionMapping(@NotNull @Size(max = 1000) Set<@NotNull @Positive Long> permissionIds) {}
    public record Decision(String operation, boolean allowed) {}
}
