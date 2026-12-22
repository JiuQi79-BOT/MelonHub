package com.melonhub.rbac.service.structured.constraint;

import com.melonhub.rbac.service.port.constraint.*;
import com.melonhub.rbac.service.port.audit.AuditWriter;
import com.melonhub.rbac.service.port.error.ApiException;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.function.Function;

/** 规则维护和快照选择与校验器解耦。 */
@org.springframework.stereotype.Service
@lombok.RequiredArgsConstructor
@Transactional(readOnly = true)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredConstraintService implements ConstraintUseCase {
    private final ConstraintRepository repository;
    private final List<ConstraintChecker> checkers;
    private final org.springframework.beans.factory.ObjectProvider<AuditWriter> audit;

    @Override public List<ConstraintDefinition> list() { return repository.all(); }

    @Override @Transactional
    public ConstraintDefinition save(Long id, ConstraintCommand command, String actor) {
        repository.lock();
        Map<String, Object> params = command.params();
        if (params.values().stream().anyMatch(Objects::isNull) || !"GLOBAL".equals(params.getOrDefault("kind", "GLOBAL")) || params.containsKey("departmentId"))
            throw ApiException.bad("约束范围或参数无效");
        for (String key : List.of("applicationId", "userId", "roleId")) {
            if (params.containsKey(key) && (!(params.get(key) instanceof Integer || params.get(key) instanceof Long)
                    || ((Number) params.get(key)).longValue() <= 0)) throw ApiException.bad("标识必须是正整数");
        }
        ConstraintDefinition rule = new ConstraintDefinition(id == null ? 0 : id, command.scope(), command.type(), params, command.enabled());
        List<ConstraintChecker> matches = checkers.stream().filter(c -> c.supports(rule.type())).toList();
        if (matches.size() != 1 || !matches.get(0).accepts(rule)) throw ApiException.bad("约束类型或参数无效");
        ConstraintDefinition saved = repository.save(rule);
        audit.getObject().audit(actor, "RBAC_CONSTRAINT_SAVED", String.valueOf(saved.id()), null, null);
        return saved;
    }

    @Override @Transactional
    public ConstraintDefinition enable(long id, boolean enabled, String actor) {
        repository.lock();
        ConstraintDefinition row = list().stream().filter(c -> c.id() == id).findFirst()
                .orElseThrow(() -> ApiException.missing("约束不存在"));
        return save(id, new ConstraintCommand(row.scope(), row.type(), new HashMap<>(row.params()), enabled), actor);
    }

    @Override @Transactional
    public void delete(long id, String actor) {
        repository.lock();
        repository.delete(id);
        audit.getObject().audit(actor, "RBAC_CONSTRAINT_DELETED", String.valueOf(id), null, null);
    }

    @Override
    public ConstraintResult status(Long userId, Long roleId, Long applicationId) {
        if (userId != null && roleId != null) throw ApiException.bad("请指定一类主体");
        if (userId == null && roleId == null) {
            if (applicationId == null) throw ApiException.bad("请选择主体或应用");
            return applicationStatus(applicationId);
        }
        long user = userId == null ? 0 : userId;
        long role = roleId == null ? 0 : roleId;
        ConstraintGraph graph = new ConstraintGraph(repository.roleLinks());
        ConstraintContext state = new ConstraintContext(user, role,
                user == 0 ? Set.of() : graph.ancestors(repository.roles(user)),
                role == 0 ? Set.of() : graph.permissions(role), applicationId == null ? 0 : applicationId, "status");
        return evaluate(user == 0 ? ConstraintScope.ROLE_PERMISSION : ConstraintScope.USER_ROLE, state, graph);
    }

    @Override
    public void validate(ConstraintScope scope, ConstraintContext context) {
        ConstraintGraph graph = new ConstraintGraph(repository.roleLinks());
        ConstraintContext state = scope == ConstraintScope.USER_ROLE
                ? new ConstraintContext(context.userId(), context.roleId(), graph.ancestors(context.roleIds()),
                        context.permissionIds(), context.applicationId(), context.operation()) : context;
        List<ConstraintViolation> errors = evaluate(scope, state, graph).violations();
        if (!errors.isEmpty()) throw new ConstraintConflict(errors);
    }

    @Override
    public void validateRoleChange(long roleId, Set<Long> parents, Set<Long> permissions) {
        List<ConstraintDefinition> enabled = list().stream().filter(ConstraintDefinition::enabled).toList();
        if (enabled.isEmpty()) return;
        Map<Long, ConstraintRepository.Links> links = new HashMap<>(repository.roleLinks());
        links.put(roleId, new ConstraintRepository.Links(parents, permissions));
        ConstraintGraph graph = new ConstraintGraph(links);
        Set<Long> changed = graph.descendants(Set.of(roleId));
        Map<Long, ConstraintViolation> failures = new TreeMap<>();
        if (enabled.stream().anyMatch(rule -> rule.scope() == ConstraintScope.ROLE_PERMISSION)) {
            for (long id : changed) {
                ConstraintContext next = new ConstraintContext(0, id, Set.of(), graph.permissions(id), 0, "role.permissions");
                evaluate(ConstraintScope.ROLE_PERMISSION, next, graph).violations()
                        .forEach(v -> failures.putIfAbsent(v.constraintId(), v));
            }
        }
        if (roleId != 0 && enabled.stream().anyMatch(rule -> rule.scope() == ConstraintScope.USER_ROLE)) {
            repository.holders(changed).forEach((user, ids) -> {
                ConstraintContext next = new ConstraintContext(user, roleId, graph.ancestors(ids), Set.of(), 0, "role.parents");
                evaluate(ConstraintScope.USER_ROLE, next, graph).violations()
                        .forEach(v -> failures.putIfAbsent(v.constraintId(), v));
            });
        }
        if (!failures.isEmpty()) throw new ConstraintConflict(List.copyOf(failures.values()));
    }

    private long app(ConstraintDefinition rule) {
        return ((Number) rule.params().getOrDefault("applicationId", 0)).longValue();
    }

    private ConstraintResult evaluate(ConstraintScope scope, ConstraintContext state, ConstraintGraph graph) {
        String key = scope == ConstraintScope.USER_ROLE ? "userId" : "roleId";
        long subject = scope == ConstraintScope.USER_ROLE ? state.userId() : state.roleId();
        java.util.function.Predicate<ConstraintDefinition> applies = d -> d.enabled() && d.scope() == scope
                && ((Number) d.params().getOrDefault(key, subject)).longValue() == subject
                && (!state.operation().equals("status") || state.applicationId() == 0
                    || app(d) == 0 || app(d) == state.applicationId());
        Function<ConstraintDefinition, ConstraintContext> projected = d -> {
            if (app(d) == 0) return state;
            return graph.project(scope, state, app(d), repository.applicationPermissions(app(d)));
        };
        List<ConstraintDefinition> rules = repository.all().stream().filter(applies).toList();
        return new ConstraintResult(rules, checkConstraints(rules, projected));
    }

    private List<ConstraintViolation> checkConstraints(List<ConstraintDefinition> rules,
            Function<ConstraintDefinition, ConstraintContext> projected) {
        List<ConstraintViolation> violations = new ArrayList<>();
        for (ConstraintDefinition rule : rules) {
            ConstraintChecker checker = checkers.stream().filter(c -> c.supports(rule.type())).findFirst().orElse(null);
            if (checker == null || !checker.accepts(rule)) {
                violations.add(new ConstraintViolation(rule.id(), "CONSTRAINT_INVALID", "约束未注册或参数无效"));
                continue;
            }
            checker.validate(rule, projected.apply(rule)).ifPresent(violations::add);
        }
        return violations;
    }

    /** 每条生效规则按主体集合检查一次。仅返回数量，避免泄露关联主体的信息。 */
    private ConstraintResult applicationStatus(long applicationId) {
        List<ConstraintDefinition> rules = list().stream().filter(ConstraintDefinition::enabled)
                .filter(d -> app(d) == 0 || app(d) == applicationId).toList();
        if (rules.isEmpty()) return new ConstraintResult(rules, List.of());
        ConstraintGraph graph = new ConstraintGraph(repository.roleLinks());
        Set<Long> allowed = repository.applicationPermissions(applicationId);
        Set<Long> affected = graph.rolesInApplication(allowed);
        List<ConstraintRepository.Sample> samples = new ArrayList<>();
        for (long id : affected) {
            ConstraintContext all = new ConstraintContext(0, id, Set.of(), graph.permissions(id), applicationId, "status");
            samples.add(new ConstraintRepository.Sample(ConstraintScope.ROLE_PERMISSION, all,
                    graph.project(ConstraintScope.ROLE_PERMISSION, all, applicationId, allowed)));
        }
        repository.holders(affected).forEach((id, ids) -> {
            ConstraintContext all = new ConstraintContext(id, 0, graph.ancestors(ids), Set.of(), applicationId, "status");
            samples.add(new ConstraintRepository.Sample(ConstraintScope.USER_ROLE, all,
                    graph.project(ConstraintScope.USER_ROLE, all, applicationId, allowed)));
        });
        List<ConstraintViolation> errors = new ArrayList<>();
        for (ConstraintDefinition rule : rules) {
            ConstraintChecker checker = checkers.stream().filter(c -> c.supports(rule.type())).findFirst().orElse(null);
            if (checker == null || !checker.accepts(rule)) {
                errors.add(new ConstraintViolation(rule.id(),"CONSTRAINT_INVALID","约束未注册或参数无效"));
                continue;
            }
            boolean user = rule.scope() == ConstraintScope.USER_ROLE;
            long target = ((Number)rule.params().getOrDefault(user ? "userId" : "roleId", 0)).longValue();
            List<ConstraintViolation> matches = samples.stream()
                    .filter(s -> s.scope() == rule.scope())
                    .map(s -> app(rule) == 0 ? s.complete() : s.inApplication())
                    .filter(c -> target == 0 || target == (user ? c.userId() : c.roleId()))
                    .map(c -> checker.validate(rule,c)).flatMap(Optional::stream).toList();
            if (!matches.isEmpty()) errors.add(new ConstraintViolation(rule.id(), matches.get(0).code(),
                    matches.size() + " 组关系不满足要求，" + matches.get(0).message()));
        }
        return new ConstraintResult(rules, errors);
    }
}
