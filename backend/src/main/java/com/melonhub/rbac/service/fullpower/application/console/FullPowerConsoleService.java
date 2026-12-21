package com.melonhub.rbac.service.fullpower.application.console;

import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.service.port.console.ConsoleUseCase;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * DDD 应用服务：控制台全局检索与容错降级系统状态看板。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerConsoleService implements ConsoleUseCase {
    private final ConsoleCatalogService catalog;

    public FullPowerConsoleService(ConsoleCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public Map<String, Object> search(String keyword, Visibility visible) {
        return catalog.search(keyword, visible);
    }

    @Override
    public Map<String, Object> status(Visibility visible) {
        return catalog.status(visible);
    }

}
