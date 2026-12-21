package com.melonhub.logging.mongodb;

import com.melonhub.logging.LayerLoggingAspect;
import com.melonhub.rbac.service.port.audit.AuditLogPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;

/** 独立日志 MongoDB 连接配置，不参与业务数据访问。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "melonhub.logging.mongodb.enabled", havingValue = "true")
@Import(LayerLoggingAspect.class)
public class MongoLogConfiguration {
    @Bean
    ThreadPoolTaskExecutor auditLogExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(512);
        executor.setThreadNamePrefix("melonhub-audit-log-");
        return executor;
    }

    @Bean(destroyMethod = "close")
    MongoClient mongoLogClient(@Value("${melonhub.logging.mongodb.uri}") String uri) {
        if (uri == null || uri.isBlank()) throw new IllegalStateException("日志 MongoDB URI 未配置");
        ConnectionString connection = new ConnectionString(uri);
        return MongoClients.create(MongoClientSettings.builder()
                .applyConnectionString(connection)
                .applyToClusterSettings(settings -> settings.serverSelectionTimeout(2, java.util.concurrent.TimeUnit.SECONDS))
                .applyToSocketSettings(settings -> settings.connectTimeout(1, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(2, java.util.concurrent.TimeUnit.SECONDS))
                .build());
    }

    @Bean
    MongoTemplate mongoLogTemplate(MongoClient mongoLogClient,
                                   @Value("${melonhub.logging.mongodb.uri}") String uri) {
        String database = new ConnectionString(uri).getDatabase();
        if (!"melonhub_log".equals(database)) throw new IllegalStateException("日志 MongoDB URI 必须指向 melonhub_log 数据库");
        return new MongoTemplate(new SimpleMongoClientDatabaseFactory(mongoLogClient, database));
    }

    @Bean
    AuditLogPort mongoAuditLogAdapter(MongoTemplate mongoLogTemplate) {
        return new MongoAuditLogAdapter(mongoLogTemplate);
    }
}
