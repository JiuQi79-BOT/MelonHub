package com.melonhub.rbac.security.integrity;

import java.sql.Connection;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

/** 轮换仅处理签名可验证的旧版本。失败时保留旧密钥与原数据，可安全重试。 */
@Component
@ConditionalOnProperty(name = "melonhub.security.rotate", havingValue = "true")
public class KeyRotation {
    private final DataSource source;
    private final V38__ProtectRecords migration;
    private final V40__ProtectDomainRelations domain;
    private final TaskExecutor executor;

    public KeyRotation(DataSource source, V38__ProtectRecords migration, V40__ProtectDomainRelations domain,
                       @org.springframework.beans.factory.annotation.Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.source = source;
        this.domain = domain;
        this.migration = migration;
        this.executor = executor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        executor.execute(() -> {
            try (Connection connection = source.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    migration.run(connection, false);
                    domain.run(connection, false);
                    connection.commit();
                } catch (Exception failure) {
                    connection.rollback();
                    throw failure;
                }
            } catch (Exception failure) {
                org.slf4j.LoggerFactory.getLogger(KeyRotation.class).error("密钥轮换失败，保留旧版密钥，异常类型={}",
                        failure.getClass().getSimpleName());
            }
        });
    }
}
