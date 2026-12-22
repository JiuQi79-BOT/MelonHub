package com.melonhub.rbac.controller;

import static org.mockito.Mockito.mock;

import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.audit.AuditLogPort;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

abstract class AuditRuntimeControllerFixture {

    protected static AdminController controller(AuditLogPort logs) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("auditLogPort", logs);
        return new AdminController(mock(RbacUseCase.class), mock(IdentityUseCase.class),
                beans.getBeanProvider(AuditLogPort.class));
    }
}
