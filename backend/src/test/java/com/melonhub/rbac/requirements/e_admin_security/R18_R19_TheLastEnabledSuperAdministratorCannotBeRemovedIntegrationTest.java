package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.service.port.error.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R18_R19_TheLastEnabledSuperAdministratorCannotBeRemovedIntegrationTest extends R18_R19_AdminBuiltInScopeIntegrationFixture {
    @DisplayName("R19 平台禁止停用或删除最后一位启用的超级管理员")
    @Test void theLastEnabledSuperAdministratorCannotBeRemoved() {
        assertThatThrownBy(() -> auth.updateAccount(auth.principal(bootstrap).id(), DEMOTE, ROOT))
                .isInstanceOf(ApiException.class).hasMessageContaining("超级管理员");
        assertThatThrownBy(() -> auth.deleteAccount(auth.principal(bootstrap).id(), ROOT)).isInstanceOf(ApiException.class).hasMessageContaining("超级管理员");
    }
}
