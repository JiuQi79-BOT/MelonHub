package com.melonhub.rbac.service.fullpower.infrastructure;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import io.r2dbc.pool.ConnectionPool;
import io.r2dbc.spi.Connection;
import io.r2dbc.spi.ValidationDepth;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** 独立用例。 */
class InvalidSecondConnectionFailsWithoutExecutingAnyBusinessQueryUnitTest extends FullPowerPoolRecoveryUnitFixture {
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
