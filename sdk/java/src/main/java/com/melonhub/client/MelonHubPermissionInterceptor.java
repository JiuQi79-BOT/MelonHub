package com.melonhub.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** MVC 业务接口的权限检查只使用统一身份令牌与服务端配置的应用编码。 */
public class MelonHubPermissionInterceptor implements HandlerInterceptor {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final MelonHubAuthorizer authorizer;

    public MelonHubPermissionInterceptor(MelonHubAuthorizer authorizer) {
        this.authorizer = authorizer;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        RequirePermission required = findAnnotation(handler);
        if (required == null) return true;
        String header = request.getHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7) ||
                header.length() <= 7 || header.substring(7).chars().anyMatch(Character::isWhitespace)) {
            writeError(response, 401, "UNAUTHORIZED", "请提供访问令牌");
            return false;
        }
        if (!authorizer.hasPermission(header.substring(7), required.value())) {
            writeError(response, 403, "FORBIDDEN", "当前操作未获授权");
            return false;
        }
        return true;
    }

    private static RequirePermission findAnnotation(Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return null;
        }
        RequirePermission onMethod = method.getMethodAnnotation(RequirePermission.class);
        return onMethod != null ? onMethod
                : AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), RequirePermission.class);
    }

    private static void writeError(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // 消息里可能带请求头原文，交给 Jackson 转义，避免拼出被篡改结构的 JSON
        Map<String, String> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        response.getOutputStream().write(JSON.writeValueAsBytes(body));
    }
}
