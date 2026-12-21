package com.melonhub.rbac.service.port.audit;

import java.util.Map;

/**
 * 审计日志 SHA-256 哈希链封存、前缀保留期清理与链路完整性校验用例端口。
 */
public interface AuditSealUseCase {
    int PURGE_BATCH = 5000;

    void scheduledSeal();

    int sealNow();

    int purge(int days);

    Map<String, Object> verify(Long fromSeq, int limit);

    /** verify 的类型化入口，旧客户端沿用原签名。 */
    record AuditSealCommand(Long fromSeq, int limit) {}
    record AuditSealResult(Map<String, Object> value) {}

    default AuditSealResult execute(AuditSealCommand command) {
        return new AuditSealResult(verify(command.fromSeq(), command.limit()));
    }
}
