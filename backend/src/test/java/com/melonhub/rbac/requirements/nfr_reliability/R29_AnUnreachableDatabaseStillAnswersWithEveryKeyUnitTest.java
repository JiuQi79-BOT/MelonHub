package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.service.port.common.Visibility;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;

/** R29 独立用例。 */
class R29_AnUnreachableDatabaseStillAnswersWithEveryKeyUnitTest extends R29_ConsoleStatusDegradeUnitFixture {
    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = { "structured", "ddd" })
    @DisplayName("R29 数据库不可达时系统状态看板仍返回完整键结构")
    void anUnreachableDatabaseStillAnswersWithEveryKey(String strategy) {
        RbacDao dao = mock(RbacDao.class);
        PermissionCache cache = mock(PermissionCache.class);
        when(dao.healthy()).thenThrow(new DataAccessResourceFailureException("down"));
        Map<String, Object> status = build(strategy, dao, cache).status(new Visibility(List.of(), List.of()));
        assertThat(status).containsEntry("database", "DOWN").containsKeys(DETAILS.toArray(String[]::new));
        DETAILS.forEach(key -> assertThat(status.get(key)).as(key).isNull());
    }
}
