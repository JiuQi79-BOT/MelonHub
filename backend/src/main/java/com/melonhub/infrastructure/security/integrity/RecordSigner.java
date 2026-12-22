package com.melonhub.infrastructure.security.integrity;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** 使用 HMAC-SHA256 对持久化记录的稳定字段和版本进行完整性签名。 */
public final class RecordSigner {
    private final SecretKeySpec key;

    public RecordSigner(String rawKey) {
        byte[] bytes = rawKey.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalArgumentException("HMAC 密钥至少需要 32 字节");
        this.key = new SecretKeySpec(bytes, "HmacSHA256");
    }

    /** 生成记录签名。字段按键排序，避免 Map 实现差异影响结果。 */
    public String sign(String recordType, long recordId, int version, Map<String, Object> fields) {
        return HexFormat.of().formatHex(mac(canonical(recordType, recordId, version, fields)));
    }

    /** 校验记录签名。任何字段、版本或记录类型变化都会导致失败。 */
    public boolean verify(String recordType, long recordId, int version, Map<String, Object> fields, String signature) {
        if (signature == null || signature.isBlank()) return false;
        return java.security.MessageDigest.isEqual(mac(canonical(recordType, recordId, version, fields)),
                decode(signature));
    }

    private byte[] mac(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("记录签名失败", e);
        }
    }

    private static String canonical(String type, long id, int version, Map<String, Object> fields) {
        return type + "|" + id + "|" + version + "|" + canonicalValue(new TreeMap<>(fields));
    }

    private static String canonicalValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            TreeMap<String, Object> ordered = new TreeMap<>();
            map.forEach((key, item) -> ordered.put(String.valueOf(key), item));
            return ordered.entrySet().stream().map(entry -> escape(entry.getKey()) + "=" + canonicalValue(entry.getValue()))
                    .collect(java.util.stream.Collectors.joining("&", "{", "}"));
        }
        if (value instanceof Iterable<?> items) {
            return java.util.stream.StreamSupport.stream(items.spliterator(), false)
                    .map(RecordSigner::canonicalValue).collect(java.util.stream.Collectors.joining(",", "[", "]"));
        }
        if (value == null) return "N";
        String text = String.valueOf(value);
        return (value instanceof Number ? "D" : value instanceof Boolean ? "B" : "S")
                + text.length() + ":" + text;
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("|", "\\|").replace("&", "\\&").replace("=", "\\=");
    }

    private static byte[] decode(String signature) {
        try {
            return HexFormat.of().parseHex(signature);
        } catch (IllegalArgumentException e) {
            return new byte[0];
        }
    }
}
