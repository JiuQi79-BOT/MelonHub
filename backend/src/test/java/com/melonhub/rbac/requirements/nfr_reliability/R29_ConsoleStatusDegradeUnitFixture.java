package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dao.AuditDao;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.dao.WebhookDao;
import com.melonhub.rbac.service.ddd.application.console.DddConsoleService;
import com.melonhub.rbac.service.ddd.application.console.DddConsoleCatalog;
import com.melonhub.rbac.service.ddd.infrastructure.JpaConsoleMetricsAdapter;
import com.melonhub.rbac.service.port.console.ConsoleUseCase;
import com.melonhub.rbac.service.structured.console.StructuredConsoleService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;

/** 对应需求：R29（见 doc/requirements.md）。覆盖结构化与 DDD 双策略。 */
abstract class R29_ConsoleStatusDegradeUnitFixture {
    static final List<String> DETAILS = List.of("counts", "pendingRequests", "openReviews", "webhookBacklog", "expiringIn7Days", "audit");

    static ConsoleUseCase build(String strategy, RbacDao dao, PermissionCache cache) {
        WebhookDao webhooks = mock(WebhookDao.class);
        AuditDao audit = mock(AuditDao.class);
        return "ddd".equals(strategy)
                ? new DddConsoleService(new DddConsoleCatalog(new JpaConsoleMetricsAdapter(dao, webhooks, audit, cache)))
                : new StructuredConsoleService(dao, webhooks, audit, cache);
    }

}
