package com.melonhub.rbac.service.common.cache;

/** 统一缓存名称，供手写缓存协议和 Spring Cache 适配层共同使用。 */
public final class MelonHubCacheNames {
    public static final String APPLICATIONS = "applications";
    public static final String API_KEYS = "apiKeys";
    public static final String PERMISSION_TREE = "permissionTree";
    public static final String ROLE_PERMISSIONS = "rolePermissions";
    public static final String USER_PERMISSIONS = "userPermissions";
    public static final String API_CATALOG = "apiCatalog";

    private MelonHubCacheNames() {
    }
}
