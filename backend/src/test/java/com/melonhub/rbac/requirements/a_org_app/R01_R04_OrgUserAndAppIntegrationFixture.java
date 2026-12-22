package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.requirements.support.RbacIntegrationSupport;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 对应需求：R1、R2、R3、R4（见 doc/requirements.md）。 */
abstract class R01_R04_OrgUserAndAppIntegrationFixture extends RbacIntegrationSupport {

    @org.springframework.beans.factory.annotation.Autowired
    com.melonhub.rbac.service.port.governance.OrganizationImportUseCase organization;

}
