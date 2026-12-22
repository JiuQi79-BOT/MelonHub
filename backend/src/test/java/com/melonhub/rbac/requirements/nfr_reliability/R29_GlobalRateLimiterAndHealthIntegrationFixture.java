package com.melonhub.rbac.requirements.nfr_reliability;

import com.melonhub.rbac.requirements.support.GovernanceIntegrationSupport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

/** 对应需求：R29（见 doc/requirements.md）。 */
abstract class R29_GlobalRateLimiterAndHealthIntegrationFixture extends GovernanceIntegrationSupport {

    protected static final String BUCKET = "test", OTHER = "other", PREFIX = "test:cross-instance:";
    protected static final int LIMIT = 2, SECONDS = 3600, RANDOM_LENGTH = 12;
    protected static final String HEALTH = "/api/health";
    @Autowired StringRedisTemplate redis;

}
