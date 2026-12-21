package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.fullpower.domain.value.DomainException;
import java.util.*;

/** 删除前核对组织成员、管理范围与应用内目录依赖。 */
public final class DirectoryUsage {
    private DirectoryUsage() {}

    public static String formatRemaining(Object... countUnitPairs) {
        ArrayList<String> parts = new ArrayList<String>();
        for (int i = 0; i < countUnitPairs.length; i += 2) {
            long n = (Long) countUnitPairs[i];
            if (n > 0) parts.add(n + " " + countUnitPairs[i + 1]);
        }
        return String.join("、", parts);
    }

    public static void assertDepartmentDeletable(long[] usage) {
        String left = formatRemaining(usage[0], "名成员", usage[1], "名限定于该部门的管理员");
        if (!left.isEmpty()) {
            throw DomainException.conflict("部门下还有 " + left + "，请先移除后再删除");
        }
    }

    public static void assertApplicationDeletable(long[] usage) {
        String left = formatRemaining(usage[0], "个 API", usage[1], "个权限");
        if (!left.isEmpty()) {
            throw DomainException.conflict("软件下还有 " + left + "，请先删除，或改为停用");
        }
    }
}
