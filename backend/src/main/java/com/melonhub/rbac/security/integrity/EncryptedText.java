package com.melonhub.rbac.security.integrity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** JPA 属性与查询投影统一经过 AES-GCM。 */
@Converter
@lombok.RequiredArgsConstructor
public class EncryptedText implements AttributeConverter<String, String> {
    private final RecordProtection security;
    public String convertToDatabaseColumn(String text) { return security.encrypt(text); }
    public String convertToEntityAttribute(String stored) { return security.decrypt(stored); }
}
