package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.fullpower.domain.value.DomainException;
import java.util.Map;
import com.melonhub.rbac.service.fullpower.domain.repository.AuthorizationStore;

@lombok.AllArgsConstructor
@lombok.Getter
public final class ApplicationPermission {
    public enum Kind { LOGIN, MENU, PAGE, BUTTON }

    @lombok.Setter private Long id;
    private long applicationId;
    private Long parentId;
    private String code;
    private String name;
    private Kind kind;
    private String route;
    private int sortOrder;
    private boolean enabled;

    @lombok.Getter(lombok.AccessLevel.NONE)
    private final AuthorizationStore repository;

    public static ApplicationPermission create(AuthorizationStore repository, long applicationId) {
        return new ApplicationPermission(repository, applicationId);
    }

    /** 领域对象负责选择创建或更新，复用调用方事务。 */
    public void save() { repository.save(this, id == null); }
    public void delete() { repository.delete(this); }

    private ApplicationPermission(AuthorizationStore repository, long applicationId) {
        this.repository = java.util.Objects.requireNonNull(repository);
        this.applicationId = applicationId;
    }

    /** 校验节点在应用权限树中的位置，再更新属性。 */
    public void configureInTree(Long parentId,
            String code, String name, Kind kind, String route, int sortOrder, boolean enabled) {
        if (id != null && this.kind != kind) {
            throw DomainException.conflict("已有权限节点的类型不可变更");
        }
        Map<Long, ApplicationPermission> tree = new java.util.HashMap<>();
        repository.permissions(applicationId).forEach(permission -> tree.put(permission.id(), permission));
        validateParent(tree, parentId, kind);
        this.parentId = parentId;
        this.code = code;
        this.name = name;
        this.kind = kind;
        this.route = route;
        this.sortOrder = sortOrder;
        this.enabled = enabled;
    }

    /** 校验根节点、父节点类型和祖先链。 */
    private void validateParent(Map<Long, ApplicationPermission> tree, Long parentId, Kind kind) {
        if (kind == Kind.LOGIN) {
            if (parentId != null) throw DomainException.bad("登录权限必须位于根节点");
            if (tree.values().stream().anyMatch(node -> node.kind() == Kind.LOGIN && !node.id().equals(id))) {
                throw DomainException.conflict("该应用已有登录权限");
            }
            return;
        }
        if (parentId == null) throw DomainException.bad("请选择同一应用的上级权限");
        ApplicationPermission parent = tree.get(parentId);
        if (parent == null) throw DomainException.bad("请选择同一应用的上级权限");
        if (parent.kind() == Kind.BUTTON
                || (kind == Kind.BUTTON && parent.kind() == Kind.LOGIN)) {
            throw DomainException.bad("上级权限的类型不适用");
        }
        for (ApplicationPermission ancestor = parent; ancestor != null; ancestor = tree.get(ancestor.parentId())) {
            if (ancestor.id().equals(id)) throw DomainException.conflict("权限树不能形成循环");
        }
    }

    public Long id() { return id; }
    public long applicationId() { return applicationId; }
    public Long parentId() { return parentId; }
    public String code() { return code; }
    public String name() { return name; }
    public Kind kind() { return kind; }
    public String route() { return route; }
    public int sortOrder() { return sortOrder; }
    public boolean enabled() { return enabled; }
}
