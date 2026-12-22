package com.melonhub.rbac.dao;

import com.melonhub.rbac.entity.*;
import com.melonhub.rbac.security.integrity.RecordProtection;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.springframework.stereotype.Component;

/** 同一事务内验证/签署明细和集合，批量获取签名避免逐条往返。 */
@Component
@lombok.RequiredArgsConstructor
public class RolePermissionIntegrity {
    private final EntityManager em;
    private final RecordProtection security;

    public void verify(List<GlobalRole> roles) {
        if (roles.isEmpty()) return;
        List<Long> ids = roles.stream().map(GlobalRole::id).toList();
        Map<Long, String> seals = new HashMap<>();
        em.createQuery("select s from RolePermissionSeal s where s.roleId in :ids", RolePermissionSeal.class)
                .setParameter("ids", ids).getResultList().forEach(s -> seals.put(s.getRoleId(), s.getSignature()));
        Map<Long, Set<Long>> members = new HashMap<>();
        for (PermissionLink link : links(ids)) {
            security.verify(link.getSignature(), "link", link.getRoleId(), link.getPermissionId());
            members.computeIfAbsent(link.getRoleId(), ignored -> new TreeSet<>()).add(link.getPermissionId());
        }
        for (GlobalRole role : roles) {
            Set<Long> actual = members.getOrDefault(role.id(), Set.of());
            if (!actual.equals(role.permissionIds())) throw RecordProtection.violation();
            security.verify(seals.get(role.id()), "permissions", role.id(), actual);
        }
    }

    public void seal(GlobalRole role) {
        for (PermissionLink link : links(List.of(role.id()))) {
            link.setSignature(security.sign("link", role.id(), link.getPermissionId()));
        }
        em.merge(new RolePermissionSeal(role.id(), security.sign("permissions", role.id(), new TreeSet<>(role.permissionIds()))));
        em.flush();
    }

    private List<PermissionLink> links(List<Long> ids) {
        return em.createQuery("select l from PermissionLink l where l.roleId in :ids", PermissionLink.class)
                .setParameter("ids", ids).getResultList();
    }
}
