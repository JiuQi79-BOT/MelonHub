package com.melonhub.rbac.service.structured.authorization;

import com.melonhub.rbac.dto.AuthorizationContracts.EffectivePermissions;
import com.melonhub.rbac.entity.ApplicationPermission;

import com.melonhub.rbac.service.structured.cache.StructuredReads;

import com.melonhub.rbac.dao.AuthorizationStore;
import com.melonhub.rbac.service.port.authorization.AuthorizationSubjects;
import com.melonhub.rbac.dto.ApiCatalogContracts.Change;
import com.melonhub.rbac.dto.ApiCatalogContracts.Decision;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportRow;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.Operation;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.entity.ApplicationApi;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.service.port.authorization.ApiCatalogUseCase;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.audit.AuditWriter;
import com.melonhub.rbac.service.port.webhook.AuthorizationEventSink;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "structured", matchIfMissing = true)
@Transactional(readOnly = true)
public class StructuredApiCatalogService implements ApiCatalogUseCase {
    private static final Pattern VARIABLE = Pattern.compile("\\{[A-Za-z_][A-Za-z0-9_]*}");
    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9_.~-]+");

    private final AuthorizationStore dao;
    private final AuthorizationSubjects subjects;
    private final AuthorizationUseCase authorization;
    private final AuditWriter rbac;
    private final StructuredReads cache;
    private final AuthorizationEventSink webhooks;

    public StructuredApiCatalogService(AuthorizationStore dao, AuthorizationSubjects subjects, AuthorizationUseCase authorization, AuditWriter rbac,
                             StructuredReads cache, AuthorizationEventSink webhooks) {
        this.dao = dao;
        this.subjects = subjects;
        this.authorization = authorization;
        this.rbac = rbac;
        this.cache = cache;
        this.webhooks = webhooks;
    }

    @Override
    public List<Operation> operations(long app) {
        return cache.operations(app, () -> {
            requireApplication(app);
            return dao.operations(app).stream().map(StructuredApiCatalogService::operation).toList();
        });
    }

    @Override
    @Transactional
    public Operation save(long app, Long id, OperationInput input, String actor) {
        if (authorization.isConsoleApplication(app)) {
            throw ApiException.conflict("控制台接口由菜单与按钮定义自动生成");
        }
        dao.lockConfiguration();
        requireApplication(app);
        String key = routeKey(input.route());
        ApplicationApi operation = id == null ? new ApplicationApi(app, input.code()) : requireOperation(app, id);
        if (!operation.code().equals(input.code())) throw ApiException.conflict("已登记 API 的标识不可修改");
        operation.configure(input.name(), input.method().name(), input.route(), key, input.enabled());
        if (input.authorityCode() != null) operation.setAuthorityCode(input.authorityCode());
        dao.save(operation, id == null);
        changed(app, actor, id == null ? "APPLICATION_API_CREATED" : "APPLICATION_API_UPDATED", input.code());
        return operation(operation);
    }

    @Override
    @Transactional
    public Operation mapping(long app, long id, Set<Long> permissions, String actor) {
        if (authorization.isConsoleApplication(app)) {
            throw ApiException.conflict("控制台接口由菜单与按钮定义自动生成");
        }
        dao.lockConfiguration();
        ApplicationApi operation = requireOperation(app, id);
        List<ApplicationPermission> available = dao.permissions(permissions);
        if (available.size() != permissions.size() || available.stream().anyMatch(permission -> permission.applicationId() != app)) {
            throw ApiException.bad("API 只能绑定本应用已登记的权限");
        }
        operation.replacePermissions(permissions);
        dao.save(operation, false);
        changed(app, actor, "APPLICATION_API_MAPPING_UPDATED", operation.code());
        return operation(operation);
    }

    @Override
    @Transactional
    public void delete(long app, long id, String actor) {
        if (authorization.isConsoleApplication(app)) {
            throw ApiException.conflict("控制台接口由菜单与按钮定义自动生成");
        }
        dao.lockConfiguration();
        ApplicationApi operation = requireOperation(app, id);
        if (!operation.permissionIds().isEmpty()) throw ApiException.conflict("请先解除 API 的权限映射");
        dao.delete(operation);
        changed(app, actor, "APPLICATION_API_DELETED", operation.code());
    }

    @Override
    public List<ImportRow> preview(long app, ImportInput input) {
        if (authorization.isConsoleApplication(app)) {
            throw ApiException.conflict("控制台接口由菜单与按钮定义自动生成");
        }
        requireApplication(app);
        return preview(input, byCode(app));
    }

    @Override
    @Transactional
    public List<ImportRow> apply(long app, ImportInput input, String actor) {
        if (authorization.isConsoleApplication(app)) {
            throw ApiException.conflict("控制台接口由菜单与按钮定义自动生成");
        }
        dao.lockConfiguration();
        requireApplication(app);
        Map<String, ApplicationApi> existing = byCode(app);
        List<ImportRow> changes = preview(input, existing);
        if (changes.stream().anyMatch(row -> row.change() == Change.CONFLICT)) {
            throw ApiException.conflict("导入存在冲突，请重新预览");
        }
        for (int index = 0; index < changes.size(); index++) {
            ImportRow change = changes.get(index);
            if (change.change() == Change.UNCHANGED) continue;
            OperationInput row = input.operations().get(index);
            ApplicationApi operation = existing.get(row.code());
            boolean create = operation == null;
            if (create) operation = new ApplicationApi(app, row.code());
            operation.configure(row.name(), row.method().name(), row.route(), routeKey(row.route()), row.enabled());
            if (row.authorityCode() != null) operation.setAuthorityCode(row.authorityCode());
            dao.save(operation, create);
        }
        if (changes.stream().anyMatch(row -> row.change() != Change.UNCHANGED)) {
            changed(app, actor, "APPLICATION_API_IMPORTED", "API 目录");
        }
        return changes;
    }

    @Override
    public Decision decide(long user, long app, String code) {
        ApplicationApi operation = dao.operation(app, code).orElse(null);
        if (operation == null || !operation.enabled() || operation.permissionIds().isEmpty()) return new Decision(code, false);
        EffectivePermissions effective = authorization.effectivePermissions(user, app);
        if (!effective.loginAllowed()) return new Decision(code, false);
        Set<Long> ids = operation.permissionIds();
        return new Decision(code, java.util.stream.Stream.concat(effective.direct().stream(), effective.inherited().stream())
                .anyMatch(permission -> ids.contains(permission.id())));
    }

    @Override
    public Decision decideAuthorityCode(long user, long app, String authorityCode) {
        List<ApplicationApi> operations = dao.operations(app).stream()
                .filter(operation -> authorityCode.equals(authority(operation))).toList();
        if (operations.isEmpty()) return new Decision(authorityCode, false);
        Set<Long> ids = effectiveIds(user, app);
        return new Decision(authorityCode, operations.stream().allMatch(operation -> allows(operation, ids)));
    }

    @Override
    public List<String> allowedAuthorityCodes(long user, long app) {
        Set<Long> ids = effectiveIds(user, app);
        if (ids.isEmpty()) return List.of();
        return dao.operations(app).stream().collect(Collectors.groupingBy(StructuredApiCatalogService::authority)).entrySet().stream()
                .filter(entry -> entry.getValue().stream().allMatch(operation -> allows(operation, ids)))
                .map(Map.Entry::getKey).sorted().toList();
    }

    private Set<Long> effectiveIds(long user, long app) {
        EffectivePermissions effective = authorization.effectivePermissions(user, app);
        if (!effective.loginAllowed()) return Set.of();
        return java.util.stream.Stream.concat(effective.direct().stream(), effective.inherited().stream())
                .map(value -> value.id()).collect(Collectors.toSet());
    }

    private static String authority(ApplicationApi operation) {
        return operation.authorityCode() == null ? operation.code() : operation.authorityCode();
    }

    private static boolean allows(ApplicationApi operation, Set<Long> ids) {
        return operation.enabled() && operation.permissionIds().stream().anyMatch(ids::contains);
    }

    private void changed(long app, String actor, String action, String target) {
        cache.touchApplication(app);
        webhooks.emit(app, "permission.updated", Map.of("applicationId", app));
        rbac.audit(actor, action, target, null, app);
    }

    private void requireApplication(long app) {
        if (!subjects.applicationExists(app)) throw ApiException.missing("应用不存在");
    }

    private ApplicationApi requireOperation(long app, long id) {
        return dao.operation(app, id).orElseThrow(() -> ApiException.missing("该应用下没有此 API"));
    }

    private Map<String, ApplicationApi> byCode(long app) {
        return dao.operations(app).stream().collect(Collectors.toMap(ApplicationApi::code, Function.identity()));
    }

    private static List<ImportRow> preview(ImportInput input, Map<String, ApplicationApi> existing) {
        Map<String, Long> codeCounts = input.operations().stream().collect(Collectors.groupingBy(OperationInput::code, Collectors.counting()));
        HashSet<String> inputRoutes = new HashSet<String>();
        return input.operations().stream().map(row -> {
            String key;
            try {
                key = routeKey(row.route());
            } catch (ApiException error) {
                return new ImportRow(row.code(), Change.CONFLICT, error.getMessage());
            }
            if (codeCounts.get(row.code()) > 1) return new ImportRow(row.code(), Change.CONFLICT, "API 标识重复");
            String method = row.method().name();
            if (!inputRoutes.add(method + " " + key) || existing.values().stream().anyMatch(operation ->
                    !operation.code().equals(row.code()) && operation.method().equals(method) && operation.routeKey().equals(key))) {
                return new ImportRow(row.code(), Change.CONFLICT, "同一方法和路由已登记");
            }
            ApplicationApi operation = existing.get(row.code());
            if (operation == null) return new ImportRow(row.code(), Change.CREATE, null);
            boolean unchanged = operation.name().equals(row.name()) && operation.method().equals(method)
                    && operation.route().equals(row.route()) && operation.enabled() == row.enabled()
                    && (row.authorityCode() == null || row.authorityCode().equals(operation.authorityCode()));
            return new ImportRow(row.code(), unchanged ? Change.UNCHANGED : Change.UPDATE, null);
        }).toList();
    }

    private static String routeKey(String route) {
        if (route.equals("/")) return route;
        if (!route.startsWith("/")) throw ApiException.bad("路由模板应以斜线开头");
        HashSet<String> parameters = new HashSet<String>();
        StringBuilder key = new StringBuilder();
        for (String segment : route.substring(1).split("/", -1)) {
            if (VARIABLE.matcher(segment).matches()) {
                if (!parameters.add(segment)) throw ApiException.bad("路由参数名重复");
                key.append("/{}");
            } else if (SEGMENT.matcher(segment).matches() && !segment.equals(".") && !segment.equals("..")) {
                key.append('/').append(segment);
            } else {
                throw ApiException.bad("路由模板包含无效片段");
            }
        }
        return key.toString();
    }

    private static Operation operation(ApplicationApi entity) {
        return new Operation(entity.id(), entity.applicationId(), entity.code(), entity.name(), Method.valueOf(entity.method()),
                entity.route(), entity.enabled(), entity.version(), entity.permissionIds(), entity.authorityCode());
    }
}
