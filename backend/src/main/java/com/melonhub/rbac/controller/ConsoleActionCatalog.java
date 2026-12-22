package com.melonhub.rbac.controller;

import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.Operation;
import com.melonhub.rbac.dto.AuthorizationContracts.Permission;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.RequiresFunction;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * The console catalog is a read-only view of the very same handler annotations checked on each request.
 * The catalog never grants access, and object scope and delegation checks still run in the handler.
 */
@Component
public class ConsoleActionCatalog {
    private final ObjectProvider<RequestMappingHandlerMapping> mappings;

    public ConsoleActionCatalog(@Qualifier("requestMappingHandlerMapping") ObjectProvider<RequestMappingHandlerMapping> mappings) {
        this.mappings = mappings;
    }

    List<Operation> operations(long app, List<Permission> permissions) {
        Map<String, Permission> nodes = permissions.stream().collect(Collectors.toMap(Permission::code, Function.identity()));
        Map<String, Operation> entries = new TreeMap<>();
        mappings.getObject().getHandlerMethods().forEach((mapping, handler) -> {
            Class<?> type = handler.getMethod().getDeclaringClass();
            if (type == AccountController.class || type == AdminRoleController.class) return;
            for (String route : mapping.getPatternValues()) {
                if (!route.startsWith("/api/admin/")) continue;
                RequiresFunction rule = handler.getMethodAnnotation(RequiresFunction.class);
                if (rule == null || rule.value().length == 0) throw new IllegalStateException("未声明控制台功能 " + route);
                List<Permission> required = Arrays.stream(rule.value()).map(AdminFunction::code).map(code -> {
                    Permission permission = nodes.get(code);
                    if (permission == null) throw new IllegalStateException("缺少控制台权限 " + code);
                    return permission;
                }).toList();
                for (var verb : mapping.getMethodsCondition().getMethods()) {
                    String key = verb.name() + ":" + route.substring("/api/admin/".length()).replace("/", ".")
                            .replace("{", "").replace("}", "");
                    String name = required.stream().map(Permission::name).collect(Collectors.joining(rule.all() ? " 且 " : " 或 "));
                    boolean enabled = rule.all() ? required.stream().allMatch(Permission::enabled)
                            : required.stream().anyMatch(Permission::enabled);
                    Operation item = new Operation(Integer.toUnsignedLong(key.hashCode()), app, key, name,
                            Method.valueOf(verb.name()), route, enabled, 0,
                            required.stream().map(Permission::id).collect(Collectors.toUnmodifiableSet()),
                            required.size() == 1 ? required.get(0).code() : null, rule.all());
                    if (entries.putIfAbsent(key, item) != null) throw new IllegalStateException("控制台操作编号重复 " + key);
                }
            }
        });
        return new ArrayList<>(entries.values());
    }
}
