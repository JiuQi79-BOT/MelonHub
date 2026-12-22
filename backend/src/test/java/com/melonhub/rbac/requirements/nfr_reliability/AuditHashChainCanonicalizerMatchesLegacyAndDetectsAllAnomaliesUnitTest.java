package com.melonhub.rbac.requirements.nfr_reliability;

import com.melonhub.rbac.service.ddd.domain.model.AuditHashChainAggregate.AuditEventData;
import com.melonhub.rbac.service.ddd.domain.model.AuditHashChainAggregate.SealMetadata;
import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.dao.AuditDao;
import com.melonhub.rbac.service.ddd.domain.model.AuditHashChainAggregate;
import com.melonhub.rbac.service.ddd.domain.value.AuditCanonicalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class AuditHashChainCanonicalizerMatchesLegacyAndDetectsAllAnomaliesUnitTest extends DddDomainAndDualStrategyParityUnitFixture {
    @Test
    @DisplayName("DDD-01 审计链哈希规范化（v1/v2）与既有 AuditDao.chainHash 逐字节一致，且可检测断链、篡改与尾缺")
    void auditHashChainCanonicalizerMatchesLegacyAndDetectsAllAnomalies() {
        LinkedHashMap<String, Object> row = new LinkedHashMap<String, Object>();
        row.put("id", 42L);
        row.put("actor", "admin");
        row.put("action", "ROLE_UPDATED");
        row.put("target", "ops|role");
        row.put("department_id", 3L);
        row.put("application_id", null);
        row.put("detail", "detail:value");
        row.put("source_ip", "127.0.0.1");
        row.put("ts", 1732440000L);

        String v1Legacy = AuditDao.chainHash(AuditDao.GENESIS, 1L, row, 5L);
        String v1Ddd = AuditCanonicalizer.chainHash(AuditCanonicalizer.GENESIS, 1L, 5L,
                42L, "admin", "ROLE_UPDATED", "ops|role", 3L, null, "detail:value", "127.0.0.1", 1732440000L);
        assertThat(v1Ddd).isEqualTo(v1Legacy);

        String v2Legacy = AuditDao.chainHash(v1Legacy, 5L, row, 5L);
        String v2Ddd = AuditCanonicalizer.chainHash(v1Ddd, 5L, 5L,
                42L, "admin", "ROLE_UPDATED", "ops|role", 3L, null, "detail:value", "127.0.0.1", 1732440000L);
        assertThat(v2Ddd).isEqualTo(v2Legacy);

        SealMetadata seal = new AuditHashChainAggregate.SealMetadata(42L, 1L, v1Ddd, 0L, AuditCanonicalizer.GENESIS, 5L, Long.MAX_VALUE);
        AuditHashChainAggregate aggregate = new AuditHashChainAggregate(seal);
        AuditEventData goodEvent = new AuditHashChainAggregate.AuditEventData(
                42L, "admin", "ROLE_UPDATED", "ops|role", 3L, null, "detail:value", "127.0.0.1", 1732440000L,
                1L, AuditCanonicalizer.GENESIS, v1Ddd, null, null, null, null);
        assertThat(aggregate.verifySegment(List.of(goodEvent), null, 100, Map.of()))
                .containsEntry("ok", true).containsEntry("problem", null).containsEntry("complete", true);

        AuditEventData modified = new AuditHashChainAggregate.AuditEventData(
                42L, "attacker", "ROLE_UPDATED", "ops|role", 3L, null, "detail:value", "127.0.0.1", 1732440000L,
                1L, AuditCanonicalizer.GENESIS, v1Ddd, null, null, null, null);
        assertThat(aggregate.verifySegment(List.of(modified), null, 100, Map.of()))
                .containsEntry("ok", false).containsEntry("problem", "MODIFIED");

        AuditEventData brokenLink = new AuditHashChainAggregate.AuditEventData(
                42L, "admin", "ROLE_UPDATED", "ops|role", 3L, null, "detail:value", "127.0.0.1", 1732440000L,
                1L, "f".repeat(64), v1Ddd, null, null, null, null);
        assertThat(aggregate.verifySegment(List.of(brokenLink), null, 100, Map.of()))
                .containsEntry("ok", false).containsEntry("problem", "LINK_BROKEN");

        assertThat(aggregate.verifySegment(List.of(), null, 100, Map.of()))
                .containsEntry("ok", false).containsEntry("problem", "TAIL_MISSING");
    }
}
