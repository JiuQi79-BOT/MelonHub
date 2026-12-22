package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ConsoleCatalogSupportsClassProxiesUsedByLayerLoggingIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void consoleCatalogSupportsClassProxiesUsedByLayerLogging() {
        var proxy = new org.springframework.aop.framework.ProxyFactory(consoleCatalog);
        proxy.setProxyTargetClass(true);
        assertThat(proxy.getProxy()).isInstanceOf(com.melonhub.rbac.controller.ConsoleActionCatalog.class);
    }
}
