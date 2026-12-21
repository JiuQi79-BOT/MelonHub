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
    @Bean
    DatabaseClient fullPowerDatabaseClient(
            @Value("${melonhub.fullpower.r2dbc-url:}") String url,
            @Value("${melonhub.fullpower.r2dbc-username:}") String username,
            @Value("${melonhub.fullpower.r2dbc-password:}") String password) {
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("FullPower 需要配置 melonhub.fullpower.r2dbc-url");
        }
        ConnectionFactoryOptions.Builder options = ConnectionFactoryOptions.parse(url).mutate();
        if (username != null && !username.isBlank()) options.option(ConnectionFactoryOptions.USER, username);
        if (password != null && !password.isBlank()) options.option(ConnectionFactoryOptions.PASSWORD, password);
        options.option(Option.valueOf("zeroDateTimeBehavior"), "CONVERT_TO_NULL");
        // A ConnectionFactory bean disables Spring Boot's JDBC datasource auto-configuration.
        ConnectionFactory factory = io.r2dbc.spi.ConnectionFactories.get(options.build());
        return DatabaseClient.builder().connectionFactory(factory).build();
    }
}
