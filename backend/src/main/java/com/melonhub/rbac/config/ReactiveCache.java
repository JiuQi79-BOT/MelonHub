package com.melonhub.rbac.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.security.integrity.RecordProtection;
import com.melonhub.rbac.service.fullpower.domain.gateway.IdentityGateway.View;
import java.time.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import reactor.core.publisher.Mono;

@Configuration(proxyBeanMethods = false)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class ReactiveCache {
    @Bean
    CacheManager reactiveCacheManager(ReactiveStringRedisTemplate redis, ObjectMapper json,
            RecordProtection security, PermissionCache epochs,
            @org.springframework.beans.factory.annotation.Value("${melonhub.cache.prefix:melonhub:}") String prefix) {
        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(new Region(redis, json, security, epochs, prefix)));
        return manager;
    }

    @Bean
    Writes identityWrites(PermissionCache cache) { return new Writes(cache); }

    /** 所有会影响授权或会话的 JPA 写入统一标记，事务内只注册一次。 */
    @Aspect
    static class Writes {
        private final PermissionCache cache;
        Writes(PermissionCache cache) { this.cache = cache; }
        @Before("execution(public * com.melonhub.rbac.dao..*.*(..))")
        public void dirty() {
            if (TransactionSynchronizationManager.isActualTransactionActive()
                    && !TransactionSynchronizationManager.isCurrentTransactionReadOnly()) cache.touchIdentity();
        }
    }

    /** Spring Cache 的异步加载入口。缓存密文绑定完整版本键，Redis 故障时只执行一次源查询。 */
    static class Region extends ConcurrentMapCache {
        private final ReactiveStringRedisTemplate redis;
        private final ObjectMapper json;
        private final RecordProtection security;
        private final PermissionCache epochs;
        private final String prefix;

        Region(ReactiveStringRedisTemplate redis, ObjectMapper json, RecordProtection security, PermissionCache epochs, String prefix) {
            super("rxIdentity");
            this.redis = redis;
            this.json = json;
            this.security = security;
            this.epochs = epochs;
            this.prefix = prefix;
        }

        private record Entry(String key, View view) {}

        private Mono<Entry> fetchEntry(Object key) {
            if (!epochs.reactiveReady()) return Mono.empty();
            return redis.opsForValue().multiGet(List.of(prefix+"epoch",prefix+"gen:rx",prefix+"gen:rx:busy"))
                    .filter(v -> v.get(2) == null)
                    .map(v -> prefix+"rx:"+v.get(0)+":"+v.get(1)+":"+key)
                    .flatMap(k -> redis.opsForValue().get(k).flatMap(value -> Mono.fromCallable(() -> {
                        String clear = security.decrypt(value);
                        if (!clear.startsWith(k+"|")) return null;
                        View view = json.readValue(clear.substring(k.length()+1), View.class);
                        return view.expiresAt().isAfter(Instant.now()) ? new Entry(k,view) : null;
                    })).defaultIfEmpty(new Entry(k,null)));
        }

        private Mono<Boolean> write(String key, View value) {
            long seconds = Math.min(60, Duration.between(Instant.now(), value.expiresAt()).toSeconds());
            if (seconds < 1) return Mono.empty();
            return Mono.fromCallable(() -> security.encrypt(key+"|"+json.writeValueAsString(value)))
                    .flatMap(text -> redis.opsForValue().set(key,text,Duration.ofSeconds(seconds)));
        }

        @Override @SuppressWarnings("unchecked")
        public <T> CompletableFuture<T> retrieve(Object key, Supplier<CompletableFuture<T>> loader) {
            return fetchEntry(key).onErrorResume(error -> Mono.empty()).defaultIfEmpty(new Entry(null,null))
                    .flatMap(entry -> {
                        if (entry.view() != null) return Mono.just((T)entry.view());
                        return Mono.fromFuture(loader).flatMap(value -> entry.key() == null ? Mono.just(value)
                                : write(entry.key(),(View)value).onErrorResume(error -> Mono.empty()).thenReturn(value));
                    }).toFuture();
        }
    }
}
