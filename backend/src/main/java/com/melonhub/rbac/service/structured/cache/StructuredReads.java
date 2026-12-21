package com.melonhub.rbac.service.structured.cache;

import static com.melonhub.rbac.service.common.cache.MelonHubCacheNames.*;
import com.melonhub.rbac.service.port.common.ReadModels.*;
import com.melonhub.rbac.dto.AuthorizationContracts.Permission;
import com.melonhub.rbac.dto.ApiCatalogContracts.Operation;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;

/** 单独的 Spring 代理入口，固定在加载前读取缓存代标记。 */
@org.springframework.stereotype.Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredReads {
    @Cacheable(cacheNames = USER_PERMISSIONS, key = "#p0 + ':' + #p1", sync = true)
    public Snapshot user(long user, long app, Supplier<Snapshot> load) { return load.get(); }

    @Cacheable(cacheNames = API_KEYS, key = "#p0", sync = true)
    public Key key(String hash, Supplier<Key> load) { return load.get(); }

    @Cacheable(cacheNames = APPLICATIONS, key = "#p0", sync = true)
    public boolean enabled(long app, Supplier<Boolean> load) { return load.get(); }

    @Cacheable(cacheNames = PERMISSION_TREE, key = "#p0", sync = true)
    public List<Permission> tree(long app, Supplier<List<Permission>> load) { return load.get(); }

    @Cacheable(cacheNames = ROLE_PERMISSIONS, key = "#p0 + ':' + #p1", sync = true)
    public Set<Long> role(long role, long app, Supplier<Set<Long>> load) { return load.get(); }

    @Cacheable(cacheNames = API_CATALOG, key = "#p0", sync = true)
    public List<Operation> operations(long app, Supplier<List<Operation>> load) { return load.get(); }

    @CacheEvict(cacheNames = USER_PERMISSIONS, key = "#p0")
    public void touchUser(long user) { }

    @CacheEvict(cacheNames = APPLICATIONS, key = "#p0")
    public void touchApplication(long app) { }
}
