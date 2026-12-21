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
        if (params.values().stream().anyMatch(Objects::isNull) || !Set.of("GLOBAL", "DOMAIN").contains(params.getOrDefault("kind", "GLOBAL")))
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
        ConstraintContext state = new ConstraintContext(user, role,
                user == 0 ? Set.of() : repository.roles(user, 0, 0),
                role == 0 ? Set.of() : repository.permissions(role), applicationId == null ? 0 : applicationId, "status");
        return evaluate(user == 0 ? ConstraintScope.ROLE_PERMISSION : ConstraintScope.USER_ROLE, state);
    }

    @Override
    public void validate(ConstraintScope scope, ConstraintContext context) {
        List<ConstraintViolation> errors = evaluate(scope, context).violations();
        if (!errors.isEmpty()) throw new ConstraintConflict(errors);
    }

    @Override
    public void domainRoles(long user, long department, long application, Collection<Long> add, Collection<Long> remove) {
        Set<Long> roles = new HashSet<>(repository.roles(user, department, application));
        roles.removeAll(remove);
        roles.addAll(add);
        validate(ConstraintScope.USER_ROLE, new ConstraintContext(user, 0, roles, Set.of(), application, "domain"));
    }

    private long app(ConstraintDefinition rule) {
        return ((Number) rule.params().getOrDefault("applicationId", 0)).longValue();
    }

    private ConstraintResult evaluate(ConstraintScope scope, ConstraintContext state) {
        boolean domain = state.operation().equals("domain");
        String key = scope == ConstraintScope.USER_ROLE ? "userId" : "roleId";
        long subject = scope == ConstraintScope.USER_ROLE ? state.userId() : state.roleId();
        java.util.function.Predicate<ConstraintDefinition> applies = d -> d.enabled() && d.scope() == scope
                && domain == "DOMAIN".equals(d.params().get("kind"))
                && ((Number) d.params().getOrDefault(key, subject)).longValue() == subject
                && (!(domain || state.operation().equals("status")) || state.applicationId() == 0
                    || app(d) == 0 || app(d) == state.applicationId());
        Function<ConstraintDefinition, ConstraintContext> projected = d -> {
            if (domain || app(d) == 0) return state;
            return new ConstraintContext(state.userId(), state.roleId(),
                    repository.filter(ConstraintScope.USER_ROLE, state.roleIds(), app(d)),
                    repository.filter(ConstraintScope.ROLE_PERMISSION, state.permissionIds(), app(d)), app(d), state.operation());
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

    @Override
    public void review(long application, List<ReviewGrant> revocations) {
        record Subject(long user, long dept) {}
        Map<Subject, Set<Long>> removals = new LinkedHashMap<>();
        for (ReviewGrant row : revocations) {
            if (repository.matches(row.user(), row.role(), row.grantId())) {
                removals.computeIfAbsent(new Subject(row.user(), row.department()), key -> new HashSet<>()).add(row.role());
            }
        }
        removals.forEach((subject, roles) -> domainRoles(subject.user(), subject.dept(), application, List.of(), roles));
    }

    /** 每条生效规则按主体集合检查一次。仅返回数量，避免泄露关联主体的信息。 */
    private ConstraintResult applicationStatus(long applicationId) {
        List<ConstraintDefinition> rules = list().stream().filter(ConstraintDefinition::enabled)
                .filter(d -> app(d) == 0 || app(d) == applicationId).toList();
        if (rules.isEmpty()) return new ConstraintResult(rules, List.of());
        List<ConstraintRepository.Sample> samples = repository.samples(applicationId);
        List<ConstraintViolation> errors = new ArrayList<>();
        for (ConstraintDefinition rule : rules) {
            ConstraintChecker checker = checkers.stream().filter(c -> c.supports(rule.type())).findFirst().orElse(null);
            if (checker == null || !checker.accepts(rule)) {
                errors.add(new ConstraintViolation(rule.id(),"CONSTRAINT_INVALID","约束未注册或参数无效"));
                continue;
            }
            boolean domain = "DOMAIN".equals(rule.params().get("kind"));
            boolean user = rule.scope() == ConstraintScope.USER_ROLE;
            long target = ((Number)rule.params().getOrDefault(user ? "userId" : "roleId", 0)).longValue();
            List<ConstraintViolation> matches = samples.stream()
                    .filter(s -> s.domain() == domain && s.scope() == rule.scope())
                    .map(s -> app(rule) == 0 ? s.complete() : s.inApplication())
                    .filter(c -> target == 0 || target == (user ? c.userId() : c.roleId()))
                    .map(c -> checker.validate(rule,c)).flatMap(Optional::stream).toList();
            if (!matches.isEmpty()) errors.add(new ConstraintViolation(rule.id(), matches.get(0).code(),
                    matches.size() + " 组关系不满足要求，" + matches.get(0).message()));
        }
        return new ConstraintResult(rules, errors);
    }
}
