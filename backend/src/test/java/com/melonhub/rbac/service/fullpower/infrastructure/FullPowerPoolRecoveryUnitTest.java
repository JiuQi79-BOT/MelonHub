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
class FullPowerPoolRecoveryUnitTest {
    private static final Duration LIMIT = Duration.ofSeconds(5);

    private Connection connection() {
        Connection delegate = mock(Connection.class);
        when(delegate.isAutoCommit()).thenReturn(true);
        when(delegate.close()).thenReturn(Mono.empty());
        when(delegate.validate(ValidationDepth.LOCAL)).thenReturn(Mono.just(true));
        return delegate;
    }

    private ConnectionPool pool(Connection first, Connection next) {
        ConnectionFactory factory = mock(ConnectionFactory.class);
        AtomicInteger attempts = new AtomicInteger();
        when(factory.getMetadata()).thenReturn(() -> "MySQL");
        doReturn(Mono.defer(() -> Mono.just(attempts.getAndIncrement() == 0 ? first : next)))
                .when(factory).create();
        return FullPowerR2dbcConfiguration.createPool(factory);
    }

    @Test
    void borrowChecksTheRemoteBeforeDispatchingTheFirstRequestAfterIdle() {
        Connection stale = connection();
        Connection fresh = connection();
        when(stale.validate(ValidationDepth.REMOTE)).thenReturn(Mono.just(true), Mono.just(false));
        when(fresh.validate(ValidationDepth.REMOTE)).thenReturn(Mono.just(true));
        ConnectionPool pool = pool(stale, fresh);
        try {
            Connection first = pool.create().block(LIMIT);
            assertThat(first).isNotNull();
            Mono.from(first.close()).block(LIMIT);
            Connection recovered = pool.create().block(LIMIT);
            assertThat(recovered).isNotNull();
            recovered.createStatement("SELECT 1");
            Mono.from(recovered.close()).block(LIMIT);
            verify(stale, never()).createStatement(anyString());
            verify(stale).close();
            verify(fresh).validate(ValidationDepth.REMOTE);
            verify(fresh, times(1)).createStatement("SELECT 1");
        } finally {
            pool.dispose();
        }
    }

    @Test
    void invalidSecondConnectionFailsWithoutExecutingAnyBusinessQuery() {
        Connection first = connection();
        Connection second = connection();
        when(first.validate(ValidationDepth.REMOTE)).thenReturn(Mono.just(false));
        when(second.validate(ValidationDepth.REMOTE)).thenReturn(Mono.just(false));
        ConnectionPool pool = pool(first, second);
        try {
            assertThatThrownBy(() -> pool.create().block(LIMIT)).isInstanceOf(RuntimeException.class);
            verify(first).validate(ValidationDepth.REMOTE);
            verify(second, times(1)).validate(ValidationDepth.REMOTE);
            verify(first, never()).createStatement(anyString());
            verify(second, never()).createStatement(anyString());
        } finally {
            pool.dispose();
        }
    }
}
