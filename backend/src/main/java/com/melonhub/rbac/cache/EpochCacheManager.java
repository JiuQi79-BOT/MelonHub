package com.melonhub.rbac.cache;

import static com.melonhub.rbac.service.common.cache.MelonHubCacheNames.*;
import com.melonhub.rbac.service.port.common.ReadModels.*;
import com.melonhub.rbac.service.port.common.AuthorizationCache.Lookup;
import com.melonhub.rbac.service.port.common.AuthorizationCache.Status;
import com.melonhub.rbac.dto.AuthorizationContracts.Permission;
import com.melonhub.rbac.dto.ApiCatalogContracts.Operation;
import com.fasterxml.jackson.databind.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Callable;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.support.SimpleValueWrapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 同步加载模式的 Spring Cache。只用固定类型反序列化，Redis 故障直接回源。 */
@Component
@EnableCaching
@org.springframework.context.annotation.Primary
public class EpochCacheManager implements CacheManager {
    private final Map<String, Cache> regions = new LinkedHashMap<>();
    private final PermissionCache redis;
    private final ObjectMapper mapper;

    public EpochCacheManager(PermissionCache redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
        register(USER_PERMISSIONS, mapper.constructType(Snapshot.class));
        register(API_KEYS, mapper.constructType(Key.class));
        register(APPLICATIONS, mapper.constructType(Boolean.class));
        register(ROLE_PERMISSIONS, mapper.getTypeFactory().constructCollectionType(LinkedHashSet.class, Long.class));
        register(PERMISSION_TREE, mapper.getTypeFactory().constructCollectionType(List.class, Permission.class));
        register(API_CATALOG, mapper.getTypeFactory().constructCollectionType(List.class, Operation.class));
    }

    private void register(String name, JavaType type) { regions.put(name, new Region(name, type)); }
    @Override public Cache getCache(String name) { return regions.get(name); }
    @Override public Collection<String> getCacheNames() { return Collections.unmodifiableSet(regions.keySet()); }

    private final class Region implements Cache {
        private final String name;
        private final JavaType type;
        private Region(String name, JavaType type) { this.name = name; this.type = type; }
        @Override public String getName() { return name; }
        @Override public Object getNativeCache() { return redis; }

        private Lookup lookup(Object key) {
            String value = key.toString();
            if (name.equals(API_KEYS)) return redis.applicationKey(value);
            String[] parts = value.split(":");
            long app = Long.parseLong(parts[parts.length - 1]);
            if (name.equals(USER_PERMISSIONS)) return redis.globalPermissions(Long.parseLong(parts[0]), app);
            return redis.snapshot(name, parts.length == 1 ? "0" : "role-" + parts[0], app);
        }

        private Instant expiry(Object value) {
            if (value instanceof Snapshot snapshot) return snapshot.expiresAt();
            if (value instanceof Key state) return state.expiresAt();
            return null;
        }

        private Object decode(Lookup lookup) {
            if (lookup.status() != Status.HIT) return null;
            try {
                Object value = mapper.readValue(lookup.payload(), type);
                Instant until = expiry(value);
                if (until != null && !until.isAfter(Instant.now())) return null;
                if (value instanceof Key state && (state.keyId() <= 0 || state.applicationId() <= 0)) return null;
                return value;
            } catch (java.io.IOException | RuntimeException invalid) {
                return null;
            }
        }

        @Override public ValueWrapper get(Object key) {
            Object value = decode(lookup(key));
            return value == null ? null : new SimpleValueWrapper(value);
        }
        @Override public <T> T get(Object key, Class<T> type) {
            Object value = decode(lookup(key));
            return value == null ? null : type.cast(value);
        }
        @Override @SuppressWarnings("unchecked")
        public <T> T get(Object key, Callable<T> loader) {
            boolean writing = TransactionSynchronizationManager.isActualTransactionActive()
                    && !TransactionSynchronizationManager.isCurrentTransactionReadOnly();
            Lookup before = writing ? Lookup.BYPASS_LOOKUP : lookup(key);
            T cached = (T) decode(before);
            if (cached != null) return cached;
            T loaded;
            try { loaded = loader.call(); }
            catch (Exception error) { throw new ValueRetrievalException(key, loader, error); }
            put(before, key, loaded);
            return loaded;
        }

        private void put(Lookup before, Object key, Object value) {
            if (value == null || before.status() == Status.BYPASS) return;
            try {
                if (value instanceof Key state && before.status() == Status.NONE) {
                    redis.putApplicationKey(key.toString(), mapper.writeValueAsString(
                            Map.of("a", Long.toString(state.applicationId()), "k", state.keyId())));
                    return;
                }
                if (before.storeKey() == null) return;
                long ttl = PermissionCache.ENTRY_TTL_SECONDS;
                Instant until = expiry(value);
                if (until != null) ttl = Math.min(ttl, java.time.Duration.between(Instant.now(), until).toSeconds());
                if (ttl > 0) redis.store(before.storeKey(), mapper.writeValueAsString(value), ttl);
            } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) {
                // 缓存序列化失败不改变业务结果。
            }
        }
        @Override public void put(Object key, Object value) { put(lookup(key), key, value); }

        @Override public void evict(Object key) {
            long id = Long.parseLong(key.toString());
            if (name.equals(USER_PERMISSIONS)) redis.touchUser(id);
            else redis.touchApplication(id);
        }
        @Override public void clear() { redis.advanceEpoch(); }
    }
}
