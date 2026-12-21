package com.melonhub.rbac.config;

import com.melonhub.rbac.identity.IdentityTokenService;
import com.melonhub.infrastructure.security.crypto.FieldCipher;
import com.melonhub.infrastructure.security.integrity.RecordSigner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 统一身份认证的密码和 JWT 配置。
 */
@Configuration(proxyBeanMethods = false)
public class IdentityConfiguration {

    /**
     * 注册统一身份密码编码器。
     *
     * @return BCrypt 编码器
     */
    @Bean
    public PasswordEncoder identityPasswordEncoder(
            @Value("${melonhub.security.bcrypt-strength:10}") int strength) {
        if (strength < 4 || strength > 31) {
            throw new IllegalArgumentException("BCrypt strength 必须在 4 到 31 之间");
        }
        return new BCryptPasswordEncoder(strength);
    }

    /**
     * 注册 JWT 令牌服务。
     *
     * @param secret HMAC 密钥
     * @param issuer 签发者
     * @param expiresInSeconds 有效期
     * @return JWT 服务
     */
    @Bean
    public IdentityTokenService identityTokenService(
            @Value("${melonhub.identity.jwt-secret}") String secret,
            @Value("${melonhub.identity.issuer:https://identity.example.edu}") String issuer,
            @Value("${melonhub.identity.expires-seconds:7200}") long expiresInSeconds
    ) {
        return new IdentityTokenService(secret, issuer, expiresInSeconds);
    }

    /** 注册 AES-GCM 字段加密器。 */
    @Bean
    public FieldCipher fieldCipher(@Value("${melonhub.security.aes-key}") String key) {
        return new FieldCipher(key);
    }

    /** 注册 HMAC-SHA256 记录签名器。 */
    @Bean
    public RecordSigner recordSigner(@Value("${melonhub.security.hmac-key}") String key) {
        return new RecordSigner(key);
    }
}
