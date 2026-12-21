package com.melonhub.rbac.service.fullpower.infrastructure;

import io.r2dbc.spi.ConnectionFactory;
import io.r2dbc.spi.ConnectionFactoryOptions;
import io.r2dbc.spi.Option;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.r2dbc.core.DatabaseClient;

/** FullPower 专用 MySQL R2DBC 连接，只有启用 FullPower 且配置 URL 时装配。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerR2dbcConfiguration {
    /** 连接池留在包装对象内，避免关闭 JDBC 自动装配。 */
    public record Pool(io.r2dbc.pool.ConnectionPool pool) implements AutoCloseable {
        @Override public void close() { pool.dispose(); }
    }
    @Bean
    DatabaseClient fullPowerDatabaseClient(Pool holder) {
        return DatabaseClient.create(holder.pool());
    }

    @Bean(destroyMethod = "close")
    Pool pool(
            @Value("${melonhub.fullpower.r2dbc-url:}") String url,
            @Value("${melonhub.fullpower.r2dbc-username:${spring.datasource.username:}}") String username,
            @Value("${melonhub.fullpower.r2dbc-password:${spring.datasource.password:}}") String password,
            @Value("${spring.datasource.url:}") String jdbcUrl) {
        if (url == null || url.isBlank()) {
            url = jdbcUrl.split("\\?", 2)[0].replace("jdbc:mysql:", "r2dbc:mysql:") + "?sslMode=REQUIRED";
        }
        ConnectionFactoryOptions.Builder options = ConnectionFactoryOptions.parse(url).mutate();
        if (username != null && !username.isBlank()) options.option(ConnectionFactoryOptions.USER, username);
        if (password != null && !password.isBlank()) options.option(ConnectionFactoryOptions.PASSWORD, password);
        options.option(Option.valueOf("zeroDateTimeBehavior"), "CONVERT_TO_NULL");
        // A ConnectionFactory bean disables Spring Boot's JDBC datasource auto-configuration.
        ConnectionFactory factory = io.r2dbc.spi.ConnectionFactories.get(options.build());
        return new Pool(new io.r2dbc.pool.ConnectionPool(io.r2dbc.pool.ConnectionPoolConfiguration.builder(factory)
                .initialSize(0).maxSize(10).maxAcquireTime(java.time.Duration.ofSeconds(4)).build()));
    }
}
