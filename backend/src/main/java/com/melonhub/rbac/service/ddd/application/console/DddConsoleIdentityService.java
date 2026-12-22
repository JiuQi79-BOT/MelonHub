package com.melonhub.rbac.service.ddd.application.console;

import com.melonhub.rbac.identity.IdentityTokenService.Claims;
import com.melonhub.rbac.service.ddd.domain.model.ConsoleOperatorScope;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore.CredentialRow;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore.UserRow;

import com.melonhub.rbac.service.ddd.domain.repository.AuthorizationStore;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore;
import com.melonhub.rbac.dto.AuthorizationContracts.EffectivePermissions;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.ddd.domain.model.ConsoleOperatorScope.Kind;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.service.port.error.ConsoleLoginFailure;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore.ConsoleAttempt;
import org.springframework.beans.factory.annotation.Value;
import com.melonhub.rbac.identity.IdentityTokenService;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.security.Totp;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.audit.AuditWriter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Comparator;
import java.util.Set;
import java.util.LinkedHashMap;
import java.net.URLEncoder;
import java.util.stream.Collectors;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
@Transactional(readOnly = true)
public class DddConsoleIdentityService implements ConsoleIdentityUseCase {
    private final IdentitySessionStore identity;
    private final AuthorizationStore dao;
    private final AuthorizationUseCase authorization;
    private final IdentityTokenService tokens;
    private final PasswordEncoder passwords;
    private final AuditWriter rbac;
    private final int maxFailures;
    private final int lockMinutes;

    public DddConsoleIdentityService(IdentitySessionStore identity, AuthorizationStore dao, AuthorizationUseCase authorization,
                                  IdentityTokenService tokens, PasswordEncoder passwords, AuditWriter rbac,
                                  @Value("${melonhub.admin-security.max-failures:5}") int maxFailures,
                                  @Value("${melonhub.admin-security.lock-minutes:15}") int lockMinutes) {
        this.maxFailures = maxFailures;
        this.lockMinutes = lockMinutes;
        this.identity = identity;
        this.dao = dao;
        this.authorization = authorization;
        this.tokens = tokens;
        this.passwords = passwords;
        this.rbac = rbac;
    }

    @Override
    @Transactional(noRollbackFor = ConsoleLoginFailure.class)
    public Session login(String username, String password, String mfaCode) {
        ConsoleAttempt attempt = identity.lockConsoleAttempt(username).orElseThrow(ApiException::unauthorized);
        if (attempt.lockedUntil() != null && attempt.lockedUntil().isAfter(Instant.now())) {
            throw ConsoleLoginFailure.locked();
        }
        CredentialRow credential = attempt.credential();
        if (password.getBytes(StandardCharsets.UTF_8).length > 72 || !passwords.matches(password, credential.passwordHash())) {
            throw failedLogin(attempt, ApiException.unauthorized());
        }
        if (credential.mfaSecret() != null) {
            if (mfaCode == null || mfaCode.isBlank()) {
                throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "MFA_REQUIRED", "请输入身份验证器中的动态口令");
            }
            Long step = Totp.verify(credential.mfaSecret(), mfaCode.strip());
            if (step == null || step <= credential.mfaLastStep()
                    || !identity.consumeIdentityMfaStep(credential.userId(), credential.passwordHash(), credential.mfaSecret(), step)) {
                throw failedLogin(attempt, new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED,
                        "MFA_INVALID", "动态口令不正确或已使用"));
            }
        }
        EffectivePermissions permissions = requireLogin(credential.userId());
        String token = tokens.issue(Long.toString(credential.userId()), List.of(APPLICATION_CODE), Instant.now());
        Claims claims = tokens.verify(token, APPLICATION_CODE);
        if (!identity.createSession(Credentials.hash(token), credential, APPLICATION_CODE, claims.expiresAt())) {
            throw ApiException.unauthorized();
        }
        if (attempt.failures() != 0 || attempt.lockedUntil() != null) {
            identity.saveConsoleAttempt(credential.userId(), 0, null);
        }
        rbac.audit(username, "UNIFIED_CONSOLE_LOGIN", "MelonHub", null, permissions.applicationId());
        return new Session(token, claims.expiresAt(), credential.userId());
    }

    private ConsoleLoginFailure failedLogin(ConsoleAttempt attempt, ApiException reason) {
        // 先前的锁定期已结束时，从新的一组连续失败开始。
        int failures = attempt.lockedUntil() == null ? attempt.failures() + 1 : 1;
        boolean lock = failures >= maxFailures;
        Instant until = lock ? Instant.now().plusSeconds(lockMinutes * 60L) : null;
        identity.saveConsoleAttempt(attempt.credential().userId(), failures, until);
        rbac.audit(attempt.credential().username(), lock ? "UNIFIED_CONSOLE_LOCKED" : "UNIFIED_CONSOLE_LOGIN_FAILED",
                "MelonHub", null, null);
        return lock ? ConsoleLoginFailure.locked() : new ConsoleLoginFailure(reason);
    }

    @Override
    public Principal principal(String header) {
        String token = bearer(header);
        Claims claims = tokens.verify(token, APPLICATION_CODE);
        UserRow user = identity.sessionUser(Credentials.hash(token), APPLICATION_CODE, Instant.now())
                .filter(row -> Long.toString(row.id()).equals(claims.subject())).orElseThrow(ApiException::unauthorized);
        return new Principal(user.id(), user.externalId(), user.name(), requireLogin(user.id()));
    }

    @Override
    public AdminPrincipal operator(String header) {
        com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.Principal principal = principal(header);
        ConsoleOperatorScope scope = dao.consoleScope(principal.id()).orElseThrow(() -> ApiException.forbidden("未配置平台管理范围"));
        return operator(principal, scope);
    }

    @Override
    public Profile profile(String header) {
        com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.Principal principal = principal(header);
        ConsoleOperatorScope scope = dao.consoleScope(principal.id()).orElse(null);
        if (scope == null) {
            return new Profile(principal.id(), principal.username(), principal.name(), "UNASSIGNED", "未配置平台范围",
                    List.of(), false, AdminPrincipal.MANAGER, false, Set.of(), false, Set.of(), identity.credential(principal.username())
                    .map(row -> row.mfaSecret() != null).orElse(false));
        }
        AdminPrincipal operator = operator(principal, scope);
        List<String> functions = operator.functions().stream().filter(operator::canUse).map(AdminFunction::code).sorted(Comparator.naturalOrder()).toList();
        return new Profile(operator.id(), operator.username(), operator.displayName(), operator.role(), operator.roleName(),
                functions, operator.root(), operator.kind(), operator.allDepartments(), operator.departmentIds(),
                operator.allApplications(), operator.applicationIds(), identity.credential(principal.username())
                        .map(row -> row.mfaSecret() != null).orElse(false));
    }

    private AdminPrincipal operator(Principal principal, com.melonhub.rbac.service.ddd.domain.model.ConsoleOperatorScope scope) {
        Set<AdminFunction> functions = java.util.Arrays.stream(AdminFunction.values())
                .filter(AdminFunction::unified).filter(function -> principal.permissions().allows(function.code())).collect(Collectors.toUnmodifiableSet());
        boolean platform = scope.kind() == Kind.PLATFORM;
        boolean department = scope.kind() == Kind.DEPARTMENT;
        boolean application = scope.kind() == Kind.APPLICATION;
        String role = platform ? AdminPrincipal.ADMIN : department ? AdminPrincipal.DEPARTMENT_ADMIN : AdminPrincipal.APP_ADMIN;
        return new AdminPrincipal(principal.id(), principal.username(), principal.name(), role, "统一授权", functions,
                false, department ? AdminPrincipal.DEPARTMENT : AdminPrincipal.MANAGER,
                !department, department ? scope.departmentIds() : Set.of(),
                !application, application ? Set.of(scope.applicationId()) : Set.of());
    }

    @Override
    @Transactional
    public void logout(String header) {
        String token = bearer(header);
        tokens.verify(token, APPLICATION_CODE);
        String tokenHash = Credentials.hash(token);
        if (identity.sessionUser(tokenHash, APPLICATION_CODE, Instant.now()).isEmpty()) throw ApiException.unauthorized();
        identity.revokeSession(tokenHash, Instant.now());
    }

    @Override
    @Transactional
    public void changePassword(String header, Requests.PasswordChange input) {
        Principal principal = principal(header);
        CredentialRow credential = identity.credential(principal.username()).orElseThrow(ApiException::unauthorized);
        String currentPassword = input.currentPassword();
        String newPassword = input.newPassword();
        if (currentPassword.getBytes(StandardCharsets.UTF_8).length > 72
                || !passwords.matches(currentPassword, credential.passwordHash())) {
            throw ApiException.unauthorized();
        }
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.bad("新密码的 UTF-8 长度不能超过 72 字节");
        }
        if (!identity.replaceCredentialPassword(principal.id(), credential.passwordHash(), passwords.encode(newPassword), Instant.now())) {
            throw ApiException.unauthorized();
        }
        rbac.audit(principal.username(), "UNIFIED_IDENTITY_PASSWORD_CHANGED", "MelonHub", null,
                principal.permissions().applicationId());
    }

    @Override
    @Transactional
    public java.util.Map<String, Object> setupMfa(String header) {
        Principal principal = principal(header);
        CredentialRow credential = identity.credential(principal.username()).orElseThrow(ApiException::unauthorized);
        if (credential.mfaSecret() != null) throw ApiException.conflict("已启用两步验证，请先停用再重新绑定");
        String secret = Totp.newSecret();
        if (!identity.setIdentityMfaPending(principal.id(), secret)) throw ApiException.conflict("身份凭据已更改，请重试");
        String label = URLEncoder.encode("MelonHub:" + principal.username(), StandardCharsets.UTF_8);
        String uri = "otpauth://totp/" + label + "?secret=" + secret + "&issuer=MelonHub&algorithm=SHA1&digits=6&period=30";
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("secret", secret);
        result.put("uri", uri);
        return result;
    }

    @Override
    @Transactional
    public void confirmMfa(String header, String code) {
        Principal principal = principal(header);
        CredentialRow credential = identity.credential(principal.username()).orElseThrow(ApiException::unauthorized);
        String pending = credential.mfaPendingSecret();
        if (pending == null) throw ApiException.bad("请先生成绑定密钥");
        Long step = Totp.verify(pending, code);
        if (step == null) throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "MFA_INVALID", "动态口令不正确，请确认设备时间准确");
        if (!identity.confirmIdentityMfa(principal.id(), pending, step, Instant.now())) {
            throw ApiException.conflict("绑定密钥已更换，请重新开始绑定");
        }
        rbac.audit(principal.username(), "UNIFIED_IDENTITY_MFA_ENABLED", "MelonHub", null,
                principal.permissions().applicationId());
    }

    @Override
    @Transactional
    public void disableMfa(String header, Requests.MfaDisable input) {
        Principal principal = principal(header);
        CredentialRow credential = identity.credential(principal.username()).orElseThrow(ApiException::unauthorized);
        String secret = credential.mfaSecret();
        if (secret == null) throw ApiException.bad("未启用两步验证");
        if (input.password().getBytes(StandardCharsets.UTF_8).length > 72
                || !passwords.matches(input.password(), credential.passwordHash())) {
            throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "BAD_CREDENTIALS", "当前密码不正确");
        }
        Long step = Totp.verify(secret, input.code());
        if (step == null || step <= credential.mfaLastStep()
                || !identity.disableIdentityMfa(principal.id(), credential.passwordHash(), secret, step, Instant.now())) {
            throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "MFA_INVALID", "动态口令不正确或已使用");
        }
        rbac.audit(principal.username(), "UNIFIED_IDENTITY_MFA_DISABLED", "MelonHub", null,
                principal.permissions().applicationId());
    }

    private EffectivePermissions requireLogin(long userId) {
        long app = dao.applicationId(APPLICATION_CODE).orElseThrow(ApiException::unauthorized);
        EffectivePermissions permissions = authorization.effectivePermissions(userId, app);
        if (!permissions.loginAllowed()) throw ApiException.forbidden("未获授权登录 MelonHub");
        return permissions;
    }

    private static String bearer(String header) {
        if (header == null || !header.startsWith("Bearer ") || header.length() > 4096) throw ApiException.unauthorized();
        return header.substring("Bearer ".length());
    }
}
