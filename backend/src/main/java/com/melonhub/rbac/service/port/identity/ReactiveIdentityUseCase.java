package com.melonhub.rbac.service.port.identity;

import java.util.List;
import reactor.core.publisher.Mono;

/** 五条身份接口的独立输入和返回契约。敏感数据不参与默认的日志输出。 */
public interface ReactiveIdentityUseCase {
    record LoginCommand(String username, String password, List<String> systems) {
        @Override public String toString() { return "LoginCommand[redacted]"; }
    }

    record AuthenticatedIdentity(String application, IdentityGateway.View view) {
        @Override public String toString() { return "AuthenticatedIdentity[redacted]"; }
    }

    sealed interface IdentityResult permits LoginResult, ProfileResult, OperationsResult, AllowedResult, OperationResult {}
    record LoginResult(String accessToken, String tokenType, long expiresIn) implements IdentityResult {
        @Override public String toString() { return "LoginResult[redacted]"; }
    }
    record ProfileResult(String subject, String no, String name, List<String> roles,
                         List<String> permissions) implements IdentityResult {
        @Override public String toString() { return "ProfileResult[redacted]"; }
    }
    record OperationsResult(List<String> operationIds) implements IdentityResult {}
    record AllowedResult(boolean allowed) implements IdentityResult {}
    record OperationResult(String operationId, boolean allowed) implements IdentityResult {}

    Mono<IdentityResult> login(LoginCommand command);
    Mono<AuthenticatedIdentity> authenticate(String authorization, String application);
    IdentityResult read(AuthenticatedIdentity identity, String route, String code);
}
