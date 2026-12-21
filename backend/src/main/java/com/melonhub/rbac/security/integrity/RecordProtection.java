package com.melonhub.rbac.security.integrity;

import com.melonhub.infrastructure.security.crypto.FieldCipher;
import com.melonhub.infrastructure.security.integrity.RecordSigner;
import com.melonhub.rbac.service.port.error.ApiException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** 共享的密码学边界。版本来自配置，签名串包含版本，拒绝缺失签名和未知密钥。 */
@Component
public final class RecordProtection {
    private final Map<Integer, FieldCipher> ciphers = new HashMap<>();
    private final Map<Integer, RecordSigner> signers = new HashMap<>();
    private final int version;

    public RecordProtection(FieldCipher cipher, RecordSigner signer,
            @Value("${melonhub.security.key-version:1}") int version,
            @Value("${melonhub.security.previous-version:0}") int previous,
            @Value("${melonhub.security.previous-aes-key:}") String oldCipher,
            @Value("${melonhub.security.previous-hmac-key:}") String oldSigner) {
        if (version < 1 || previous < 0 || previous >= version) throw new IllegalArgumentException("密钥版本配置无效");
        this.version = version;
        ciphers.put(version, cipher);
        signers.put(version, signer);
        if (previous != 0) {
            ciphers.put(previous, new FieldCipher(oldCipher));
            signers.put(previous, new RecordSigner(oldSigner));
        }
    }

    public int version() { return version; }

    public String encrypt(String text) {
        return text == null ? null : "enc:" + version + ":" + ciphers.get(version).encrypt(text);
    }

    public String decrypt(String text) {
        if (text == null) return null;
        try {
            String[] parts = text.split(":", 3);
            if (parts.length == 3 && parts[0].equals("enc")) {
                FieldCipher cipher = ciphers.get(Integer.valueOf(parts[1]));
                if (cipher != null) return cipher.decrypt(parts[2]);
            }
        } catch (IllegalArgumentException invalid) {
            throw violation();
        }
        throw violation();
    }

    public String index(String name) {
        return signers.get(version).sign("exact-name", 0, version, Map.of("value", name.strip()));
    }

    public String sign(String type, long id, Object... values) {
        return version + ":" + signers.get(version).sign(type, id, version, fields(values));
    }

    public void verify(String signature, String type, long id, Object... values) {
        if (signature != null) {
            String[] parts = signature.split(":", 2);
            try {
                int key = Integer.parseInt(parts[0]);
                RecordSigner signer = signers.get(key);
                if (parts.length == 2 && signer != null && signer.verify(type, id, key, fields(values), parts[1])) return;
            } catch (NumberFormatException invalid) {
                throw violation();
            }
        }
        throw violation();
    }

    private static Map<String, Object> fields(Object[] values) {
        Map<String, Object> result = new TreeMap<>();
        for (int i = 0; i < values.length; i++) {
            Object v = values[i];
            result.put(Integer.toString(i), v instanceof Instant instant ? instant.truncatedTo(ChronoUnit.MICROS) : v);
        }
        return result;
    }

    public static ApiException violation() {
        org.slf4j.LoggerFactory.getLogger(RecordProtection.class).warn("INTEGRITY_VIOLATION requestId={}",
                org.slf4j.MDC.get("requestId"));
        return new ApiException(HttpStatus.CONFLICT, "INTEGRITY_VIOLATION", "数据完整性校验失败");
    }
}
