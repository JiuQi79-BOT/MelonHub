package com.melonhub.rbac.service.port;

import com.melonhub.rbac.dto.AuthorizationContracts.EffectivePermissions;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

public interface ConsoleIdentityUseCase {
    String APPLICATION_CODE = "melonhub-console";

    record Session(String accessToken, Instant expiresAt, long userId) {}
    record Principal(long id, String username, String name, EffectivePermissions permissions) {}
    record Profile(long id, String username, String displayName, String role, String roleName,
                   List<String> functions, boolean root, String kind, boolean allDepartments,
                   Set<Long> departmentIds, boolean allApplications, Set<Long> applicationIds,
                   boolean mfaEnabled) {}

    Session login(String username, String password, String mfaCode);
    Principal principal(String authorization);
    Profile profile(String authorization);
    AdminPrincipal operator(String authorization);
    void logout(String authorization);
    void changePassword(String authorization, Requests.PasswordChange input);
    java.util.Map<String, Object> setupMfa(String authorization);
    void confirmMfa(String authorization, String code);
    void disableMfa(String authorization, Requests.MfaDisable input);
}
