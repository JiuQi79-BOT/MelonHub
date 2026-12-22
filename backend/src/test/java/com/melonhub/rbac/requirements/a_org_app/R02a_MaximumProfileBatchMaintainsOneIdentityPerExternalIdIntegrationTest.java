package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R02a_MaximumProfileBatchMaintainsOneIdentityPerExternalIdIntegrationTest extends R02a_UserBulkImportIntegrationFixture {
    @DisplayName("R2a 批量导入接受最大行数，重复外部标识只创建一个用户")
    @Test void maximumProfileBatchMaintainsOneIdentityPerExternalId() throws Exception {
        var row = new Requests.UserImportRow(NAME, external + NEW_RECORD, null, List.of());
        var rows = new Requests.UserImport(Collections.nCopies(MAX_ROWS, row));
        JsonNode first = call(post(PROFILE_IMPORT), rows, OK);
        assertThat(first.path("created").asInt()).isEqualTo(1);
        assertThat(first.path("updated").asInt()).isEqualTo(MAX_ROWS - 1);
        assertThat(first.path("failed")).isEmpty();
        assertThat(findUser(row.externalId()).path("departmentIds")).isEmpty();
    }
}
