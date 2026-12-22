package com.melonhub.rbac.service.ddd.application.console;

import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.service.port.console.ConsoleUseCase;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class DddConsoleService implements ConsoleUseCase {
    private final DddConsoleCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddConsoleService(DddConsoleCatalog catalog) {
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
