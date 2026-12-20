package com.melonhub.rbac.config;

import com.melonhub.rbac.security.AdminFunctionGuard;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.HandlerInterceptor;

@Configuration(proxyBeanMethods = false)
public class WebConfiguration implements WebMvcConfigurer {
    private final AdminFunctionGuard functions;
    private final String allowedOrigins;

    /**
     * 创建 Web 配置。
     *
     * @param functions 管理员功能拦截器
     * @param allowedOrigins 允许的跨域来源，逗号分隔
     */
    public WebConfiguration(AdminFunctionGuard functions,
                            @Value("${melonhub.cors.allowed-origins:*}") String allowedOrigins) {
        this.functions = functions;
        this.allowedOrigins = allowedOrigins;
    }

    /**
     * 注册管理员功能拦截器。
     *
     * @param registry 拦截器注册表
     */
    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(functions).addPathPatterns("/api/admin", "/api/admin/**");
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public boolean preHandle(jakarta.servlet.http.HttpServletRequest request,
                                                jakarta.servlet.http.HttpServletResponse response, Object handler) {
                response.setHeader("Deprecation", "true");
                response.setHeader("Sunset", "2027-06-30T00:00:00Z");
                response.setHeader("Link", "</auth>; rel=\"successor-version\"");
                return true;
            }
        }).addPathPatterns("/api/v1", "/api/v1/**");
    }

    /**
     * 注册课程系统前端所需的跨域策略。
     *
     * @param registry CORS 注册表
     */
    @Override public void addCorsMappings(CorsRegistry registry) {
        String[] origins = allowedOrigins.isBlank() ? new String[]{"*"} : allowedOrigins.split(",");
        registry.addMapping("/**")
                .allowedOriginPatterns(origins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("X-Request-Id", "Retry-After", "Deprecation", "Sunset", "Link")
                .maxAge(3600);
    }
}
