package com.melonhub.rbac.service.fullpower.application.common;

import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.exception.ApiErrors;
import com.melonhub.rbac.service.fullpower.domain.value.DomainException;
import com.melonhub.rbac.service.fullpower.domain.value.DomainVisibility;
import java.util.function.Supplier;

/**
 * DDD 应用层边界辅助：在应用服务出口将纯领域异常 {@link DomainException} 统一映射为 {@link com.melonhub.rbac.service.port.error.ApiException}，
 * 并将接口层 {@link Visibility} 转换为领域值对象 {@link DomainVisibility}。
 */
public final class FullPowerBoundary {
    private FullPowerBoundary() {}

    public static <T> T execute(Supplier<T> action) {
        try {
            return action.get();
        } catch (DomainException e) {
            throw ApiErrors.toApiException(e);
        }
    }

    public static void run(Runnable action) {
        try {
            action.run();
        } catch (DomainException e) {
            throw ApiErrors.toApiException(e);
        }
    }

    public static DomainVisibility toDomainVisibility(Visibility visibility) {
        return visibility == null ? DomainVisibility.ALL : new DomainVisibility(visibility.applications(), visibility.departments());
    }
}
