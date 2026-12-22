package com.melonhub.rbac.service.fullpower.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import io.r2dbc.pool.ConnectionPool;
import io.r2dbc.spi.Connection;
import io.r2dbc.spi.ValidationDepth;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** 独立用例。 */
class BorrowChecksTheRemoteBeforeDispatchingTheFirstRequestAfterIdleUnitTest extends FullPowerPoolRecoveryUnitFixture {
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
}
