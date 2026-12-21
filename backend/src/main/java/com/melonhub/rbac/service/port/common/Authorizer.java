package com.melonhub.rbac.service.port.common;

import com.melonhub.rbac.service.port.error.ApiException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

/** MVC 与 WebFlux 共用的路径、请求标识和 Bearer 入口规则。 */
public final class Authorizer {
    private static final Pattern PATH = Pattern.compile("/|(/[A-Za-z0-9_@-][A-Za-z0-9._@-]*)+");
    private static final Pattern REQUEST = Pattern.compile("[A-Za-z0-9._-]{8,64}");
    private Authorizer() {}
    public static void path(String path) {
        if (path == null || !PATH.matcher(path).matches())
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PATH", "请求路径格式不正确");
    }
    public static String requestId(String supplied) {
        return supplied != null && REQUEST.matcher(supplied).matches() ? supplied : UUID.randomUUID().toString();
    }
    public static String token(String header) {
        if (header == null || !header.startsWith("Bearer ") || header.length() <= 7) throw ApiException.unauthorized();
        return header.substring(7).trim();
    }
}
