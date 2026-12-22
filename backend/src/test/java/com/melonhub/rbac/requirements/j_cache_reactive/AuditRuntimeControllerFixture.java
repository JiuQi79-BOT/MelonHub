package com.melonhub.rbac.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.audit.AuditLogEntry;
import com.melonhub.rbac.service.port.audit.AuditLogPort;
import com.melonhub.rbac.service.port.audit.AuditLogQuery;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

abstract class AuditRuntimeControllerFixture {

    static AdminController controller(AuditLogPort logs) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("auditLogPort", logs);
        return new AdminController(mock(RbacUseCase.class), mock(IdentityUseCase.class),
                beans.getBeanProvider(AuditLogPort.class));
    }
}
