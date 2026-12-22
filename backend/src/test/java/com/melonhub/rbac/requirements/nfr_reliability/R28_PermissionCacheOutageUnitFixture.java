package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;

import java.time.Duration;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;

/** 对应需求：R28（见 doc/requirements.md）。 */
abstract class R28_PermissionCacheOutageUnitFixture {
    protected static final RedisStandaloneConfiguration UNREACHABLE_REDIS = new RedisStandaloneConfiguration("127.0.0.1", 1);
    protected static final Duration COMMAND_TIMEOUT = Duration.ofMillis(200);
    protected static final String OUTAGE_PREFIX = "outage-test:", DISABLED_PREFIX = "disabled-test:";
    protected static final String MISSING_KEY = "missing";
    protected static final long USER = 1, APPLICATION = 2;

}
