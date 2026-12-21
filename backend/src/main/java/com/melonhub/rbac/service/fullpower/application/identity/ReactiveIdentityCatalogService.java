package com.melonhub.rbac.service.fullpower.application.identity;

import com.melonhub.rbac.identity.IdentityTokenService.Claims;

import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.identity.IdentityTokenService;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.identity.IdentityGateway;
import com.melonhub.rbac.service.fullpower.domain.value.CoursePermissionCatalog;
import com.melonhub.rbac.service.fullpower.application.common.FullPowerBoundary;
import com.melonhub.rbac.service.port.common.Authorizer;
import com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@org.springframework.stereotype.Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class ReactiveIdentityCatalogService {
    private final IdentityGateway gateway;
    private final ReactiveReads reads;
    private final IdentityTokenService tokens;
    private final PasswordEncoder passwords;
    private final boolean courseGlobal;

    public ReactiveIdentityCatalogService(IdentityGateway gateway, ReactiveReads reads,
            IdentityTokenService tokens, PasswordEncoder passwords,
            @org.springframework.beans.factory.annotation.Value("${melonhub.identity.course-global-enabled:false}") boolean courseGlobal) {
        this.gateway = gateway;
        this.reads = reads;
        this.tokens = tokens;
        this.passwords = passwords;
        this.courseGlobal = courseGlobal;
    }

    public Mono<IdentityResult> login(LoginCommand command) {
        List<String> systems = command.systems();
        if (new HashSet<>(systems).size() != systems.size()) throw ApiException.bad("systems 不能包含重复的目标系统");
        if (command.password().getBytes(StandardCharsets.UTF_8).length > 72) throw ApiException.unauthorized();
        boolean legacy = !courseGlobal && systems.equals(List.of(CoursePermissionCatalog.COURSE_SYSTEM));
        return gateway.credential(command.username())
                .filterWhen(c -> Mono.fromCallable(() -> passwords.matches(command.password(), c.hash()))
                        .subscribeOn(Schedulers.parallel()))
                .switchIfEmpty(Mono.error(ApiException.unauthorized()))
                .flatMap(c -> (legacy ? Mono.<Void>empty() : Flux.fromIterable(systems)
                        .concatMap(app -> gateway.requireLogin(c.id(), app)).then()).then(Mono.defer(() -> {
                    Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
                    String token = tokens.issue(c.username(), systems, now);
                    Instant expiry = tokens.verify(token, systems.get(0)).expiresAt();
                    return gateway.create(c, Credentials.hash(token), systems.get(0), expiry)
                            .thenReturn(new LoginResult(token, "Bearer", expiry.getEpochSecond() - now.getEpochSecond()));
                })));
    }

    public Mono<IdentityResult> read(ReadCommand command) {
        String application = command.application();
        String token = Authorizer.token(command.authorization());
        Claims claims = tokens.verifyAnyAudience(token);
        if (application == null && claims.audience().size() != 1) throw ApiException.bad("多受众会话需要指定目标应用");
        String target = application == null ? claims.audience().get(0) : application;
        if (!claims.audience().contains(target)) throw ApiException.unauthorized();
        boolean course = CoursePermissionCatalog.COURSE_SYSTEM.equals(target);
        boolean legacy = course && !courseGlobal;
        return reads.view(Credentials.hash(token), claims.audience().get(0), target, claims.subject(), legacy)
                .map(view -> response(view, course, legacy, command.route(), command.code()));
    }

    private IdentityResult response(IdentityGateway.View view, boolean course, boolean legacy, String route, String code) {
        List<String> ui = course && !legacy ? view.permissions().stream()
                .filter(IdentityProtocolCatalogService.COURSE_UI_PERMISSIONS::contains).toList() : view.permissions();
        List<String> operations = course ? view.operations().stream()
                .filter(IdentityProtocolCatalogService.COURSE_AUTHORITIES::contains).toList() : view.operations();
        return switch (route) {
            case "/auth/me" -> new ProfileResult(view.subject(), view.subject(), view.name(), view.roles(), ui);
            case "/auth/api-permissions" -> new OperationsResult(operations);
            case "/auth/permissions/{permission}" -> new AllowedResult(ui.contains(code));
            case "/auth/api-permissions/{operationId}" -> {
                if (legacy) {
                    String required = FullPowerBoundary.execute(() -> CoursePermissionCatalog.requirePermissionForOperation(code));
                    yield new OperationResult(code, ui.contains(required));
                }
                if (course && !IdentityProtocolCatalogService.COURSE_AUTHORITIES.contains(code))
                    throw new ApiException(org.springframework.http.HttpStatus.NOT_FOUND,"API_OPERATION_NOT_FOUND","没有找到对应的 API 操作");
                yield new OperationResult(code, operations.contains(code));
            }
            default -> throw ApiException.missing();
        };
    }
}
