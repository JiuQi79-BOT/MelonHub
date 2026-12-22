package com.melonhub.rbac.service.port.identity;

import com.melonhub.rbac.dto.Requests;
import java.time.OffsetDateTime;
import java.util.Map;

/** 统一入口的业务契约。 */
public interface IdentityProtocolUseCase {
    Map<String, Object> login(Requests.IdentityLogin body);
    void logout(String header);
    Map<String, Object> currentUser(String header, String application);
    Map<String, Object> checkUiPermission(String header, String application, String permission);
    Map<String, Object> checkApiPermission(String header, String application, String operationId);
    Map<String, Object> lookupUser(String header, String application, String userId);
    Map<String, Object> apiPermissions(String header, String application);
    Map<String, Object> departments(String header, String application, String keyword, Long parentId,
                                            int page, int pageSize);
    Map<String, Object> departmentUsers(String header, String application, long departmentId, String keyword,
                                                int page, int pageSize);
    Map<String, Object> auditLogs(String header, String actor, Long actorId, String keyword,
                                         OffsetDateTime from, OffsetDateTime to, int page, int pageSize);
    Map<String, Object> writeAuditLog(String header, String applicationKey, Requests.IdentityAuditWrite body);

    /** currentUser 的类型化入口，旧客户端沿用原签名。 */
    record IdentityProtocolCommand(String header, String application) {
        @Override public String toString() { return "已隐藏请求字段"; }
    }
    record IdentityProtocolResult(Map<String, Object> value) {}

    default IdentityProtocolResult execute(IdentityProtocolCommand command) {
        return new IdentityProtocolResult(currentUser(command.header(), command.application()));
    }
}
