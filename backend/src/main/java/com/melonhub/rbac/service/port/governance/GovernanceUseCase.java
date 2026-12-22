package com.melonhub.rbac.service.port.governance;

import com.melonhub.rbac.dto.Requests;
import java.util.Map;

/**
 * 授权治理用例端口：全局授权到期清理与用户批量导入。
 */
public interface GovernanceUseCase {
    int expireAssignments(int limit);

    Map<String, Object> importUsers(Requests.UserImport body, String actor);

    record GovernanceCommand(Requests.UserImport users, String actor) {}
    record GovernanceResult(Map<String, Object> value) {}
    default GovernanceResult execute(GovernanceCommand command) {
        return new GovernanceResult(importUsers(command.users(), command.actor()));
    }
}
