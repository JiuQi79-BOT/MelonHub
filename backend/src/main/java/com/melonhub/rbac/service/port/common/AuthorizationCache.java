package com.melonhub.rbac.service.port.common;

/** 授权缓存的代标记协议。 */
public interface AuthorizationCache {
    public enum Status { HIT, MISS, NONE, BYPASS }
    /** HIT: meta + payload; MISS: meta + storeKey (null while busy); NONE: unknown id; BYPASS: cache unusable. */
    public record Lookup(Status status, String meta, String payload, String storeKey) {
        public static final Lookup BYPASS_LOOKUP = new Lookup(Status.BYPASS, null, null, null);
        public static final Lookup NONE_LOOKUP = new Lookup(Status.NONE, null, null, null);
    }

    long ENTRY_TTL_SECONDS = 60;
    Lookup globalPermissions(long user, long application);
    void store(String key, String value, long ttlSeconds);
    void touchUser(long user);
    void touchApplication(long application);
}
