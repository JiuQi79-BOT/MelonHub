package com.melonhub.rbac.service.fullpower.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import io.r2dbc.pool.ConnectionPool;
import io.r2dbc.spi.Connection;
import io.r2dbc.spi.ConnectionFactory;
import io.r2dbc.spi.ValidationDepth;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** R39 模拟网络丢弃了本地仍显示打开的数据库连接。 */
abstract class FullPowerPoolRecoveryUnitFixture {
    static final Duration LIMIT = Duration.ofSeconds(5);

    Connection connection() {
        Connection delegate = mock(Connection.class);
        when(delegate.isAutoCommit()).thenReturn(true);
        when(delegate.close()).thenReturn(Mono.empty());
        when(delegate.validate(ValidationDepth.LOCAL)).thenReturn(Mono.just(true));
        return delegate;
    }

    ConnectionPool pool(Connection first, Connection next) {
        ConnectionFactory factory = mock(ConnectionFactory.class);
        AtomicInteger attempts = new AtomicInteger();
        when(factory.getMetadata()).thenReturn(() -> "MySQL");
        doReturn(Mono.defer(() -> Mono.just(attempts.getAndIncrement() == 0 ? first : next)))
                .when(factory).create();
        return FullPowerR2dbcConfiguration.createPool(factory);
    }

}
