package com.melonhub.rbac.service.port.governance;

import com.melonhub.rbac.dto.Requests;
import java.util.Map;

/** 统一入口的业务契约。 */
public interface OrganizationImportUseCase {
    Map<String, Object> importHierarchy(Requests.DepartmentImport input, String actor);

    /** importHierarchy 的类型化入口，旧客户端沿用原签名。 */
    record OrganizationImportCommand(Requests.DepartmentImport input, String actor) {}
    record OrganizationImportResult(Map<String, Object> value) {}

    default OrganizationImportResult execute(OrganizationImportCommand command) {
        return new OrganizationImportResult(importHierarchy(command.input(), command.actor()));
    }
}
