package com.melonhub.rbac.requirements.a_org_app;

import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** 对应需求：R2a（见 doc/requirements.md）。 */
abstract class R02a_UserBulkImportValidationIntegrationFixture extends SecurityIntegrationSupport {
    protected static final String IMPORT = "/api/admin/users/import", ACTOR = "test";
    protected static final String EXISTING = "source-existing-", NEW = "source-new-", DEPT = "sec-";
    protected static final String ORIGINAL = "原姓名", UPDATED = "更新姓名", NEW_NAME = "新员工", EMAIL = "source@example.com";
    protected static final String VALID_ROW = "导入一", MISSING_DEPARTMENTS = "缺部门";
    protected static final String VALID_ID = "imp-", MISSING_NAME_ID = "imp2-", MISSING_DEPARTMENTS_ID = "imp3-";

    protected List<Map<String, ?>> profileRows(String existing, String added) {
        return List.of(Map.of("name", UPDATED, "externalId", existing, "departmentCodes", List.of()),
                Map.of("name", NEW_NAME, "externalId", added, "departmentCodes", List.of()));
    }

    protected List<Map<String, ?>> mixedRows() {
        return Arrays.asList(
                Map.of("name", VALID_ROW, "externalId", VALID_ID + suffix, "departmentCodes", List.of(DEPT + suffix)),
                Map.of("name", "", "externalId", MISSING_NAME_ID + suffix, "departmentCodes", List.of(DEPT + suffix)),
                Map.of("name", MISSING_DEPARTMENTS, "externalId", MISSING_DEPARTMENTS_ID + suffix), null);
    }

    @org.springframework.beans.factory.annotation.Autowired protected com.melonhub.rbac.security.integrity.RecordProtection cipher;
}
